package com.javadocassistant.retrieval;

import java.util.List;

/**
 * Reclasse des passages candidats selon leur pertinence pour la question : un score par passage,
 * dans le même ordre ; plus il est élevé, plus le passage est pertinent.
 */
@FunctionalInterface
public interface Reranker {

    double[] scores(String question, List<Candidate> candidates);
}
