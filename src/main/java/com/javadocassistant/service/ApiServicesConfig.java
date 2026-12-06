package com.javadocassistant.service;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.retrieval.RetrievalPipeline;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/** Services propres à l'API REST, absents des profils console (sans serveur web). */
@Configuration
@ConditionalOnWebApplication
class ApiServicesConfig {

    @Bean
    @Lazy
    PassageSearchService passageSearchService(AssistantProperties properties, RetrievalPipeline pipeline) {
        return new PassageSearchService(pipeline::search, properties.retrieval().defaultK());
    }

    @Bean
    CorpusCatalog corpusCatalog(AssistantProperties properties) {
        return new CorpusCatalog(IndexPaths.forEmbeddingsFile(Path.of(properties.index().path())));
    }

    @Bean
    SystemStatusService systemStatusService(AssistantProperties properties, LlmClient llmClient,
            CorpusCatalog catalog) {
        return new SystemStatusService(properties, llmClient, catalog);
    }
}
