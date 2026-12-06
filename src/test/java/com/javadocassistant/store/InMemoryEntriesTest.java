package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import org.junit.jupiter.api.Test;

class InMemoryEntriesTest {

    @Test
    void returnsEveryEntryWithItsVectorAndSegmentSortedById() {
        var store = FakeIndex.store();
        // Vecteur opposé à l'axe de la requête interne : score relatif 0, il doit quand même sortir.
        store.add("opposite#0", Embedding.from(FakeIndex.vector(-1, 0, 0)), TextSegment.from("opposite"));

        var entries = InMemoryEntries.all(store, FakeIndex.DIMENSION);

        assertThat(entries).extracting(EmbeddingMatch::embeddingId)
                .containsExactly("gadgets.md#0", "opposite#0", "style.html#0", "widgets.pdf#0", "widgets.pdf#1");
        var widget = entries.get(3);
        assertThat(widget.embedding().vector()).containsExactly(FakeIndex.vector(1, 0.05f, 0));
        assertThat(widget.embedded().metadata().getString("section")).isEqualTo("Item 1: Build widgets");
    }

    @Test
    void rejectsAnInvalidDimension() {
        assertThatThrownBy(() -> InMemoryEntries.all(FakeIndex.store(), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
