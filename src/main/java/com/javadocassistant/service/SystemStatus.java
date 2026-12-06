package com.javadocassistant.service;

/**
 * État de l'application.
 *
 * @param up            faux si l'index est absent ou la base vectorielle injoignable
 * @param store         {@code pgvector} ou {@code memory}
 * @param storeReachable toujours vrai en mémoire ; en pgvector, résultat d'une connexion d'essai
 * @param chunkCount    chunks indexés, {@code null} si l'index est absent
 */
public record SystemStatus(boolean up, String store, boolean storeReachable, Integer chunkCount, String llmProvider,
                           String llmModel, boolean rerankerActive) {
}
