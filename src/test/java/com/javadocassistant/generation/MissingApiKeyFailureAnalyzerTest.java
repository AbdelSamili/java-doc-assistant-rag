package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.JavaDocAssistantApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** Clé absente : arrêt au démarrage avec un message pour Docker. Aucun appel réseau (le client n'est pas créé). */
class MissingApiKeyFailureAnalyzerTest {

    private final MissingApiKeyFailureAnalyzer analyzer = new MissingApiKeyFailureAnalyzer();

    @Test
    void tellsToAddTheKeyToTheEnvFile() {
        var failure = new BeanCreationException("llmKeyStartupCheck", new MissingApiKeyException("groq", "GROQ_API_KEY"));

        var analysis = analyzer.analyze(failure);

        assertThat(analysis.getDescription()).isEqualTo(
                "GROQ_API_KEY manquante : ajoutez-la dans le fichier .env à la racine, puis docker compose up -d");
        assertThat(analysis.getAction()).contains("GROQ_API_KEY=votre_cle", "docker compose up -d", "LLM_PROVIDER=mock");
    }

    @Test
    void webStartupStopsWhenGroqIsChosenWithoutKey() {
        // Le profil test vide les clés : même un .env local rempli ne peut pas fournir de clé ici.
        String[] args = {"--assistant.llm.provider=groq", "--server.port=0", "--spring.main.banner-mode=off"};
        var builder = new SpringApplicationBuilder(JavaDocAssistantApplication.class).profiles("test");

        assertThatThrownBy(() -> builder.run(args).close())
                .satisfies(e -> assertThat(analyzer.analyze(e).getDescription())
                        .startsWith("GROQ_API_KEY manquante"));
    }

    @Test
    void consoleClientCreationGivesTheSameMessage() {
        assertThatThrownBy(() -> LlmKeyStartupCheck.require(false, "gemini", "GEMINI_API_KEY"))
                .isInstanceOf(MissingApiKeyException.class)
                .hasMessage("GEMINI_API_KEY manquante : ajoutez-la dans le fichier .env à la racine, puis docker compose up -d");
    }
}
