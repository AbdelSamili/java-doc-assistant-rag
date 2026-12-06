package com.javadocassistant.ingestion;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Lance l'ingestion au démarrage avec le profil {@code ingest}
 * ({@code mvn spring-boot:run -Dspring-boot.run.profiles=ingest}) ; l'application s'arrête ensuite.
 */
@Component
@Profile("ingest")
class IngestionRunner implements CommandLineRunner {

    private final IngestionService ingestionService;

    IngestionRunner(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @Override
    public void run(String... args) throws Exception {
        ingestionService.run();
    }
}
