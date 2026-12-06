package com.javadocassistant.generation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vérifie que chaque référence [n] désigne un passage fourni (1 à n). Les références invalides sont retirées
 * du texte et de la liste {@code citations}, et comptées. {@code [1, 7]} devient {@code [1]} avec 5 passages.
 *
 * <p>Une référence ne suit pas une lettre, un chiffre, {@code _} ou {@code )} : {@code args[0]} dans le texte
 * reste du code. L'exemple de code n'est pas examiné.
 */
public final class CitationValidator {

    private static final Pattern REFERENCE = Pattern.compile("(?<![\\w)])\\[(\\d+(?:\\s*,\\s*\\d+)*)]");

    public CitationCheck check(StructuredAnswer answer, int passageCount) {
        var foundInText = new LinkedHashSet<Integer>();
        var removed = new int[1];
        var explanation = clean(answer.explanation(), passageCount, foundInText, removed);
        var bestPractice = clean(answer.bestPractice(), passageCount, foundInText, removed);
        var pitfalls = answer.pitfalls().stream().map(text -> clean(text, passageCount, foundInText, removed)).toList();
        var caveats = answer.caveats().stream().map(text -> clean(text, passageCount, foundInText, removed)).toList();
        // Ordre de pertinence : la liste du modèle d'abord, puis les références du texte qu'elle oublie.
        var cited = new LinkedHashSet<Integer>();
        for (int number : answer.citations()) {
            if (valid(number, passageCount)) {
                cited.add(number);
            } else {
                removed[0]++;
            }
        }
        cited.addAll(foundInText);
        var checked = new StructuredAnswer(answer.status(), explanation, bestPractice, answer.codeExample(), pitfalls,
                caveats, List.copyOf(cited));
        return new CitationCheck(checked, removed[0], List.copyOf(cited));
    }

    private static String clean(String text, int passageCount, Set<Integer> cited, int[] removed) {
        Matcher matcher = REFERENCE.matcher(text);
        var result = new StringBuilder();
        while (matcher.find()) {
            var kept = new ArrayList<String>();
            for (String part : matcher.group(1).split(",")) {
                int number = Integer.parseInt(part.strip());
                if (valid(number, passageCount)) {
                    kept.add(String.valueOf(number));
                    cited.add(number);
                } else {
                    removed[0]++;
                }
            }
            var replacement = kept.isEmpty() ? "" : "[" + String.join(", ", kept) + "]";
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
            if (kept.isEmpty() && !result.isEmpty() && result.charAt(result.length() - 1) == ' ') {
                result.setLength(result.length() - 1); // « texte [9]. » devient « texte. »
            }
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static boolean valid(int number, int passageCount) {
        return number >= 1 && number <= passageCount;
    }
}
