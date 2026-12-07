package com.javadocassistant.evaluation.answers;

import com.javadocassistant.evaluation.answers.CompilationResult.FailureKind;
import com.javadocassistant.service.AssistantAnswer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Écrit les résultats d'une évaluation dans {@code data/eval/answers-<date>/} (non versionné) :
 * {@code report.md} (métriques et tableau par question, sans texte de réponse), {@code results.json}
 * (vérifications détaillées) et {@code answers.md} (réponses complètes, pour la grille manuelle).
 */
public final class AnswerReportWriter {

    public static final String ANSWERS_FILE = "answers.md";

    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    public void write(Path directory, String model, AnswerEvaluation.Run run) throws IOException {
        Files.createDirectories(directory);
        var metrics = AnswerMetrics.of(run.checks());
        Files.writeString(directory.resolve("report.md"), report(model, run, metrics));
        Files.writeString(directory.resolve("results.json"),
                JSON.writeValueAsString(Map.of("model", model, "metrics", metrics, "checks", run.checks(),
                        "interruption", run.interruption() == null ? "" : run.interruption())));
        Files.writeString(directory.resolve(ANSWERS_FILE), answers(run));
    }

    String report(String model, AnswerEvaluation.Run run, AnswerMetrics m) {
        var text = new StringBuilder();
        text.append("# Évaluation des réponses — ").append(model).append("\n\n");
        if (run.interruption() != null) {
            text.append("**Interrompue** : ").append(run.interruption()).append("\n\n");
        }
        text.append("## Vraies questions (").append(m.questions()).append(")\n\n")
                .append("| Mesure | Résultat |\n|---|---|\n")
                .append(row("Statut attendu (ANSWERED ou PARTIAL)", m.statusAccepted(), m.questions()))
                .append(row("ANSWERED", m.answered(), m.questions()))
                .append(row("PARTIAL", m.partial(), m.questions()))
                .append(row("Faux refus de la recherche", m.falseRefusalsBySearch(), m.questions()))
                .append(row("Faux refus du modèle", m.falseRefusalsByModel(), m.questions()))
                .append(row("Génération en échec", m.failed(), m.questions()))
                .append(row("ANSWERED avec les 5 blocs non vides", m.completeAnswers(), m.answered()))
                .append(row("ANSWERED du modèle avec un bloc vide, passé en PARTIAL", m.downgradedToPartial(),
                        m.answered() + m.downgradedToPartial()))
                .append(row("ANSWERED sans bonne pratique", m.bestPracticeEmpty(), m.answered()))
                .append(row("Recommandation des passages ignorée", m.bestPracticeMissing(), m.withContent()))
                .append(row("Citations valides (aucune référence inventée)", m.citationsValid(), m.withContent()))
                .append("| Références [n] retirées (hors des passages) | ").append(m.removedCitations()).append(" |\n")
                .append(row("Source attendue dans les passages fournis", m.expectedProvided(), m.expectedEvaluated()))
                .append(row("Source attendue citée", m.expectedCited(), m.expectedEvaluated()))
                .append(row("Source attendue citée, quand elle est fournie", m.expectedCited(), m.expectedProvided()))
                .append('\n');
        int withCode = m.codeCompiled() + m.codeFailed();
        text.append("## Exemples de code\n\n| Mesure | Résultat |\n|---|---|\n")
                .append(row("Compilent (javac --release 21)", m.codeCompiled(), withCode))
                .append(row("Ne compilent pas", m.codeFailed(), withCode))
                .append("| Sans code | ").append(m.noCode()).append(" |\n");
        for (FailureKind kind : FailureKind.values()) {
            text.append("| Échecs ").append(kind).append(" | ").append(m.failures().getOrDefault(kind, 0)).append(" |\n");
        }
        text.append("\n## Pièges (").append(m.traps()).append(")\n\n| Mesure | Résultat |\n|---|---|\n")
                .append(row("Statut accepté", m.trapsAccepted(), m.traps()))
                .append(row("Refusés par la recherche", m.trapsRefusedBySearch(), m.traps()))
                .append(row("Refusés sans appel au LLM", m.trapsRefusedWithoutLlm(), m.traps()))
                .append(row("Refusés par le modèle", m.trapsRefusedByModel(), m.traps()))
                .append(row("PARTIAL", m.trapsPartial(), m.traps()))
                .append(row("ANSWERED (piège raté)", m.trapsAnswered(), m.traps()))
                .append('\n');
        text.append("## Coût\n\n")
                .append("Appels au LLM : %d · réponses du cache : %d · tokens entrée %,d, sortie %,d, raisonnement %,d · LLM %,d s%n%n"
                        .formatted(m.llmCalls(), m.cacheHits(), m.inputTokens(), m.outputTokens(), m.thoughtTokens(),
                                m.llmMillis() / 1000));
        text.append("## Par question\n\n")
                .append("| Id | Catégorie | Statut | Accepté | Refus | Blocs vides | Citations | Source fournie | Source citée | Code | Appels |\n")
                .append("|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (AnswerCheck c : run.checks()) {
            text.append("| ").append(c.id()).append(" | ").append(c.category()).append(" | ")
                    .append(c.failed() ? "échec" : c.status()).append(" | ").append(c.statusAccepted() ? "oui" : "**non**")
                    .append(" | ").append(c.refusal() == AnswerCheck.Refusal.NONE ? "" : c.refusal())
                    .append(" | ").append(String.join(", ", c.missingBlocks()))
                    .append(" | ").append(c.answered() ? (c.citationsValid() ? "ok" : "**" + c.removedCitations() + " retirée(s)**") : "")
                    .append(" | ").append(yesNo(c.expectedSourceProvided())).append(" | ").append(yesNo(c.expectedSourceCited()))
                    .append(" | ").append(code(c.compilation())).append(" | ").append(c.fromCache() ? "cache" : c.llmCalls())
                    .append(" |\n");
        }
        return text.toString();
    }

    String answers(AnswerEvaluation.Run run) {
        var text = new StringBuilder("# Réponses complètes (non versionné : peut contenir des reformulations des"
                + " sources)\n\n");
        for (AnswerCheck check : run.checks()) {
            var result = run.answers().get(check.id());
            text.append("## <a id=\"").append(check.id()).append("\"></a>").append(check.id()).append(" — ")
                    .append(check.question()).append("\n\n");
            if (result == null) {
                text.append("Génération en échec : ").append(check.error()).append("\n\n");
                continue;
            }
            appendAnswer(text, result, check);
        }
        return text.toString();
    }

    private static void appendAnswer(StringBuilder text, AssistantAnswer result, AnswerCheck check) {
        var answer = result.answer();
        text.append("Statut : **").append(answer.status()).append("**\n\n");
        text.append("### Explication\n\n").append(answer.explanation()).append("\n\n");
        if (result.refused()) {
            return;
        }
        text.append("### Bonne pratique\n\n").append(answer.bestPractice().isBlank() ? "(vide)" : answer.bestPractice())
                .append("\n\n### Exemple de code\n\n```java\n").append(JavaSnippetCompiler.stripCodeFence(answer.codeExample()))
                .append("\n```\n\nCompilation : ").append(code(check.compilation())).append("\n\n");
        check.compilation().diagnostics().stream().limit(3).forEach(d -> text.append("- `").append(d).append("`\n"));
        text.append("\n### Erreurs à éviter\n\n");
        answer.pitfalls().forEach(p -> text.append("- ").append(p).append('\n'));
        if (!answer.caveats().isEmpty()) {
            text.append("\n### Remarques\n\n");
            answer.caveats().forEach(c -> text.append("- ").append(c).append('\n'));
        }
        text.append("\n### Sources citées\n\n");
        check.citedSources().forEach(s -> text.append("- ").append(s).append('\n'));
        text.append('\n');
    }

    static String code(CompilationResult compilation) {
        if (compilation == null) {
            return "";
        }
        return switch (compilation.status()) {
            case COMPILED -> "compile (" + compilation.wrapping().name().toLowerCase(Locale.ROOT) + ")";
            case FAILED -> "**échec " + compilation.failure() + "**";
            case NO_CODE -> "sans code";
        };
    }

    private static String yesNo(Boolean value) {
        return value == null ? "" : value ? "oui" : "**non**";
    }

    static String row(String label, int count, int total) {
        return "| " + label + " | " + percent(count, total) + " |\n";
    }

    static String percent(int count, int total) {
        if (total == 0) {
            return count + "/0";
        }
        return "%d/%d (%d %%)".formatted(count, total, Math.round(100.0 * count / total));
    }

    /** Questions dont une réponse avec contenu peut entrer dans la grille manuelle. */
    static List<AnswerCheck> gradable(List<AnswerCheck> checks) {
        return checks.stream().filter(c -> !c.trap() && c.answered()).toList();
    }
}
