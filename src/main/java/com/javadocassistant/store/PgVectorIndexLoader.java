package com.javadocassistant.store;

import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.ingestion.index.ManifestStore;
import com.javadocassistant.retrieval.EmbeddingIndexLoader;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copie l'index JSON de l'étape 2 (chunks + embeddings déjà calculés) dans PGVector : aucun embedding n'est
 * recalculé. La table n'est rechargée que si elle ne contient pas déjà cet index (voir
 * {@link LoadedIndexInfo#matches}), ou si on le demande.
 *
 * <p>Rechargement : suppression et recréation des tables, insertion par lots, puis création des index
 * (HNSW, GIN), plus rapide que de les maintenir à chaque insertion.
 */
public final class PgVectorIndexLoader {

    private static final Logger log = LoggerFactory.getLogger(PgVectorIndexLoader.class);

    private final DataSource dataSource;
    private final PgVectorSchema schema;
    private final LoadedIndexInfoRepository infoRepository;
    private final int batchSize;

    public PgVectorIndexLoader(DataSource dataSource, PgVectorSchema schema, int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize doit être > 0 : " + batchSize);
        }
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
        this.schema = Objects.requireNonNull(schema, "schema");
        this.infoRepository = new LoadedIndexInfoRepository(dataSource, schema);
        this.batchSize = batchSize;
    }

    /**
     * @param forceReload vider et recharger la table même si elle contient déjà cet index
     */
    public LoadResult load(IndexPaths paths, EmbeddingModelKind model, boolean forceReload) {
        long start = System.nanoTime();
        if (model.dimension() != schema.dimension()) {
            throw new IllegalArgumentException("Dimension du modèle " + model.dimension()
                    + " ≠ dimension de la table " + schema.dimension());
        }
        // Le chargeur JSON vérifie aussi que l'index a été calculé avec le modèle configuré.
        var memoryStore = new EmbeddingIndexLoader().load(paths, model);
        var manifest = new ManifestStore(paths.manifest()).load().orElseThrow();

        var current = infoRepository.read();
        boolean currentSchema = current.isPresent() && schema.hasCurrentVersion(dataSource);
        if (!forceReload && currentSchema && current.get().matches(manifest)
                && infoRepository.rowCount() == manifest.chunkCount()) {
            log.info("PGVector à jour : la table {} contient déjà l'index du {} ({} chunks, chargé le {})."
                    + " --assistant.pgvector.reload=true pour la vider et la recharger.",
                    schema.table(), manifest.createdAt(), manifest.chunkCount(), current.get().loadedAt());
            return new LoadResult(false, manifest.chunkCount(), elapsed(start));
        }
        log.info("Chargement PGVector : {} (raison : {})", schema.table(),
                forceReload ? "rechargement demandé" : current.isEmpty() ? "table absente ou vide"
                        : !currentSchema ? "structure de table modifiée" : "index modifié");

        var rows = InMemoryEntries.all(memoryStore, model.dimension()).stream().map(PgVectorRow::from).toList();
        schema.drop(dataSource);
        schema.createTables(dataSource);
        insert(rows);
        schema.createIndexes(dataSource);
        infoRepository.write(new LoadedIndexInfo(model.displayName(), model.dimension(), rows.size(),
                manifest.createdAt(), Instant.now()));

        long inTable = infoRepository.rowCount();
        if (inTable != rows.size()) {
            throw new IllegalStateException("PGVector : " + inTable + " lignes en table pour " + rows.size()
                    + " chunks dans l'index");
        }
        var duration = elapsed(start);
        log.info("PGVector chargé : {} chunks dans {} en {} s (embeddings repris de {}, aucun recalcul)",
                rows.size(), schema.table(), duration.toMillis() / 1000.0, paths.embeddings());
        return new LoadResult(true, rows.size(), duration);
    }

    private void insert(List<PgVectorRow> rows) {
        var store = PgVectorStoreFactory.embeddingStore(dataSource, schema);
        for (int from = 0; from < rows.size(); from += batchSize) {
            var batch = rows.subList(from, Math.min(rows.size(), from + batchSize));
            var ids = new ArrayList<String>(batch.size());
            var embeddings = new ArrayList<Embedding>(batch.size());
            var segments = new ArrayList<TextSegment>(batch.size());
            for (PgVectorRow row : batch) {
                ids.add(row.embeddingId());
                embeddings.add(row.embedding());
                segments.add(row.segment());
            }
            store.addAll(ids, embeddings, segments);
            log.debug("PGVector : {}/{} lignes", from + batch.size(), rows.size());
        }
    }

    private static Duration elapsed(long start) {
        return Duration.ofNanos(System.nanoTime() - start);
    }

    /** @param reloaded faux si la table était déjà à jour */
    public record LoadResult(boolean reloaded, int rows, Duration duration) {
    }
}
