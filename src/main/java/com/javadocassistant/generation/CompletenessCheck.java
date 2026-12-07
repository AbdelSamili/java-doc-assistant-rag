package com.javadocassistant.generation;

import java.util.ArrayList;
import java.util.List;

/**
 * Une réponse ANSWERED doit remplir ses quatre blocs de contenu (explication, bonne pratique, exemple de code,
 * erreurs à éviter). Sinon elle devient PARTIAL, avec une remarque qui nomme les blocs vides : l'interface
 * et l'évaluation ne présentent jamais comme complète une réponse à laquelle il manque une partie.
 */
public final class CompletenessCheck {

    /** Début de la remarque ajoutée ; l'évaluation s'en sert pour compter les réponses rétrogradées. */
    public static final String CAVEAT_PREFIX = "Réponse incomplète : ";

    /** @param emptyBlocks noms des blocs vides (champs du schéma), vide si la réponse n'a pas été modifiée */
    public record Result(StructuredAnswer answer, List<String> emptyBlocks) {

        public Result {
            emptyBlocks = List.copyOf(emptyBlocks);
        }

        public boolean downgraded() {
            return !emptyBlocks.isEmpty();
        }
    }

    public Result check(StructuredAnswer answer) {
        if (answer.status() != AnswerStatus.ANSWERED) {
            return new Result(answer, List.of());
        }
        var empty = emptyBlocks(answer);
        if (empty.isEmpty()) {
            return new Result(answer, List.of());
        }
        var caveats = new ArrayList<>(answer.caveats());
        caveats.add(CAVEAT_PREFIX + "le modèle a laissé vide(s) : " + String.join(", ", labels(empty)) + ".");
        var partial = new StructuredAnswer(AnswerStatus.PARTIAL, answer.explanation(), answer.bestPractice(),
                answer.codeExample(), answer.pitfalls(), caveats, answer.citations());
        return new Result(partial, empty);
    }

    /** Blocs de contenu vides, dans l'ordre d'affichage. */
    public static List<String> emptyBlocks(StructuredAnswer answer) {
        var empty = new ArrayList<String>();
        if (answer.explanation().isBlank()) {
            empty.add("explanation");
        }
        if (answer.bestPractice().isBlank()) {
            empty.add("bestPractice");
        }
        if (answer.codeExample().isBlank()) {
            empty.add("codeExample");
        }
        if (answer.pitfalls().stream().allMatch(String::isBlank)) {
            empty.add("pitfalls");
        }
        return empty;
    }

    private static List<String> labels(List<String> blocks) {
        return blocks.stream().map(block -> switch (block) {
            case "explanation" -> "explication";
            case "bestPractice" -> "bonne pratique";
            case "codeExample" -> "exemple de code";
            case "pitfalls" -> "erreurs à éviter";
            default -> block;
        }).toList();
    }
}
