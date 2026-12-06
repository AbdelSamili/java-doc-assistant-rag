package com.javadocassistant.retrieval;

import java.util.Objects;

/**
 * Passage retrouvé pour une question.
 *
 * @param id     identifiant du chunk dans l'index ({@code source#index})
 * @param score  similarité cosinus entre la question et le passage (entre -1 et 1)
 * @param text   texte du chunk (sans le chemin titre › chapitre › section)
 * @param source de quoi citer le passage
 */
public record SearchResult(String id, double score, String text, SourceReference source) {

    public SearchResult {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(source, "source");
    }
}
