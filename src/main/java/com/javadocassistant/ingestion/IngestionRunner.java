package com.javadocassistant.ingestion;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.StoreKind;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.store.PgVectorIndexLoader;
import com.javadocassistant.store.PgVectorStoreFactory;
import java.nio.file.Path;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Lance l'ingestion au démarrage avec le profil {@code ingest}
 * ({@code mvn spring-boot:run -Dspring-boot.run.profiles=ingest}) ; l'application s'arrête ensuite.
 * Avec {@code assistant.store=pgvector}, l'index JSON est ensuite copié dans PGVector (sans recalcul).
 */
@Component
@Profile("ingest")
class IngestionRunner implements CommandLineRunner {

    private final IngestionService ingestionService;
    private final AssistantProperties properties;

    IngestionRunner(IngestionService ingestionService, AssistantProperties properties) {
        this.ingestionService = ingestionService;
        this.properties = properties;
    }

    @Override
    public void run(String... args) throws Exception {
        ingestionService.run();
        if (properties.store() == StoreKind.PGVECTOR) {
            var settings = properties.pgvector();
            var model = properties.embedding().model();
            var loader = new PgVectorIndexLoader(PgVectorStoreFactory.dataSource(settings),
                    PgVectorStoreFactory.schema(settings, model), settings.batchSize());
            loader.load(IndexPaths.forEmbeddingsFile(Path.of(properties.index().path())), model, settings.reload());
        }
    }
}
