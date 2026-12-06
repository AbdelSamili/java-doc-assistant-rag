package com.javadocassistant.evaluation;

import java.util.Optional;

/** Plage de pages imprimées en chiffres arabes (les pages en chiffres romains ne sont pas comparées). */
public record PageRange(int first, int last) {

    public PageRange {
        if (first > last) {
            throw new IllegalArgumentException("Plage inversée : " + first + "-" + last);
        }
    }

    /** « 10-16 » ou « 46 » ; vide si le texte n'est pas numérique. */
    public static Optional<PageRange> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        var parts = text.strip().split("\\s*-\\s*");
        try {
            int first = Integer.parseInt(parts[0]);
            int last = parts.length > 1 ? Integer.parseInt(parts[1]) : first;
            return first <= last ? Optional.of(new PageRange(first, last)) : Optional.empty();
        } catch (NumberFormatException notNumeric) {
            return Optional.empty();
        }
    }

    /** Plage d'un chunk à partir de ses pages de début et de fin (étiquettes imprimées). */
    public static Optional<PageRange> of(String start, String end) {
        var from = parse(start);
        var to = parse(end == null ? start : end);
        if (from.isEmpty() || to.isEmpty() || from.get().first() > to.get().first()) {
            return Optional.empty();
        }
        return Optional.of(new PageRange(from.get().first(), to.get().first()));
    }

    public boolean overlaps(PageRange other) {
        return first <= other.last && other.first <= last;
    }
}
