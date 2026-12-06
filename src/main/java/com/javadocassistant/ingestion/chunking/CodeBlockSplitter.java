package com.javadocassistant.ingestion.chunking;

import com.javadocassistant.ingestion.model.Block;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Coupe un bloc de code trop long en morceaux d'au plus {@code maxWords} mots.
 *
 * <p>La coupure se fait d'abord aux lignes vides (entre deux méthodes ou deux blocs) ; les morceaux
 * consécutifs sont regroupés tant qu'ils tiennent dans la limite. Un morceau sans ligne vide encore
 * trop long est coupé aux fins de ligne. Chaque morceau garde les pages du bloc d'origine.
 */
public final class CodeBlockSplitter {

    private static final Pattern BLANK_LINES = Pattern.compile("\\n[ \\t]*\\n");
    private static final String BLANK_LINE = "\n\n";

    private final int maxWords;

    public CodeBlockSplitter(int maxWords) {
        if (maxWords <= 0) {
            throw new IllegalArgumentException("maxWords doit être > 0 : " + maxWords);
        }
        this.maxWords = maxWords;
    }

    /** Le bloc lui-même s'il tient dans la limite, sinon ses morceaux dans l'ordre. */
    public List<Block> split(Block code) {
        if (!code.code() || code.wordCount() <= maxWords) {
            return List.of(code);
        }
        var units = new ArrayList<String>();
        for (String paragraph : BLANK_LINES.split(code.text())) {
            if (paragraph.isBlank()) {
                continue;
            }
            if (TextMetrics.countWords(paragraph) <= maxWords) {
                units.add(paragraph);
            } else {
                units.addAll(packLines(paragraph));
            }
        }
        return pack(units, BLANK_LINE).stream().map(code::withText).toList();
    }

    /** Regroupe les lignes d'un morceau sans ligne vide ; une ligne géante est coupée par mots. */
    private List<String> packLines(String paragraph) {
        var lines = new ArrayList<String>();
        for (String line : paragraph.split("\\n")) {
            if (TextMetrics.countWords(line) > maxWords) {
                lines.addAll(TextMetrics.splitByWords(line, maxWords));
            } else if (!line.isBlank()) {
                lines.add(line);
            }
        }
        return pack(lines, "\n");
    }

    private List<String> pack(List<String> units, String separator) {
        var parts = new ArrayList<String>();
        var current = new StringBuilder();
        int currentWords = 0;
        for (String unit : units) {
            int words = TextMetrics.countWords(unit);
            if (currentWords + words > maxWords && currentWords > 0) {
                parts.add(current.toString());
                current.setLength(0);
                currentWords = 0;
            }
            if (!current.isEmpty()) {
                current.append(separator);
            }
            current.append(unit);
            currentWords += words;
        }
        if (!current.isEmpty()) {
            parts.add(current.toString());
        }
        return parts;
    }
}
