package com.javadocassistant.store;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.retrieval.SourceReference;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

/**
 * Recherche plein texte simple sur la colonne {@code text_tsv} (index GIN, configuration anglaise).
 * Elle sert à vérifier la préparation de la recherche hybride ; la fusion avec la recherche vectorielle
 * viendra à l'étape 3.
 */
public final class FullTextSearch {

    private final DataSource dataSource;
    private final PgVectorSchema schema;

    public FullTextSearch(DataSource dataSource, PgVectorSchema schema) {
        this.dataSource = dataSource;
        this.schema = schema;
    }

    /** Les chunks dont le texte contient tous les mots de la requête (racinisés), par {@code ts_rank} décroissant. */
    public List<Hit> search(String query, int limit) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("La requête est vide");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("limit doit être > 0 : " + limit);
        }
        var sql = """
                SELECT %2$s, %3$s, %4$s, %5$s, %6$s, %7$s, %8$s, %9$s, %10$s, ts_rank(text_tsv, query) AS rank
                FROM %1$s, plainto_tsquery('%11$s', ?) AS query
                WHERE text_tsv @@ query
                ORDER BY rank DESC, %2$s
                LIMIT ?""".formatted(schema.table(), ChunkMetadata.CHUNK_ID, ChunkMetadata.SOURCE_TYPE,
                ChunkMetadata.SOURCE_ID, ChunkMetadata.TITLE, ChunkMetadata.CHAPTER, ChunkMetadata.SECTION,
                ChunkMetadata.PAGE_START, ChunkMetadata.PAGE_END, ChunkMetadata.URL, PgVectorSchema.TEXT_SEARCH_CONFIG);
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, query.strip());
            statement.setInt(2, limit);
            var hits = new ArrayList<Hit>();
            try (var rs = statement.executeQuery()) {
                while (rs.next()) {
                    var source = new SourceReference(rs.getString(ChunkMetadata.SOURCE_TYPE),
                            rs.getString(ChunkMetadata.SOURCE_ID), rs.getString(ChunkMetadata.TITLE),
                            rs.getString(ChunkMetadata.CHAPTER), rs.getString(ChunkMetadata.SECTION),
                            rs.getString(ChunkMetadata.PAGE_START), rs.getString(ChunkMetadata.PAGE_END),
                            rs.getString(ChunkMetadata.URL));
                    hits.add(new Hit(rs.getString(ChunkMetadata.CHUNK_ID), rs.getDouble("rank"), source));
                }
            }
            return hits;
        } catch (SQLException e) {
            throw new IllegalStateException("Recherche plein texte impossible : " + e.getMessage(), e);
        }
    }

    /** Un chunk trouvé, son score {@code ts_rank} et sa source. */
    public record Hit(String chunkId, double rank, SourceReference source) {
    }
}
