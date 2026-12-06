package com.javadocassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.LlmProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;

/** {@code LLM_PROVIDER} : casse indifférente, message clair si la valeur est inconnue. */
class LlmProviderConfigTest {

    @ParameterizedTest
    @CsvSource({"groq, GROQ", "GROQ, GROQ", " Gemini , GEMINI", "mock, MOCK"})
    void parsesWithoutCase(String value, LlmProvider expected) {
        assertThat(LlmProvider.parse(value)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"openai", ""})
    void unknownValueListsThePossibleValues(String value) {
        assertThatThrownBy(() -> LlmProvider.parse(value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("LLM_PROVIDER inconnu")
                .hasMessageContaining("mock, gemini, groq");
    }

    @Test
    void springBindsALowercaseOrUppercaseProvider() {
        for (var value : new String[] {"groq", "GROQ"}) {
            try (var context = start("--assistant.llm.provider=" + value)) {
                assertThat(context.getBean(AssistantProperties.class).llm().provider()).isEqualTo(LlmProvider.GROQ);
            }
        }
    }

    @Test
    void springStartupFailsWithTheClearMessage() {
        assertThatThrownBy(() -> start("--assistant.llm.provider=openai").close())
                .rootCause()
                .hasMessageContaining("LLM_PROVIDER inconnu : 'openai'")
                .hasMessageContaining("mock, gemini, groq");
    }

    /** Contexte du profil test, sans serveur web (la clé Groq n'est pas lue : le client LLM est paresseux). */
    private static ConfigurableApplicationContext start(String argument) {
        var application = new SpringApplication(JavaDocAssistantApplication.class);
        application.setAdditionalProfiles("test");
        application.setWebApplicationType(WebApplicationType.NONE);
        return application.run(argument, "--spring.main.banner-mode=off");
    }
}
