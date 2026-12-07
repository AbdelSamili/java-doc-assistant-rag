package com.javadocassistant.generation;

import java.util.Objects;

/**
 * Le fournisseur LLM choisi exige une clé absente. Arrête le démarrage ; {@link MissingApiKeyFailureAnalyzer}
 * affiche le message et quoi faire. Le message ne contient jamais la clé, seulement le nom de la variable.
 */
public final class MissingApiKeyException extends IllegalStateException {

    private final String provider;
    private final String variable;

    public MissingApiKeyException(String provider, String variable) {
        super(message(variable));
        this.provider = Objects.requireNonNull(provider, "provider");
        this.variable = Objects.requireNonNull(variable, "variable");
    }

    /** Message affiché, pensé pour Docker Compose (la clé vient du fichier .env à la racine). */
    public static String message(String variable) {
        return variable + " manquante : ajoutez-la dans le fichier .env à la racine, puis docker compose up -d";
    }

    public String provider() {
        return provider;
    }

    public String variable() {
        return variable;
    }
}
