package com.javadocassistant.generation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Faux LLM pour développer et tester toute la chaîne sans quota ({@code LLM_PROVIDER=mock}, défaut) :
 * renvoie une réponse JSON valide construite à partir des titres, chapitres et sections des passages. Comme le
 * prompt le demande au vrai modèle, chaque passage-recommandation ({@link Recommendations}) alimente
 * {@code bestPractice} et {@code pitfalls} ; sans recommandation, le conseil d'usage vient du premier passage.
 *
 * <p>Il applique aussi, de façon simplifiée, la règle de refus du prompt : REFUSED, blocs vides, si la question
 * renvoie à un contexte absent (« this code », « this error », « which one ») ou nomme une technologie (mot
 * à majuscule hors début de phrase) qu'aucun passage ne mentionne.
 */
public final class MockLlmClient implements LlmClient {

    public static final String MODEL = "mock";

    /** Contexte que l'utilisateur n'a pas fourni. */
    private static final Pattern MISSING_CONTEXT = Pattern.compile(
            "(?i)\\b(?:this|that|these|those|my)\\s+(?:code|snippet|error|exception|program|stack\\s*trace)\\b"
                    + "|\\bwhich\\s+one\\b");
    /** Nom propre (technologie) : mot à majuscule qui n'ouvre pas la question. */
    private static final Pattern NAMED_TERM = Pattern.compile("(?<=\\s)[A-Z][A-Za-z]{2,}\\b");
    private static final Pattern QUESTION_LINE = Pattern.compile("(?m)^Question: (.+)$");

    private final AnswerParser json = new AnswerParser();

    @Override
    public LlmResponse generate(LlmRequest request) {
        var passages = request.passages();
        var refusal = refusalReason(question(request), passages);
        if (refusal.isPresent()) {
            var answer = StructuredAnswer.refusal("Simulated refusal (LLM_PROVIDER=mock): the sources do not cover "
                    + refusal.get() + ".");
            return new LlmResponse(json.toJson(answer), MODEL, 0, 0, 0, 0, false);
        }
        var topics = new ArrayList<String>();
        var numbers = new ArrayList<Integer>();
        for (var passage : passages) {
            topics.add(topic(passage) + " [" + passage.number() + "]");
            numbers.add(passage.number());
        }
        var recommendations = passages.stream().filter(p -> Recommendations.isRecommendation(p.result())).toList();
        var bestPractice = recommendations.isEmpty()
                ? "Simulated usage advice from " + topic(passages.getFirst()) + " [" + passages.getFirst().number()
                        + "]: use it the way the source describes, for the reasons it gives."
                : recommendations.stream()
                        .map(p -> "Simulated recommendation from " + topic(p) + " [" + p.number() + "]: follow it,"
                                + " because the source explains why it is better.")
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

    /** Raison du refus simulé : contexte absent, ou technologie qu'aucun passage ne mentionne. */
    static Optional<String> refusalReason(String question, List<NumberedPassage> passages) {
        if (MISSING_CONTEXT.matcher(question).find()) {
            return Optional.of("code or context that the question refers to but does not include");
        }
        var corpus = passages.stream()
                .map(p -> String.join(" ", p.result().text(), p.source().title(), p.source().chapter(),
                        p.source().section()))
                .collect(Collectors.joining(" ")).toLowerCase(Locale.ROOT);
        var named = NAMED_TERM.matcher(question);
        while (named.find()) {
            var term = named.group();
            if (!term.equals("Java") && !corpus.contains(term.toLowerCase(Locale.ROOT))) {
                return Optional.of(term);
            }
        }
        return Optional.empty();
    }

    /** La question telle que le prompt utilisateur la porte (dernière ligne « Question: »). */
    private static String question(LlmRequest request) {
        var matcher = QUESTION_LINE.matcher(request.userPrompt());
        String question = "";
        while (matcher.find()) {
            question = matcher.group(1);
        }
        return question;
    }

    private static String topic(NumberedPassage passage) {
        var source = passage.source();
        var section = source.section().isBlank() ? source.chapter() : source.section();
        return section.isBlank() ? source.title() : source.title() + " › " + section;
    }
}
