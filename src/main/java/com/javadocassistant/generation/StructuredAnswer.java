package com.javadocassistant.generation;

import java.util.List;
import java.util.Objects;

/**
 * Réponse en cinq parties, telle que le modèle la renvoie (JSON conforme à {@link AnswerSchema}).
 * Les affirmations importantes sont suivies de références [n] aux passages fournis.
 *
 * @param explanation le concept, clair et précis
 * @param bestPractice recommandation trouvée dans les passages (Item, règle, principe), reformulée, citée et
 *                     justifiée ; vide seulement si aucun passage n'en contient
 * @param codeExample  exemple Java propre qui applique la bonne pratique ; vide si la question ne s'y prête pas
 * @param pitfalls     erreurs à éviter, quand ne pas appliquer la pratique, avec les raisons des sources
 * @param caveats     partie non couverte, sources contradictoires, livre dépassé par une version récente de Java
 * @param citations   numéros des passages utilisés, le plus pertinent d'abord
 */
public record StructuredAnswer(
        AnswerStatus status,
        String explanation,
        String bestPractice,
        String codeExample,
        List<String> pitfalls,
        List<String> caveats,
        List<Integer> citations) {

    public StructuredAnswer {
        Objects.requireNonNull(status, "status");
        explanation = explanation == null ? "" : explanation;
        bestPractice = bestPractice == null ? "" : bestPractice;
        codeExample = codeExample == null ? "" : codeExample;
        pitfalls = pitfalls == null ? List.of() : List.copyOf(pitfalls);
        caveats = caveats == null ? List.of() : List.copyOf(caveats);
        citations = citations == null ? List.of() : List.copyOf(citations);
    }

    /** Réponse de refus : les sources ne permettent pas de répondre. */
    public static StructuredAnswer refusal(String explanation) {
        return new StructuredAnswer(AnswerStatus.REFUSED, explanation, "", "", List.of(), List.of(), List.of());
    }
}
