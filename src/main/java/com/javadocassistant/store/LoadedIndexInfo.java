package com.javadocassistant.store;

import com.javadocassistant.ingestion.index.IndexManifest;
import java.time.Duration;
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
                && sameMicrosecond(indexCreatedAt, manifest.createdAt());
    }

    /**
     * PostgreSQL garde les dates à la microseconde (en arrondissant), le manifeste à la nanoseconde : deux dates
     * à moins d'une microseconde l'une de l'autre sont la même construction. Tronquer des deux côtés ne suffit
     * pas (…789 ns est arrondi à …790 µs par PostgreSQL mais tronqué à …789 µs côté Java).
     */
    static boolean sameMicrosecond(Instant stored, Instant manifest) {
        if (stored == null || manifest == null) {
            return stored == manifest;
        }
        return Duration.between(stored, manifest).abs().compareTo(Duration.of(1, ChronoUnit.MICROS)) < 0;
    }
}
