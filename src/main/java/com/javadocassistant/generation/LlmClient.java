package com.javadocassistant.generation;

/**
 * Modèle de langage qui produit la réponse JSON. Implémentations : {@link ChatModelLlmClient} (Gemini, Groq) et
 * {@link MockLlmClient}, choisies par {@code assistant.llm.provider} ({@code LLM_PROVIDER}).
 */
public interface LlmClient {

    /**
     * @throws LlmQuotaException   quota épuisé (429) : aucune nouvelle tentative
     * @throws GenerationException toute autre erreur d'appel
     */
    LlmResponse generate(LlmRequest request);

    /** Modèle utilisé (fait partie de la clé du cache). */
    String model();

    /** Vrai si un appel consomme un quota payant ou limité (le cache ne sert qu'à ce client). */
    boolean usesQuota();
}
