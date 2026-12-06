package com.javadocassistant.service;

import com.javadocassistant.ingestion.model.SourceType;

/**
 * Droit d'auteur : un livre ne sort jamais en entier, au plus un court extrait ; dev.java et le style guide
 * (licences ouvertes) sont désignés par leur URL, sans texte.
 */
public final class ExcerptPolicy {

    /** Longueur maximale d'un extrait, « … » compris. */
    public static final int MAX_CHARS = 250;

    private static final String ELLIPSIS = "…";

    private ExcerptPolicy() {
    }

    /** Extrait d'un passage de livre, {@code null} pour toute autre source (l'URL suffit). */
    public static String excerpt(String sourceType, String text) {
        if (!SourceType.BOOK.label().equals(sourceType) || text == null) {
            return null;
        }
        var flat = text.strip().replaceAll("\\s+", " ");
        if (flat.length() <= MAX_CHARS) {
            return flat;
        }
        var limit = MAX_CHARS - ELLIPSIS.length();
        int cut = flat.lastIndexOf(' ', limit);
        if (cut < limit / 2) {
            cut = limit; // pas d'espace raisonnable : coupe nette
        }
        return flat.substring(0, cut).stripTrailing() + ELLIPSIS;
    }
}
