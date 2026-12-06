package com.javadocassistant.ingestion.model;

import com.javadocassistant.ingestion.chunking.TextMetrics;
import java.util.Objects;

/**
 * Unité de texte indivisible pour le découpeur : un paragraphe, ou un bloc de code
 * qui ne doit jamais être coupé.
 *
 * @param start première page couverte (null hors PDF)
 * @param end   dernière page couverte (null hors PDF)
 */
public record Block(String text, boolean code, PageRef start, PageRef end) {

    public Block {
        Objects.requireNonNull(text, "text");
        if ((start == null) != (end == null)) {
            throw new IllegalArgumentException("start et end doivent être tous deux présents ou absents");
        }
    }

    public static Block prose(String text) {
        return new Block(text, false, null, null);
    }

    public static Block code(String text) {
        return new Block(text, true, null, null);
    }

    public int wordCount() {
        return TextMetrics.countWords(text);
    }

    public Block withText(String newText) {
        return new Block(newText, code, start, end);
    }
}
