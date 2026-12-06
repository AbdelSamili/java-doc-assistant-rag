package com.javadocassistant.evaluation;

import com.javadocassistant.config.AssistantProperties.Experiment;
import java.time.Duration;

/**
 * Mesures d'un réglage comparé : construction de l'index et qualité de la recherche.
 *
 * @param buildTime  durée de la dernière construction de l'index (lecture des sources, découpage, embeddings)
 * @param indexBytes taille de {@code embeddings.json}
 * @param store      stockage interrogé (memory ou pgvector)
 * @param pipeline   description de la chaîne de recherche (hybride, dédoublonnage, MMR)
 */
public record ExperimentSummary(Experiment experiment, IndexStatistics statistics, Duration buildTime,
        long indexBytes, String store, String pipeline, EvaluationResult result) {
}
