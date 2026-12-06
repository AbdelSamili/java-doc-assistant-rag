package com.javadocassistant.service;

import com.javadocassistant.retrieval.SearchResult;
import java.util.List;

/**
 * Recherche des passages pour une question, refus compris : liste vide si la question sort des sources.
 * En production : {@code RetrievalPipeline::search} ; dans les tests : une liste choisie à la main.
 */
@FunctionalInterface
public interface PassageSearch {

    List<SearchResult> search(String question, int k);
}
