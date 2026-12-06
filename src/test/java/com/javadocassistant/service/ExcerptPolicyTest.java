package com.javadocassistant.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExcerptPolicyTest {

    @Test
    void shortBookTextIsKeptWithNormalizedSpaces() {
        assertThat(ExcerptPolicy.excerpt("book", "  A builder\n collects   settings. ")).isEqualTo(
                "A builder collects settings.");
    }

    @Test
    void longBookTextIsCutAtAWordBoundaryWithinTheLimit() {
        var text = "word ".repeat(200);

        var excerpt = ExcerptPolicy.excerpt("book", text);

        assertThat(excerpt).hasSizeLessThanOrEqualTo(ExcerptPolicy.MAX_CHARS).endsWith("word…");
    }

    @Test
    void textWithoutSpacesIsCutSharply() {
        var excerpt = ExcerptPolicy.excerpt("book", "x".repeat(1000));

        assertThat(excerpt).hasSize(ExcerptPolicy.MAX_CHARS).endsWith("…");
    }

    @Test
    void openSourcesGetNoTextOnlyTheirUrl() {
        assertThat(ExcerptPolicy.excerpt("official-doc", "Records are transparent carriers.")).isNull();
        assertThat(ExcerptPolicy.excerpt("style-guide", "Each line holds at most one hundred characters.")).isNull();
    }
}
