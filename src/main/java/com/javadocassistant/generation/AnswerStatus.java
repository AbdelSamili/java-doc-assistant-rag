package com.javadocassistant.generation;

/** Ce que les passages ont permis de faire. */
public enum AnswerStatus {
    /** Les passages couvrent la question. */
    ANSWERED,
    /** Les passages ne couvrent qu'une partie de la question (signalé dans {@code caveats}). */
    PARTIAL,
    /** Les passages ne permettent pas de répondre (refus de la recherche ou du modèle). */
    REFUSED
}
