package com.javadocassistant.ingestion.chunking;

import com.javadocassistant.config.AssistantProperties;
import java.util.List;

/**
 * Règles appliquées aux sections avant le découpage.
 *
 * @param minSectionWords une section plus courte est fusionnée avec la suivante du même chapitre (0 : jamais)
 * @param ignoredTitles   titres de chapitre ou de section écartés (index, bibliographie, table des matières...)
 * @param mergeStyleGuideSections fusionner aussi les sections courtes du style guide ; faux : une règle = une section
 */
public record SectionParameters(int minSectionWords, List<String> ignoredTitles, boolean mergeStyleGuideSections) {

    public SectionParameters {
        if (minSectionWords < 0) {
            throw new IllegalArgumentException("Taille minimale de section invalide : " + minSectionWords);
        }
        ignoredTitles = ignoredTitles == null ? List.of() : List.copyOf(ignoredTitles);
    }

    public static SectionParameters from(AssistantProperties.Ingestion ingestion) {
        return new SectionParameters(ingestion.minSectionWords(), ingestion.ignoredSections(),
                ingestion.mergeStyleGuideSections());
    }
}
