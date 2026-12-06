package com.javadocassistant.generation;

import dev.langchain4j.model.chat.request.json.JsonSchema;
import java.util.List;
import java.util.Objects;

/**
 * Appel au LLM : prompt système, prompt utilisateur (contexte + question) et schéma de la sortie JSON.
 *
 * @param passages passages contenus dans le prompt ; seul le client mock s'en sert (le vrai modèle lit le prompt)
 */
public record LlmRequest(String systemPrompt, String userPrompt, JsonSchema schema, List<NumberedPassage> passages) {

    public LlmRequest {
        Objects.requireNonNull(systemPrompt, "systemPrompt");
        Objects.requireNonNull(userPrompt, "userPrompt");
        Objects.requireNonNull(schema, "schema");
        passages = List.copyOf(passages);
    }
}
