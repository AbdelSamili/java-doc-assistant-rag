package com.javadocassistant.evaluation.answers;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.evaluation.EvalQuestion;
import com.javadocassistant.evaluation.ExpectedAnswer;
import com.javadocassistant.generation.AnswerCache;
import com.javadocassistant.generation.TestPassages;
import com.javadocassistant.service.PassageSearch;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Export RAGAS à partir de runs factices (textes écrits pour le test, recherche factice, aucun appel au LLM). */
class RagasExporterTest {

    private static final EvalQuestion WIDGETS = new EvalQuestion("q-1", "book", "How do I build widgets?",
            List.of(new ExpectedAnswer("widgets.pdf", null, "Item 1", null),
                    new ExpectedAnswer("widgets.pdf", null, "Item 9", null)));
    private static final EvalQuestion GADGETS = new EvalQuestion("q-2", "official-doc", "What is a gadget?",
            List.of(new ExpectedAnswer("https://dev.java/learn/gadgets", null, null, null)));
    private static final EvalQuestion TRAP = new EvalQuestion("off-1", "off-topic", "How do I bake bread?", List.of());

    private static final PassageSearch SEARCH = (question, k) -> TestPassages.three();

    private static final String BOOK = "[1] " + TestPassages.book().source().citation();
    private static final String DEV_JAVA = "[2] " + TestPassages.devJava().source().citation();

    @TempDir
    Path dir;

    @Test
    void readsBlocksWithoutEvaluationLines() {
        var markdown = """
                # Réponses complètes

                ## <a id="q-1"></a>q-1 — How do I build widgets?

                Statut : **ANSWERED**

                ### Explication

                A builder collects settings [1].

                ### Exemple de code

                ```java
                record Widget(String name) {}
                ```

                Compilation : **échec SYNTAX**

                - `line 1: error`

                ### Erreurs à éviter

                - `null` names are rejected [1].

                ### Sources citées

                - %s

                ## <a id="q-9"></a>q-9 — Broken question

                Génération en échec : JSON illisible
                """.formatted(BOOK);

        var answers = new AnswersMarkdownReader().read(markdown);

        var widget = answers.get("q-1");
        assertThat(widget.status()).isEqualTo("ANSWERED");
        assertThat(widget.text()).startsWith("### Explication").contains("record Widget", "- `null` names", BOOK)
                .doesNotContain("Statut", "Compilation", "line 1: error");
        assertThat(answers.get("q-9").status()).isEqualTo(AnswersMarkdownReader.FAILED);
        assertThat(answers.get("q-9").text()).isEmpty();
    }

    @Test
    void laterRunWinsAndIdsFollowExpectedAnswers() throws Exception {
        var full = run("full", "q-1", "first answer [1]", List.of(BOOK), "q-2", "gadget answer [2]", List.of(DEV_JAVA));
        var rerun = run("rerun", "q-1", "second answer [1]", List.of(BOOK), null, null, null);

        var lines = new RagasExporter(SEARCH, 5, List.of())
                .export(List.of(WIDGETS, GADGETS, TRAP), List.of(full, rerun));

        assertThat(lines).extracting(RagasExporter.Line::id).containsExactly("q-1", "q-2");
        var widget = lines.getFirst();
        assertThat(widget.run()).isEqualTo("rerun");
        assertThat(widget.response()).contains("second answer");
        assertThat(widget.retrievedContextIds()).containsExactly("exp-0", "dev.java/gadgets.md#0", "style.html#0");
        assertThat(widget.referenceContextIds()).containsExactly("exp-0", "exp-1");
        assertThat(widget.retrievedContexts().getFirst()).startsWith(TestPassages.book().source().citation() + "\n");
        assertThat(widget.passagesVerified()).isTrue();
        assertThat(lines.get(1).retrievedContextIds().get(1)).isEqualTo("exp-0");
    }

    @Test
    void flagsPassagesThatDifferFromTheRunOrTheCache() throws Exception {
        var wrongCitation = "[1] " + TestPassages.styleGuide().source().citation();
        var full = run("full", "q-1", "answer [1]", List.of(wrongCitation), "q-2", "gadget [2]", List.of(DEV_JAVA));
        var staleCache = new AnswerCache.Entry("What is a gadget?", "test-model", List.of("other#1"),
                "2026-01-01T00:00:00Z", TestPassages.answer(), 0);

        var lines = new RagasExporter(SEARCH, 5, List.of(staleCache)).export(List.of(WIDGETS, GADGETS), List.of(full));

        assertThat(lines.get(0).passagesVerified()).isFalse();
        assertThat(lines.get(0).verificationIssues()).containsExactly("[1] différent du passage recalculé");
        assertThat(lines.get(1).verificationIssues()).containsExactly("identifiants différents de ceux du cache");
    }

    @Test
    void writesSnakeCaseJsonLines() throws Exception {
        var full = run("full", "q-1", "answer [1]", List.of(BOOK), null, null, null);
        var exporter = new RagasExporter(SEARCH, 5, List.of());
        var file = dir.resolve("out").resolve(RagasExporter.OUTPUT_FILE);

        exporter.write(file, exporter.export(List.of(WIDGETS), List.of(full)));

        var content = Files.readString(file);
        assertThat(content.lines()).hasSize(1);
        assertThat(content).contains("\"user_input\":", "\"retrieved_contexts\":", "\"retrieved_context_ids\":",
                "\"reference_context_ids\":", "\"passages_verified\":true");
    }

    private Path run(String name, String id1, String text1, List<String> cited1, String id2, String text2,
            List<String> cited2) throws Exception {
        var directory = Files.createDirectories(dir.resolve(name));
        var markdown = new StringBuilder("# Réponses complètes\n\n");
        var checks = new StringBuilder();
        append(markdown, checks, id1, text1, cited1);
        if (id2 != null) {
            checks.append(',');
            append(markdown, checks, id2, text2, cited2);
        }
        Files.writeString(directory.resolve(AnswerReportWriter.ANSWERS_FILE), markdown);
        Files.writeString(directory.resolve("results.json"),
                "{\"model\":\"test-model\",\"checks\":[" + checks + "]}");
        return directory;
    }

    private static void append(StringBuilder markdown, StringBuilder checks, String id, String text,
            List<String> cited) {
        markdown.append("## <a id=\"").append(id).append("\"></a>").append(id).append(" — question\n\n")
                .append("Statut : **ANSWERED**\n\n### Explication\n\n").append(text).append("\n\n### Sources citées\n\n");
        cited.forEach(c -> markdown.append("- ").append(c).append('\n'));
        checks.append("{\"id\":\"").append(id).append("\",\"expectedSourceCited\":true,\"citedSources\":[")
                .append(String.join(",", cited.stream().map(c -> "\"" + c.replace("\"", "\\\"") + "\"").toList()))
                .append("]}");
    }
}
