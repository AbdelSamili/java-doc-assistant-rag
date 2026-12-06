package com.javadocassistant.retrieval;

import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.ingestion.model.ChunkMetadata;
import dev.langchain4j.data.embedding.Embedding;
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
        requireValid(question, k);
        return matches(embedQuestion(question), k, minCosine).stream().map(VectorSearchService::toResult).toList();
    }

    /** Embedding de la question, avec le préfixe de requête propre au modèle (bge). */
    public Embedding embedQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("La question est vide");
        }
        return embeddingModel.embed(modelKind.queryText(question.strip())).content();
    }

    /** Les {@code n} passages les plus proches de l'embedding donné, sans filtre de score, avec leur embedding. */
    public List<Candidate> candidates(Embedding queryEmbedding, int n) {
        if (n <= 0) {
            throw new IllegalArgumentException("n doit être > 0 : " + n);
        }
        return matches(queryEmbedding, n, -1.0).stream().map(VectorSearchService::toCandidate).toList();
    }

    private List<EmbeddingMatch<TextSegment>> matches(Embedding queryEmbedding, int k, double minCosine) {
        var request = EmbeddingSearchRequest.builder()
                .queryEmbedding(queryEmbedding)
                .maxResults(k)
                .minScore(RelevanceScore.fromCosineSimilarity(Math.max(-1.0, minCosine)))
                .build();
        return store().search(request).matches();
    }

    private static void requireValid(String question, int k) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("La question est vide");
        }
        if (k <= 0) {
            throw new IllegalArgumentException("k doit être > 0 : " + k);
        }
    }

    private static Candidate toCandidate(EmbeddingMatch<TextSegment> match) {
        var segment = match.embedded();
        return new Candidate(idOf(match), segment.text(), SourceReference.from(segment.metadata()), match.embedding());
    }

    private static SearchResult toResult(EmbeddingMatch<TextSegment> match) {
        // Les deux stockages renvoient (cos + 1) / 2 : on revient à la similarité cosinus.
        double cosine = CosineSimilarity.fromRelevanceScore(match.score());
        var segment = match.embedded();
        return new SearchResult(idOf(match), cosine, segment.text(), SourceReference.from(segment.metadata()));
    }

    /** PGVector impose des UUID : l'id lisible du chunk est alors dans la métadonnée chunk_id. */
    private static String idOf(EmbeddingMatch<TextSegment> match) {
        var chunkId = match.embedded().metadata().getString(ChunkMetadata.CHUNK_ID);
        return chunkId != null ? chunkId : match.embeddingId();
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
