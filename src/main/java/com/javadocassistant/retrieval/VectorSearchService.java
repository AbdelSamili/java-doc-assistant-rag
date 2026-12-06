package com.javadocassistant.retrieval;

import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.CosineSimilarity;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.RelevanceScore;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Recherche vectorielle : les k passages les plus proches d'une question, avec leur score
 * (similarité cosinus) et de quoi les citer. L'index est chargé au premier appel.
 */
public final class VectorSearchService {

    private final Supplier<? extends EmbeddingStore<TextSegment>> storeLoader;
    private final EmbeddingModel embeddingModel;
    private final EmbeddingModelKind modelKind;
    private final double minScore;
    private volatile EmbeddingStore<TextSegment> store;

    /**
     * @param storeLoader charge l'index (appelé une seule fois, au premier appel de {@link #search})
     * @param minScore    similarité cosinus minimale d'un résultat (0 : pas de filtre utile)
     */
    public VectorSearchService(Supplier<? extends EmbeddingStore<TextSegment>> storeLoader,
            EmbeddingModel embeddingModel, EmbeddingModelKind modelKind, double minScore) {
        this.storeLoader = Objects.requireNonNull(storeLoader, "storeLoader");
        this.embeddingModel = Objects.requireNonNull(embeddingModel, "embeddingModel");
        this.modelKind = Objects.requireNonNull(modelKind, "modelKind");
        this.minScore = minScore;
    }

    /** Les {@code k} passages les plus proches, du plus au moins similaire, au-dessus du score minimal. */
    public List<SearchResult> search(String question, int k) {
        return search(question, k, minScore);
    }

    /** Variante avec un score minimal explicite (l'évaluation demande les résultats sans filtre). */
    public List<SearchResult> search(String question, int k, double minCosine) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("La question est vide");
        }
        if (k <= 0) {
            throw new IllegalArgumentException("k doit être > 0 : " + k);
        }
        var queryEmbedding = embeddingModel.embed(modelKind.queryText(question.strip())).content();
        var request = EmbeddingSearchRequest.builder()
                .queryEmbedding(queryEmbedding)
                .maxResults(k)
                .minScore(RelevanceScore.fromCosineSimilarity(Math.max(-1.0, minCosine)))
                .build();
        return store().search(request).matches().stream().map(VectorSearchService::toResult).toList();
    }

    private static SearchResult toResult(EmbeddingMatch<TextSegment> match) {
        // Les deux stockages renvoient (cos + 1) / 2 : on revient à la similarité cosinus.
        double cosine = CosineSimilarity.fromRelevanceScore(match.score());
        var segment = match.embedded();
        // PGVector impose des UUID : l'id lisible du chunk est alors dans la métadonnée chunk_id.
        var chunkId = segment.metadata().getString(ChunkMetadata.CHUNK_ID);
        var id = chunkId != null ? chunkId : match.embeddingId();
        return new SearchResult(id, cosine, segment.text(), SourceReference.from(segment.metadata()));
    }

    private EmbeddingStore<TextSegment> store() {
        var loaded = store;
        if (loaded == null) {
            synchronized (this) {
                if (store == null) {
                    store = Objects.requireNonNull(storeLoader.get(), "index");
                }
                loaded = store;
            }
        }
        return loaded;
    }
}
