package com.javadocassistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.generation.AnswerCache;
import com.javadocassistant.generation.AnswerParser;
import com.javadocassistant.generation.AnswerStatus;
import com.javadocassistant.generation.CompletenessCheck;
import com.javadocassistant.generation.GenerationException;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.generation.LlmRequest;
import com.javadocassistant.generation.LlmResponse;
import com.javadocassistant.generation.MockLlmClient;
import com.javadocassistant.generation.StructuredAnswer;
import com.javadocassistant.generation.TestPassages;
import com.javadocassistant.retrieval.SearchResult;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Chaîne complète avec une recherche factice et des clients LLM scriptés (aucun appel Gemini). */
class AnswerServiceTest {

    private static final String VALID = new AnswerParser().toJson(TestPassages.answer());

    @TempDir
    Path cacheDir;

    private final List<String> searchedQuestions = new ArrayList<>();

    private PassageSearch searchReturning(List<SearchResult> results) {
        return (question, k) -> {
            searchedQuestions.add(question);
            return results.subList(0, Math.min(k, results.size()));
        };
    }

    @Test
    void refusedSearchAnswersNotFoundWithoutCallingTheLlm() {
        var llm = new ScriptedLlm(VALID);
        var service = new AnswerService(searchReturning(List.of()), llm, Optional.empty(), 5);

        var result = service.ask("How do I configure Hibernate?");

        assertThat(result.status()).isEqualTo(AnswerStatus.REFUSED);
        assertThat(result.answer().explanation()).isEqualTo(AnswerService.NOT_FOUND);
        assertThat(result.passages()).isEmpty();
        assertThat(result.stats().llmCalls()).isZero();
        assertThat(llm.requests).isEmpty();
    }

    @Test
    void askWithKSearchesThatManyPassages() {
        var asked = new ArrayList<Integer>();
        PassageSearch search = (question, k) -> {
            asked.add(k);
            return TestPassages.three().subList(0, Math.min(k, 3));
        };
        var service = new AnswerService(search, new ScriptedLlm(VALID), Optional.empty(), 5);

        service.ask("How do I use a builder?");
        var result = service.ask("How do I use a builder?", 2);

        assertThat(asked).containsExactly(5, 2);
        assertThat(result.passages()).hasSize(2);
    }

    @Test
    void askRejectsAnInvalidK() {
        var service = new AnswerService(searchReturning(TestPassages.three()), new ScriptedLlm(VALID),
                Optional.empty(), 5);

        assertThatThrownBy(() -> service.ask("How do I use a builder?", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validAnswerKeepsOnlyCitedSources() {
        var llm = new ScriptedLlm(VALID);
        var service = new AnswerService(searchReturning(TestPassages.three()), llm, Optional.empty(), 5);

        var result = service.ask("  How do I build a widget?  ");

        assertThat(searchedQuestions).containsExactly("How do I build a widget?");
        assertThat(result.status()).isEqualTo(AnswerStatus.ANSWERED);
        assertThat(result.passages()).hasSize(3);
        assertThat(result.cited()).extracting(p -> p.number()).containsExactly(1, 2);
        assertThat(result.stats().llmCalls()).isEqualTo(1);
        assertThat(result.stats().inputTokens()).isEqualTo(100);
        assertThat(llm.requests.getFirst().userPrompt()).contains("[3] Style guide");
    }

    @Test
    void citedSourcesFollowTheModelsOrderOfRelevance() {
        var answer = new StructuredAnswer(AnswerStatus.ANSWERED, "Main point [3], also [1].", "Rule [3].", "",
                List.of(), List.of(), List.of(3, 1));
        var llm = new ScriptedLlm(new AnswerParser().toJson(answer));

        var result = new AnswerService(searchReturning(TestPassages.three()), llm, Optional.empty(), 5).ask("q");

        assertThat(result.cited()).extracting(p -> p.number()).containsExactly(3, 1);
        assertThat(result.bestPracticeMissing()).isFalse();
    }

    @Test
    void emptyBestPracticeDespiteARecommendationIsFlagged() {
        var answer = new StructuredAnswer(AnswerStatus.ANSWERED, "Builders exist [1].", "", "", List.of(),
                List.of(), List.of(1));
        var llm = new ScriptedLlm(new AnswerParser().toJson(answer));

        var flagged = new AnswerService(searchReturning(TestPassages.three()), llm, Optional.empty(), 5).ask("q");
        var notFlagged = new AnswerService(searchReturning(List.of(TestPassages.devJava())), llm, Optional.empty(), 5)
                .ask("q");

        assertThat(flagged.bestPracticeMissing()).isTrue(); // Item 1 et la règle du style guide sont fournis
        assertThat(notFlagged.bestPracticeMissing()).isFalse(); // aucune recommandation dans dev.java seul
    }

    @Test
    void invalidReferencesAreRemovedAndCounted() {
        var withBadReference = new StructuredAnswer(AnswerStatus.ANSWERED, "Builders [1] and factories [9].", "",
                "", List.of(), List.of(), List.of(1, 9));
        var llm = new ScriptedLlm(new AnswerParser().toJson(withBadReference));
        var service = new AnswerService(searchReturning(TestPassages.three()), llm, Optional.empty(), 5);

        var result = service.ask("q");

        assertThat(result.answer().explanation()).isEqualTo("Builders [1] and factories.");
        assertThat(result.removedCitations()).isEqualTo(2);
        assertThat(result.cited()).extracting(p -> p.number()).containsExactly(1);
    }

    @Test
    void invalidJsonIsRetriedOnce() {
        var llm = new ScriptedLlm("Sorry, here is prose instead of JSON", VALID);
        var service = new AnswerService(searchReturning(TestPassages.three()), llm, Optional.empty(), 5);

        var result = service.ask("q");

        assertThat(result.status()).isEqualTo(AnswerStatus.ANSWERED);
        assertThat(result.stats().llmCalls()).isEqualTo(2);
        assertThat(result.stats().inputTokens()).isEqualTo(200);
    }

    @Test
    void invalidJsonTwiceGivesAClearError() {
        var llm = new ScriptedLlm("not json", "{\"status\": \"ANSWERED\"}", VALID);
        var service = new AnswerService(searchReturning(TestPassages.three()), llm, Optional.empty(), 5);

        assertThatThrownBy(() -> service.ask("q"))
                .isInstanceOf(GenerationException.class)
                .hasMessageContaining("invalide après 2 essais")
                .hasMessageContaining("champs manquants");
        assertThat(llm.requests).hasSize(2);
    }

    @Test
    void secondIdenticalQuestionComesFromTheCache() {
        var llm = new ScriptedLlm(VALID);
        var cache = Optional.of(new AnswerCache(cacheDir));
        var service = new AnswerService(searchReturning(TestPassages.three()), llm, cache, 5);

        var first = service.ask("How do I build a widget?");
        var second = new AnswerService(searchReturning(TestPassages.three()), llm, cache, 5)
                .ask("how do I build a   widget");

        assertThat(llm.requests).hasSize(1);
        assertThat(second.stats().fromCache()).isTrue();
        assertThat(second.stats().llmCalls()).isZero();
        assertThat(second.answer()).isEqualTo(first.answer());
        assertThat(second.cited()).isEqualTo(first.cited());
    }

    @Test
    void otherPassagesMissTheCache() {
        var llm = new ScriptedLlm(VALID);
        var cache = Optional.of(new AnswerCache(cacheDir));

        new AnswerService(searchReturning(TestPassages.three()), llm, cache, 5).ask("q");
        new AnswerService(searchReturning(List.of(TestPassages.book(), TestPassages.devJava())), llm, cache, 5)
                .ask("q");

        assertThat(llm.requests).hasSize(2);
    }

    @Test
    void modelRefusalIsReturnedAndNotCached() {
        var refusal = new AnswerParser().toJson(StructuredAnswer.refusal("The sources do not cover this."));
        var llm = new ScriptedLlm(refusal);
        var cache = Optional.of(new AnswerCache(cacheDir));
        var service = new AnswerService(searchReturning(TestPassages.three()), llm, cache, 5);

        var first = service.ask("q");
        service.ask("q");

        assertThat(first.refused()).isTrue();
        assertThat(first.cited()).isEmpty();
        assertThat(llm.requests).hasSize(2);
    }

    @Test
    void answeredWithAnEmptyBlockBecomesPartialWithACaveat() {
        var answer = new StructuredAnswer(AnswerStatus.ANSWERED, "Builders exist [1].", "Prefer builders [1].", "",
                List.of(), List.of(), List.of(1));
        var service = new AnswerService(searchReturning(TestPassages.three()),
                new ScriptedLlm(new AnswerParser().toJson(answer)), Optional.empty(), 5);

        var result = service.ask("q");

        assertThat(result.status()).isEqualTo(AnswerStatus.PARTIAL);
        assertThat(result.answer().caveats()).singleElement().asString()
                .startsWith(CompletenessCheck.CAVEAT_PREFIX)
                .contains("exemple de code, erreurs à éviter");
        assertThat(result.answer().explanation()).isEqualTo("Builders exist [1].");
    }

    @Test
    void completeAnsweredAnswerIsLeftUntouched() {
        var service = new AnswerService(searchReturning(TestPassages.three()),
                new ScriptedLlm(new AnswerParser().toJson(TestPassages.answer())), Optional.empty(), 5);

        var result = service.ask("q");

        assertThat(result.status()).isEqualTo(AnswerStatus.ANSWERED);
        assertThat(result.answer().caveats()).containsExactlyElementsOf(TestPassages.answer().caveats());
    }

    @Test
    void mockRefusesAnUncoveredTechnologyWithEmptyBlocksAndNothingCached() {
        var cache = Optional.of(new AnswerCache(cacheDir));
        var service = new AnswerService(searchReturning(TestPassages.three()), new MockLlmClient(), cache, 5);

        var result = service.ask("What is the difference between a Kotlin data class and a record?");

        assertThat(result.status()).isEqualTo(AnswerStatus.REFUSED);
        assertThat(result.passages()).hasSize(3); // refus du modèle, pas de la recherche
        assertThat(result.stats().llmCalls()).isEqualTo(1);
        assertThat(result.answer().bestPractice()).isEmpty();
        assertThat(result.answer().codeExample()).isEmpty();
        assertThat(result.answer().pitfalls()).isEmpty();
        assertThat(result.cited()).isEmpty();
        assertThat(cacheDir).isEmptyDirectory();
    }

    @Test
    void mockRunsTheWholeChain() {
        var service = new AnswerService(searchReturning(TestPassages.three()), new MockLlmClient(), Optional.empty(),
                5);

        var result = service.ask("How do I build a widget?");

        assertThat(result.status()).isEqualTo(AnswerStatus.ANSWERED);
        assertThat(result.cited()).hasSize(3);
        assertThat(result.removedCitations()).isZero();
        assertThat(result.stats().model()).isEqualTo("mock");
    }

    /** Renvoie les textes prévus dans l'ordre (le dernier ensuite), 100 tokens d'entrée par appel. */
    private static final class ScriptedLlm implements LlmClient {

        private final Deque<String> texts;
        private final List<LlmRequest> requests = new ArrayList<>();

        ScriptedLlm(String... texts) {
            this.texts = new ArrayDeque<>(List.of(texts));
        }

        @Override
        public LlmResponse generate(LlmRequest request) {
            requests.add(request);
            var text = texts.size() > 1 ? texts.poll() : texts.peek();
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
