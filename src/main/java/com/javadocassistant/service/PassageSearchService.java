package com.javadocassistant.service;

/** Recherche de passages sans appel au LLM (refus de la recherche compris : liste vide). */
public class PassageSearchService {

    private final PassageSearch search;
    private final int defaultK;

    public PassageSearchService(PassageSearch search, int defaultK) {
        this.search = search;
        this.defaultK = defaultK;
    }

    /** @param k nombre de passages, {@code null} pour la valeur par défaut */
    public FoundPassages find(String query, Integer k) {
        int count = k == null ? defaultK : k;
        var cleanQuery = query.strip();
        long start = System.nanoTime();
        var passages = search.search(cleanQuery, count);
        return new FoundPassages(cleanQuery, count, passages, (System.nanoTime() - start) / 1_000_000);
    }
}
