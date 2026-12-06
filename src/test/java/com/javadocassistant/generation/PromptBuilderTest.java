package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class PromptBuilderTest {

    private final PromptBuilder builder = new PromptBuilder();

    @Test
    void numbersPassagesWithTheirMetadataThenAsksTheQuestion() {
        var request = builder.build("  How do I build a widget?  ", TestPassages.numbered());

        assertThat(request.userPrompt())
                .contains("[1] Book: The Widget Book | Chapter: 2 Widgets | Section: Item 1: Build widgets"
                        + " | Pages: 10-12\nA widget builder collects optional settings")
                .contains("[2] dev.java: Gadgets | Chapter: Basics | Section: Creating gadgets"
                        + " | URL: https://dev.java/learn/gadgets/#creating")
                .contains("[3] Style guide: Style Guide | Section: Column limit | URL: https://example.org/style#limit")
                .endsWith("Question: How do I build a widget?\n");
        assertThat(request.userPrompt().indexOf("[1]")).isLessThan(request.userPrompt().indexOf("[2]"));
        assertThat(request.passages()).hasSize(3);
        assertThat(request.schema()).isSameAs(AnswerSchema.schema());
    }

    @Test
    void systemPromptCarriesTheGroundingRules() {
        var system = builder.build("q", TestPassages.numbered()).systemPrompt();

        assertThat(system)
                .contains("ONLY the information in the passages")
                .contains("\"PARTIAL\"")
                .contains("\"REFUSED\"")
                .contains("contradict")
                .contains("superseded by a more recent Java")
                .contains("at most one or two sentences word for word")
                .contains("language of the question")
                .contains("use English");
    }

    @Test
    void singlePageIsWrittenOnce() {
        var passage = new NumberedPassage(4, new com.javadocassistant.retrieval.SearchResult("b#0", 0.5, "t",
                new com.javadocassistant.retrieval.SourceReference("book", "b", "B", "C", "C", "7", "7", null)));

        assertThat(PromptBuilder.header(passage)).isEqualTo("[4] Book: B | Chapter: C | Pages: 7");
    }

    @Test
    void refusesToBuildAPromptWithoutPassages() {
        assertThatThrownBy(() -> builder.build("q", List.of())).isInstanceOf(IllegalArgumentException.class);
    }
}
