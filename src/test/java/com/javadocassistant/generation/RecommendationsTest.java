package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.retrieval.SourceReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RecommendationsTest {

    private static SearchResult bookSection(String section, String text) {
        return new SearchResult("b#0", 0.5, text,
                new SourceReference("book", "b.pdf", "Book", "4 Classes", section, "1", "2", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Item 24: Favor gadget members over nested ones", "G35: Keep Settings High",
            "N1: Choose Descriptive Names", "Prefer Exceptions to Error Codes", "Do One Thing", "Avoid Widgets"})
    void ruleLikeSectionsAreRecommendations(String section) {
        assertThat(Recommendations.isRecommendation(bookSection(section, "text"))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Varargs: Variable-Length Arguments", "Nested and Inner Classes", "Introduction",
            "Users of widgets"})
    void descriptiveSectionsAreNot(String section) {
        assertThat(Recommendations.isRecommendation(bookSection(section, "Plain description."))).isFalse();
    }

    @Test
    void designPrincipleBoxAndStyleGuideRulesAreRecommendations() {
        assertThat(Recommendations.isRecommendation(bookSection("The Widget Pattern",
                "Design Principle: depend on gadget abstractions."))).isTrue();
        assertThat(Recommendations.isRecommendation(TestPassages.styleGuide())).isTrue();
        assertThat(Recommendations.isRecommendation(TestPassages.devJava())).isFalse();
    }
}
