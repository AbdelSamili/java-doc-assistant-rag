package com.javadocassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.javadocassistant.retrieval.Candidate;
import com.javadocassistant.retrieval.CrossEncoderReranker;
import com.javadocassistant.retrieval.SourceReference;
import dev.langchain4j.data.embedding.Embedding;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Vérifie que le cross-encoder ms-marco-MiniLM-L-6-v2 (ONNX) se charge sur la machine (Smart App Control
 * peut bloquer les DLL natives) et classe un passage pertinent devant un passage hors sujet.
 * Ignoré si le modèle n'est pas téléchargé dans data/models/ (il n'est pas versionné).
 */
class CrossEncoderSmokeTest {

    private static final Path DIRECTORY = Path.of("data/models/ms-marco-MiniLM-L-6-v2");

    @Test
    void loadsModelAndRanksARelevantPassageFirst() {
        var modelFile = DIRECTORY.resolve("model.onnx");
        var tokenizerFile = DIRECTORY.resolve("tokenizer.json");
        assumeTrue(Files.isRegularFile(modelFile) && Files.isRegularFile(tokenizerFile),
                "modèle du reranker absent de " + DIRECTORY);

        var reranker = CrossEncoderReranker.load(modelFile, tokenizerFile, 512);
        var scores = reranker.scores("What is an immutable data carrier class?", List.of(
                candidate("The bakery opens at seven every morning and sells fresh bread."),
                candidate("A record is an immutable data carrier class: its fields are final.")));

        assertThat(scores).hasSize(2);
        assertThat(scores[1]).isGreaterThan(scores[0]);
    }

    private static Candidate candidate(String text) {
        var source = new SourceReference("book", "fake.pdf", "Fake Book", "1 Basics", "Classes", "1", "1", null);
        return new Candidate(text.substring(0, 12), text, source, Embedding.from(new float[] {1, 0}));
    }
}
