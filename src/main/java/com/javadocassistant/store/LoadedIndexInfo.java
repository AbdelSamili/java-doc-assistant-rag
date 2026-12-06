package com.javadocassistant.store;

import com.javadocassistant.ingestion.index.IndexManifest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Index chargé dans PGVector (ligne unique de {@code <table>_info}).
 *
 * @param indexCreatedAt date de construction de l'index JSON (manifeste) dont viennent les lignes
 */
public record LoadedIndexInfo(String embeddingModel, int dimension, int chunkCount, Instant indexCreatedAt,
        Instant loadedAt) {

    public LoadedIndexInfo {
        Objects.requireNonNull(embeddingModel, "embeddingModel");
        Objects.requireNonNull(loadedAt, "loadedAt");
    }

    /** Vrai si la table contient déjà cet index : même modèle, même construction, même nombre de chunks. */
    public boolean matches(IndexManifest manifest) {
        return embeddingModel.equals(manifest.embeddingModel())
                && dimension == manifest.embeddingDimension()
                && chunkCount == manifest.chunkCount()
                && Objects.equals(toMicros(indexCreatedAt), toMicros(manifest.createdAt()));
    }

    /** PostgreSQL garde les dates à la microseconde, le manifeste à la nanoseconde. */
    private static Instant toMicros(Instant instant) {
        return instant == null ? null : instant.truncatedTo(ChronoUnit.MICROS);
    }
}
