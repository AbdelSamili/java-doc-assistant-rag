package com.javadocassistant.retrieval;

import static com.javadocassistant.retrieval.TestCandidates.candidate;
import static com.javadocassistant.retrieval.TestCandidates.ids;
import static com.javadocassistant.retrieval.TestCandidates.ranked;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class MaximalMarginalRelevanceTest {

    // « near » est presque identique à « top » ; « other » est orthogonal, un peu moins bien classé.
    private final List<RankedCandidate> input = ranked(
            candidate("top", "A", 1, 0, 0),
            candidate("near", "B", 0.99f, 0.14f, 0),
            candidate("other", "C", 0, 1, 0),
            candidate("last", "D", 0, 0, 1));

    @Test
    void lambdaOneKeepsTheIncomingOrder() {
        assertThat(ids(new MaximalMarginalRelevance(1.0).select(input, 3))).containsExactly("top", "near", "other");
    }

    @Test
    void lowerLambdaPushesTheNearDuplicateDown() {
        var selected = ids(new MaximalMarginalRelevance(0.5).select(input, 3));

        assertThat(selected.getFirst()).isEqualTo("top");
        assertThat(selected.get(1)).isEqualTo("other");
        assertThat(selected).doesNotContain("near");
    }

    @Test
    void returnsAllCandidatesWhenKIsLargerAndRejectsInvalidArguments() {
        assertThat(new MaximalMarginalRelevance(0.7).select(input, 10)).hasSize(4);
        assertThat(new MaximalMarginalRelevance(0.7).select(List.of(), 3)).isEmpty();
        assertThatThrownBy(() -> new MaximalMarginalRelevance(1.5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MaximalMarginalRelevance(0.5).select(input, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void equalScoresAreAllFullyRelevant() {
        var flat = List.of(new RankedCandidate(candidate("a", "A", 1, 0), 0.5),
                new RankedCandidate(candidate("b", "B", 0, 1), 0.5));

        assertThat(ids(new MaximalMarginalRelevance(1.0).select(flat, 2))).containsExactly("a", "b");
    }
}
