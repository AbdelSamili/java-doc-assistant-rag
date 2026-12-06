package com.javadocassistant.service;

import com.javadocassistant.retrieval.SearchResult;
import java.util.List;

/** Passages trouvés par la recherche seule (sans LLM) et sa durée. */
public record FoundPassages(String query, int k, List<SearchResult> passages, long searchMillis) {

    public FoundPassages {
        passages = List.copyOf(passages);
    }
}
