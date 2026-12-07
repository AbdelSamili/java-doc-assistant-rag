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
    private final double appMinCosine;

    /** @param search recherche sans seuil : (question, k) → passages triés par score décroissant */
    public RetrievalEvaluator(BiFunction<String, Integer, List<SearchResult>> search) {
        this(search, 0.0);
    }

    /**
     * @param appMinCosine score cosinus minimal de l'application ({@code assistant.retrieval.min-score}) : elle
     *                     écarte les passages en dessous avant d'appliquer le refus du reranker
     */
    public RetrievalEvaluator(BiFunction<String, Integer, List<SearchResult>> search, double appMinCosine) {
        this.search = search;
        this.appMinCosine = appMinCosine;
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
        // L'application écarte d'abord les passages sous son score cosinus minimal, puis refuse si le meilleur
        // score du reranker des passages restants est sous le seuil : même calcul ici.
        var kept = answered.stream().filter(result -> result.score() >= appMinCosine).toList();
        double keptRerankScore = Double.isNaN(topRerankScore) ? Double.NaN
                : kept.isEmpty() ? Double.NEGATIVE_INFINITY
                : kept.stream().filter(SearchResult::hasRerankScore).mapToDouble(SearchResult::rerankScore).max()
                        .orElse(Double.NEGATIVE_INFINITY);
        return new QuestionOutcome(question.id(), question.category(), question.primarySourceType(),
                question.primarySource(), question.offTopic(), rank, topScore, topRerankScore, keptRerankScore,
                firstCorrectScore, top, latencyMillis);
    }
}
