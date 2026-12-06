package com.javadocassistant.ingestion.model;

import java.util.List;
import java.util.Objects;

/**
 * Partie logique d'une source (section de chapitre, titre Markdown, section du style guide),
 * frontière que le découpage ne franchit jamais.
 *
 * @param sourceId nom du fichier source (ex. {@code effective-java.pdf})
 * @param title    titre du livre ou de la page
 * @param chapter  chapitre (peut être vide)
 * @param section  section (peut être vide)
 * @param url      URL publique de la section, ou null pour un livre
 */
public record Section(
        SourceType sourceType,
        String sourceId,
        String title,
        String chapter,
        String section,
        String url,
        List<Block> blocks) {

    public Section {
        Objects.requireNonNull(sourceType, "sourceType");
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(title, "title");
        chapter = chapter == null ? "" : chapter;
        section = section == null ? "" : section;
        blocks = List.copyOf(blocks);
    }
}
