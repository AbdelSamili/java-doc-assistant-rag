package com.javadocassistant.store;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

/**
 * Ligne à insérer dans PGVector, tirée d'une entrée de l'index JSON. {@code PgVectorEmbeddingStore} impose
 * des UUID : l'UUID est dérivé de l'id du chunk ({@code sourceId#chunkIndex}, toujours le même pour le même
 * chunk), et l'id lisible est gardé dans la colonne {@code chunk_id}.
 */
public record PgVectorRow(String embeddingId, Embedding embedding, TextSegment segment) {

    public PgVectorRow {
        Objects.requireNonNull(embeddingId, "embeddingId");
        Objects.requireNonNull(embedding, "embedding");
        Objects.requireNonNull(segment, "segment");
    }

    public static PgVectorRow from(EmbeddingMatch<TextSegment> entry) {
        var chunkId = entry.embeddingId();
        var source = Objects.requireNonNull(entry.embedded(), () -> "Entrée sans texte : " + chunkId);
        var metadata = source.metadata().copy().put(ChunkMetadata.CHUNK_ID, chunkId);
        return new PgVectorRow(uuidOf(chunkId), entry.embedding(), TextSegment.from(source.text(), metadata));
    }

    /** UUID déterministe (version 3) d'un id de chunk. */
    public static String uuidOf(String chunkId) {
        return UUID.nameUUIDFromBytes(chunkId.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
