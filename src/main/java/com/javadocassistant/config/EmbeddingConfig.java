package com.javadocassistant.config;

import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * Modèle d'embedding local choisi par {@code assistant.embedding.model}, chargé au premier usage.
 */
@Configuration
public class EmbeddingConfig {

    @Bean
    @Lazy
    public EmbeddingModel embeddingModel(AssistantProperties properties) {
        return properties.embedding().model().create();
    }
}
