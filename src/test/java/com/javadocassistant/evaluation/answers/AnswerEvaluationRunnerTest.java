package com.javadocassistant.evaluation.answers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.config.LlmProvider;
import com.javadocassistant.evaluation.EvalQuestion;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

/** Options du profil evaluate-answers. */
class AnswerEvaluationRunnerTest {

    private static final List<EvalQuestion> QUESTIONS = List.of(
            new EvalQuestion("a", "book", "Question A?", List.of()),
            new EvalQuestion("b", "book", "Question B?", List.of()),
            new EvalQuestion("c", "book", "Question C?", List.of()));

    @Test
    void withoutOptionEveryQuestionIsSelected() {
        assertThat(AnswerEvaluationRunner.select(QUESTIONS, new DefaultApplicationArguments()))
                .extracting(EvalQuestion::id).containsExactly("a", "b", "c");
    }

    @Test
    void questionsOptionKeepsTheDatasetOrder() {
        var args = new DefaultApplicationArguments("--questions=c,a");

        assertThat(AnswerEvaluationRunner.select(QUESTIONS, args)).extracting(EvalQuestion::id).containsExactly("a", "c");
    }

    @Test
    void unknownQuestionIsRejected() {
        var args = new DefaultApplicationArguments("--questions=a,zz");

        assertThatThrownBy(() -> AnswerEvaluationRunner.select(QUESTIONS, args)).hasMessageContaining("zz");
    }

    @Test
    void onlyACompleteFullRunOfARealProviderReplacesTheVersionedGrid() {
        assertThat(AnswerEvaluationRunner.replacesVersionedGrid(LlmProvider.GROQ, true, true)).isTrue();
        assertThat(AnswerEvaluationRunner.replacesVersionedGrid(LlmProvider.GROQ, true, false)).isFalse();
        assertThat(AnswerEvaluationRunner.replacesVersionedGrid(LlmProvider.GROQ, false, true)).isFalse();
        assertThat(AnswerEvaluationRunner.replacesVersionedGrid(LlmProvider.MOCK, true, true)).isFalse();
    }
}
