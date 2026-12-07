package com.javadocassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.generation.AnswerStatus;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Le jeu versionné eval/questions.json est lisible et cohérent. */
class EvalDatasetTest {

    private static final Set<String> KNOWN_FILES = Set.of("java-beginners-guide.pdf", "head-first-design-patterns.pdf",
            "effective-java.pdf", "clean-code.pdf", "javaguide.html");

    @Test
    void versionedDatasetHasFortyFiveAnswerableAndTwentySixTrapQuestions() throws IOException {
        var dataset = EvalDataset.load(Path.of("eval", "questions.json"));

        assertThat(dataset.questions()).hasSize(71);
        assertThat(dataset.questions().stream().filter(EvalQuestion::offTopic)).hasSize(26);
        assertThat(dataset.questions().stream().filter(question -> question.category().equals("paraphrased")))
                .hasSize(5);
        // Pièges : refus attendu ; une question Java hors corpus accepte aussi une réponse partielle honnête.
        assertThat(dataset.questions()).filteredOn(EvalQuestion::offTopic).allSatisfy(question -> {
            assertThat(question.acceptedStatuses()).as(question.id()).contains(AnswerStatus.REFUSED)
                    .doesNotContain(AnswerStatus.ANSWERED);
            assertThat(question.acceptedStatuses().contains(AnswerStatus.PARTIAL)).as(question.id())
                    .isEqualTo(question.category().equals("off-java"));
        });
        assertThat(dataset.questions()).filteredOn(question -> !question.offTopic())
                .allSatisfy(question -> assertThat(question.acceptedStatuses())
                        .containsExactly(AnswerStatus.ANSWERED, AnswerStatus.PARTIAL));
        assertThat(dataset.questions().stream().map(EvalQuestion::primarySourceType).distinct())
                .contains("book", "style-guide", "official-doc");
        assertThat(dataset.questions()).allSatisfy(question -> assertThat(question.expected()).allSatisfy(answer -> {
            if (answer.isUrl()) {
                assertThat(answer.source()).startsWith("https://dev.java/learn/");
            } else {
                assertThat(KNOWN_FILES).contains(answer.source());
            }
            if (answer.sourceType().equals("book")) {
                assertThat(answer.chapter()).as(question.id()).isNotBlank();
                assertThat(answer.pageRange()).as(question.id()).isPresent();
            }
        }));
    }
}
