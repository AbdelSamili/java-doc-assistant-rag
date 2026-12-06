package com.javadocassistant.service;

/** Une source du corpus et le nombre de chunks indexés qui en viennent. */
public record SourceSummary(String sourceId, String title, String sourceType, int chunkCount) {
}
