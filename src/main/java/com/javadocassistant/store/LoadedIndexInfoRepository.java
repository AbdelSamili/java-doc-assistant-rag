package com.javadocassistant.store;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Optional;
import javax.sql.DataSource;

/** Lecture et écriture de {@code <table>_info}, et nombre de lignes de la table des chunks. */
public final class LoadedIndexInfoRepository {

    private final DataSource dataSource;
    private final PgVectorSchema schema;

    public LoadedIndexInfoRepository(DataSource dataSource, PgVectorSchema schema) {
        this.dataSource = dataSource;
        this.schema = schema;
    }

    /** L'index chargé, vide si les tables n'existent pas encore ou n'ont jamais été remplies. */
    public Optional<LoadedIndexInfo> read() {
        try (var connection = dataSource.getConnection()) {
            if (!tableExists(connection, schema.infoTable()) || !tableExists(connection, schema.table())) {
                return Optional.empty();
            }
            try (var statement = connection.createStatement();
                    var rs = statement.executeQuery("SELECT embedding_model, dimension, chunk_count,"
                            + " index_created_at, loaded_at FROM " + schema.infoTable() + " WHERE id = 1")) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                var created = rs.getTimestamp("index_created_at");
                return Optional.of(new LoadedIndexInfo(rs.getString("embedding_model"), rs.getInt("dimension"),
                        rs.getInt("chunk_count"), created == null ? null : created.toInstant(),
                        rs.getTimestamp("loaded_at").toInstant()));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Lecture de " + schema.infoTable() + " impossible : " + e.getMessage(), e);
        }
    }

    public void write(LoadedIndexInfo info) {
        var sql = "INSERT INTO " + schema.infoTable()
                + " (id, embedding_model, dimension, chunk_count, index_created_at, loaded_at)"
                + " VALUES (1, ?, ?, ?, ?, ?) ON CONFLICT (id) DO UPDATE SET"
                + " embedding_model = EXCLUDED.embedding_model, dimension = EXCLUDED.dimension,"
                + " chunk_count = EXCLUDED.chunk_count, index_created_at = EXCLUDED.index_created_at,"
                + " loaded_at = EXCLUDED.loaded_at";
        try (var connection = dataSource.getConnection(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, info.embeddingModel());
            statement.setInt(2, info.dimension());
            statement.setInt(3, info.chunkCount());
            statement.setTimestamp(4, info.indexCreatedAt() == null ? null : Timestamp.from(info.indexCreatedAt()));
            statement.setTimestamp(5, Timestamp.from(info.loadedAt()));
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Écriture de " + schema.infoTable() + " impossible : " + e.getMessage(), e);
        }
    }

    public long rowCount() {
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement();
                var rs = statement.executeQuery("SELECT count(*) FROM " + schema.table())) {
            rs.next();
            return rs.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException("Comptage de " + schema.table() + " impossible : " + e.getMessage(), e);
        }
    }

    private static boolean tableExists(Connection connection, String table) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT to_regclass(?) IS NOT NULL")) {
            statement.setString(1, table);
            try (var rs = statement.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }
}
