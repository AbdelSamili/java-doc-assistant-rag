package com.javadocassistant.retrieval;

import dev.langchain4j.store.embedding.CosineSimilarity;
import java.util.ArrayList;
import java.util.List;

/**
 * Maximal Marginal Relevance : choisit les passages un à un en préférant ceux qui sont pertinents
 * <em>et</em> différents de ceux déjà choisis :
 * {@code λ · pertinence − (1 − λ) · max cosinus avec les passages déjà choisis}.
 *
 * <p>La pertinence est le score de l'étape précédente (cosinus, ou score RRF en hybride), ramené sur
 * [0, 1] par min-max : MMR respecte donc l'ordre hybride au lieu de revenir au seul cosinus.
 * Avec λ = 1, l'ordre reçu est conservé.
 */
public final class MaximalMarginalRelevance {

    private final double lambda;

    public MaximalMarginalRelevance(double lambda) {
        if (lambda < 0.0 || lambda > 1.0) {
            throw new IllegalArgumentException("lambda doit être dans [0, 1] : " + lambda);
        }
        this.lambda = lambda;
    }

    /** Les {@code k} passages choisis, dans l'ordre du choix (score MMR décroissant au moment du choix). */
    public List<RankedCandidate> select(List<RankedCandidate> ranked, int k) {
        if (k <= 0) {
            throw new IllegalArgumentException("k doit être > 0 : " + k);
        }
        var relevance = normalizedScores(ranked);
        var remaining = new ArrayList<Integer>();
        for (int i = 0; i < ranked.size(); i++) {
            remaining.add(i);
        }
        var selected = new ArrayList<RankedCandidate>();
        while (selected.size() < k && !remaining.isEmpty()) {
            int best = -1;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (int index : remaining) {
                double redundancy = maxSimilarity(ranked.get(index).candidate(), selected);
                double score = lambda * relevance[index] - (1.0 - lambda) * redundancy;
                if (score > bestScore) { // à égalité, le premier (mieux classé) l'emporte
                    bestScore = score;
                    best = index;
                }
            }
            selected.add(ranked.get(best));
            remaining.remove(Integer.valueOf(best));
        }
        return List.copyOf(selected);
    }

    private static double maxSimilarity(Candidate candidate, List<RankedCandidate> selected) {
        double max = 0.0;
        for (RankedCandidate chosen : selected) {
            max = Math.max(max, CosineSimilarity.between(candidate.embedding(), chosen.candidate().embedding()));
        }
        return max;
    }

    /** Scores ramenés sur [0, 1] ; tous égaux (ou un seul passage) : 1. */
    private static double[] normalizedScores(List<RankedCandidate> ranked) {
        double min = ranked.stream().mapToDouble(RankedCandidate::score).min().orElse(0.0);
        double max = ranked.stream().mapToDouble(RankedCandidate::score).max().orElse(0.0);
        var result = new double[ranked.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = max > min ? (ranked.get(i).score() - min) / (max - min) : 1.0;
        }
        return result;
    }
}
