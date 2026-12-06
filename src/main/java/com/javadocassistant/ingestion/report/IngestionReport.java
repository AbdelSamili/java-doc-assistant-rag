package com.javadocassistant.ingestion.report;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import java.time.Duration;
import java.util.List;

/**
 * Résumé d'une ingestion complète.
 *
 * @param rebuilt faux si l'index était déjà à jour et n'a pas été reconstruit
 * @param excludedSources fichiers présents dans le corpus mais ignorés par configuration
 * @param samples         métadonnées (sans texte) de quelques chunks tirés au hasard
 */
public record IngestionReport(boolean rebuilt, List<SourceReport> sources, List<String> excludedSources,
        List<ChunkMetadata> samples, Duration total) {

    public IngestionReport {
        sources = List.copyOf(sources);
        excludedSources = List.copyOf(excludedSources);
        samples = List.copyOf(samples);
    }

    public static IngestionReport upToDate(Duration total) {
        return new IngestionReport(false, List.of(), List.of(), List.of(), total);
    }

    public int totalChunks() {
        return sources.stream().mapToInt(SourceReport::chunkCount).sum();
    }
}
