package com.javadocassistant.evaluation.answers;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.evaluation.EvalQuestion;
import com.javadocassistant.evaluation.ExpectedAnswer;
import com.javadocassistant.evaluation.answers.AnswerCheck.Refusal;
import com.javadocassistant.evaluation.answers.CompilationResult.Status;
import com.javadocassistant.generation.AnswerCache;
import com.javadocassistant.generation.AnswerParser;
import com.javadocassistant.generation.AnswerStatus;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.generation.LlmQuotaException;
import com.javadocassistant.generation.LlmRequest;
import com.javadocassistant.generation.LlmResponse;
import com.javadocassistant.generation.StructuredAnswer;
import com.javadocassistant.generation.TestPassages;
import com.javadocassistant.service.AnswerService;
import com.javadocassistant.service.PassageSearch;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Évaluation de bout en bout avec une recherche factice et un client LLM scripté qui déclare un quota :
 * aucun appel à Groq ni à Gemini.
 */
class AnswerEvaluationTest {

    private static final AnswerParser JSON = new AnswerParser();
    private static final EvalQuestion WIDGETS = new EvalQuestion("q-1", "book", "How do I build widgets?",
            List.of(new ExpectedAnswer("widgets.pdf", null, "Item 1", null)));
    private static final EvalQuestion GADGETS = new EvalQuestion("q-2", "official-doc", "What is a gadget?",
            List.of(new ExpectedAnswer("https://dev.java/learn/gadgets", null, null, null)));
    private static final EvalQuestion TRAP = new EvalQuestion("off-1", "off-topic", "How do I bake bread?",
            List.of());
    private static final EvalQuestion JAVA_TRAP = new EvalQuestion("off-2", "off-java", "How do I use JShell?",
            List.of(), List.of(AnswerStatus.REFUSED, AnswerStatus.PARTIAL));

    @TempDir
    Path cacheDir;

    private final List<Duration> pauses = new ArrayList<>();

    /** Recherche factice : rien pour les pièges « bread », les trois passages factices sinon. */
    private static final PassageSearch SEARCH = (question, k) -> question.contains("bread")
            ? List.of()
            : TestPassages.three().subList(0, Math.min(k, 3));

    private AnswerEvaluation evaluation(ScriptedLlm llm) {
        var service = new AnswerService(SEARCH, llm, Optional.empty(), 5);
        return new AnswerEvaluation(SEARCH, service, llm, Optional.empty(), 5, 2048, Duration.ofSeconds(30),
                pauses::add, new AnswerEvaluator(new JavaSnippetCompiler()));
    }

    @Test
    void estimateNeverCallsTheLlm() {
        var llm = new ScriptedLlm(JSON.toJson(TestPassages.answer()));

        var estimate = evaluation(llm).estimate(List.of(WIDGETS, GADGETS, TRAP, JAVA_TRAP));

        assertThat(llm.requests).isZero();
        assertThat(estimate.questions()).isEqualTo(4);
        assertThat(estimate.refusedBySearch()).isEqualTo(1);
        assertThat(estimate.llmCalls()).isEqualTo(3);
        assertThat(estimate.trapsReachingLlm()).containsExactly("off-2");
        assertThat(estimate.inputTokens()).isPositive();
        assertThat(estimate.maxOutputTokens()).isEqualTo(3 * 2048L);
        assertThat(estimate.duration()).isEqualTo(Duration.ofSeconds(3 * 36));
    }

    @Test
    void estimateCountsCachedAnswers() {
        var llm = new ScriptedLlm(JSON.toJson(TestPassages.answer()));
        var cache = new AnswerCache(cacheDir);
        var service = new AnswerService(SEARCH, llm, Optional.of(cache), 5);
        service.ask(WIDGETS.question());
        var evaluation = new AnswerEvaluation(SEARCH, service, llm, Optional.of(cache), 5, 2048, Duration.ZERO,
                pauses::add, new AnswerEvaluator(new JavaSnippetCompiler()));

        var estimate = evaluation.estimate(List.of(WIDGETS, GADGETS));

        assertThat(estimate.cached()).isEqualTo(1);
        assertThat(estimate.llmCalls()).isEqualTo(1);
    }

    @Test
    void completeAnswerPassesEveryCheck() {
        var llm = new ScriptedLlm(JSON.toJson(TestPassages.answer()));

        var check = evaluation(llm).execute(List.of(WIDGETS)).checks().getFirst();

        assertThat(check.status()).isEqualTo(AnswerStatus.ANSWERED);
        assertThat(check.statusAccepted()).isTrue();
        assertThat(check.missingBlocks()).isEmpty();
        assertThat(check.citationsValid()).isTrue();
        assertThat(check.expectedSourceProvided()).isTrue();
        assertThat(check.expectedSourceCited()).isTrue();
        assertThat(check.compilation().status()).isEqualTo(Status.COMPILED);
        assertThat(check.citedSources()).first().asString().startsWith("[1] The Widget Book");
    }

    @Test
    void reportsEmptyBlocksInventedReferencesAndUncitedExpectedSource() {
        var answer = new StructuredAnswer(AnswerStatus.ANSWERED, "Gadgets are records [3] [9].", "", "class Broken {",
                List.of(), List.of(), List.of(3));
        var llm = new ScriptedLlm(JSON.toJson(answer));

        var check = evaluation(llm).execute(List.of(GADGETS)).checks().getFirst();

        assertThat(check.missingBlocks()).containsExactly("bestPractice", "pitfalls");
        assertThat(check.removedCitations()).isEqualTo(1);
        assertThat(check.citationsValid()).isFalse();
        assertThat(check.expectedSourceProvided()).isTrue();
        assertThat(check.expectedSourceCited()).isFalse();
        assertThat(check.compilation().status()).isEqualTo(Status.FAILED);
    }

    @Test
    void trapRefusedBySearchNeverReachesTheLlm() {
        var llm = new ScriptedLlm(JSON.toJson(TestPassages.answer()));

        var check = evaluation(llm).execute(List.of(TRAP)).checks().getFirst();

        assertThat(llm.requests).isZero();
        assertThat(check.statusAccepted()).isTrue();
        assertThat(check.refusal()).isEqualTo(Refusal.SEARCH);
        assertThat(check.refusedWithoutLlm()).isTrue();
        assertThat(check.compilation()).isNull();
        assertThat(pauses).isEmpty();
    }

    @Test
    void javaTrapAcceptsAnHonestPartialButNotAnAnswer() {
        var partial = new StructuredAnswer(AnswerStatus.PARTIAL, "Only records are covered [2].", "", "", List.of(),
                List.of("JShell is not covered."), List.of(2));
        var run = evaluation(new ScriptedLlm(JSON.toJson(partial), JSON.toJson(TestPassages.answer())))
                .execute(List.of(JAVA_TRAP, new EvalQuestion("off-3", "off-framework", "How do I use Lombok?", List.of())));

        assertThat(run.checks().get(0).statusAccepted()).isTrue();
        assertThat(run.checks().get(0).refusal()).isEqualTo(Refusal.NONE);
        assertThat(run.checks().get(1).status()).isEqualTo(AnswerStatus.ANSWERED);
        assertThat(run.checks().get(1).statusAccepted()).isFalse();
        var metrics = AnswerMetrics.of(run.checks());
        assertThat(metrics.trapsAccepted()).isEqualTo(1);
        assertThat(metrics.trapsPartial()).isEqualTo(1);
        assertThat(metrics.trapsAnswered()).isEqualTo(1);
    }

    @Test
    void pausesBetweenRealCallsOnly() {
        var answer = JSON.toJson(TestPassages.answer());
        var llm = new ScriptedLlm(answer, answer);

        evaluation(llm).execute(List.of(WIDGETS, TRAP, GADGETS));

        assertThat(llm.requests).isEqualTo(2);
        assertThat(pauses).containsExactly(Duration.ofSeconds(30)); // après q-1 ; ni après le refus, ni à la fin
    }

    @Test
    void quotaStopsTheRunAndKeepsWhatWasAnswered() {
        var llm = new ScriptedLlm(JSON.toJson(TestPassages.answer()));
        llm.quotaAfter = 1;

        var run = evaluation(llm).execute(List.of(WIDGETS, GADGETS, TRAP));

        assertThat(run.checks()).extracting(AnswerCheck::id).containsExactly("q-1");
        assertThat(run.interruption()).contains("q-2");
    }

    @Test
    void invalidJsonTwiceCountsAsAFailedQuestion() {
        var run = evaluation(new ScriptedLlm("not json", "still not json")).execute(List.of(WIDGETS));

        var check = run.checks().getFirst();
        assertThat(check.failed()).isTrue();
        assertThat(check.statusAccepted()).isFalse();
        assertThat(AnswerMetrics.of(run.checks()).failed()).isEqualTo(1);
    }

    @Test
    void reportAndGridContainNoAnswerText() {
        var answer = JSON.toJson(TestPassages.answer());
        var run = evaluation(new ScriptedLlm(answer, answer)).execute(List.of(WIDGETS, GADGETS, TRAP));
        var writer = new AnswerReportWriter();

        var report = writer.report("scripted", run, AnswerMetrics.of(run.checks()));
        var grid = new EvaluationGridWriter().grid("scripted", "data/eval/x/answers.md",
                new EvaluationGridWriter().pick(run.checks(), 10, 7), 7);

        assertThat(report).contains("| q-1 |").doesNotContain("A builder gathers optional settings");
        assertThat(grid).contains("## q-1", "## q-2", "Fidélité aux sources").doesNotContain("## off-1")
                .doesNotContain("A builder gathers optional settings");
        assertThat(writer.answers(run)).contains("A builder gathers optional settings", "<a id=\"q-1\"></a>");
    }

    @Test
    void gridPickIsReproducible() {
        var checks = new ArrayList<AnswerCheck>();
        var evaluator = new AnswerEvaluator(new JavaSnippetCompiler());
        for (int i = 0; i < 15; i++) {
            checks.add(evaluator.failed(new EvalQuestion("q" + i, "book", "?", List.of()), "x"));
        }
        assertThat(new EvaluationGridWriter().pick(checks, 10, 7)).isEmpty(); // pièges et échecs exclus

        var answer = JSON.toJson(TestPassages.answer());
        var many = new ArrayList<EvalQuestion>();
        var replies = new ArrayList<String>();
        for (int i = 0; i < 12; i++) {
            many.add(new EvalQuestion("w" + i, "book", "How do I build widgets " + i + "?", WIDGETS.expected()));
            replies.add(answer);
        }
        var run = evaluation(new ScriptedLlm(replies.toArray(String[]::new))).execute(many);
        var first = new EvaluationGridWriter().pick(run.checks(), 10, 7);
        var second = new EvaluationGridWriter().pick(run.checks(), 10, 7);

        assertThat(first).hasSize(10).isEqualTo(second);
    }

    /** Client à quota scripté : renvoie les réponses dans l'ordre, puis lève un 429 après {@code quotaAfter} appels. */
    private static final class ScriptedLlm implements LlmClient {

        private final Deque<String> replies;
        private int requests;
        private int quotaAfter = Integer.MAX_VALUE;

        ScriptedLlm(String... replies) {
            this.replies = new ArrayDeque<>(List.of(replies));
        }

        @Override
        public LlmResponse generate(LlmRequest request) {
            if (requests >= quotaAfter) {
                throw new LlmQuotaException("429 (scripté)", null);
            }
            requests++;
            var text = replies.isEmpty() ? "{}" : replies.poll();
            return new LlmResponse(text, model(), 100, 50, 10, 5, false);
        }

        @Override
        public String model() {
            return "scripted";
        }

        @Override
        public boolean usesQuota() {
            return true;
        }
    }
}
