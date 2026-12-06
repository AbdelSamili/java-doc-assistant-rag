package com.javadocassistant.service;

/**
 * Coût de la génération d'une réponse.
 *
 * @param model          modèle utilisé ({@code none} si la recherche a refusé la question)
 * @param llmCalls       appels au LLM (0 : refus de la recherche ou réponse du cache ; 2 : JSON invalide au 1er essai)
 * @param fromCache      réponse lue dans le cache
 * @param searchMillis   durée de la recherche
 * @param llmMillis      durée cumulée des appels au LLM
 */
public record GenerationStats(String model, int llmCalls, boolean fromCache, long searchMillis, long llmMillis,
                              int inputTokens, int outputTokens, int thoughtTokens) {

    public static GenerationStats searchOnly(long searchMillis) {
        return new GenerationStats("none", 0, false, searchMillis, 0, 0, 0, 0);
    }
}
