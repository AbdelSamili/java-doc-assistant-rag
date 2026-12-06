package com.javadocassistant.retrieval;

import static com.javadocassistant.retrieval.TestCandidates.candidates;
import static com.javadocassistant.retrieval.TestCandidates.ids;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

class ReciprocalRankFusionTest {

    @Test
    void sumsReciprocalRanksAcrossRankings() {
        var vector = candidates("a", "b", "c");
        var text = candidates("c", "a", "d");

        var fused = new ReciprocalRankFusion(60).fuse(List.of(vector, text));

        // a : 1/61 + 1/62 ; c : 1/63 + 1/61 ; b : 1/62 ; d : 1/63
        assertThat(ids(fused)).containsExactly("a", "c", "b", "d");
        assertThat(fused.get(0).score()).isCloseTo(1.0 / 61 + 1.0 / 62, within(1e-12));
        assertThat(fused.get(1).score()).isCloseTo(1.0 / 63 + 1.0 / 61, within(1e-12));
        assertThat(fused.get(3).score()).isCloseTo(1.0 / 63, within(1e-12));
    }

    @Test
    void aPassageFoundTwiceBeatsOneFoundFirstOnOneSideOnly() {
        var vector = candidates("solo", "both");
        var text = candidates("both");

        assertThat(ids(new ReciprocalRankFusion(60).fuse(List.of(vector, text)))).containsExactly("both", "solo");
    }

    @Test
    void smallKGivesMoreWeightToTheFirstRanks() {
        // x : 1er d'un côté seulement ; y : 4e des deux côtés.
        var first = candidates("x", "p", "q", "y");
        var second = candidates("r", "s", "t", "y");

        // k = 1 : x = 1/2, y = 2/5 ; k = 60 : x = 1/61, y = 2/64.
        assertThat(ids(new ReciprocalRankFusion(1).fuse(List.of(first, second)))).containsSubsequence("x", "y");
        assertThat(ids(new ReciprocalRankFusion(60).fuse(List.of(first, second)))).startsWith("y");
    }

    @Test
    void ignoresDuplicatesInsideARankingAndBreaksTiesById() {
        var fused = new ReciprocalRankFusion(60).fuse(List.of(candidates("b", "b", "c"), candidates("c", "b")));

        assertThat(ids(fused)).containsExactly("b", "c");
        assertThat(fused.get(0).score()).isCloseTo(fused.get(1).score(), within(1e-12));
    }

    @Test
    void handlesEmptyRankingsAndRejectsInvalidK() {
        assertThat(new ReciprocalRankFusion(60).fuse(List.of(List.of(), candidates("a")))).hasSize(1);
        assertThatThrownBy(() -> new ReciprocalRankFusion(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
