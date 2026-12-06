package com.javadocassistant.service;

import com.javadocassistant.generation.AnswerStatus;
import com.javadocassistant.generation.NumberedPassage;
import com.javadocassistant.generation.StructuredAnswer;
import java.util.List;
import java.util.Objects;

/**
 * Réponse finale : les cinq parties validées et les sources citées.
 *
 * @param passages         passages donnés au modèle, numérotés comme dans la réponse (vide si refus de la recherche)
 * @param cited            passages cités, le plus pertinent d'abord (ordre donné par le modèle)
 * @param removedCitations références [n] retirées car hors des passages fournis
 * @param bestPracticeMissing {@code bestPractice} vide alors qu'un passage fourni porte une recommandation
 */
public record AssistantAnswer(String question, StructuredAnswer answer, List<NumberedPassage> passages,
                              List<NumberedPassage> cited, int removedCitations, boolean bestPracticeMissing,
                              GenerationStats stats) {

    public AssistantAnswer {
        Objects.requireNonNull(question, "question");
        Objects.requireNonNull(answer, "answer");
        passages = List.copyOf(passages);
        cited = List.copyOf(cited);
        Objects.requireNonNull(stats, "stats");
    }

    public AnswerStatus status() {
        return answer.status();
    }

    public boolean refused() {
        return answer.status() == AnswerStatus.REFUSED;
    }
}
