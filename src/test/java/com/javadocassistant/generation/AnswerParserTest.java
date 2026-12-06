package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AnswerParserTest {

    private final AnswerParser parser = new AnswerParser();

    @Test
    void roundTripsAValidAnswer() {
        var json = parser.toJson(TestPassages.answer());

        assertThat(parser.parse(json)).isEqualTo(TestPassages.answer());
    }

    @Test
    void acceptsAMarkdownFenceAndALowercaseStatus() {
        var text = """
                ```json
                {"status": "partial", "explanation": "e [1]", "bestPractice": "", "codeExample": "",
                 "pitfalls": [], "caveats": ["not covered"], "citations": [1]}
                ```""";

        var answer = parser.parse(text);

        assertThat(answer.status()).isEqualTo(AnswerStatus.PARTIAL);
        assertThat(answer.caveats()).containsExactly("not covered");
    }

    @Test
    void rejectsTextThatIsNotJson() {
        assertThatThrownBy(() -> parser.parse("Builders are great [1]."))
                .isInstanceOf(InvalidAnswerException.class).hasMessageContaining("JSON illisible");
    }

    @Test
    void rejectsTruncatedJson() {
        assertThatThrownBy(() -> parser.parse("{\"status\": \"ANSWERED\", \"explanation\": \"Buil"))
                .isInstanceOf(InvalidAnswerException.class);
    }

    @Test
    void rejectsMissingFields() {
        assertThatThrownBy(() -> parser.parse("{\"status\": \"ANSWERED\", \"explanation\": \"e\"}"))
                .isInstanceOf(InvalidAnswerException.class)
                .hasMessageContaining("bestPractice").hasMessageContaining("citations");
    }

    @Test
    void rejectsUnknownStatusAndWrongTypes() {
        var unknown = """
                {"status": "MAYBE", "explanation": "", "bestPractice": "", "codeExample": "",
                 "pitfalls": [], "caveats": [], "citations": []}""";
        var wrongType = """
                {"status": "ANSWERED", "explanation": "", "bestPractice": "", "codeExample": "",
                 "pitfalls": "one", "caveats": [], "citations": ["1"]}""";

        assertThatThrownBy(() -> parser.parse(unknown)).hasMessageContaining("status inconnu");
        assertThatThrownBy(() -> parser.parse(wrongType)).hasMessageContaining("pitfalls");
    }

    @Test
    void rejectsEmptyText() {
        assertThatThrownBy(() -> parser.parse("  ")).isInstanceOf(InvalidAnswerException.class);
    }
}
