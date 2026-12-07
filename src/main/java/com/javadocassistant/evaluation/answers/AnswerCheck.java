package com.javadocassistant.evaluation.answers;

import com.javadocassistant.generation.AnswerStatus;
import java.util.List;
import java.util.Objects;

/**
 * Vérifications automatiques d'une réponse de la chaîne complète (étape 7).
 *
 * @param status                 statut de la réponse ({@code null} si la génération a échoué)
 * @param error                  message d'échec de la génération, {@code null} sinon
 * @param statusAccepted         statut parmi ceux que la question accepte
 * @param refusal                qui a refusé (recherche ou modèle), ou {@code NONE}
 * @param missingBlocks          blocs vides d'une réponse ANSWERED, ou d'une réponse ANSWERED rétrogradée en
 *                               PARTIAL par la chaîne (explanation, bestPractice, codeExample, pitfalls,
 *                               citations) ; vide sinon
 * @param removedCitations       références [n] hors des passages fournis, retirées par la chaîne
 * @param citationsValid         aucune référence retirée et chaque numéro cité désigne un passage fourni
 * @param expectedSourceProvided la source attendue figure dans les passages donnés au modèle ({@code null} : piège
 *                               ou refus de la recherche)
 * @param expectedSourceCited    la source attendue figure dans les passages cités ({@code null} : piège ou refus)
 * @param compilation            exemple de code compilé ({@code null} : refus ou échec de génération)
 * @param citedSources           citations (livre › chapitre › section, pages ou URL) des passages cités
 */
public record AnswerCheck(
        String id,
        String category,
        String question,
        boolean trap,
        List<AnswerStatus> acceptedStatuses,
        AnswerStatus status,
        String error,
        boolean statusAccepted,
        Refusal refusal,
        List<String> missingBlocks,
        boolean bestPracticeMissing,
        int removedCitations,
        boolean citationsValid,
        Boolean expectedSourceProvided,
        Boolean expectedSourceCited,
        CompilationResult compilation,
        List<String> citedSources,
        int llmCalls,
        boolean fromCache,
        int inputTokens,
        int outputTokens,
        int thoughtTokens,
        long llmMillis) {

    /** Origine d'un refus. */
    public enum Refusal {
        /** Aucun passage au-dessus du seuil : le LLM n'est pas appelé. */
        SEARCH,
        /** Le modèle a lu les passages et répondu REFUSED. */
        MODEL,
        /** Pas de refus. */
        NONE
    }

    public AnswerCheck {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(refusal, "refusal");
        acceptedStatuses = List.copyOf(acceptedStatuses);
        missingBlocks = List.copyOf(missingBlocks);
        citedSources = List.copyOf(citedSources);
    }

    public boolean failed() {
        return error != null;
    }

    /** Refus sans appel au LLM : la recherche n'a rien trouvé et le modèle n'a pas été appelé. */
    public boolean refusedWithoutLlm() {
        return refusal == Refusal.SEARCH && llmCalls == 0;
    }

    /** Réponse ANSWERED du modèle rétrogradée en PARTIAL par la chaîne parce qu'un bloc était vide. */
    public boolean downgraded() {
        return status == AnswerStatus.PARTIAL && !missingBlocks.isEmpty();
    }

    /** Réponse avec contenu (ANSWERED ou PARTIAL). */
    public boolean answered() {
        return status == AnswerStatus.ANSWERED || status == AnswerStatus.PARTIAL;
    }
}
