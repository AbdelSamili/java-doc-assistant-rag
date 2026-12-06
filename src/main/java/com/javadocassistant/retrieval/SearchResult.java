package com.javadocassistant.retrieval;

import java.util.Objects;

/**
 * Passage retrouvé pour une question.
 *
 * @param id          identifiant du chunk dans l'index ({@code source#index})
 * @param score       similarité cosinus entre la question et le passage (entre -1 et 1)
 * @param text        texte du chunk (sans le chemin titre › chapitre › section)
 * @param source      de quoi citer le passage
 * @param rerankScore score du cross-encoder (logit), NaN si le reranker n'a pas été appliqué
 */
public record SearchResult(String id, double score, String text, SourceReference source, double rerankScore) {

    public SearchResult {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(source, "source");
    }

    /** Passage sans score de reranker. */
    public SearchResult(String id, double score, String text, SourceReference source) {
        this(id, score, text, source, Double.NaN);
    }

    public boolean hasRerankScore() {
        return !Double.isNaN(rerankScore);
    }
}
