package com.javadocassistant.evaluation.answers;

import com.javadocassistant.evaluation.AnswerMatcher;
import com.javadocassistant.evaluation.EvalQuestion;
import com.javadocassistant.evaluation.answers.AnswerCheck.Refusal;
import com.javadocassistant.generation.AnswerStatus;
import com.javadocassistant.generation.CompletenessCheck;
import com.javadocassistant.generation.NumberedPassage;
import com.javadocassistant.service.AssistantAnswer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Vérifie une réponse de la chaîne complète par rapport à la question du jeu d'évaluation. */
public final class AnswerEvaluator {

    private final AnswerMatcher matcher = new AnswerMatcher();
    private final JavaSnippetCompiler compiler;

    public AnswerEvaluator(JavaSnippetCompiler compiler) {
        this.compiler = Objects.requireNonNull(compiler, "compiler");
    }

    public AnswerCheck evaluate(EvalQuestion question, AssistantAnswer result) {
        var answer = result.answer();
        var status = answer.status();
        var stats = result.stats();
        var refusal = status != AnswerStatus.REFUSED ? Refusal.NONE
                : result.passages().isEmpty() ? Refusal.SEARCH : Refusal.MODEL;

        var missing = new ArrayList<String>();
        boolean downgraded = status == AnswerStatus.PARTIAL && answer.caveats().stream()
                .anyMatch(caveat -> caveat.startsWith(CompletenessCheck.CAVEAT_PREFIX));
        if (status == AnswerStatus.ANSWERED || downgraded) {
            addIfBlank(missing, "explanation", answer.explanation());
            addIfBlank(missing, "bestPractice", answer.bestPractice());
            addIfBlank(missing, "codeExample", answer.codeExample());
            if (answer.pitfalls().stream().allMatch(String::isBlank)) {
                missing.add("pitfalls");
            }
            if (answer.citations().isEmpty()) {
                missing.add("citations");
            }
        }

        int passageCount = result.passages().size();
        boolean citationsInRange = answer.citations().stream().allMatch(n -> n >= 1 && n <= passageCount);
        boolean citationsValid = result.removedCitations() == 0 && citationsInRange;

        Boolean provided = null;
        Boolean cited = null;
        if (!question.offTopic() && passageCount > 0) {
            provided = anyExpected(question, result.passages());
            cited = status == AnswerStatus.REFUSED ? Boolean.FALSE : anyExpected(question, result.cited());
        }

        var compilation = status == AnswerStatus.REFUSED ? null : compiler.compile(answer.codeExample());
        var citedSources = result.cited().stream().map(p -> "[" + p.number() + "] " + p.source().citation()).toList();

        return new AnswerCheck(question.id(), question.category(), question.question(), question.offTopic(),
                question.acceptedStatuses(), status, null, question.acceptedStatuses().contains(status), refusal,
                missing, result.bestPracticeMissing(), result.removedCitations(), citationsValid, provided, cited,
                compilation, citedSources, stats.llmCalls(), stats.fromCache(), stats.inputTokens(),
                stats.outputTokens(), stats.thoughtTokens(), stats.llmMillis());
    }

    /** Génération en échec (JSON invalide deux fois, erreur du fournisseur) : la question compte comme ratée. */
    public AnswerCheck failed(EvalQuestion question, String error) {
        return new AnswerCheck(question.id(), question.category(), question.question(), question.offTopic(),
                question.acceptedStatuses(), null, error, false, Refusal.NONE, List.of(), false, 0, false, null, null,
                null, List.of(), 0, false, 0, 0, 0, 0);
    }

    private boolean anyExpected(EvalQuestion question, List<NumberedPassage> passages) {
        return passages.stream().anyMatch(p -> matcher.matchesAny(question.expected(), p.source()));
    }

    private static void addIfBlank(List<String> missing, String name, String value) {
        if (value.isBlank()) {
            missing.add(name);
        }
    }
}
