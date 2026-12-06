package com.javadocassistant.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Question posée à l'assistant. */
public record AskRequest(
        @Schema(description = "Question sur Java, de 3 à 500 caractères", example = "How do I use a builder?",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "la question ne doit pas être vide")
        @Size(min = 3, max = 500, message = "la question doit faire de 3 à 500 caractères")
        String question,

        @Schema(description = "Nombre de passages donnés au modèle, de 1 à 10 (5 par défaut)", example = "5")
        @Min(value = 1, message = "k doit valoir au moins 1")
        @Max(value = 10, message = "k doit valoir au plus 10")
        Integer k) {

    /** Nombre de passages demandés, {@code defaultK} si le client n'en a pas donné. */
    public int passages(int defaultK) {
        return k == null ? defaultK : k;
    }
}
