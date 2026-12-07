package com.javadocassistant.evaluation;

import com.javadocassistant.generation.AnswerStatus;
import java.util.List;
import java.util.Objects;

/**
 * Question du jeu d'évaluation.
 *
 * @param expected         réponses acceptées ; vide pour une question hors sujet (sans réponse dans le corpus)
 * @param acceptedStatuses statuts de réponse corrects (étape 7) ; par défaut ANSWERED ou PARTIAL pour une question
 *                         avec réponse, REFUSED pour un piège
 */
public record EvalQuestion(String id, String category, String question, List<ExpectedAnswer> expected,
                           List<AnswerStatus> acceptedStatuses) {

    public EvalQuestion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(question, "question");
        category = category == null ? "" : category;
        expected = expected == null ? List.of() : List.copyOf(expected);
        if (acceptedStatuses == null || acceptedStatuses.isEmpty()) {
            acceptedStatuses = expected.isEmpty()
                    ? List.of(AnswerStatus.REFUSED)
                    : List.of(AnswerStatus.ANSWERED, AnswerStatus.PARTIAL);
        } else {
            acceptedStatuses = List.copyOf(acceptedStatuses);
        }
    }

    public EvalQuestion(String id, String category, String question, List<ExpectedAnswer> expected) {
        this(id, category, question, expected, null);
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
