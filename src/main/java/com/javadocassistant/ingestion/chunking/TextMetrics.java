package com.javadocassistant.ingestion.chunking;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/** Comptage de mots et découpage en phrases, partagés par le découpeur et les rapports. */
public final class TextMetrics {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?])\\s+(?=[\\p{Lu}\\p{N}\"'(\\[`])");

    private TextMetrics() {
    }

    public static int countWords(String text) {
        var trimmed = text.strip();
        return trimmed.isEmpty() ? 0 : WHITESPACE.split(trimmed).length;
    }

    /** Phrases d'un paragraphe ; une phrase reste entière (ponctuation incluse). */
    public static List<String> sentences(String text) {
        var result = new ArrayList<String>();
        for (String sentence : SENTENCE_END.split(text.strip())) {
            if (!sentence.isBlank()) {
                result.add(sentence.strip());
            }
        }
        return result;
    }

    /** Coupe un texte en morceaux d'au plus {@code maxWords} mots (dernier recours pour une phrase géante). */
    public static List<String> splitByWords(String text, int maxWords) {
        var words = WHITESPACE.split(text.strip());
        var parts = new ArrayList<String>();
        for (int from = 0; from < words.length; from += maxWords) {
            parts.add(String.join(" ", Arrays.copyOfRange(words, from, Math.min(words.length, from + maxWords))));
        }
        return parts;
    }

    /** Les {@code count} derniers mots du texte. */
    public static String lastWords(String text, int count) {
        var words = WHITESPACE.split(text.strip());
        return String.join(" ", Arrays.copyOfRange(words, Math.max(0, words.length - count), words.length));
    }
}
