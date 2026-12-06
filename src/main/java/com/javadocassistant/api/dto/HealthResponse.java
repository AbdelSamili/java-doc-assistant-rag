package com.javadocassistant.api.dto;

import com.javadocassistant.service.SystemStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** État de l'application. */
public record HealthResponse(
        @Schema(description = "UP, ou DEGRADED si l'index est absent ou la base vectorielle injoignable")
        String status,
        @Schema(description = "pgvector ou memory") String store,
        @Schema(description = "Base vectorielle joignable (toujours vrai en mémoire)") boolean storeReachable,
        @Schema(description = "Chunks indexés, absent si l'index n'a pas été construit", nullable = true)
        Integer chunkCount,
        Llm llm,
        @Schema(description = "Le cross-encoder est chargé") boolean rerankerActive) {

    public record Llm(@Schema(description = "mock, gemini ou groq") String provider, String model) {
    }

    public static HealthResponse from(SystemStatus status) {
        return new HealthResponse(status.up() ? "UP" : "DEGRADED", status.store(), status.storeReachable(),
                status.chunkCount(), new Llm(status.llmProvider(), status.llmModel()), status.rerankerActive());
    }
}
