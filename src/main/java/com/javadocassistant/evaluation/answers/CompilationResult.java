package com.javadocassistant.evaluation.answers;

import java.util.List;
import java.util.Objects;

/**
 * Résultat de la compilation de l'exemple de code d'une réponse.
 *
 * @param wrapping    enveloppe qui a compilé, ou celle dont les erreurs sont rapportées ({@code null} sans code)
 * @param failure     classe du premier message d'erreur ({@code null} si compilé ou sans code)
 * @param diagnostics erreurs du compilateur (« ligne : code : message »), vides si compilé
 */
public record CompilationResult(Status status, Wrapping wrapping, FailureKind failure, List<String> diagnostics) {

    /** Ce qu'a donné la compilation. */
    public enum Status { COMPILED, FAILED, NO_CODE }

    /** Comment l'extrait a été placé dans une unité de compilation. */
    public enum Wrapping {
        /** Tel quel (il déclare au moins un type de premier niveau). */
        AS_IS,
        /** Dans le corps d'une classe (méthodes, champs, types imbriqués). */
        MEMBERS,
        /** Dans le corps d'une méthode (instructions, types locaux). */
        STATEMENTS
    }

    /** Classe d'échec, d'après le code du premier message d'erreur de javac. */
    public enum FailureKind {
        /** Code incomplet ou mal formé (« ; attendu », début d'expression illégal...). */
        SYNTAX,
        /**
         * Classe, méthode ou variable utilisée mais jamais définie : fragment d'illustration (classe des passages
         * non reproduite) ou bibliothèque externe (JUnit, Guava).
         */
        MISSING_SYMBOL,
        /** Seuls des types du JDK sont introuvables : import oublié (vraie erreur Java). */
        MISSING_IMPORT,
        /** Erreur de typage ou autre. */
        OTHER
    }

    public CompilationResult {
        Objects.requireNonNull(status, "status");
        diagnostics = diagnostics == null ? List.of() : List.copyOf(diagnostics);
    }

    public static CompilationResult noCode() {
        return new CompilationResult(Status.NO_CODE, null, null, List.of());
    }

    public boolean compiled() {
        return status == Status.COMPILED;
    }
}
