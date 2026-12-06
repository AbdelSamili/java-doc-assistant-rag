package com.javadocassistant.store;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.store.PgVectorUnavailableException.Reason;
import java.sql.SQLException;

/** Ouvre une connexion d'essai et traduit l'échec en {@link PgVectorUnavailableException} explicite. */
public final class PgVectorConnectionCheck {

    private PgVectorConnectionCheck() {
    }

    public static void verify(AssistantProperties.Pgvector settings) {
        var dataSource = PgVectorStoreFactory.unpooledDataSource(settings);
        try (var connection = dataSource.getConnection()) {
            connection.isValid(PgVectorStoreFactory.CONNECT_TIMEOUT_SECONDS);
        } catch (SQLException e) {
            throw new PgVectorUnavailableException(reasonOf(e), target(settings), e.getMessage(), e);
        }
    }

    static String target(AssistantProperties.Pgvector settings) {
        return settings.user() + "@" + settings.host() + ":" + settings.port() + "/" + settings.database();
    }

    /** Codes SQLSTATE PostgreSQL : 08xxx connexion, 28xxx authentification, 3D000 base inexistante. */
    private static Reason reasonOf(SQLException e) {
        var state = e.getSQLState() == null ? "" : e.getSQLState();
        if (state.startsWith("08")) {
            return Reason.UNREACHABLE;
        }
        if (state.startsWith("28")) {
            return Reason.AUTHENTICATION_FAILED;
        }
        if (state.equals("3D000")) {
            return Reason.DATABASE_MISSING;
        }
        return Reason.OTHER;
    }
}
