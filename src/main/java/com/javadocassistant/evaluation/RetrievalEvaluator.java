package com.javadocassistant.evaluation;

import com.javadocassistant.retrieval.SearchResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

/**
 * Pose chaque question du jeu au moteur de recherche (top-k, sans seuil de score) et relève le rang
 * du premier passage correct.
 */
public final class RetrievalEvaluator {

    /** Profondeur de recherche : MRR@10, Hit@1/3/5. */
    public static final int DEPTH = 10;
    private static final int KEPT_RESULTS = 5;
    /** Passages sur lesquels porte le meilleur score (seuil de refus) : le k par défaut de l'application. */
    static final int BEST_SCORE_DEPTH = 5;

    private final AnswerMatcher matcher = new AnswerMatcher();
    private final BiFunction<String, Integer, List<SearchResult>> search;

    /** @param search recherche sans seuil : (question, k) → passages triés par score décroissant */
    public RetrievalEvaluator(BiFunction<String, Integer, List<SearchResult>> search) {
        this.search = search;
    }

    /**
     * Évalue toutes les questions. Une première recherche, non comptée, charge l'index et le modèle :
     * la latence mesurée ensuite est celle d'une question ordinaire (embedding compris).
     */
    public EvaluationResult evaluate(EvalDataset dataset) {
        if (!dataset.questions().isEmpty()) {
            search.apply(dataset.questions().getFirst().question(), DEPTH);
        }
        var outcomes = new ArrayList<QuestionOutcome>();
        for (EvalQuestion question : dataset.questions()) {
            outcomes.add(evaluate(question));
        }
        return new EvaluationResult(outcomes);
    }

    QuestionOutcome evaluate(EvalQuestion question) {
        long start = System.nanoTime();
        var results = search.apply(question.question(), DEPTH);
        double latencyMillis = (System.nanoTime() - start) / 1_000_000.0;
        int rank = 0;
        double firstCorrectScore = Double.NaN;
        for (int i = 0; i < results.size() && rank == 0; i++) {
            if (matcher.matchesAny(question.expected(), results.get(i).source())) {
                rank = i + 1;
                firstCorrectScore = results.get(i).score();
            }
        }
        var top = results.stream().limit(KEPT_RESULTS)
                .map(result -> String.format(Locale.ROOT, "%.3f %s", result.score(), result.source().citation()))
                .toList();
        // Meilleur score des passages qu'aurait l'application (k = 5) : c'est sur eux que porte le refus.
        // Le 1er n'est pas forcément le plus proche après reranking ou MMR.
        var answered = results.stream().limit(BEST_SCORE_DEPTH).toList();
        double topScore = answered.stream().mapToDouble(SearchResult::score).max().orElse(Double.NaN);
        double topRerankScore = answered.stream().filter(SearchResult::hasRerankScore)
                .mapToDouble(SearchResult::rerankScore).max().orElse(Double.NaN);
        return new QuestionOutcome(question.id(), question.category(), question.primarySourceType(),
                question.primarySource(), question.offTopic(), rank, topScore, topRerankScore, firstCorrectScore, top, latencyMillis);
    }
}
