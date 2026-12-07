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
                        + " | Pages: 10-12 | Recommendation: yes\nA widget builder collects optional settings")
                .contains("[2] dev.java: Gadgets | Chapter: Basics | Section: Creating gadgets"
                        + " | URL: https://dev.java/learn/gadgets/#creating\n")
                .contains("[3] Style guide: Style Guide | Section: Column limit | URL: https://example.org/style#limit"
                        + " | Recommendation: yes")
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
    void bestPracticeMustCarryTheRecommendationFoundInThePassages() {
        var system = builder.build("q", TestPassages.numbered()).systemPrompt();

        assertThat(system)
                .contains("\"bestPractice\": the recommendation found in the passages, rephrased, with its reference [n]")
                .contains("WHY it is better")
                .contains("If no passage states an explicit recommendation, give the usage advice the passages support")
                .contains("\"Recommendation: yes\"")
                .contains("Effective Java item")
                .contains("Clean Code rule")
                .contains("Google Java Style Guide rule")
                .doesNotContain("\"principle\"");
    }

    @Test
    void refusalRuleCoversUncoveredSubjectsOtherTechnologiesAndMissingContext() {
        var system = builder.build("q", TestPassages.numbered()).systemPrompt();

        assertThat(system)
                .contains("When to refuse: set \"status\" to \"REFUSED\", write ONE sentence")
                .contains("leave every other field empty")
                .contains("no passage addresses the subject of the question")
                .contains("do not answer only the Java half of a comparison")
                .contains("(\"this code\", \"this error\", \"which one\")")
                .contains("Never use your own knowledge to fill the gap");
    }

    @Test
    void answeredRequiresEveryBlockAndSelfContainedCode() {
        var system = builder.build("q", TestPassages.numbered()).systemPrompt();

        assertThat(system)
                .contains("With \"status\" \"ANSWERED\", \"explanation\", \"bestPractice\", \"codeExample\"")
                .contains("compile as is with Java 21")
                .contains("every import it needs")
                .contains("declare a minimal stand-in")
                .contains("only the JDK: no JUnit, Guava, Lombok")
                .contains("public static void main(String[] args)")
                .contains("At least one item when \"status\" is \"ANSWERED\"")
                .doesNotContain("Empty string if the question does not call for code");
    }

    @Test
    void codeExampleAndPitfallsFollowTheSources() {
        var system = builder.build("q", TestPassages.numbered()).systemPrompt();

        assertThat(system)
                .contains("\"codeExample\": a short, clean Java example that APPLIES the recommended practice")
                .contains("(not just the syntax)")
                .contains("\"pitfalls\": mistakes to avoid and when NOT to apply the practice, using the reasons"
                        + " and consequences the sources give");
    }

    @Test
    void mostRelevantPassagesAreCitedFirst() {
        var system = builder.build("q", TestPassages.numbered()).systemPrompt();

        assertThat(system)
                .contains("Rely first on the passages most relevant to the question, and cite them first")
                .contains("Ignore passages that are off topic")
                .contains("the most relevant first");
    }

    @Test
    void schemaUsesBestPracticeInsteadOfPrinciple() {
        assertThat(AnswerSchema.REQUIRED).contains("bestPractice").doesNotContain("principle");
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
