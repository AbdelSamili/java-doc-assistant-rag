package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class MockLlmClientTest {

    @Test
    void buildsAValidAnswerFromThePassageTitles() {
        var mock = new MockLlmClient();
        var request = new PromptBuilder().build("How do I build a widget?", TestPassages.numbered());

        var response = mock.generate(request);
        var answer = new AnswerParser().parse(response.text());
        var check = new CitationValidator().check(answer, request.passages().size());

        assertThat(answer.status()).isEqualTo(AnswerStatus.ANSWERED);
        assertThat(answer.explanation())
                .contains("The Widget Book › Item 1: Build widgets [1]")
                .contains("Gadgets › Creating gadgets [2]")
                .contains("Style Guide › Column limit [3]");
        // Item 1 (livre) et la règle du style guide sont des recommandations ; la page dev.java n'en est pas une.
        assertThat(answer.bestPractice()).contains("Item 1: Build widgets [1]").contains("Column limit [3]")
                .doesNotContain("[2]");
        assertThat(answer.pitfalls()).hasSize(2).allMatch(p -> p.contains("[1]") || p.contains("[3]"));
        assertThat(answer.codeExample()).contains("applying the recommended practice");
        assertThat(check.removed()).isZero();
        assertThat(check.cited()).containsExactly(1, 2, 3);
        assertThat(mock.usesQuota()).isFalse();
    }

    @Test
    void withoutRecommendationBestPracticeGivesTheUsageAdviceOfThePassages() {
        var request = new PromptBuilder().build("What is a gadget?",
                NumberedPassage.number(List.of(TestPassages.devJava())));

        var answer = new AnswerParser().parse(new MockLlmClient().generate(request).text());

        assertThat(answer.status()).isEqualTo(AnswerStatus.ANSWERED);
        assertThat(answer.bestPractice()).startsWith("Simulated usage advice from Gadgets").contains("[1]");
    }

    @Test
    void refusesAQuestionAboutATechnologyThePassagesDoNotMention() {
        var request = new PromptBuilder().build("How does a Kotlin data class compare with a record?",
                TestPassages.numbered());

        var answer = new AnswerParser().parse(new MockLlmClient().generate(request).text());

        assertRefusal(answer);
        assertThat(answer.explanation()).contains("Kotlin");
    }

    @Test
    void refusesAQuestionAboutCodeTheUserDidNotInclude() {
        var request = new PromptBuilder().build("What does this code do?", TestPassages.numbered());

        assertRefusal(new AnswerParser().parse(new MockLlmClient().generate(request).text()));
    }

    @Test
    void namedTermsFoundInThePassagesDoNotTriggerARefusal() {
        // « Widget » est dans le titre du livre, « Java » est toujours accepté.
        assertThat(MockLlmClient.refusalReason("How do I build a Widget in Java?", TestPassages.numbered()))
                .isEmpty();
    }

    private static void assertRefusal(StructuredAnswer answer) {
        assertThat(answer.status()).isEqualTo(AnswerStatus.REFUSED);
        assertThat(answer.bestPractice()).isEmpty();
        assertThat(answer.codeExample()).isEmpty();
        assertThat(answer.pitfalls()).isEmpty();
        assertThat(answer.caveats()).isEmpty();
        assertThat(answer.citations()).isEmpty();
    }
}
