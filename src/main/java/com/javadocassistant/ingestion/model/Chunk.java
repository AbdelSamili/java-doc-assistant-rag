package com.javadocassistant.ingestion.model;

import java.util.Objects;

/** Segment de texte prêt à être indexé, avec ses métadonnées de source. */
public record Chunk(String text, ChunkMetadata metadata) {

    public Chunk {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(metadata, "metadata");
    }

    /**
     * Texte réellement transmis au modèle d'embedding : le chemin titre › chapitre › section
     * est préfixé pour donner du contexte à un passage isolé.
     */
    public String textForEmbedding() {
        return textForEmbedding(metadata.title(), metadata.chapter(), metadata.section(), text);
    }

    /** Même construction à partir de champs lus ailleurs (fichier chunks.jsonl). */
    public static String textForEmbedding(String title, String chapter, String section, String text) {
        var path = new StringBuilder(title);
        if (chapter != null && !chapter.isBlank()) {
            path.append(" › ").append(chapter);
        }
        if (section != null && !section.isBlank() && !section.equals(chapter)) {
            path.append(" › ").append(section);
        }
        return path + "\n\n" + text;
    }
}
