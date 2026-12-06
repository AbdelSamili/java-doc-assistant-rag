package com.javadocassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.config.EmbeddingModelKind;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.CosineSimilarity;
import org.junit.jupiter.api.Test;

/**
 * Vérifie que bge-small-en-v1.5 (ONNX) se charge sur la machine (Smart App Control peut bloquer
 * les DLL natives) et qu'une question est plus proche d'un passage pertinent que d'un passage hors sujet.
 */
class BgeEmbeddingSmokeTest {

    @Test
    void loadsModelAndRanksARelevantPassageFirst() {
        var kind = EmbeddingModelKind.BGE_SMALL_EN_V15;
        EmbeddingModel model = kind.create();

        Embedding question = model.embed(kind.queryText("What is an immutable data carrier class?")).content();
        Embedding relevant = model.embed("A record is an immutable data carrier class.").content();
        Embedding unrelated = model.embed("The bakery opens at seven every morning.").content();

        assertThat(question.dimension()).isEqualTo(kind.dimension());
        assertThat(CosineSimilarity.between(question, relevant))
                .isGreaterThan(CosineSimilarity.between(question, unrelated));
    }
}
