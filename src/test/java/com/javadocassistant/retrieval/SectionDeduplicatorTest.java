package com.javadocassistant.retrieval;

import static com.javadocassistant.retrieval.TestCandidates.candidate;
import static com.javadocassistant.retrieval.TestCandidates.ids;
import static com.javadocassistant.retrieval.TestCandidates.ranked;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SectionDeduplicatorTest {

    private final java.util.List<RankedCandidate> input = ranked(
            candidate("a1", "Item 1", 1, 0),
            candidate("a2", "Item 1", 1, 0),
            candidate("b1", "Item 2", 0, 1),
            candidate("a3", "Item 1", 1, 0),
            candidate("b2", "Item 2", 0, 1));

    @Test
    void keepsAtMostNPassagesPerSectionInTheOriginalOrder() {
        assertThat(ids(new SectionDeduplicator(1).limit(input))).containsExactly("a1", "b1");
        assertThat(ids(new SectionDeduplicator(2).limit(input))).containsExactly("a1", "a2", "b1", "b2");
    }

    @Test
    void zeroDisablesTheLimit() {
        assertThat(new SectionDeduplicator(0).limit(input)).isEqualTo(input);
        assertThatThrownBy(() -> new SectionDeduplicator(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sameSectionNameInAnotherSourceIsADifferentSection() {
        var other = new Candidate("guide#0", "text",
                new SourceReference("style-guide", "guide.html", "Guide", "2 Widgets", "Item 1", null, null, null),
                dev.langchain4j.data.embedding.Embedding.from(new float[] {1, 0}));

        var result = new SectionDeduplicator(1).limit(ranked(candidate("a1", "Item 1", 1, 0), other));

        assertThat(ids(result)).containsExactly("a1", "guide#0");
    }
}
