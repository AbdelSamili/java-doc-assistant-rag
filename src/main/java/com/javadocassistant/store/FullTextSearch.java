package com.javadocassistant.store;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import com.javadocassistant.retrieval.Candidate;
import com.javadocassistant.retrieval.SourceReference;
import com.javadocassistant.retrieval.TextSearch;
import dev.langchain4j.data.embedding.Embedding;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;

/**
 * Recherche plein texte sur la colonne {@code text_tsv} (index GIN, configuration anglaise), côté lexical
 * de la recherche hybride. Les mots de la question sont racinisés et reliés par OU : un passage qui
 * contient une partie seulement des mots est trouvé, et {@code ts_rank} classe d'abord ceux qui en
 * contiennent le plus (exiger tous les mots écarterait presque tout pour une question en langue naturelle).
 */
public final class FullTextSearch implements TextSearch {

    private final DataSource dataSource;
    private final PgVectorSchema schema;

    public FullTextSearch(DataSource dataSource, PgVectorSchema schema) {
        this.dataSource = dataSource;
        this.schema = schema;
    }

    /** Les chunks qui contiennent au moins un mot (racinisé) de la requête, par {@code ts_rank} décroissant. */
    public List<Hit> search(String query, int limit) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("La requête est vide");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("limit doit être > 0 : " + limit);
        }
        var sql = """
                SELECT %2$s, %3$s, %4$s, %5$s, %6$s, %7$s, %8$s, %9$s, %10$s, text, embedding::text AS vector,
                       ts_rank(text_tsv, q.query) AS rank
                FROM %1$s, (SELECT replace(plainto_tsquery('%11$s', ?)::text, '&', '|')::tsquery AS query) AS q
                WHERE text_tsv @@ q.query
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
                    hits.add(new Hit(rs.getString(ChunkMetadata.CHUNK_ID), rs.getDouble("rank"), rs.getString("text"),
                            source, parseVector(rs.getString("vector"))));
                }
            }
            return hits;
        } catch (SQLException e) {
            throw new IllegalStateException("Recherche plein texte impossible : " + e.getMessage(), e);
        }
    }

    @Override
    public List<Candidate> candidates(String question, int limit) {
        return search(question, limit).stream().map(Hit::toCandidate).toList();
    }

    /** Lit la forme texte d'un vecteur pgvector : {@code [0.1,-0.2,...]}. */
    static Embedding parseVector(String text) {
        var body = text.strip();
        if (body.length() < 2 || body.charAt(0) != '[' || body.charAt(body.length() - 1) != ']') {
            throw new IllegalArgumentException("Vecteur pgvector illisible : " + text);
        }
        var parts = body.substring(1, body.length() - 1).split(",");
        var vector = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            vector[i] = Float.parseFloat(parts[i].strip());
        }
        return Embedding.from(vector);
    }

    /** Un chunk trouvé, son score {@code ts_rank}, son texte, sa source et son embedding. */
    public record Hit(String chunkId, double rank, String text, SourceReference source, Embedding embedding) {

        public Candidate toCandidate() {
            return new Candidate(chunkId, text, source, embedding);
        }
    }
}
