package com.javadocassistant.evaluation;

import java.util.List;

/**
 * Résultat de la recherche pour une question.
 *
 * @param rank              rang (1 = premier) du premier passage correct, 0 s'il n'est pas dans le top-k
 * @param topScore          score du premier passage, qu'il soit correct ou non
 * @param firstCorrectScore score du premier passage correct, NaN s'il n'y en a pas
 * @param topResults        identifiants et citations des premiers passages, pour analyser les échecs
 * @param latencyMillis     durée de la recherche (embedding de la question compris), en millisecondes
 */
public record QuestionOutcome(
        String id,
        String category,
        String sourceType,
        String source,
        boolean offTopic,
        int rank,
        double topScore,
        double firstCorrectScore,
        List<String> topResults,
        double latencyMillis) {

    public QuestionOutcome {
        topResults = List.copyOf(topResults);
    }

    public boolean hitAt(int k) {
        return rank > 0 && rank <= k;
    }

    public double reciprocalRank() {
        return rank > 0 ? 1.0 / rank : 0.0;
    }
}
