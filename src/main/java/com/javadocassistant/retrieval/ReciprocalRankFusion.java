package com.javadocassistant.retrieval;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Reciprocal Rank Fusion : combine plusieurs classements sans comparer leurs scores (cosinus et
 * {@code ts_rank} n'ont pas la même échelle). Chaque passage reçoit la somme de {@code 1 / (k + rang)}
 * sur les classements où il figure (rang à partir de 1) ; un passage bien placé des deux côtés passe devant.
 */
public final class ReciprocalRankFusion {

    private final int k;

    /** @param k constante de lissage : plus elle est grande, moins les premiers rangs pèsent (60 est l'usage) */
    public ReciprocalRankFusion(int k) {
        if (k <= 0) {
            throw new IllegalArgumentException("k doit être > 0 : " + k);
        }
        this.k = k;
    }

    /** Passages fusionnés, par score RRF décroissant ; égalités départagées par id pour un ordre stable. */
    public List<RankedCandidate> fuse(List<List<Candidate>> rankings) {
        var scores = new LinkedHashMap<String, Double>();
        var candidates = new LinkedHashMap<String, Candidate>();
        for (List<Candidate> ranking : rankings) {
            var seen = new HashSet<String>();
            int rank = 0;
            for (Candidate candidate : ranking) {
                if (!seen.add(candidate.id())) {
                    continue; // doublon dans un même classement : seul le meilleur rang compte
                }
                rank++;
                scores.merge(candidate.id(), 1.0 / (k + rank), Double::sum);
                candidates.putIfAbsent(candidate.id(), candidate);
            }
        }
        return scores.entrySet().stream()
                .map(entry -> new RankedCandidate(candidates.get(entry.getKey()), entry.getValue()))
                .sorted(Comparator.comparingDouble(RankedCandidate::score).reversed()
                        .thenComparing(ranked -> ranked.candidate().id()))
                .toList();
    }
}
