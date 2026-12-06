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
        var path = new StringBuilder(metadata.title());
        if (!metadata.chapter().isBlank()) {
            path.append(" › ").append(metadata.chapter());
        }
        if (!metadata.section().isBlank() && !metadata.section().equals(metadata.chapter())) {
            path.append(" › ").append(metadata.section());
        }
        return path + "\n\n" + text;
    }
}
