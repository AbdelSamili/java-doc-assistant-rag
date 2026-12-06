package com.javadocassistant.ingestion.pdf;

import java.util.regex.Pattern;

/** Recolle deux morceaux de texte consécutifs en réparant les mots coupés par une césure. */
public final class HyphenationJoiner {

    private static final Pattern HYPHENATED_END = Pattern.compile("\\p{L}-$");
    private static final char SOFT_HYPHEN = '\u00AD';

    private HyphenationJoiner() {
    }

    /**
     * Joint {@code left} et {@code right} : « encap- » + « sulation » donne « encapsulation »,
     * sinon les deux morceaux sont séparés par une espace.
     */
    public static String join(String left, String right) {
        var head = removeSoftHyphens(left).stripTrailing();
        var tail = removeSoftHyphens(right).stripLeading();
        if (head.isEmpty()) {
            return tail;
        }
        if (tail.isEmpty()) {
            return head;
        }
        if (HYPHENATED_END.matcher(head).find() && Character.isLowerCase(tail.codePointAt(0))) {
            return head.substring(0, head.length() - 1) + tail;
        }
        return head + " " + tail;
    }

    public static String removeSoftHyphens(String text) {
        return text.indexOf(SOFT_HYPHEN) < 0 ? text : text.replace(String.valueOf(SOFT_HYPHEN), "");
    }
}
