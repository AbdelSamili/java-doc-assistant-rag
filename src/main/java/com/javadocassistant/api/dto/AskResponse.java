package com.javadocassistant.api.dto;

import com.javadocassistant.generation.AnswerStatus;
import com.javadocassistant.generation.StructuredAnswer;
import com.javadocassistant.service.AssistantAnswer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Réponse de l'assistant : statut, parties de la réponse, sources citées, coût. */
public record AskResponse(
        String question,
        @Schema(description = "ANSWERED, PARTIAL (sources incomplètes) ou REFUSED (question hors des sources)")
        AnswerStatus status,
        Answer answer,
        @Schema(description = "Sources citées, la plus pertinente d'abord") List<SourceView> sources,
        @Schema(description = "Références [n] hors des passages fournis, retirées de la réponse")
        int removedCitations,
        @Schema(description = "Un passage porte une recommandation que le modèle n'a pas reprise")
        boolean bestPracticeMissing,
        @Schema(description = "Modèle utilisé, none si la recherche a refusé la question") String model,
        @Schema(description = "Réponse relue dans le cache : aucun appel au LLM") boolean fromCache,
        Timings timings,
        Usage usage) {

    /** Les parties 1 à 4 de la réponse (la partie 5, les sources, est {@code sources}). */
    public record Answer(String explanation, String bestPractice, String codeExample, List<String> pitfalls,
                         List<String> caveats) {

        static Answer from(StructuredAnswer answer) {
            return new Answer(answer.explanation(), answer.bestPractice(), answer.codeExample(), answer.pitfalls(),
                    answer.caveats());
        }
    }

    public record Timings(long searchMs, long llmMs) {
    }

    public record Usage(int llmCalls, int inputTokens, int outputTokens, int thoughtTokens) {
    }

    public static AskResponse from(AssistantAnswer result) {
        var stats = result.stats();
        var sources = result.cited().stream().map(p -> SourceView.from(p.number(), p.result())).toList();
        return new AskResponse(result.question(), result.status(), Answer.from(result.answer()), sources,
                result.removedCitations(), result.bestPracticeMissing(), stats.model(), stats.fromCache(),
                new Timings(stats.searchMillis(), stats.llmMillis()),
                new Usage(stats.llmCalls(), stats.inputTokens(), stats.outputTokens(), stats.thoughtTokens()));
    }
}
