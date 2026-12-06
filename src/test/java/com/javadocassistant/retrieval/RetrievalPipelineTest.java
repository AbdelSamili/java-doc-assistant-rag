package com.javadocassistant.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.javadocassistant.config.AssistantProperties.Diversity;
import com.javadocassistant.config.AssistantProperties.Hybrid;
import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.ingestion.model.SourceType;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Chaîne complète sur un index factice (vecteurs 3D choisis à la main) et une fausse recherche plein texte. */
class RetrievalPipelineTest {

    private static final Hybrid HYBRID = new Hybrid(true, 10, 10, 60);

    private final InMemoryEmbeddingStore<TextSegment> store = new InMemoryEmbeddingStore<>();
    private VectorSearchService vectorSearch;

    /** Le plein texte trouve en tête un passage lointain pour le vecteur, qui partage les mots de la question. */
    private final TextSearch textSearch = (question, limit) -> List.of(
            candidate("lexical#0", "Item 9", new float[] {0, 0.6f, 0.8f}),
            candidate("widgets#0", "Item 1", new float[] {1, 0, 0}));

    @BeforeEach
    void buildIndex() {
        add("widgets#0", "Item 1", new float[] {1, 0, 0});
        add("widgets#1", "Item 1", new float[] {0.98f, 0.2f, 0});
        add("widgets#2", "Item 1", new float[] {0.96f, 0.28f, 0});
        add("gadgets#0", "Item 2", new float[] {0.9f, 0, 0.44f});
        add("lexical#0", "Item 9", new float[] {0, 0.6f, 0.8f});
        vectorSearch = new VectorSearchService(() -> store, new AxisEmbeddingModel(),
                EmbeddingModelKind.ALL_MINILM_L6_V2, 0.0);
    }

    @Test
    void withoutOptionalStepsItIsThePlainVectorSearch() {
        var pipeline = new RetrievalPipeline(vectorSearch, null, Hybrid.DISABLED, Diversity.DISABLED, 0.0);

        assertThat(ids(pipeline.search("x", 3, -1.0)))
                .isEqualTo(ids(vectorSearch.search("x", 3, -1.0)))
                .containsExactly("widgets#0", "widgets#1", "widgets#2");
    }

    @Test
    void hybridSearchBringsUpAPassageFoundByTheTextSearchWithItsRealCosine() {
        var pipeline = new RetrievalPipeline(vectorSearch, textSearch, HYBRID, Diversity.DISABLED, 0.0);

        var results = pipeline.search("x", 3, -1.0);

        // widgets#0 : 1er des deux côtés ; lexical#0 : 1er en plein texte, 5e en vecteur.
        assertThat(ids(results)).containsExactly("widgets#0", "lexical#0", "widgets#1");
        assertThat(results.get(1).score()).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void sectionLimitLeavesRoomForOtherSections() {
        var pipeline = new RetrievalPipeline(vectorSearch, null, Hybrid.DISABLED, new Diversity(1, false, 1.0), 0.0);

        assertThat(ids(pipeline.search("x", 3, -1.0))).containsExactly("widgets#0", "gadgets#0", "lexical#0");
    }

    @Test
    void mmrPrefersAPassageThatAddsSomethingNew() {
        var pipeline = new RetrievalPipeline(vectorSearch, null, Hybrid.DISABLED, new Diversity(0, true, 0.3), 0.0);

        var top2 = ids(pipeline.search("x", 2, -1.0));

        assertThat(top2.getFirst()).isEqualTo("widgets#0");
        assertThat(top2.get(1)).isNotEqualTo("widgets#1");
    }

    @Test
    void filtersFinalResultsByCosineSimilarity() {
        var pipeline = new RetrievalPipeline(vectorSearch, textSearch, HYBRID, Diversity.DISABLED, 0.5);

        assertThat(pipeline.search("x", 5)).extracting(SearchResult::score).allMatch(score -> score >= 0.5);
        assertThat(ids(pipeline.search("x", 5))).doesNotContain("lexical#0");
    }

    @Test
    void refusesHybridSearchWithoutTextSearch() {
        assertThatThrownBy(() -> new RetrievalPipeline(vectorSearch, null, HYBRID, Diversity.DISABLED, 0.0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private void add(String id, String section, float[] vector) {
        var metadata = metadata(section).toLangChainMetadata().put(ChunkMetadata.CHUNK_ID, id);
        store.add(id, Embedding.from(vector), TextSegment.from("text of " + id, metadata));
    }

    private static Candidate candidate(String id, String section, float[] vector) {
        var metadata = metadata(section).toLangChainMetadata().put(ChunkMetadata.CHUNK_ID, id);
        return new Candidate(id, "text of " + id, SourceReference.from(metadata), Embedding.from(vector));
    }

    private static ChunkMetadata metadata(String section) {
        return new ChunkMetadata(SourceType.BOOK, "widgets.pdf", "The Widget Book", "2 Widgets", section, "10", "12",
                20, 22, null, false, 0, 150);
    }

    private static List<String> ids(List<SearchResult> results) {
        return results.stream().map(SearchResult::id).toList();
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
