package com.javadocassistant;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2q.AllMiniLmL6V2QuantizedEmbeddingModel;
import org.junit.jupiter.api.Test;

/**
 * Vérifie que la bibliothèque native ONNX Runtime se charge réellement sur la machine
 * (Smart App Control peut bloquer les DLL natives).
 */
class OnnxEmbeddingSmokeTest {

    @Test
    void computesEmbeddingOfASentence() {
        EmbeddingModel model = new AllMiniLmL6V2QuantizedEmbeddingModel();

        Embedding embedding = model.embed("A record is an immutable data carrier class.").content();

        assertThat(embedding.dimension()).isEqualTo(384);
        double norm = 0;
        for (float value : embedding.vector()) {
            norm += value * value;
        }
        assertThat(norm).isGreaterThan(0.0);
    }
}
