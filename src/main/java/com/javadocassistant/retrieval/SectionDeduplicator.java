package com.javadocassistant.retrieval;

import java.util.HashMap;
import java.util.List;

/**
 * Limite le nombre de passages d'une même section ({@link Candidate#sectionKey()}) : des chunks voisins
 * d'une section disent souvent la même chose et prendraient toutes les places du top k.
 */
public final class SectionDeduplicator {

    private final int maxPerSection;

    /** @param maxPerSection au plus N passages par section, dans l'ordre reçu (0 : pas de limite) */
    public SectionDeduplicator(int maxPerSection) {
        if (maxPerSection < 0) {
            throw new IllegalArgumentException("maxPerSection doit être >= 0 : " + maxPerSection);
        }
        this.maxPerSection = maxPerSection;
    }

    /** Les passages dans le même ordre, sans ceux qui dépassent la limite de leur section. */
    public List<RankedCandidate> limit(List<RankedCandidate> ranked) {
        if (maxPerSection == 0) {
            return List.copyOf(ranked);
        }
        var counts = new HashMap<String, Integer>();
        return ranked.stream()
                .filter(r -> counts.merge(r.candidate().sectionKey(), 1, Integer::sum) <= maxPerSection)
                .toList();
    }
}
