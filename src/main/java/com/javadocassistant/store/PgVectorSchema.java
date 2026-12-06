package com.javadocassistant.store;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import java.sql.SQLException;
import java.util.List;
import java.util.regex.Pattern;
import javax.sql.DataSource;

/**
 * Tables PGVector : {@code <table>} pour les chunks, {@code <table>_info} pour décrire l'index chargé.
 *
 * <p>Les métadonnées des chunks ont chacune leur colonne (mode {@code COLUMN_PER_KEY} de LangChain4j).
 * La table est créée ici plutôt que par {@code PgVectorEmbeddingStore}, qui ne sait créer qu'un index IVFFlat :
 * on veut un index HNSW (similarité cosinus) et une colonne {@code tsvector} générée, indexée en GIN, pour la
 * recherche hybride de l'étape 3. Les index sont créés après le chargement, plus rapide qu'à chaque insertion.
 */
public final class PgVectorSchema {

    /** Configuration de recherche plein texte (racinisation anglaise : « builders » trouve « builder »). */
    public static final String TEXT_SEARCH_CONFIG = "english";
    /**
     * Version de la structure des tables, posée en commentaire de la table des chunks : une table d'une
     * autre version est rechargée. v2 : les titres de chapitre et de section entrent dans {@code text_tsv}.
     */
    static final String SCHEMA_VERSION = "java-doc-assistant schema v2";

    private static final Pattern TABLE_NAME = Pattern.compile("[a-z_][a-z0-9_]*");

    /**
     * Colonnes de métadonnées, au format attendu par LangChain4j (« nom type ... ») : le nom est la clé de
     * métadonnée. Les pages imprimées sont du texte (numéros romains possibles) ; {@code has_code} reste du
     * texte "true"/"false" comme dans l'index JSON, car les métadonnées LangChain4j n'acceptent pas de booléen.
     */
    private static final List<String> METADATA_COLUMNS = List.of(
            ChunkMetadata.CHUNK_ID + " text NOT NULL UNIQUE",
            ChunkMetadata.SOURCE_TYPE + " text NOT NULL",
            ChunkMetadata.SOURCE_ID + " text NOT NULL",
            ChunkMetadata.TITLE + " text NOT NULL",
            ChunkMetadata.CHAPTER + " text NOT NULL",
            ChunkMetadata.SECTION + " text NOT NULL",
            ChunkMetadata.PAGE_START + " text NULL",
            ChunkMetadata.PAGE_END + " text NULL",
            ChunkMetadata.PDF_PAGE_START + " integer NULL",
            ChunkMetadata.PDF_PAGE_END + " integer NULL",
            ChunkMetadata.URL + " text NULL",
            ChunkMetadata.HAS_CODE + " text NOT NULL CHECK (has_code IN ('true', 'false'))",
            ChunkMetadata.CHUNK_INDEX + " integer NOT NULL",
            ChunkMetadata.WORD_COUNT + " integer NOT NULL");

    private final String table;
    private final int dimension;

    public PgVectorSchema(String table, int dimension) {
        if (table == null || !TABLE_NAME.matcher(table).matches()) {
            throw new IllegalArgumentException("Nom de table invalide : " + table);
        }
        if (dimension <= 0) {
            throw new IllegalArgumentException("dimension doit être > 0 : " + dimension);
        }
        this.table = table;
        this.dimension = dimension;
    }

    public String table() {
        return table;
    }

    public String infoTable() {
        return table + "_info";
    }

    public int dimension() {
        return dimension;
    }

    public List<String> metadataColumnDefinitions() {
        return METADATA_COLUMNS;
    }

    /** Extension, table des chunks (sans index) et table d'information. */
    public List<String> createTableStatements() {
        return List.of(
                "CREATE EXTENSION IF NOT EXISTS vector",
                """
                CREATE TABLE IF NOT EXISTS %s (
                    embedding_id uuid PRIMARY KEY,
                    embedding vector(%d) NOT NULL,
                    text text NOT NULL,
                    %s,
                    text_tsv tsvector GENERATED ALWAYS AS (%s) STORED
                )""".formatted(table, dimension, String.join(",\n    ", METADATA_COLUMNS), textVectorExpression()),
                "COMMENT ON TABLE %s IS '%s'".formatted(table, SCHEMA_VERSION),
                """
                CREATE TABLE IF NOT EXISTS %s (
                    id smallint PRIMARY KEY CHECK (id = 1),
                    embedding_model text NOT NULL,
                    dimension integer NOT NULL,
                    chunk_count integer NOT NULL,
                    index_created_at timestamptz NULL,
                    loaded_at timestamptz NOT NULL
                )""".formatted(infoTable()));
    }

    /**
     * Texte indexé pour la recherche plein texte : titres de chapitre et de section (poids A), puis texte
     * (poids D). C'est le pendant du chemin « titre › chapitre › section » ajouté au texte embarqué : sans
     * lui, le côté lexical ignorerait les mots des titres. Le titre du livre est laissé de côté : « Java »
     * figurerait alors dans presque toutes les sources.
     */
    static String textVectorExpression() {
        return ("setweight(to_tsvector('%1$s', coalesce(%2$s, '') || ' ' || coalesce(%3$s, '')), 'A')"
                + " || setweight(to_tsvector('%1$s', coalesce(text, '')), 'D')")
                .formatted(TEXT_SEARCH_CONFIG, ChunkMetadata.CHAPTER, ChunkMetadata.SECTION);
    }

    /** Vrai si la table des chunks existe et porte la version de structure actuelle. */
    public boolean hasCurrentVersion(DataSource dataSource) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("SELECT obj_description(to_regclass(?), 'pg_class')")) {
            statement.setString(1, table);
            try (var rs = statement.executeQuery()) {
                return rs.next() && SCHEMA_VERSION.equals(rs.getString(1));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Échec SQL sur PGVector : " + e.getMessage(), e);
        }
    }

    /** Index HNSW (cosinus) sur les vecteurs, GIN sur le texte, B-tree sur les filtres de source. */
    public List<String> createIndexStatements() {
        return List.of(
                "CREATE INDEX IF NOT EXISTS %1$s_embedding_hnsw ON %1$s USING hnsw (embedding vector_cosine_ops)"
                        .formatted(table),
                "CREATE INDEX IF NOT EXISTS %1$s_text_tsv_gin ON %1$s USING gin (text_tsv)".formatted(table),
                "CREATE INDEX IF NOT EXISTS %1$s_source_type ON %1$s (source_type)".formatted(table),
                "CREATE INDEX IF NOT EXISTS %1$s_source_id ON %1$s (source_id)".formatted(table),
                "ANALYZE " + table);
    }

    public List<String> dropStatements() {
        return List.of("DROP TABLE IF EXISTS " + table, "DROP TABLE IF EXISTS " + infoTable());
    }

    public void createTables(DataSource dataSource) {
        execute(dataSource, createTableStatements());
    }

    public void createIndexes(DataSource dataSource) {
        execute(dataSource, createIndexStatements());
    }

    /** Vide les deux tables en les supprimant (la structure suit ainsi le code et la dimension du modèle). */
    public void drop(DataSource dataSource) {
        execute(dataSource, dropStatements());
    }

    private static void execute(DataSource dataSource, List<String> statements) {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Échec SQL sur PGVector : " + e.getMessage(), e);
        }
    }
}
