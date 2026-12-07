package com.javadocassistant.evaluation.answers;

import com.javadocassistant.evaluation.EvalQuestion;
import com.javadocassistant.generation.AnswerCache;
import com.javadocassistant.generation.GenerationException;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.generation.LlmQuotaException;
import com.javadocassistant.generation.NumberedPassage;
import com.javadocassistant.generation.PromptBuilder;
import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.service.AnswerService;
import com.javadocassistant.service.AssistantAnswer;
import com.javadocassistant.service.PassageSearch;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Évaluation de bout en bout : {@link #estimate} prévoit le coût sans appeler le LLM ; {@link #execute} pose
 * chaque question à la chaîne complète ({@link AnswerService}), vérifie la réponse et attend {@code pause}
 * après chaque vrai appel à un client à quota. Un quota épuisé arrête l'évaluation (rapport partiel ; une
 * relance reprend grâce au cache).
 */
public final class AnswerEvaluation {

    /** Attente entre deux appels ; remplaçable dans les tests. */
    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    /**
     * Résultat d'une évaluation.
     *
     * @param answers      réponses complètes par id de question (pour le fichier non versionné answers.md)
     * @param interruption raison de l'arrêt anticipé (quota), {@code null} si toutes les questions ont été posées
     */
    public record Run(List<AnswerCheck> checks, Map<String, AssistantAnswer> answers, String interruption) {

        public Run {
            checks = List.copyOf(checks);
            answers = Map.copyOf(answers);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(AnswerEvaluation.class);

    private final PassageSearch search;
    private final AnswerService answerService;
    private final LlmClient llm;
    private final Optional<AnswerCache> cache;
    private final int passageCount;
    private final int maxOutputTokens;
    private final Duration pause;
    private final Sleeper sleeper;
    private final AnswerEvaluator evaluator;
    private final PromptBuilder promptBuilder = new PromptBuilder();

    /**
     * @param search        recherche utilisée par {@code answerService} (refus compris), pour l'estimation
     * @param cache         cache de {@code answerService}, lu par l'estimation
     * @param maxOutputTokens plafond de sortie du fournisseur (estimation au pire)
     */
    public AnswerEvaluation(PassageSearch search, AnswerService answerService, LlmClient llm,
            Optional<AnswerCache> cache, int passageCount, int maxOutputTokens, Duration pause, Sleeper sleeper,
            AnswerEvaluator evaluator) {
        this.search = Objects.requireNonNull(search, "search");
        this.answerService = Objects.requireNonNull(answerService, "answerService");
        this.llm = Objects.requireNonNull(llm, "llm");
        this.cache = Objects.requireNonNull(cache, "cache");
        this.passageCount = passageCount;
        this.maxOutputTokens = maxOutputTokens;
        this.pause = Objects.requireNonNull(pause, "pause");
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
    }

    /** Coût prévu : recherche et construction des prompts seulement, jamais d'appel au LLM. */
    public CostEstimate estimate(List<EvalQuestion> questions) {
        int refused = 0;
        int cached = 0;
        int calls = 0;
        long inputChars = 0;
        var traps = new ArrayList<String>();
        for (EvalQuestion question : questions) {
            var cleanQuestion = question.question().strip();
            List<SearchResult> results = search.search(cleanQuestion, passageCount);
            if (results.isEmpty()) {
                refused++;
                continue;
            }
            var ids = results.stream().map(SearchResult::id).toList();
            var key = AnswerCache.key(cleanQuestion, ids, llm.model());
            if (cache.flatMap(c -> c.find(key)).isPresent()) {
                cached++;
                continue;
            }
            if (question.offTopic()) {
                traps.add(question.id());
            }
            calls++;
            var request = promptBuilder.build(cleanQuestion, NumberedPassage.number(results));
            inputChars += request.systemPrompt().length() + request.userPrompt().length();
        }
        long seconds = calls * (CostEstimate.TYPICAL_CALL.toSeconds() + (llm.usesQuota() ? pause.toSeconds() : 0));
        return new CostEstimate(questions.size(), refused, cached, calls, Math.round(inputChars / 4.0),
                (long) calls * CostEstimate.TYPICAL_OUTPUT_TOKENS, (long) calls * maxOutputTokens,
                Duration.ofSeconds(seconds), traps);
    }

    /** Pose les questions à la chaîne complète et vérifie chaque réponse. */
    public Run execute(List<EvalQuestion> questions) {
        var checks = new ArrayList<AnswerCheck>();
        var answers = new LinkedHashMap<String, AssistantAnswer>();
        String interruption = null;
        for (int i = 0; i < questions.size(); i++) {
            var question = questions.get(i);
            AssistantAnswer result;
            try {
                result = answerService.ask(question.question());
            } catch (LlmQuotaException e) {
                interruption = "Quota du LLM épuisé à la question " + question.id() + " (" + (i + 1) + "/"
                        + questions.size() + ") : relancer plus tard, les réponses déjà obtenues sont en cache.";
                log.warn(interruption);
                break;
            } catch (GenerationException e) {
                log.warn("{} : génération en échec : {}", question.id(), e.getMessage());
                checks.add(evaluator.failed(question, e.getMessage()));
                pauseAfterCall(i, questions.size());
                continue;
            }
            var check = evaluator.evaluate(question, result);
            checks.add(check);
            answers.put(question.id(), result);
            log.info("{} : {} ({}){}", question.id(), check.status(), check.statusAccepted() ? "attendu" : "inattendu",
                    check.llmCalls() > 0 ? ", " + check.llmCalls() + " appel(s) au LLM" : "");
            if (result.stats().llmCalls() > 0) {
                pauseAfterCall(i, questions.size());
            }
        }
        return new Run(checks, answers, interruption);
    }

    private void pauseAfterCall(int index, int total) {
        if (!llm.usesQuota() || pause.isZero() || index == total - 1) {
            return;
        }
        try {
            sleeper.sleep(pause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Évaluation interrompue", e);
        }
    }
}
