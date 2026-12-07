package com.javadocassistant.generation;

import com.javadocassistant.config.AssistantProperties;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Component;

/**
 * Serveur web : vérifie dès le démarrage que la clé du fournisseur choisi est présente (le client LLM, paresseux,
 * ne serait sinon créé qu'à la première question). Aucun appel réseau. Les profils console qui n'appellent pas le
 * LLM (ingest, search, experiment, store-check) n'en ont pas besoin ; ask et evaluate-answers échouent à la création
 * du client, avec le même message.
 */
@Component
@ConditionalOnWebApplication
class LlmKeyStartupCheck implements InitializingBean {

    private final AssistantProperties properties;

    LlmKeyStartupCheck(AssistantProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        switch (properties.llm().provider()) {
            case GROQ -> require(properties.groq().hasApiKey(), "groq", "GROQ_API_KEY");
            case GEMINI -> require(properties.gemini().hasApiKey(), "gemini", "GEMINI_API_KEY");
            case MOCK -> {
                // aucune clé
            }
        }
    }

    static void require(boolean present, String provider, String variable) {
        if (!present) {
            throw new MissingApiKeyException(provider, variable);
        }
    }
}
