package com.javadocassistant.ingestion.model;

import java.util.List;

/**
 * Résultat de la lecture d'une source.
 *
 * @param sourceId       identifiant affiché dans le résumé (nom de fichier ou de collection)
 * @param unitsRead      pages (PDF) ou fichiers (Markdown, HTML) lus
 * @param unitsDiscarded pages écartées car illisibles (PDF uniquement)
 */
public record SourceDocument(
        String sourceId,
        SourceType sourceType,
        List<Section> sections,
        int unitsRead,
        int unitsDiscarded) {

    public SourceDocument {
        sections = List.copyOf(sections);
    }
}
