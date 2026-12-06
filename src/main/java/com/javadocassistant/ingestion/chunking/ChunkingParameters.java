package com.javadocassistant.ingestion.chunking;

import com.javadocassistant.config.AssistantProperties;

/**
 * Paramètres du découpage, configurables pour pouvoir comparer plusieurs réglages.
 *
 * @param minWords     taille visée minimale d'un chunk (en mots)
 * @param maxWords     taille maximale d'un chunk
 * @param overlapRatio part du chunk précédent reprise au début du suivant (même section)
 * @param maxCodeWords un bloc de code plus long est coupé aux lignes vides ; la limite réelle est
 *                     {@code min(maxCodeWords, maxWords)}, pour qu'aucun morceau ne dépasse un chunk
 */
public record ChunkingParameters(int minWords, int maxWords, double overlapRatio, int maxCodeWords) {

    public static final int DEFAULT_MAX_CODE_WORDS = 250;

    public ChunkingParameters {
        if (minWords <= 0 || maxWords < minWords) {
            throw new IllegalArgumentException("Tailles invalides : min=" + minWords + ", max=" + maxWords);
        }
        if (overlapRatio < 0 || overlapRatio > 0.5) {
            throw new IllegalArgumentException("Chevauchement invalide : " + overlapRatio);
        }
        if (maxCodeWords <= 0) {
            throw new IllegalArgumentException("Taille maximale de bloc de code invalide : " + maxCodeWords);
        }
    }

    public ChunkingParameters(int minWords, int maxWords, double overlapRatio) {
        this(minWords, maxWords, overlapRatio, DEFAULT_MAX_CODE_WORDS);
    }

    /** Taille au-delà de laquelle un bloc de code est coupé. */
    public int effectiveMaxCodeWords() {
        return Math.min(maxCodeWords, maxWords);
    }

    public static ChunkingParameters from(AssistantProperties.Ingestion ingestion) {
        return new ChunkingParameters(ingestion.chunkMinWords(), ingestion.chunkMaxWords(), ingestion.overlapRatio(),
                ingestion.maxCodeBlockWords());
    }
}
