package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnswerCacheTest {

    private static final List<String> IDS = List.of("widgets.pdf#3", "style.html#0");

    @TempDir
    Path directory;

    @Test
    void normalizedQuestionGivesTheSameKey() {
        assertThat(AnswerCache.key("  What is a  Builder ? ", IDS, "m"))
                .isEqualTo(AnswerCache.key("what is a builder", IDS, "m"));
    }

    @Test
    void passagesAndModelArePartOfTheKey() {
        var key = AnswerCache.key("q", IDS, "m");

        assertThat(AnswerCache.key("q", List.of("widgets.pdf#3"), "m")).isNotEqualTo(key);
        assertThat(AnswerCache.key("q", IDS.reversed(), "m")).isNotEqualTo(key);
        assertThat(AnswerCache.key("q", IDS, "other")).isNotEqualTo(key);
    }

    @Test
    void storesAndReadsBackAnAnswer() {
        var cache = new AnswerCache(directory.resolve("answers"));
        var key = AnswerCache.key("q", IDS, "m");

        assertThat(cache.find(key)).isEmpty();
        cache.put(key, "q", "m", IDS, TestPassages.answer(), 2);

        var entry = new AnswerCache(directory.resolve("answers")).find(key).orElseThrow();
        assertThat(entry.answer()).isEqualTo(TestPassages.answer());
        assertThat(entry.removedCitations()).isEqualTo(2);
        assertThat(entry.passageIds()).isEqualTo(IDS);
    }

    @Test
    void unreadableEntryIsIgnored() throws Exception {
        var cache = new AnswerCache(directory);
        var key = AnswerCache.key("q", IDS, "m");
        Files.writeString(directory.resolve(key + ".json"), "{ broken");

        assertThat(cache.find(key)).isEmpty();
    }
}
