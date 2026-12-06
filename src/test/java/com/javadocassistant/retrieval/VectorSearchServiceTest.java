package com.javadocassistant.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.ingestion.model.SourceType;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Recherche sur un petit index factice : vecteurs choisis à la main, pas d'ONNX. */
class VectorSearchServiceTest {

    private final InMemoryEmbeddingStore<TextSegment> store = new InMemoryEmbeddingStore<>();
    private final AtomicInteger loads = new AtomicInteger();
    private VectorSearchService service;

    @BeforeEach
    void buildIndex() {
        add("widgets.pdf#0", new float[] {1, 0, 0}, book("Item 1: Build widgets", "10", "12"));
        add("widgets.pdf#1", new float[] {0.8f, 0.6f, 0}, book("Item 2: Paint widgets", "13", "15"));
        add("guide#0", new float[] {0, 0, 1}, new ChunkMetadata(SourceType.OFFICIAL_DOC, "dev.java/gadgets.md",
                "Gadgets", "Basics", "Creating gadgets", null, null, null, null,
                "https://dev.java/learn/gadgets/#creating", true, 0, 40));
        service = new VectorSearchService(() -> {
            loads.incrementAndGet();
            return store;
        }, new AxisEmbeddingModel(), EmbeddingModelKind.ALL_MINILM_L6_V2, 0.0);
    }

    @Test
    void returnsTheKNearestChunksSortedByCosineSimilarity() {
        var results = service.search("x", 2);

        assertThat(results).extracting(SearchResult::id).containsExactly("widgets.pdf#0", "widgets.pdf#1");
        assertThat(results.get(0).score()).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(results.get(1).score()).isCloseTo(0.8, org.assertj.core.data.Offset.offset(1e-6));
    }

    @Test
    void exposesSourceMetadataForCitation() {
        var book = service.search("x", 1).getFirst().source();
        assertThat(book.sourceType()).isEqualTo("book");
        assertThat(book.citation()).isEqualTo("The Widget Book › 2 Widgets › Item 1: Build widgets, p. 10-12");

        var doc = service.search("z", 1).getFirst().source();
        assertThat(doc.url()).isEqualTo("https://dev.java/learn/gadgets/#creating");
        assertThat(doc.pageStart()).isNull();
        assertThat(doc.citation()).isEqualTo("Gadgets › Basics › Creating gadgets (https://dev.java/learn/gadgets/#creating)");
    }

    @Test
    void filtersResultsBelowTheMinimumScore() {
        assertThat(service.search("x", 3, 0.9)).extracting(SearchResult::id).containsExactly("widgets.pdf#0");
        assertThat(service.search("x", 3, -1.0)).hasSize(3);
    }

    @Test
    void loadsTheIndexOnlyOnceAndRejectsInvalidInput() {
        service.search("x", 1);
        service.search("y", 1);
        assertThat(loads.get()).isEqualTo(1);
        assertThatThrownBy(() -> service.search(" ", 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search("x", 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void prefersTheChunkIdMetadataOverAStoreUuid() {
        var uuidStore = new InMemoryEmbeddingStore<TextSegment>();
        var metadata = book("Item 1: Build widgets", "10", "12").toLangChainMetadata()
                .put(ChunkMetadata.CHUNK_ID, "widgets.pdf#0");
        uuidStore.add("6f1c2a52-8d1e-3c39-9a47-1f0e2b7c5d10", Embedding.from(new float[] {1, 0, 0}),
                TextSegment.from("text", metadata));
        var uuidService = new VectorSearchService(() -> uuidStore, new AxisEmbeddingModel(),
                EmbeddingModelKind.ALL_MINILM_L6_V2, 0.0);

        assertThat(uuidService.search("x", 1)).extracting(SearchResult::id).containsExactly("widgets.pdf#0");
    }

    private void add(String id, float[] vector, ChunkMetadata metadata) {
        store.add(id, Embedding.from(vector), TextSegment.from("text of " + id, metadata.toLangChainMetadata()));
    }

    private static ChunkMetadata book(String section, String from, String to) {
        return new ChunkMetadata(SourceType.BOOK, "widgets.pdf", "The Widget Book", "2 Widgets", section, from, to,
                Integer.parseInt(from) + 10, Integer.parseInt(to) + 10, null, false, 0, 300);
    }

    /** « x », « y », « z » : vecteur unitaire sur l'axe correspondant. */
    private static final class AxisEmbeddingModel implements EmbeddingModel {

        @Override
        public Response<List<Embedding>> embedAll(List<TextSegment> segments) {
            return Response.from(segments.stream().map(segment -> switch (segment.text()) {
                case "x" -> Embedding.from(new float[] {1, 0, 0});
                case "y" -> Embedding.from(new float[] {0, 1, 0});
                default -> Embedding.from(new float[] {0, 0, 1});
            }).toList());
        }
    }
}
