package com.javadocassistant.evaluation;

import java.util.List;

/**
 * Métriques sur un groupe de questions avec réponse (les questions hors sujet sont ignorées).
 * Hit@k : part des questions dont un passage correct est dans les k premiers ; MRR : moyenne de 1/rang.
 */
public record RetrievalMetrics(int questions, double hitAt1, double hitAt3, double hitAt5, double mrr) {

    public static RetrievalMetrics of(List<QuestionOutcome> outcomes) {
        var answerable = outcomes.stream().filter(outcome -> !outcome.offTopic()).toList();
        if (answerable.isEmpty()) {
            return new RetrievalMetrics(0, 0, 0, 0, 0);
        }
        int count = answerable.size();
        return new RetrievalMetrics(count,
                share(answerable, 1), share(answerable, 3), share(answerable, 5),
                answerable.stream().mapToDouble(QuestionOutcome::reciprocalRank).sum() / count);
    }

    private static double share(List<QuestionOutcome> outcomes, int k) {
        return outcomes.stream().filter(outcome -> outcome.hitAt(k)).count() / (double) outcomes.size();
    }
}
