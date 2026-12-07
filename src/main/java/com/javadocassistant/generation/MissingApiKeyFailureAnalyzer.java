package com.javadocassistant.generation;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * Rapport court quand la clé du fournisseur LLM manque, à la place de la pile d'erreurs. Déclaré dans
 * {@code META-INF/spring.factories}.
 */
class MissingApiKeyFailureAnalyzer extends AbstractFailureAnalyzer<MissingApiKeyException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, MissingApiKeyException cause) {
        var action = """
                Avec Docker : ajoutez la ligne %1$s=votre_cle dans le fichier .env à la racine du projet (copié de
                .env.example, jamais versionné), puis :
                    docker compose up -d
                Sans Docker (Maven) : la même ligne dans .env, ou set %1$s=votre_cle dans la console.
                Sans clé : LLM_PROVIDER=mock dans .env (réponses simulées, aucun appel externe).""".formatted(
                cause.variable());
        return new FailureAnalysis(cause.getMessage(), action, cause);
    }
}
