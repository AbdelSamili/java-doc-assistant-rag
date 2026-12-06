package com.javadocassistant.ingestion.index;

import com.javadocassistant.ingestion.chunking.ChunkingParameters;
import com.javadocassistant.ingestion.chunking.SectionParameters;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Description de l'index construit : si l'un des paramètres ou l'une des sources change,
 * l'index doit être reconstruit.
 *
 * @param pipelineVersion version du code d'ingestion (à incrémenter quand le traitement change)
 * @param sourceHashes    SHA-256 de chaque fichier source, par chemin relatif au corpus
 */
public record IndexManifest(
        int pipelineVersion,
        String embeddingModel,
        int embeddingDimension,
        ChunkingParameters chunking,
        SectionParameters sections,
        double maxUnreadableRatio,
        Map<String, String> sourceHashes,
        Instant createdAt,
        int chunkCount) {

    public IndexManifest {
        Objects.requireNonNull(embeddingModel, "embeddingModel");
        Objects.requireNonNull(chunking, "chunking");
        Objects.requireNonNull(sections, "sections");
        sourceHashes = new TreeMap<>(sourceHashes);
    }

    /** Vrai si les deux index ont été construits avec les mêmes entrées (date et nombre de chunks exclus). */
    public boolean hasSameInputsAs(IndexManifest other) {
        return other != null
                && pipelineVersion == other.pipelineVersion
                && embeddingModel.equals(other.embeddingModel)
                && embeddingDimension == other.embeddingDimension
                && chunking.equals(other.chunking)
                && Objects.equals(sections, other.sections)
                && Double.compare(maxUnreadableRatio, other.maxUnreadableRatio) == 0
                && sourceHashes.equals(other.sourceHashes);
    }

    public IndexManifest withResult(Instant builtAt, int chunks) {
        return new IndexManifest(pipelineVersion, embeddingModel, embeddingDimension, chunking, sections,
                maxUnreadableRatio, sourceHashes, builtAt, chunks);
    }
}
