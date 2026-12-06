package com.javadocassistant.generation;

import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import java.util.Arrays;
import java.util.List;

/** Schéma JSON de {@link StructuredAnswer}, imposé au modèle (sortie structurée). */
public final class AnswerSchema {

    public static final String STATUS = "status";
    public static final String EXPLANATION = "explanation";
    public static final String BEST_PRACTICE = "bestPractice";
    public static final String CODE_EXAMPLE = "codeExample";
    public static final String PITFALLS = "pitfalls";
    public static final String CAVEATS = "caveats";
    public static final String CITATIONS = "citations";

    /** Tous les champs sont obligatoires : un champ sans contenu est une chaîne ou une liste vide. */
    public static final List<String> REQUIRED = List.of(STATUS, EXPLANATION, BEST_PRACTICE, CODE_EXAMPLE, PITFALLS,
            CAVEATS, CITATIONS);

    private static final JsonSchema SCHEMA = JsonSchema.builder()
            .name("JavaAnswer")
            .rootElement(JsonObjectSchema.builder()
                    .addEnumProperty(STATUS, Arrays.stream(AnswerStatus.values()).map(Enum::name).toList(),
                            "ANSWERED if the passages cover the question, PARTIAL if only part of it,"
                                    + " REFUSED if they do not allow an answer")
                    .addStringProperty(EXPLANATION, "The concept, clear and precise, with [n] references")
                    .addStringProperty(BEST_PRACTICE, "Recommendation found in the passages (Effective Java item,"
                            + " Clean Code rule, style guide rule, design principle), rephrased, with its [n] and why"
                            + " it is better; empty string only if no passage contains a recommendation")
                    .addStringProperty(CODE_EXAMPLE, "Clean modern Java example that applies the recommended"
                            + " practice, consistent with the passages; empty string if not applicable")
                    .addProperty(PITFALLS, stringList("Mistakes to avoid and when not to apply the practice, with"
                            + " the reasons given by the sources and [n] references"))
                    .addProperty(CAVEATS, stringList("Uncovered parts of the question, contradictions between"
                            + " sources, book advice superseded by recent Java; empty if none"))
                    .addProperty(CITATIONS, JsonArraySchema.builder()
                            .description("Numbers of the passages actually used, the most relevant first")
                            .items(new JsonIntegerSchema())
                            .build())
                    .required(REQUIRED)
                    .build())
            .build();

    private AnswerSchema() {
    }

    public static JsonSchema schema() {
        return SCHEMA;
    }

    private static JsonArraySchema stringList(String description) {
        return JsonArraySchema.builder().description(description).items(new JsonStringSchema()).build();
    }
}
