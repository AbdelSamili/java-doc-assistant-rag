package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.retrieval.SourceReference;
import java.util.List;
import org.junit.jupiter.api.Test;

class StoreCheckRunnerTest {

    @Test
    void sameRankingRequiresSameIdsInSameOrderAndCloseScores() {
        var memory = List.of(result("a#0", 0.91), result("b#0", 0.80));

        assertThat(StoreCheckRunner.sameRanking(memory, List.of(result("a#0", 0.910_02), result("b#0", 0.8))))
                .isTrue();
        assertThat(StoreCheckRunner.sameRanking(memory, List.of(result("b#0", 0.91), result("a#0", 0.80))))
                .isFalse();
        assertThat(StoreCheckRunner.sameRanking(memory, List.of(result("a#0", 0.95), result("b#0", 0.80))))
                .isFalse();
        assertThat(StoreCheckRunner.sameRanking(memory, List.of(result("a#0", 0.91)))).isFalse();
    }

    private static SearchResult result(String id, double score) {
        return new SearchResult(id, score, "text", new SourceReference("book", "s", "T", "", "", null, null, null));
    }
}
