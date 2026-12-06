package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;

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
        assertThat(answer.codeExample()).isNotBlank();
        assertThat(check.removed()).isZero();
        assertThat(check.cited()).containsExactly(1, 2, 3);
        assertThat(mock.usesQuota()).isFalse();
    }
}
