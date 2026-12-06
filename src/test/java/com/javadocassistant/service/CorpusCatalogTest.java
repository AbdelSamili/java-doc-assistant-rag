package com.javadocassistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.ingestion.index.IndexPaths;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CorpusCatalogTest {

    @TempDir
    Path directory;

    @Test
    void countsChunksPerSourceSortedByTitle() throws IOException {
        var paths = IndexPaths.forEmbeddingsFile(directory.resolve("embeddings.json"));
        Files.writeString(paths.chunks(), """
                {"id":"b.pdf#0","source_type":"book","source_id":"b.pdf","title":"Zebra Book","text":"fake one"}
                {"id":"a.md#0","source_type":"official-doc","source_id":"a.md","title":"alpha doc","text":"fake two"}
                {"id":"b.pdf#1","source_type":"book","source_id":"b.pdf","title":"Zebra Book","text":"fake three"}
                """);

        var catalog = new CorpusCatalog(paths);

        assertThat(catalog.sources()).containsExactly(
                new SourceSummary("a.md", "alpha doc", "official-doc", 1),
                new SourceSummary("b.pdf", "Zebra Book", "book", 2));
        assertThat(catalog.chunkCount()).isEqualTo(3);
    }

    @Test
    void missingIndexIsReportedClearly() {
        var catalog = new CorpusCatalog(IndexPaths.forEmbeddingsFile(directory.resolve("embeddings.json")));

        assertThatThrownBy(catalog::sources).isInstanceOf(IndexNotAvailableException.class)
                .hasMessageContaining("ingestion");
    }

    @Test
    void corruptedIndexIsReportedAsUnavailable() throws IOException {
        var paths = IndexPaths.forEmbeddingsFile(directory.resolve("embeddings.json"));
        Files.writeString(paths.chunks(), "not json at all\n");

        assertThatThrownBy(() -> new CorpusCatalog(paths).sources()).isInstanceOf(IndexNotAvailableException.class);
    }
}
