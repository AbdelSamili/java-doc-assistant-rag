package com.javadocassistant.generation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lit la sortie JSON du modèle et vérifie qu'elle suit {@link AnswerSchema} : tous les champs présents,
 * du bon type, statut connu. Un bloc Markdown {@code ```json} autour du JSON est toléré.
 */
public final class AnswerParser {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** @throws InvalidAnswerException si le texte n'est pas un JSON conforme au schéma */
    public StructuredAnswer parse(String text) {
        if (text == null || text.isBlank()) {
            throw new InvalidAnswerException("réponse vide");
        }
        JsonNode root;
        try {
            root = JSON.readTree(stripCodeFence(text.strip()));
        } catch (JacksonException e) {
            throw new InvalidAnswerException("JSON illisible : " + e.getOriginalMessage(), e);
        }
        if (root == null || !root.isObject()) {
            throw new InvalidAnswerException("la réponse doit être un objet JSON");
        }
        var missing = AnswerSchema.REQUIRED.stream().filter(field -> !root.has(field)).toList();
        if (!missing.isEmpty()) {
            throw new InvalidAnswerException("champs manquants : " + String.join(", ", missing));
        }
        return new StructuredAnswer(
                status(root.get(AnswerSchema.STATUS)),
                string(root, AnswerSchema.EXPLANATION),
                string(root, AnswerSchema.BEST_PRACTICE),
                string(root, AnswerSchema.CODE_EXAMPLE),
                strings(root, AnswerSchema.PITFALLS),
                strings(root, AnswerSchema.CAVEATS),
                integers(root, AnswerSchema.CITATIONS));
    }

    /** JSON de la réponse (mock et cache), dans le format attendu par {@link #parse}. */
    public String toJson(StructuredAnswer answer) {
        return JSON.writeValueAsString(answer);
    }

    private static AnswerStatus status(JsonNode node) {
        if (!node.isString()) {
            throw new InvalidAnswerException("status doit être une chaîne");
        }
        try {
            return AnswerStatus.valueOf(node.stringValue().strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidAnswerException("status inconnu : " + node.stringValue());
        }
    }

    private static String string(JsonNode root, String field) {
        var node = root.get(field);
        if (node.isNull()) {
            return "";
        }
        if (!node.isString()) {
            throw new InvalidAnswerException(field + " doit être une chaîne");
        }
        return node.stringValue().strip();
    }

    private static List<String> strings(JsonNode root, String field) {
        var values = new ArrayList<String>();
        for (JsonNode item : array(root, field)) {
            if (!item.isString()) {
                throw new InvalidAnswerException(field + " doit être une liste de chaînes");
            }
            if (!item.stringValue().isBlank()) {
                values.add(item.stringValue().strip());
            }
        }
        return values;
    }

    private static List<Integer> integers(JsonNode root, String field) {
        var values = new ArrayList<Integer>();
        for (JsonNode item : array(root, field)) {
            if (!item.isIntegralNumber() || !item.canConvertToInt()) {
                throw new InvalidAnswerException(field + " doit être une liste d'entiers");
            }
            values.add(item.intValue());
        }
        return values;
    }

    private static JsonNode array(JsonNode root, String field) {
        var node = root.get(field);
        if (!node.isArray()) {
            throw new InvalidAnswerException(field + " doit être une liste");
        }
        return node;
    }

    private static String stripCodeFence(String text) {
        if (!text.startsWith("```")) {
            return text;
        }
        int firstLineEnd = text.indexOf('\n');
        int closing = text.lastIndexOf("```");
        return firstLineEnd < 0 || closing <= firstLineEnd ? text : text.substring(firstLineEnd + 1, closing).strip();
    }
}
