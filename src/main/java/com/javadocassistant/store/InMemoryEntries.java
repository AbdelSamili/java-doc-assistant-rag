package com.javadocassistant.store;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import java.util.Comparator;
import java.util.List;

/**
 * Toutes les entrées (id, vecteur, segment) d'un {@link InMemoryEmbeddingStore}, qui n'offre pas de parcours :
 * une recherche sans limite avec un score minimal de 0 les renvoie toutes, car le score
 * {@code (cos + 1) / 2} d'un vecteur non nul est toujours positif ou nul.
 */
public final class InMemoryEntries {

    private InMemoryEntries() {
    }

    /** Entrées triées par id, pour un chargement reproductible. */
    public static List<EmbeddingMatch<TextSegment>> all(InMemoryEmbeddingStore<TextSegment> store, int dimension) {
        if (dimension <= 0) {
            throw new IllegalArgumentException("dimension doit être > 0 : " + dimension);
        }
        var axis = new float[dimension];
        axis[0] = 1f;
        var request = EmbeddingSearchRequest.builder()
                .queryEmbedding(Embedding.from(axis))
                .maxResults(Integer.MAX_VALUE)
                .minScore(0.0)
                .build();
        return store.search(request).matches().stream()
                .sorted(Comparator.comparing(EmbeddingMatch::embeddingId))
                .toList();
    }
}
