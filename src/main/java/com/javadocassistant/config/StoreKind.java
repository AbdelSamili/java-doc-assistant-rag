package com.javadocassistant.config;

/** Stockage des vecteurs utilisé par la recherche ({@code assistant.store}). */
public enum StoreKind {

    /** Index JSON chargé en mémoire ({@code InMemoryEmbeddingStore}) : défaut, aucun service externe. */
    MEMORY,

    /** PostgreSQL + pgvector (voir docker-compose.yml), chargé depuis l'index JSON. */
    PGVECTOR
}
