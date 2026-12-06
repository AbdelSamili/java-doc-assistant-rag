package com.javadocassistant.evaluation;

import com.javadocassistant.ingestion.model.Chunk;
import dev.langchain4j.model.TokenCountEstimator;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/**
 * Taille des chunks d'un index, lue dans {@code chunks.jsonl}.
 *
 * @param chunks          nombre de chunks
 * @param medianWords     médiane des mots par chunk
 * @param maxWords        plus gros chunk, en mots
 * @param overLimitShare  part des chunks dont le texte embarqué dépasse la limite de tokens du modèle
 * @param maxTokens       limite de tokens du modèle
 */
public record IndexStatistics(int chunks, int medianWords, int maxWords, double overLimitShare, int maxTokens) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /**
     * @param tokens estimation du nombre de tokens (tokenizer WordPiece BERT uncased, partagé par
     *               all-MiniLM-L6-v2 et bge-small-en-v1.5), appliquée au texte réellement embarqué
     */
    public static IndexStatistics read(Path chunksJsonl, TokenCountEstimator tokens, int maxTokens) {
        try (var lines = Files.lines(chunksJsonl, StandardCharsets.UTF_8)) {
            var sizes = lines.filter(line -> !line.isBlank())
                    .map(line -> (Map<?, ?>) JSON.readValue(line, Map.class))
                    .map(chunk -> new int[] {
                            ((Number) chunk.get("word_count")).intValue(),
                            tokens.estimateTokenCountInText(embeddedText(chunk))})
                    .toList();
            if (sizes.isEmpty()) {
                return new IndexStatistics(0, 0, 0, 0, maxTokens);
            }
            int[] words = sizes.stream().mapToInt(size -> size[0]).sorted().toArray();
            long overLimit = sizes.stream().filter(size -> size[1] > maxTokens).count();
            return new IndexStatistics(words.length, words[words.length / 2], Arrays.stream(words).max().orElse(0),
                    overLimit / (double) words.length, maxTokens);
        } catch (IOException failure) {
            throw new UncheckedIOException("Lecture impossible : " + chunksJsonl, failure);
        }
    }

    private static String embeddedText(Map<?, ?> chunk) {
        return Chunk.textForEmbedding(text(chunk, "title"), text(chunk, "chapter"), text(chunk, "section"),
                text(chunk, "text"));
    }

    private static String text(Map<?, ?> chunk, String key) {
        var value = chunk.get(key);
        return value == null ? "" : value.toString();
    }
}
