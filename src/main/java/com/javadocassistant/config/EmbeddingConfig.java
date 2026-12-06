package com.javadocassistant.config;

import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2q.AllMiniLmL6V2QuantizedEmbeddingModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * Modèle d'embedding local all-MiniLM-L6-v2 (ONNX quantifié, 384 dimensions).
 */
@Configuration
public class EmbeddingConfig {

    /** Nom enregistré dans le manifeste de l'index : changer de modèle impose de reconstruire l'index. */
    public static final String MODEL_NAME = "all-MiniLM-L6-v2 (ONNX quantifié)";
    public static final int DIMENSION = 384;

    @Bean
    @Lazy
    public EmbeddingModel embeddingModel() {
        return new AllMiniLmL6V2QuantizedEmbeddingModel();
    }
}
