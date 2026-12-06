package com.javadocassistant.ingestion.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OutlineResolverTest {

    @Test
    void exactAndPrefixMatchesIgnoreCaseAndPunctuation() {
        assertThat(OutlineResolver.lineMatchesTitle("ITEM 3 : Build Gadgets", "Item 3: Build gadgets")).isTrue();
        assertThat(OutlineResolver.lineMatchesTitle("Item 3: Build gadgets with", "Item 3: Build gadgets with care"))
                .isTrue();
    }

    @Test
    void toleratesALostLigatureOrATypoInTheBookmark() {
        assertThat(OutlineResolver.lineMatchesTitle("G9: Keep Configurable Widgets High",
                "G9: Keep Congurable Widgets High")).isTrue();
        assertThat(OutlineResolver.lineMatchesTitle("The updated gadget code, using lambda expressions",
                "The updated gadget code, using lambda expressiobs")).isTrue();
    }

    @Test
    void doesNotMatchShortOrDifferentTitles() {
        assertThat(OutlineResolver.lineMatchesTitle("Gadget", "Gidget")).isFalse(); // trop court pour l'approché
        assertThat(OutlineResolver.lineMatchesTitle("Varargs: Variable-Length Arguments",
                "Nested and Inner Classes")).isFalse();
        assertThat(OutlineResolver.lineMatchesTitle("Builders gather many optional settings",
                "Builders gather many parameters")).isFalse();
    }

    @Test
    void editDistanceCountsInsertionsDeletionsAndSubstitutions() {
        assertThat(OutlineResolver.editDistance("configurable", "congurable")).isEqualTo(2);
        assertThat(OutlineResolver.editDistance("abc", "abc")).isZero();
        assertThat(OutlineResolver.editDistance("", "abc")).isEqualTo(3);
    }
}
