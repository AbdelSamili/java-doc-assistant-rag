package com.javadocassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Le jeu versionné eval/questions.json est lisible et cohérent. */
class EvalDatasetTest {

    private static final Set<String> KNOWN_FILES = Set.of("java-beginners-guide.pdf", "head-first-design-patterns.pdf",
            "effective-java.pdf", "clean-code.pdf", "javaguide.html");

    @Test
    void versionedDatasetHasFortyFiveAnswerableAndSevenOffTopicQuestions() throws IOException {
        var dataset = EvalDataset.load(Path.of("eval", "questions.json"));

        assertThat(dataset.questions()).hasSize(52);
        assertThat(dataset.questions().stream().filter(EvalQuestion::offTopic)).hasSize(7);
        assertThat(dataset.questions().stream().filter(question -> question.category().equals("paraphrased")))
                .hasSize(5);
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
