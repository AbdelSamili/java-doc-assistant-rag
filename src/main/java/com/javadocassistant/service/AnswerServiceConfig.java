package com.javadocassistant.service;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.generation.AnswerCache;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.retrieval.RetrievalPipeline;
import java.nio.file.Path;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * Service de réponse : recherche par défaut (refus compris), client LLM choisi, cache si le client a un quota.
 * Pas de {@code @Lazy} sur les paramètres : {@code RetrievalPipeline} est {@code final} (proxy CGLIB impossible),
 * le bean lui-même est paresseux.
 */
@Configuration
class AnswerServiceConfig {

    @Bean
    @Lazy
    AnswerService answerService(AssistantProperties properties, RetrievalPipeline pipeline,
            LlmClient llmClient) {
        var generation = properties.generation();
        Optional<AnswerCache> cache = generation.cache().enabled() && llmClient.usesQuota()
                ? Optional.of(new AnswerCache(Path.of(generation.cache().dir())))
                : Optional.empty();
        return new AnswerService(pipeline::search, llmClient, cache, generation.passages());
    }
}
