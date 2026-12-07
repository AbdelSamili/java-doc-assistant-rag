package com.javadocassistant.evaluation.answers;

import java.time.Duration;
import java.util.List;

/**
 * Coût prévu d'une évaluation réelle, calculé sans appeler le LLM : recherche pour chaque question, prompt
 * construit sur les passages retenus, tokens d'entrée estimés à 4 caractères par token.
 *
 * @param questions          questions du jeu
 * @param refusedBySearch    questions refusées par la recherche (aucun appel)
 * @param cached             questions dont la réponse est déjà dans le cache (aucun appel)
 * @param llmCalls           appels prévus (sans compter une 2e tentative sur JSON invalide)
 * @param inputTokens        tokens d'entrée estimés pour ces appels
 * @param typicalOutputTokens sortie estimée (valeur typique par appel × appels, raisonnement compris)
 * @param maxOutputTokens    sortie au pire (plafond {@code max-output-tokens} × appels)
 * @param duration           durée estimée, pause comprise
 * @param trapsReachingLlm   pièges qui passeraient le seuil de refus (ils coûtent un appel)
 */
public record CostEstimate(int questions, int refusedBySearch, int cached, int llmCalls, long inputTokens,
                           long typicalOutputTokens, long maxOutputTokens, Duration duration,
                           List<String> trapsReachingLlm) {

    /** Sortie typique d'une réponse JSON en cinq parties, raisonnement « low » compris (mesure de l'étape 4). */
    public static final int TYPICAL_OUTPUT_TOKENS = 1_200;

    /** Durée moyenne d'un appel, hors pause. */
    public static final Duration TYPICAL_CALL = Duration.ofSeconds(6);

    public CostEstimate {
        trapsReachingLlm = List.copyOf(trapsReachingLlm);
    }

    public long inputTokensPerCall() {
        return llmCalls == 0 ? 0 : inputTokens / llmCalls;
    }

    public String describe(String model) {
        return """
                Estimation (aucun appel au LLM) — modèle %s
                  questions ................. %d
                  refusées par la recherche . %d
                  déjà en cache ............. %d
                  appels au LLM prévus ...... %d
                  tokens d'entrée ........... ≈ %,d (≈ %,d par appel, 4 caractères par token)
                  tokens de sortie .......... ≈ %,d typique (%,d par appel), %,d au plus (plafond)
                  total ..................... ≈ %,d tokens (typique)
                  durée ..................... ≈ %d min, pause comprise
                  pièges qui atteindraient le LLM : %s
                """.formatted(model, questions, refusedBySearch, cached, llmCalls, inputTokens, inputTokensPerCall(),
                typicalOutputTokens, TYPICAL_OUTPUT_TOKENS, maxOutputTokens, inputTokens + typicalOutputTokens,
                Math.max(1, Math.round(duration.toSeconds() / 60.0)),
                trapsReachingLlm.isEmpty() ? "aucun" : String.join(", ", trapsReachingLlm));
    }
}
