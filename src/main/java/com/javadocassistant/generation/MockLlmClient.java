package com.javadocassistant.generation;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Faux LLM pour développer et tester toute la chaîne sans quota ({@code LLM_PROVIDER=mock}, défaut) :
 * renvoie une réponse JSON valide construite à partir des titres, chapitres et sections des passages. Comme le
 * prompt le demande au vrai modèle, chaque passage-recommandation ({@link Recommendations}) alimente
 * {@code bestPractice} et {@code pitfalls}.
 */
public final class MockLlmClient implements LlmClient {

    public static final String MODEL = "mock";

    private final AnswerParser json = new AnswerParser();

    @Override
    public LlmResponse generate(LlmRequest request) {
        var passages = request.passages();
        var topics = new ArrayList<String>();
        var numbers = new ArrayList<Integer>();
        for (var passage : passages) {
            topics.add(topic(passage) + " [" + passage.number() + "]");
            numbers.add(passage.number());
        }
        var recommendations = passages.stream().filter(p -> Recommendations.isRecommendation(p.result())).toList();
        var bestPractice = recommendations.stream()
                .map(p -> "Simulated recommendation from " + topic(p) + " [" + p.number() + "]: follow it, because"
                        + " the source explains why it is better.")
                .collect(Collectors.joining(" "));
        var pitfalls = recommendations.isEmpty()
                ? List.of("Simulated pitfall: check the cited passages yourself before relying on this answer [1].")
                : recommendations.stream()
                        .map(p -> "Simulated pitfall: ignoring " + topic(p) + " has the consequences the source"
                                + " describes [" + p.number() + "].")
                        .toList();
        var answer = new StructuredAnswer(
                AnswerStatus.ANSWERED,
                "Simulated answer (LLM_PROVIDER=mock, no model was called). The retrieved passages cover: "
                        + String.join("; ", topics) + ".",
                bestPractice,
                """
                // Simulated example applying the recommended practice: set LLM_PROVIDER=gemini or groq.
                record Source(String title, String section) {
                }
                """.strip(),
                pitfalls,
                List.of(),
                numbers);
        return new LlmResponse(json.toJson(answer), MODEL, 0, 0, 0, 0, false);
    }

    @Override
    public String model() {
        return MODEL;
    }

    @Override
    public boolean usesQuota() {
        return false;
    }

    private static String topic(NumberedPassage passage) {
        var source = passage.source();
        var section = source.section().isBlank() ? source.chapter() : source.section();
        return section.isBlank() ? source.title() : source.title() + " › " + section;
    }
}
