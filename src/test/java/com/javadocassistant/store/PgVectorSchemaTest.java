package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import org.junit.jupiter.api.Test;

class PgVectorSchemaTest {

    private final PgVectorSchema schema = new PgVectorSchema("java_chunks", 384);

    @Test
    void createsTheChunkTableWithMetadataColumnsAndAGeneratedTsvector() {
        var ddl = String.join("\n", schema.createTableStatements());

        assertThat(ddl).contains("CREATE EXTENSION IF NOT EXISTS vector")
                .contains("embedding vector(384) NOT NULL")
                .contains("chunk_id text NOT NULL UNIQUE", "source_type text NOT NULL", "page_start text NULL",
                        "pdf_page_start integer NULL", "url text NULL", "has_code text NOT NULL")
                .contains("text_tsv tsvector GENERATED ALWAYS AS (setweight(to_tsvector('english', coalesce(chapter, '')"
                        + " || ' ' || coalesce(section, '')), 'A') || setweight(to_tsvector('english',"
                        + " coalesce(text, '')), 'D')) STORED")
                .contains("CREATE TABLE IF NOT EXISTS java_chunks_info");
    }

    @Test
    void indexesVectorsWithHnswCosineAndTextWithGin() {
        assertThat(schema.createIndexStatements())
                .anySatisfy(sql -> assertThat(sql).contains("USING hnsw (embedding vector_cosine_ops)"))
                .anySatisfy(sql -> assertThat(sql).contains("USING gin (text_tsv)"));
    }

    @Test
    void exposesOneColumnPerChunkMetadataKey() {
        assertThat(schema.metadataColumnDefinitions()).extracting(definition -> definition.split(" ")[0])
                .containsExactly(ChunkMetadata.CHUNK_ID, ChunkMetadata.SOURCE_TYPE, ChunkMetadata.SOURCE_ID,
                        ChunkMetadata.TITLE, ChunkMetadata.CHAPTER, ChunkMetadata.SECTION, ChunkMetadata.PAGE_START,
                        ChunkMetadata.PAGE_END, ChunkMetadata.PDF_PAGE_START, ChunkMetadata.PDF_PAGE_END,
                        ChunkMetadata.URL, ChunkMetadata.HAS_CODE, ChunkMetadata.CHUNK_INDEX, ChunkMetadata.WORD_COUNT);
    }

    @Test
    void rejectsUnsafeTableNamesAndInvalidDimensions() {
        assertThatThrownBy(() -> new PgVectorSchema("chunks; DROP TABLE x", 384))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PgVectorSchema("Chunks", 384)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PgVectorSchema("chunks", 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
