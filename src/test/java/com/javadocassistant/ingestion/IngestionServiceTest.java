package com.javadocassistant.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.ingestion.html.StyleGuideHtmlReaderTest;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.ingestion.index.ManifestStore;
import com.javadocassistant.ingestion.markdown.DevJavaMarkdownReaderTest;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.ingestion.pdf.FakeBookPdf;
import com.javadocassistant.ingestion.report.IngestionReport;
import com.javadocassistant.ingestion.report.IngestionReportPrinter;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

/** Ingestion de bout en bout sur un corpus factice, avec un faux modèle d'embedding (pas d'ONNX). */
class IngestionServiceTest {

    @TempDir
    Path tempDir;

    private CorpusLayout corpus;
    private IndexPaths paths;
    private final FakeEmbeddingModel embeddingModel = new FakeEmbeddingModel();

    @BeforeEach
    void createFakeCorpus() throws IOException {
        var root = tempDir.resolve("raw");
        FakeBookPdf.create(Files.createDirectories(root.resolve("books")).resolve("fake-book.pdf"));
        Files.writeString(Files.createDirectories(root.resolve("styleguide")).resolve("javaguide.html"),
                StyleGuideHtmlReaderTest.FAKE_GUIDE);
        var learn = Files.createDirectories(root.resolve("devjava/app/pages/learn/01_tutorial"));
        Files.writeString(learn.resolve("01_widgets.md"), DevJavaMarkdownReaderTest.PAGE_WITH_SLUG);
        corpus = new CorpusLayout(root);
        paths = IndexPaths.forEmbeddingsFile(tempDir.resolve("index").resolve("embeddings.json"));
    }

    @Test
    void buildsIndexManifestAndReadableChunks() throws IOException {
        IngestionReport report = service(false).run();

        assertThat(report.rebuilt()).isTrue();
        assertThat(report.sources()).extracting(source -> source.sourceId())
                .containsExactlyInAnyOrder("fake-book.pdf", "javaguide.html", "dev.java");
        var book = report.sources().stream().filter(source -> source.sourceId().equals("fake-book.pdf")).findFirst().orElseThrow();
        assertThat(book.unitsRead()).isEqualTo(5);
        assertThat(book.unitsDiscarded()).isEqualTo(1);
        assertThat(report.samples()).hasSize(3);

        var store = InMemoryEmbeddingStore.fromFile(paths.embeddings());
        var all = store.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(embeddingModel.embed("widget").content()).maxResults(1000).minScore(0.0).build());
        assertThat(all.matches()).hasSize(report.totalChunks());
        assertThat(all.matches()).allSatisfy(match ->
                assertThat(match.embedded().metadata().getString(ChunkMetadata.SOURCE_TYPE)).isNotBlank());

        var lines = Files.readAllLines(paths.chunks());
        assertThat(lines).hasSize(report.totalChunks());
        var firstLine = JsonMapper.builder().build().readValue(lines.getFirst(), Map.class);
        assertThat(firstLine).containsKeys("id", "source_type", "title", "chapter", "section", "has_code", "text");

        var manifest = new ManifestStore(paths.manifest()).load().orElseThrow();
        assertThat(manifest.chunkCount()).isEqualTo(report.totalChunks());
        assertThat(manifest.sourceHashes()).containsKeys(
                "books/fake-book.pdf", "styleguide/javaguide.html", "devjava/app/pages/learn/01_tutorial/01_widgets.md");
        assertThat(Files.readString(paths.report())).contains("fake-book.pdf", "Chunks");
    }

    @Test
    void skipsRebuildWhenNothingChangedAndRebuildsWhenASourceChanges() throws IOException {
        service(false).run();
        int callsAfterFirstBuild = embeddingModel.calls.get();

        assertThat(service(false).run().rebuilt()).isFalse();
        assertThat(embeddingModel.calls.get()).isEqualTo(callsAfterFirstBuild);

        Files.writeString(corpus.root().resolve("styleguide/javaguide.html"),
                StyleGuideHtmlReaderTest.FAKE_GUIDE.replace("one screen", "one small screen"));
        assertThat(service(false).run().rebuilt()).isTrue();

        assertThat(service(true).run().rebuilt()).as("reconstruction forcée").isTrue();
    }

    @Test
    void reportNeverContainsChunkText() throws IOException {
        var report = service(false).run();
        var printed = new IngestionReportPrinter().format(report);
        assertThat(printed).doesNotContain("encapsulation", "UpperCamelCase", "building blocks");
    }

    private IngestionService service(boolean forceRebuild) {
        var settings = new AssistantProperties.Ingestion(60, 120, 0.15, 0.10, 4, forceRebuild,
                Map.of("fake-book", "The Fake Widget Book"));
        return new IngestionService(settings, corpus, paths, embeddingModel);
    }

    /** Embedding déterministe dérivé des caractères du texte (dimension 384, comme le vrai modèle). */
    static final class FakeEmbeddingModel implements EmbeddingModel {

        final AtomicInteger calls = new AtomicInteger();

        @Override
        public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
            calls.incrementAndGet();
            return Response.from(segments.stream().map(segment -> vectorOf(segment.text())).toList());
        }

        @Override
        public int dimension() {
            return 384;
        }

        private static Embedding vectorOf(String text) {
            var vector = new float[384];
            for (int i = 0; i < text.length(); i++) {
                vector[(text.charAt(i) * 31 + i) % 384] += 1;
            }
            vector[0] += 1;
            return Embedding.from(vector);
        }
    }
}
