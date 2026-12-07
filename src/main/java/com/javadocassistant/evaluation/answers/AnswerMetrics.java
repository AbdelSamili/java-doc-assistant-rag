package com.javadocassistant.evaluation.answers;

import com.javadocassistant.evaluation.answers.AnswerCheck.Refusal;
import com.javadocassistant.evaluation.answers.CompilationResult.FailureKind;
import com.javadocassistant.evaluation.answers.CompilationResult.Status;
import com.javadocassistant.generation.AnswerStatus;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Métriques agrégées d'une évaluation des réponses. « Vraies questions » : questions avec réponse attendue ;
 * « pièges » : questions sans réponse dans le corpus.
 */
public record AnswerMetrics(
        int questions,
        int failed,
        int statusAccepted,
        int answered,
        int partial,
        int falseRefusalsBySearch,
        int falseRefusalsByModel,
        int completeAnswers,
        int downgradedToPartial,
        int bestPracticeEmpty,
        int bestPracticeMissing,
        int withContent,
        int citationsValid,
        int removedCitations,
        int expectedEvaluated,
        int expectedProvided,
        int expectedCited,
        int codeCompiled,
        int codeFailed,
        int noCode,
        Map<FailureKind, Integer> failures,
        int traps,
        int trapsAccepted,
        int trapsRefusedBySearch,
        int trapsRefusedWithoutLlm,
        int trapsRefusedByModel,
        int trapsPartial,
        int trapsAnswered,
        int llmCalls,
        int cacheHits,
        long inputTokens,
        long outputTokens,
        long thoughtTokens,
        long llmMillis) {

    public AnswerMetrics {
        failures = Map.copyOf(failures);
    }

    public static AnswerMetrics of(List<AnswerCheck> checks) {
        Objects.requireNonNull(checks, "checks");
        var real = checks.stream().filter(c -> !c.trap()).toList();
        var traps = checks.stream().filter(AnswerCheck::trap).toList();
        var withContent = real.stream().filter(AnswerCheck::answered).toList();
        var answered = real.stream().filter(c -> c.status() == AnswerStatus.ANSWERED).toList();
        var compiled = checks.stream().filter(c -> c.compilation() != null && !c.trap()).toList();
        var failures = new EnumMap<FailureKind, Integer>(FailureKind.class);
        compiled.stream().filter(c -> c.compilation().status() == Status.FAILED)
                .forEach(c -> failures.merge(c.compilation().failure(), 1, Integer::sum));
        return new AnswerMetrics(
                real.size(),
                count(real, AnswerCheck::failed),
                count(real, AnswerCheck::statusAccepted),
                answered.size(),
                count(real, c -> c.status() == AnswerStatus.PARTIAL),
                count(real, c -> c.refusal() == Refusal.SEARCH),
                count(real, c -> c.refusal() == Refusal.MODEL),
                count(answered, c -> c.missingBlocks().isEmpty()),
                count(real, AnswerCheck::downgraded),
                count(answered, c -> c.missingBlocks().contains("bestPractice")),
                count(withContent, AnswerCheck::bestPracticeMissing),
                withContent.size(),
                count(withContent, AnswerCheck::citationsValid),
                checks.stream().mapToInt(AnswerCheck::removedCitations).sum(),
                count(real, c -> c.expectedSourceProvided() != null),
                count(real, c -> Boolean.TRUE.equals(c.expectedSourceProvided())),
                count(real, c -> Boolean.TRUE.equals(c.expectedSourceCited())),
                count(compiled, c -> c.compilation().status() == Status.COMPILED),
                count(compiled, c -> c.compilation().status() == Status.FAILED),
                count(compiled, c -> c.compilation().status() == Status.NO_CODE),
                failures,
                traps.size(),
                count(traps, AnswerCheck::statusAccepted),
                count(traps, c -> c.refusal() == Refusal.SEARCH),
                count(traps, AnswerCheck::refusedWithoutLlm),
                count(traps, c -> c.refusal() == Refusal.MODEL),
                count(traps, c -> c.status() == AnswerStatus.PARTIAL),
                count(traps, c -> c.status() == AnswerStatus.ANSWERED),
                checks.stream().mapToInt(AnswerCheck::llmCalls).sum(),
                count(checks, AnswerCheck::fromCache),
                checks.stream().mapToLong(AnswerCheck::inputTokens).sum(),
                checks.stream().mapToLong(AnswerCheck::outputTokens).sum(),
                checks.stream().mapToLong(AnswerCheck::thoughtTokens).sum(),
                checks.stream().mapToLong(AnswerCheck::llmMillis).sum());
    }

    private static int count(List<AnswerCheck> checks, Predicate<AnswerCheck> predicate) {
        return (int) checks.stream().filter(predicate).count();
    }
}
