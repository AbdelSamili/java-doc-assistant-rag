package com.javadocassistant.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Propriétés {@code assistant.*} lues depuis application.yml et les variables d'environnement.
 */
@Validated
@ConfigurationProperties(prefix = "assistant")
public record AssistantProperties(
        @NotNull Llm llm,
        @NotNull Gemini gemini,
        @NotNull Index index,
        @NotNull Corpus corpus,
        @NotNull Ingestion ingestion) {

    public enum LlmProvider { MOCK, GEMINI }

    public record Llm(@NotNull LlmProvider provider) {
    }

    /** La clé vient uniquement de GEMINI_API_KEY ; elle peut être vide en mode mock. */
    public record Gemini(String apiKey, @NotBlank String model) {

        @Override
        public String toString() {
            return "Gemini[apiKey=" + (apiKey == null || apiKey.isBlank() ? "<absente>" : "<masquée>")
                    + ", model=" + model + "]";
        }
    }

    public record Index(@NotBlank String path) {
    }

    public record Corpus(@NotBlank String path) {
    }

    /**
     * Paramètres de l'ingestion : découpage, seuil de qualité des pages PDF, lots d'embeddings.
     *
     * @param bookTitles      titre lisible de chaque livre, indexé par nom de fichier sans extension
     * @param excludedSources fichiers du corpus ignorés par l'ingestion (nom de fichier ou chemin relatif au corpus)
     * @param minSectionWords une section plus courte est fusionnée avec la section suivante du même chapitre
     * @param ignoredSections titres de chapitre ou de section sans intérêt pour répondre (index, bibliographie...)
     */
    public record Ingestion(
            @Positive int chunkMinWords,
            @Positive int chunkMaxWords,
            @DecimalMin("0.0") @DecimalMax("0.5") double overlapRatio,
            @DecimalMin("0.0") @DecimalMax("1.0") double maxUnreadableRatio,
            @Positive int embeddingBatchSize,
            boolean forceRebuild,
            Map<String, String> bookTitles,
            List<String> excludedSources,
            @PositiveOrZero int minSectionWords,
            List<String> ignoredSections) {

        public Ingestion {
            bookTitles = bookTitles == null ? Map.of() : Map.copyOf(bookTitles);
            excludedSources = excludedSources == null ? List.of() : List.copyOf(excludedSources);
            ignoredSections = ignoredSections == null ? List.of() : List.copyOf(ignoredSections);
        }

        @AssertTrue(message = "chunk-min-words doit être inférieur ou égal à chunk-max-words")
        public boolean isChunkRangeValid() {
            return chunkMinWords <= chunkMaxWords;
        }
    }
}
