package com.javadocassistant.evaluation.answers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Relit le fichier {@code answers.md} écrit par {@link AnswerReportWriter} : par question, le statut et le texte
 * des blocs de la réponse (explication, bonne pratique, code, erreurs à éviter, remarques, sources citées), sans
 * les lignes ajoutées par l'évaluation (statut, compilation et ses diagnostics).
 */
public final class AnswersMarkdownReader {

    /** Statut d'une question dont la génération a échoué. */
    public static final String FAILED = "FAILED";

    private static final Pattern ENTRY = Pattern.compile("^## <a id=\"([^\"]+)\"></a>.*$");
    private static final Pattern STATUS = Pattern.compile("^Statut : \\*\\*([A-Z]+)\\*\\*$");
    private static final String FAILURE_PREFIX = "Génération en échec";
    private static final String COMPILATION_PREFIX = "Compilation : ";
    private static final String BLOCK_PREFIX = "### ";

    /** Réponse relue : {@code text} est le texte Markdown des blocs, vide pour un échec de génération. */
    public record ParsedAnswer(String id, String status, String text) {
    }

    public Map<String, ParsedAnswer> read(String markdown) {
        var answers = new LinkedHashMap<String, ParsedAnswer>();
        String id = null;
        String status = null;
        var lines = new ArrayList<String>();
        boolean skippingDiagnostics = false;
        for (String line : markdown.split("\\R", -1)) {
            var entry = ENTRY.matcher(line);
            if (entry.matches()) {
                put(answers, id, status, lines);
                id = entry.group(1);
                status = null;
                lines.clear();
                skippingDiagnostics = false;
                continue;
            }
            if (id == null) {
                continue;
            }
            var statusLine = STATUS.matcher(line);
            if (status == null && statusLine.matches()) {
                status = statusLine.group(1);
            } else if (status == null && line.startsWith(FAILURE_PREFIX)) {
                status = FAILED;
            } else if (line.startsWith(COMPILATION_PREFIX)) {
                skippingDiagnostics = true;
            } else if (line.startsWith(BLOCK_PREFIX)) {
                skippingDiagnostics = false;
                lines.add(line);
            } else if (!skippingDiagnostics) {
                lines.add(line);
            }
        }
        put(answers, id, status, lines);
        return answers;
    }

    private static void put(Map<String, ParsedAnswer> answers, String id, String status, List<String> lines) {
        if (id == null) {
            return;
        }
        var resolved = status == null ? FAILED : status;
        var text = resolved.equals(FAILED) ? "" : String.join("\n", lines).strip().replaceAll("\n{3,}", "\n\n");
        answers.put(id, new ParsedAnswer(id, resolved, text));
    }
}
