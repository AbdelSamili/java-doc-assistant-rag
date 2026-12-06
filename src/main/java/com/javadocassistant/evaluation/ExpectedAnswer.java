package com.javadocassistant.evaluation;

import java.util.Objects;
import java.util.Optional;

/**
 * Réponse attendue, décrite par sa place dans le corpus et non par un identifiant de chunk,
 * pour rester valable quand le découpage change.
 *
 * @param source  nom du fichier source ({@code effective-java.pdf}, {@code javaguide.html}),
 *                ou préfixe d'URL pour dev.java
 * @param chapter début du titre du chapitre (livres), facultatif
 * @param section début d'un titre de section (« Item 2 », « 4.2 », « Naming Variables »), facultatif
 * @param pages   plage de pages imprimées « 10-16 » (livres), facultative
 */
public record ExpectedAnswer(String source, String chapter, String section, String pages) {

    public ExpectedAnswer {
        Objects.requireNonNull(source, "source");
        if (pages != null && PageRange.parse(pages).isEmpty()) {
            throw new IllegalArgumentException("Plage de pages invalide : " + pages);
        }
    }

    public boolean isUrl() {
        return source.startsWith("http://") || source.startsWith("https://");
    }

    /** Type de source, comme dans les métadonnées des chunks : book, style-guide ou official-doc. */
    public String sourceType() {
        if (isUrl()) {
            return "official-doc";
        }
        return source.endsWith(".html") ? "style-guide" : "book";
    }

    /** Nom court de la source pour les rapports. */
    public String sourceLabel() {
        return isUrl() ? "dev.java" : source;
    }

    public Optional<PageRange> pageRange() {
        return pages == null ? Optional.empty() : PageRange.parse(pages);
    }
}
