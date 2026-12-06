package com.javadocassistant.evaluation;

import java.util.List;
import java.util.Objects;

/**
 * Question du jeu d'évaluation.
 *
 * @param expected réponses acceptées ; vide pour une question hors sujet (sans réponse dans le corpus)
 */
public record EvalQuestion(String id, String category, String question, List<ExpectedAnswer> expected) {

    public EvalQuestion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(question, "question");
        category = category == null ? "" : category;
        expected = expected == null ? List.of() : List.copyOf(expected);
    }

    public boolean offTopic() {
        return expected.isEmpty();
    }

    /** Type de la première réponse attendue (book, style-guide, official-doc), ou off-topic. */
    public String primarySourceType() {
        return offTopic() ? "off-topic" : expected.getFirst().sourceType();
    }

    /** Source de la première réponse attendue, ou off-topic. */
    public String primarySource() {
        return offTopic() ? "off-topic" : expected.getFirst().sourceLabel();
    }
}
