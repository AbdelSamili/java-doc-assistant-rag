package com.javadocassistant.ingestion.index;

import com.javadocassistant.ingestion.model.Chunk;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Calcule les embeddings des chunks par lots, en affichant la progression, et les range
 * dans un {@link InMemoryEmbeddingStore} avec leurs métadonnées.
 */
public final class EmbeddingIndexer {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingIndexer.class);
    private static final Duration PROGRESS_INTERVAL = Duration.ofSeconds(5);

    private final EmbeddingModel embeddingModel;
    private final int batchSize;

    public EmbeddingIndexer(EmbeddingModel embeddingModel, int batchSize) {
        this.embeddingModel = Objects.requireNonNull(embeddingModel, "embeddingModel");
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize doit être > 0");
        }
        this.batchSize = batchSize;
    }

    /** Identifiant stable d'un chunk dans l'index. */
    public static String idOf(Chunk chunk) {
        return chunk.metadata().sourceId() + "#" + chunk.metadata().chunkIndex();
    }

    public InMemoryEmbeddingStore<TextSegment> index(List<Chunk> chunks) {
        var store = new InMemoryEmbeddingStore<TextSegment>();
        int batches = (chunks.size() + batchSize - 1) / batchSize;
        long start = System.nanoTime();
        long lastLog = start;
        for (int batch = 0; batch < batches; batch++) {
            var slice = chunks.subList(batch * batchSize, Math.min(chunks.size(), (batch + 1) * batchSize));
            var inputs = slice.stream().map(chunk -> TextSegment.from(chunk.textForEmbedding())).toList();
            List<Embedding> embeddings = embeddingModel.embedAll(inputs).content();

            var ids = new ArrayList<String>(slice.size());
            var segments = new ArrayList<TextSegment>(slice.size());
            for (Chunk chunk : slice) {
                ids.add(idOf(chunk));
                segments.add(TextSegment.from(chunk.text(), chunk.metadata().toLangChainMetadata()));
            }
            store.addAll(ids, embeddings, segments);

            long now = System.nanoTime();
            if (now - lastLog >= PROGRESS_INTERVAL.toNanos() || batch == batches - 1) {
                int done = Math.min(chunks.size(), (batch + 1) * batchSize);
                double seconds = (now - start) / 1e9;
                log.info("Embeddings : lot {}/{} – {}/{} chunks ({} %) – {} chunks/s",
                        batch + 1, batches, done, chunks.size(), done * 100 / chunks.size(),
                        String.format("%.0f", done / Math.max(seconds, 1e-3)));
                lastLog = now;
            }
        }
        return store;
    }
}
