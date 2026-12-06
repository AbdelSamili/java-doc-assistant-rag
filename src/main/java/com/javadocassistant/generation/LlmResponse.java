package com.javadocassistant.generation;

import java.util.Objects;

/**
 * Texte renvoyé par le LLM et coût de l'appel (0 si le fournisseur ne donne pas le nombre de tokens).
 *
 * @param thoughtTokens tokens de raisonnement (facturés en sortie chez Gemini)
 * @param truncated     vrai si la sortie a été coupée par le plafond de tokens
 */
public record LlmResponse(String text, String model, int inputTokens, int outputTokens, int thoughtTokens,
                          long durationMillis, boolean truncated) {

    public LlmResponse {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(model, "model");
    }
}
