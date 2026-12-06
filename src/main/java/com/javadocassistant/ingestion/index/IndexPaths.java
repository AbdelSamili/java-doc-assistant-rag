package com.javadocassistant.ingestion.index;

import java.nio.file.Path;

/**
 * Fichiers produits par l'indexation, tous dans le dossier de l'index.
 *
 * @param embeddings index vectoriel sérialisé ({@code embeddings.json})
 * @param manifest   paramètres et empreintes des sources ({@code manifest.json})
 * @param chunks     chunks lisibles, un objet JSON par ligne ({@code chunks.jsonl})
 * @param report     dernier résumé d'ingestion ({@code ingestion-report.txt})
 */
public record IndexPaths(Path embeddings, Path manifest, Path chunks, Path report) {

    public static IndexPaths forEmbeddingsFile(Path embeddings) {
        return new IndexPaths(
                embeddings,
                embeddings.resolveSibling("manifest.json"),
                embeddings.resolveSibling("chunks.jsonl"),
                embeddings.resolveSibling("ingestion-report.txt"));
    }
}
