package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CitationValidatorTest {

    private final CitationValidator validator = new CitationValidator();

    @Test
    void keepsValidReferencesAndRemovesTheOthers() {
        var answer = new StructuredAnswer(AnswerStatus.ANSWERED,
                "Builders help [1]. Factories too [6]. Both [1, 7] and [2][0].",
                "Immutability [3].", "int first = args[9];", List.of("Avoid it for two fields [4]."),
                List.of("Superseded [2]."), List.of(1, 2, 8));

        var check = validator.check(answer, 3);

        assertThat(check.answer().explanation()).isEqualTo("Builders help [1]. Factories too. Both [1] and [2].");
        assertThat(check.answer().bestPractice()).isEqualTo("Immutability [3].");
        assertThat(check.answer().pitfalls()).containsExactly("Avoid it for two fields.");
        assertThat(check.answer().codeExample()).isEqualTo("int first = args[9];"); // le code n'est pas touché
        assertThat(check.removed()).isEqualTo(5); // [6], 7, [0], [4] dans le texte ; 8 dans la liste
        assertThat(check.cited()).containsExactly(1, 2, 3);
        assertThat(check.answer().citations()).containsExactly(1, 2, 3);
    }

    @Test
    void arrayIndexInProseIsNotAReference() {
        var answer = new StructuredAnswer(AnswerStatus.ANSWERED, "Read values[7] then call get()[8] [2].", "", "",
                List.of(), List.of(), List.of());

        var check = validator.check(answer, 2);

        assertThat(check.answer().explanation()).isEqualTo("Read values[7] then call get()[8] [2].");
        assertThat(check.removed()).isZero();
        assertThat(check.cited()).containsExactly(2);
    }

    @Test
    void validAnswerIsUnchanged() {
        var check = validator.check(TestPassages.answer(), 3);

        assertThat(check.answer()).isEqualTo(TestPassages.answer());
        assertThat(check.removed()).isZero();
    }
}
