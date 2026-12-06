package com.javadocassistant.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
        @NotNull Corpus corpus) {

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
}
