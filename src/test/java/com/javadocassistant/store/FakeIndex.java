package com.javadocassistant.store;

import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.ingestion.chunking.ChunkingParameters;
import com.javadocassistant.ingestion.chunking.SectionParameters;
import com.javadocassistant.ingestion.index.IndexManifest;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.ingestion.index.ManifestStore;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.ingestion.model.SourceType;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Petit index factice (textes écrits pour les tests) au format de l'étape 2 : {@code embeddings.json} +
 * {@code manifest.json}. Vecteurs de 384 dimensions choisis à la main sur trois axes.
 */
final class FakeIndex {

    static final EmbeddingModelKind MODEL = EmbeddingModelKind.ALL_MINILM_L6_V2;
    static final int DIMENSION = MODEL.dimension();

    private FakeIndex() {
    }

    static InMemoryEmbeddingStore<TextSegment> store() {
        var store = new InMemoryEmbeddingStore<TextSegment>();
        add(store, "widgets.pdf#0", vector(1, 0.05f, 0),
                "Builders help when a constructor needs many optional parameters, and the result stays immutable.",
                book("Item 1: Build widgets", "10", "12", true));
        add(store, "widgets.pdf#1", vector(0.8f, 0.6f, 0.02f),
                "Static factory methods have names, unlike constructors.",
                book("Item 2: Name factories", "xiv", "xv", false));
        add(store, "gadgets.md#0", vector(0.1f, 0, 0.995f),
                "Records are transparent carriers for immutable data.",
                new ChunkMetadata(SourceType.OFFICIAL_DOC, "dev.java/gadgets.md", "Gadgets", "Basics",
                        "Creating gadgets", null, null, null, null, "https://dev.java/learn/gadgets/#creating", true,
                        0, 8));
        add(store, "style.html#0", vector(0, 0.5f, 0.866f),
                "Each line holds at most one hundred characters.",
                new ChunkMetadata(SourceType.STYLE_GUIDE, "style.html", "Style Guide", "", "Column limit", null,
                        null, null, null, "https://example.org/style#limit", false, 0, 7));
        return store;
    }

    /** Écrit l'index et son manifeste dans {@code directory}. */
    static IndexPaths write(Path directory, Instant createdAt) throws IOException {
        var paths = IndexPaths.forEmbeddingsFile(directory.resolve("embeddings.json"));
        var store = store();
        store.serializeToFile(paths.embeddings());
        var manifest = new IndexManifest(1, MODEL.displayName(), DIMENSION, new ChunkingParameters(120, 190, 0.0),
                new SectionParameters(80, List.of(), false), 0.1, Map.of("fake.pdf", "abc"), createdAt, 4);
        new ManifestStore(paths.manifest()).save(manifest);
        return paths;
    }

    static float[] vector(float x, float y, float z) {
        var vector = new float[DIMENSION];
        vector[0] = x;
        vector[1] = y;
        vector[2] = z;
        return vector;
    }

    /** « x », « y », « z » : vecteur unitaire sur l'axe correspondant ; tout autre texte : diagonale x+y. */
    static EmbeddingModel axisModel() {
        return new EmbeddingModel() {
            @Override
            public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
                return Response.from(segments.stream().map(segment -> Embedding.from(switch (segment.text()) {
                    case "x" -> vector(1, 0, 0);
                    case "y" -> vector(0, 1, 0);
                    case "z" -> vector(0, 0, 1);
                    default -> vector(0.7071f, 0.7071f, 0);
                })).toList());
            }
        };
    }

    private static void add(InMemoryEmbeddingStore<TextSegment> store, String id, float[] vector, String text,
            ChunkMetadata metadata) {
        store.add(id, Embedding.from(vector), TextSegment.from(text, metadata.toLangChainMetadata()));
    }

    private static ChunkMetadata book(String section, String from, String to, boolean hasCode) {
        return new ChunkMetadata(SourceType.BOOK, "widgets.pdf", "The Widget Book", "2 Widgets", section, from, to,
                20, 22, null, hasCode, 0, 15);
    }
}
