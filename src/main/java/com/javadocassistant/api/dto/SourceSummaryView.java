package com.javadocassistant.api.dto;

import com.javadocassistant.service.SourceSummary;
import io.swagger.v3.oas.annotations.media.Schema;

/** Une source du corpus. */
public record SourceSummaryView(String sourceId, String title,
                                @Schema(description = "book, official-doc ou style-guide") String sourceType,
                                int chunkCount) {

    public static SourceSummaryView from(SourceSummary summary) {
        return new SourceSummaryView(summary.sourceId(), summary.title(), summary.sourceType(),
                summary.chunkCount());
    }
}
