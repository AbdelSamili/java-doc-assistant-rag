package com.javadocassistant.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** Fournisseur du LLM ({@code LLM_PROVIDER}), lu sans tenir compte de la casse. */
public enum LlmProvider {

    MOCK("Mock", null),
    GEMINI("Gemini", "GEMINI_MODEL"),
    GROQ("Groq", "GROQ_MODEL");

    private final String displayName;
    private final String modelVariable;

    LlmProvider(String displayName, String modelVariable) {
        this.displayName = displayName;
        this.modelVariable = modelVariable;
    }

    public String displayName() {
        return displayName;
    }

    /** Variable d'environnement qui choisit le modèle (null pour le mock). */
    public String modelVariable() {
        return modelVariable;
    }

    /** « mock, gemini, groq » */
    public static String possibleValues() {
        return Arrays.stream(values()).map(p -> p.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));
    }

    /**
     * @throws IllegalArgumentException valeur vide ou inconnue, avec les valeurs possibles
     */
    public static LlmProvider parse(String value) {
        var normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(provider -> provider.name().equals(normalized))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("LLM_PROVIDER inconnu : '" + value
                        + "'. Valeurs possibles : " + possibleValues() + " (sans tenir compte de la casse)."));
    }
}
