package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PgVectorRowTest {

    @Test
    void derivesAStableUuidAndKeepsTheChunkIdInTheMetadata() {
        var entry = InMemoryEntries.all(FakeIndex.store(), FakeIndex.DIMENSION).stream()
                .filter(match -> match.embeddingId().equals("widgets.pdf#1"))
                .findFirst().orElseThrow();

        var row = PgVectorRow.from(entry);

        assertThat(UUID.fromString(row.embeddingId()).version()).isEqualTo(3);
        assertThat(row.embeddingId()).isEqualTo(PgVectorRow.uuidOf("widgets.pdf#1"))
                .isNotEqualTo(PgVectorRow.uuidOf("widgets.pdf#0"));
        assertThat(row.segment().text()).isEqualTo(entry.embedded().text());
        assertThat(row.segment().metadata().getString(ChunkMetadata.CHUNK_ID)).isEqualTo("widgets.pdf#1");
        assertThat(row.segment().metadata().getString(ChunkMetadata.PAGE_START)).isEqualTo("xiv");
        assertThat(row.segment().metadata().getString(ChunkMetadata.HAS_CODE)).isEqualTo("false");
        assertThat(row.embedding()).isSameAs(entry.embedding());
        // La métadonnée d'origine n'est pas modifiée.
        assertThat(entry.embedded().metadata().containsKey(ChunkMetadata.CHUNK_ID)).isFalse();
    }
}
