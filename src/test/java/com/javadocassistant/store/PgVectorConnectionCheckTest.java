package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.store.PgVectorUnavailableException.Reason;
import java.io.IOException;
import java.net.ServerSocket;
import org.junit.jupiter.api.Test;

/** Sans Docker : un port local fermé simule une base arrêtée. */
class PgVectorConnectionCheckTest {

    @Test
    void reportsAnUnreachableDatabaseQuickly() throws IOException {
        var settings = settings(closedPort(), "secret");
        long start = System.nanoTime();

        assertThatThrownBy(() -> PgVectorConnectionCheck.verify(settings))
                .isInstanceOfSatisfying(PgVectorUnavailableException.class, e -> {
                    assertThat(e.reason()).isEqualTo(Reason.UNREACHABLE);
                    assertThat(e.target()).isEqualTo("javadoc@localhost:" + settings.port() + "/javadoc");
                    assertThat(e.getMessage()).doesNotContain("secret");
                });
        assertThat((System.nanoTime() - start) / 1_000_000_000).isLessThan(10);
    }

    @Test
    void reportsAMissingPassword() {
        assertThatThrownBy(() -> PgVectorConnectionCheck.verify(settings(5432, " ")))
                .isInstanceOfSatisfying(PgVectorUnavailableException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.MISSING_PASSWORD));
    }

    static AssistantProperties.Pgvector settings(int port, String password) {
        return new AssistantProperties.Pgvector("localhost", port, "javadoc", "javadoc", password, "java_chunks",
                100, false, 500);
    }

    /** Un port libre, aussitôt refermé : la connexion y est refusée. */
    static int closedPort() throws IOException {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
