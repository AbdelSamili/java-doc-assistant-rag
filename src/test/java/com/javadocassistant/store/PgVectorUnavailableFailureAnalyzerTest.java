package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.JavaDocAssistantApplication;
import com.javadocassistant.store.PgVectorUnavailableException.Reason;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.boot.builder.SpringApplicationBuilder;

class PgVectorUnavailableFailureAnalyzerTest {

    private final PgVectorUnavailableFailureAnalyzer analyzer = new PgVectorUnavailableFailureAnalyzer();

    @Test
    void tellsToStartDockerComposeWhenTheDatabaseIsUnreachable() {
        var failure = new BeanCreationException("pgVectorStartupCheck",
                new PgVectorUnavailableException(Reason.UNREACHABLE, "javadoc@localhost:5432/javadoc", "refused", null));

        var analysis = analyzer.analyze(failure);

        assertThat(analysis.getDescription()).contains("injoignable", "javadoc@localhost:5432/javadoc");
        assertThat(analysis.getAction()).contains("docker compose up -d", "set ASSISTANT_STORE=memory");
    }

    @Test
    void tellsToCreateTheEnvFileWhenThePasswordIsMissing() {
        var analysis = analyzer.analyze(
                new PgVectorUnavailableException(Reason.MISSING_PASSWORD, "javadoc@localhost:5432/javadoc", "", null));

        assertThat(analysis.getAction()).contains("copy .env.example .env");
    }

    @Test
    void applicationStartupStopsWithThisFailureWhenPgvectorIsDown() throws Exception {
        var builder = new SpringApplicationBuilder(JavaDocAssistantApplication.class).profiles("test");
        // Arguments de ligne de commande : prioritaires sur application-test.yml (store=memory).
        String[] args = {"--assistant.store=pgvector", "--assistant.pgvector.password=secret",
                "--assistant.pgvector.port=" + PgVectorConnectionCheckTest.closedPort(),
                "--spring.main.web-application-type=none"};

        assertThatThrownBy(() -> builder.run(args))
                .satisfies(e -> assertThat(analyzer.analyze(e).getDescription()).contains("injoignable"));
    }
}
