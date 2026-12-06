package com.javadocassistant.generation;

import java.util.List;
import java.util.Objects;

/**
 * Réponse en cinq parties, telle que le modèle la renvoie (JSON conforme à {@link AnswerSchema}).
 * Les affirmations importantes sont suivies de références [n] aux passages fournis.
 *
 * @param explanation le concept, clair et précis
 * @param principle   design pattern ou principe adapté ; vide s'il n'y en a pas de pertinent
 * @param codeExample exemple Java propre, cohérent avec les passages ; vide si la question ne s'y prête pas
 * @param pitfalls    erreurs à éviter, quand ne pas appliquer la pratique
 * @param caveats     partie non couverte, sources contradictoires, livre dépassé par une version récente de Java
 * @param citations   numéros des passages utilisés
 */
public record StructuredAnswer(
        AnswerStatus status,
        String explanation,
        String principle,
        String codeExample,
        List<String> pitfalls,
        List<String> caveats,
        List<Integer> citations) {

    public StructuredAnswer {
        Objects.requireNonNull(status, "status");
        explanation = explanation == null ? "" : explanation;
        principle = principle == null ? "" : principle;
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
