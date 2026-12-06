package com.javadocassistant.store;

import com.javadocassistant.config.AssistantProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Avec {@code assistant.store=pgvector}, vérifie dès le démarrage que la base répond. En cas d'échec, le
 * démarrage s'arrête et {@link PgVectorUnavailableFailureAnalyzer} affiche quoi faire (docker compose up -d...).
 */
@Component
@ConditionalOnProperty(name = "assistant.store", havingValue = "pgvector")
class PgVectorStartupCheck implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(PgVectorStartupCheck.class);

    private final AssistantProperties.Pgvector settings;

    PgVectorStartupCheck(AssistantProperties properties) {
        this.settings = properties.pgvector();
    }

    @Override
    public void afterPropertiesSet() {
        PgVectorConnectionCheck.verify(settings);
        log.info("PGVector joignable : {}", PgVectorConnectionCheck.target(settings));
    }
}
