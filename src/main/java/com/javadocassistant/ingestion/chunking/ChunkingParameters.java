package com.javadocassistant.ingestion.chunking;

import com.javadocassistant.config.AssistantProperties;

/**
 * Paramètres du découpage, configurables pour pouvoir comparer plusieurs réglages.
 *
 * @param minWords     taille visée minimale d'un chunk (en mots)
 * @param maxWords     taille maximale d'un chunk, sauf bloc de code plus long que cette limite
 * @param overlapRatio part du chunk précédent reprise au début du suivant (même section)
 */
public record ChunkingParameters(int minWords, int maxWords, double overlapRatio) {

    public ChunkingParameters {
        if (minWords <= 0 || maxWords < minWords) {
            throw new IllegalArgumentException("Tailles invalides : min=" + minWords + ", max=" + maxWords);
        }
        if (overlapRatio < 0 || overlapRatio > 0.5) {
            throw new IllegalArgumentException("Chevauchement invalide : " + overlapRatio);
        }
    }

    public static ChunkingParameters from(AssistantProperties.Ingestion ingestion) {
        return new ChunkingParameters(ingestion.chunkMinWords(), ingestion.chunkMaxWords(), ingestion.overlapRatio());
    }
}
