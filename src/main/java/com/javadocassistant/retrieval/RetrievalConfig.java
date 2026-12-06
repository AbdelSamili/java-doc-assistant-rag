package com.javadocassistant.retrieval;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.store.PgVectorStoreFactory;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import java.nio.file.Path;
import java.util.function.Supplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/** Service de recherche sur le stockage choisi par {@code assistant.store} (index JSON en mémoire ou PGVector). */
@Configuration
class RetrievalConfig {

    @Bean
    @Lazy
    VectorSearchService vectorSearchService(AssistantProperties properties, @Lazy EmbeddingModel embeddingModel) {
        var model = properties.embedding().model();
        Supplier<EmbeddingStore<TextSegment>> storeLoader = switch (properties.store()) {
            case MEMORY -> {
                var paths = IndexPaths.forEmbeddingsFile(Path.of(properties.index().path()));
                yield () -> new EmbeddingIndexLoader().load(paths, model);
            }
            case PGVECTOR -> () -> PgVectorStoreFactory.openForSearch(properties.pgvector(), model);
        };
        return new VectorSearchService(storeLoader, embeddingModel, model, properties.retrieval().minScore());
    }
}
