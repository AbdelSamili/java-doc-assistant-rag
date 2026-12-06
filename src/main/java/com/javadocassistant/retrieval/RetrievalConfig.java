package com.javadocassistant.retrieval;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.ingestion.index.IndexPaths;
import dev.langchain4j.model.embedding.EmbeddingModel;
import java.nio.file.Path;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/** Service de recherche sur l'index par défaut ({@code assistant.index.path}). */
@Configuration
class RetrievalConfig {

    @Bean
    @Lazy
    VectorSearchService vectorSearchService(AssistantProperties properties, @Lazy EmbeddingModel embeddingModel) {
        var paths = IndexPaths.forEmbeddingsFile(Path.of(properties.index().path()));
        var model = properties.embedding().model();
        return new VectorSearchService(() -> new EmbeddingIndexLoader().load(paths, model), embeddingModel, model,
                properties.retrieval().minScore());
    }
}
