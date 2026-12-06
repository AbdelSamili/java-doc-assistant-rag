package com.javadocassistant.generation;

import java.util.ArrayList;
import java.util.List;

/**
 * Faux LLM pour développer et tester toute la chaîne sans quota ({@code LLM_PROVIDER=mock}, défaut) :
 * renvoie une réponse JSON valide construite à partir des titres, chapitres et sections des passages.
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
        var first = passages.getFirst();
        var answer = new StructuredAnswer(
                AnswerStatus.ANSWERED,
                "Simulated answer (LLM_PROVIDER=mock, no model was called). The retrieved passages cover: "
                        + String.join("; ", topics) + ".",
                "Simulated principle taken from the first passage: " + topic(first) + " [1].",
                """
                // Simulated example: set LLM_PROVIDER=gemini for a real answer.
                record Source(String title, String section) {
                }
                """.strip(),
                List.of("Simulated pitfall: check the cited passages yourself before relying on this answer [1]."),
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
