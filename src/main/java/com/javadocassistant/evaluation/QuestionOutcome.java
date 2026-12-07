package com.javadocassistant.evaluation;

import java.util.List;

/**
 * Résultat de la recherche pour une question.
 *
 * @param rank              rang (1 = premier) du premier passage correct, 0 s'il n'est pas dans le top-k
 * @param topScore          meilleure similarité cosinus des passages renvoyés, qu'ils soient corrects ou non
 * @param topRerankScore    meilleur score du reranker, NaN sans reranker
 * @param keptRerankScore   meilleur score du reranker parmi les passages que l'application garde (similarité
 *                          cosinus au moins égale à son score minimal) : c'est sur lui que porte son refus ;
 *                          moins l'infini si le filtre cosinus les écarte tous (refus sans reranker), NaN sans
 *                          reranker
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
        double topRerankScore,
        double keptRerankScore,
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
