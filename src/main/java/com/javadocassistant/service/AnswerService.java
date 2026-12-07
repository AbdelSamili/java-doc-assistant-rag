package com.javadocassistant.service;

import com.javadocassistant.generation.AnswerCache;
import com.javadocassistant.generation.AnswerParser;
import com.javadocassistant.generation.AnswerStatus;
import com.javadocassistant.generation.CitationValidator;
import com.javadocassistant.generation.CompletenessCheck;
import com.javadocassistant.generation.GenerationException;
import com.javadocassistant.generation.InvalidAnswerException;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.generation.LlmResponse;
import com.javadocassistant.generation.NumberedPassage;
import com.javadocassistant.generation.PromptBuilder;
import com.javadocassistant.generation.Recommendations;
import com.javadocassistant.generation.StructuredAnswer;
import com.javadocassistant.retrieval.SearchResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Chaîne complète : question → recherche → (refus sans appel au LLM) → prompt avec passages numérotés →
 * cache → LLM → JSON validé → références vérifiées → ANSWERED incomplet rétrogradé en PARTIAL.
 *
 * <p>JSON invalide : une seule nouvelle tentative, puis {@link GenerationException}. Seules les réponses
 * valides qui ne sont pas des refus vont dans le cache.
 */
public final class AnswerService {

    /** Réponse quand la recherche ne trouve aucun passage assez proche (seuil du reranker). */
    public static final String NOT_FOUND = "Information non trouvée : les sources indexées (livres, Google Java"
            + " Style Guide, dev.java) ne couvrent pas cette question.";

    static final int MAX_ATTEMPTS_ON_INVALID_JSON = 2;

    private static final Logger log = LoggerFactory.getLogger(AnswerService.class);
    private static final CompletenessCheck COMPLETENESS = new CompletenessCheck();

    private final PassageSearch search;
    private final LlmClient llm;
    private final Optional<AnswerCache> cache;
    private final int passageCount;
    private final PromptBuilder promptBuilder = new PromptBuilder();
    private final AnswerParser parser = new AnswerParser();
    private final CitationValidator citations = new CitationValidator();

    /** @param cache cache des réponses, vide pour toujours appeler le LLM */
    public AnswerService(PassageSearch search, LlmClient llm, Optional<AnswerCache> cache, int passageCount) {
        this.search = Objects.requireNonNull(search, "search");
        this.llm = Objects.requireNonNull(llm, "llm");
        this.cache = Objects.requireNonNull(cache, "cache");
        if (passageCount <= 0) {
            throw new IllegalArgumentException("passageCount doit être > 0 : " + passageCount);
        }
        this.passageCount = passageCount;
    }

    public AssistantAnswer ask(String question) {
        return ask(question, passageCount);
    }

    /** @param k nombre de passages demandés à la recherche et numérotés dans le prompt */
    public AssistantAnswer ask(String question, int k) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("question vide");
        }
        if (k <= 0) {
            throw new IllegalArgumentException("k doit être > 0 : " + k);
        }
        var cleanQuestion = question.strip();
        long start = System.nanoTime();
        List<SearchResult> results = search.search(cleanQuestion, k);
        long searchMillis = (System.nanoTime() - start) / 1_000_000;
        if (results.isEmpty()) {
            log.info("Question refusée par la recherche, LLM non appelé");
            return new AssistantAnswer(cleanQuestion, StructuredAnswer.refusal(NOT_FOUND), List.of(), List.of(), 0,
                    false, GenerationStats.searchOnly(searchMillis));
        }

        var passages = NumberedPassage.number(results);
        var passageIds = results.stream().map(SearchResult::id).toList();
        var key = AnswerCache.key(cleanQuestion, passageIds, llm.model());
        var cached = cache.flatMap(c -> c.find(key));
        if (cached.isPresent()) {
            var entry = cached.get();
            log.info("Réponse lue dans le cache ({})", key.substring(0, 12));
            return answer(cleanQuestion, entry.answer(), passages, entry.removedCitations(),
                    new GenerationStats(llm.model(), 0, true, searchMillis, 0, 0, 0, 0));
        }

        var request = promptBuilder.build(cleanQuestion, passages);
        var responses = new ArrayList<LlmResponse>();
        StructuredAnswer parsed = null;
        InvalidAnswerException lastError = null;
        while (parsed == null && responses.size() < MAX_ATTEMPTS_ON_INVALID_JSON) {
            var response = llm.generate(request);
            responses.add(response);
            try {
                parsed = parser.parse(response.text());
            } catch (InvalidAnswerException e) {
                lastError = e;
                log.warn("Réponse {} du modèle invalide{} : {}", responses.size(),
                        response.truncated() ? " (sortie coupée)" : "", e.getMessage());
            }
        }
        if (parsed == null) {
            throw new GenerationException("Réponse du modèle invalide après " + MAX_ATTEMPTS_ON_INVALID_JSON
                    + " essais (JSON non conforme au schéma) : " + lastError.getMessage(), lastError);
        }

        var check = citations.check(parsed, passages.size());
        if (check.removed() > 0) {
            log.warn("{} référence(s) [n] invalide(s) retirée(s)", check.removed());
        }
        var stats = stats(responses, searchMillis);
        if (check.answer().status() == AnswerStatus.REFUSED) {
            log.info("Le modèle refuse de répondre : les passages ne couvrent pas la question");
            return new AssistantAnswer(cleanQuestion, check.answer(), passages, List.of(), check.removed(), false,
                    stats);
        }
        cache.ifPresent(c -> c.put(key, cleanQuestion, llm.model(), passageIds, check.answer(), check.removed()));
        return answer(cleanQuestion, check.answer(), passages, check.removed(), stats);
    }

    private static AssistantAnswer answer(String question, StructuredAnswer modelAnswer, List<NumberedPassage> passages,
            int removed, GenerationStats stats) {
        var completeness = COMPLETENESS.check(modelAnswer);
        if (completeness.downgraded()) {
            log.warn("Réponse ANSWERED avec bloc(s) vide(s) {} : statut PARTIAL", completeness.emptyBlocks());
        }
        var answer = completeness.answer();
        var cited = answer.citations().stream().map(number -> passages.get(number - 1)).toList();
        boolean bestPracticeMissing = answer.bestPractice().isBlank() && Recommendations.anyRecommendation(passages);
        if (bestPracticeMissing) {
            log.warn("bestPractice vide alors qu'au moins un passage porte une recommandation");
        }
        return new AssistantAnswer(question, answer, passages, cited, removed, bestPracticeMissing, stats);
    }

    private GenerationStats stats(List<LlmResponse> responses, long searchMillis) {
        return new GenerationStats(llm.model(), responses.size(), false, searchMillis,
                responses.stream().mapToLong(LlmResponse::durationMillis).sum(),
                responses.stream().mapToInt(LlmResponse::inputTokens).sum(),
                responses.stream().mapToInt(LlmResponse::outputTokens).sum(),
                responses.stream().mapToInt(LlmResponse::thoughtTokens).sum());
    }
}
