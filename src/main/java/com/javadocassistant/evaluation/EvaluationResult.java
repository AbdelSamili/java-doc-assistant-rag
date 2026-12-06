package com.javadocassistant.evaluation;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Résultats d'une évaluation : détail par question, métriques globales et par groupe. */
public record EvaluationResult(List<QuestionOutcome> outcomes) {

    public static final String PARAPHRASED = "paraphrased";
    public static final String OTHERS = "autres (vocabulaire des titres)";

    public EvaluationResult {
        outcomes = List.copyOf(outcomes);
    }

    public RetrievalMetrics total() {
        return RetrievalMetrics.of(outcomes);
    }

    /** Par type de source de la première réponse attendue (book, style-guide, official-doc). */
    public Map<String, RetrievalMetrics> bySourceType() {
        return groupBy(QuestionOutcome::sourceType);
    }

    /** Par source de la première réponse attendue (un livre, le style guide, dev.java). */
    public Map<String, RetrievalMetrics> bySource() {
        return groupBy(QuestionOutcome::source);
    }

    /** Par catégorie du jeu (basics, design-patterns, paraphrased...). */
    public Map<String, RetrievalMetrics> byCategory() {
        return groupBy(QuestionOutcome::category);
    }

    /**
     * Questions paraphrasées (problème de développeur, sans les mots des titres) contre toutes les autres :
     * l'écart montre si la recherche suit le sens ou seulement les mots-clés.
     */
    public Map<String, RetrievalMetrics> paraphrasedVersusOthers() {
        return groupBy(outcome -> PARAPHRASED.equals(outcome.category()) ? PARAPHRASED : OTHERS);
    }

    /** Meilleur score des questions avec réponse (score du premier passage). */
    public List<Double> answerableTopScores() {
        return outcomes.stream().filter(outcome -> !outcome.offTopic()).map(QuestionOutcome::topScore).toList();
    }

    /** Meilleur score des questions hors sujet. */
    public List<Double> offTopicTopScores() {
        return outcomes.stream().filter(QuestionOutcome::offTopic).map(QuestionOutcome::topScore).toList();
    }

    /** Meilleur score du reranker des questions avec réponse (NaN sans reranker). */
    public List<Double> answerableTopRerankScores() {
        return outcomes.stream().filter(outcome -> !outcome.offTopic()).map(QuestionOutcome::topRerankScore).toList();
    }

    /** Meilleur score du reranker des questions hors sujet. */
    public List<Double> offTopicTopRerankScores() {
        return outcomes.stream().filter(QuestionOutcome::offTopic).map(QuestionOutcome::topRerankScore).toList();
    }

    /** Vrai si les scores du reranker sont présents. */
    public boolean hasRerankScores() {
        return outcomes.stream().anyMatch(outcome -> !Double.isNaN(outcome.topRerankScore()));
    }

    /** Latence moyenne et médiane par question (toutes les questions, hors sujet comprises). */
    public Latency latency() {
        var values = outcomes.stream().mapToDouble(QuestionOutcome::latencyMillis).sorted().toArray();
        if (values.length == 0) {
            return new Latency(0, 0, 0);
        }
        double mean = Arrays.stream(values).average().orElse(0);
        double median = values.length % 2 == 1 ? values[values.length / 2]
                : (values[values.length / 2 - 1] + values[values.length / 2]) / 2;
        return new Latency(mean, median, values[values.length - 1]);
    }

    /** Latence d'une recherche, en millisecondes. */
    public record Latency(double meanMillis, double medianMillis, double maxMillis) {
    }

    private Map<String, RetrievalMetrics> groupBy(Function<QuestionOutcome, String> key) {
        return outcomes.stream().filter(outcome -> !outcome.offTopic())
                .collect(Collectors.groupingBy(key, TreeMap::new, Collectors.collectingAndThen(Collectors.toList(),
                        RetrievalMetrics::of)));
    }
}
