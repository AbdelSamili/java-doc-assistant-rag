package com.javadocassistant.retrieval;

import java.util.Objects;

/**
 * Candidat avec le score de classement de l'étape qui l'a produit (cosinus seul, ou score RRF).
 */
public record RankedCandidate(Candidate candidate, double score) {

    public RankedCandidate {
        Objects.requireNonNull(candidate, "candidate");
    }
}
