package com.javadocassistant.retrieval;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import dev.langchain4j.data.document.Metadata;

/**
 * Source d'un passage retrouvé, de quoi le citer : livre + chapitre + pages, ou URL.
 * Les pages sont les numéros imprimés (null hors PDF) ; l'URL est null pour un livre.
 */
public record SourceReference(
        String sourceType,
        String sourceId,
        String title,
        String chapter,
        String section,
        String pageStart,
        String pageEnd,
        String url) {

    public SourceReference {
        chapter = chapter == null ? "" : chapter;
        section = section == null ? "" : section;
    }

    public static SourceReference from(Metadata metadata) {
        return new SourceReference(
                metadata.getString(ChunkMetadata.SOURCE_TYPE),
                metadata.getString(ChunkMetadata.SOURCE_ID),
                metadata.getString(ChunkMetadata.TITLE),
                metadata.getString(ChunkMetadata.CHAPTER),
                metadata.getString(ChunkMetadata.SECTION),
                metadata.getString(ChunkMetadata.PAGE_START),
                metadata.getString(ChunkMetadata.PAGE_END),
                metadata.getString(ChunkMetadata.URL));
    }

    /** Citation lisible : « Titre › chapitre › section, p. 10-16 » ou « Titre › section (URL) ». */
    public String citation() {
        var text = new StringBuilder(title);
        if (!chapter.isBlank()) {
            text.append(" › ").append(chapter);
        }
        if (!section.isBlank() && !section.equals(chapter)) {
            text.append(" › ").append(section);
        }
        if (pageStart != null) {
            text.append(", p. ").append(pageStart);
            if (pageEnd != null && !pageEnd.equals(pageStart)) {
                text.append('-').append(pageEnd);
            }
        }
        if (url != null) {
            text.append(" (").append(url).append(')');
        }
        return text.toString();
    }
}
