package com.javadocassistant.generation;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.LlmProvider;
import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.googleai.GeminiThinkingConfig;
import dev.langchain4j.model.googleai.GeminiThinkingConfig.GeminiThinkingLevel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/** Client LLM choisi par {@code assistant.llm.provider} ({@code LLM_PROVIDER} : mock par défaut, gemini, groq). */
@Configuration
class LlmConfig {

    private static final Logger log = LoggerFactory.getLogger(LlmConfig.class);

    @Bean
    @Lazy
    LlmClient llmClient(AssistantProperties properties) {
        return switch (properties.llm().provider()) {
            case MOCK -> {
                log.info("LLM : mock (LLM_PROVIDER=mock), aucun appel externe");
                yield new MockLlmClient();
            }
            case GEMINI -> gemini(properties.gemini());
            case GROQ -> groq(properties.groq());
        };
    }

    static ChatModelLlmClient gemini(AssistantProperties.Gemini settings) {
        requireKey(settings.hasApiKey(), "gemini", "GEMINI_API_KEY");
        var level = GeminiThinkingLevel.valueOf(settings.thinkingLevel().strip().toUpperCase(Locale.ROOT));
        var chatModel = GoogleAiGeminiChatModel.builder()
                .apiKey(settings.apiKey())
                .modelName(settings.model())
                .temperature(settings.temperature())
                .maxOutputTokens(settings.maxOutputTokens())
                .thinkingConfig(GeminiThinkingConfig.builder().thinkingLevel(level).build())
                .returnThinking(false)
                .timeout(settings.timeout())
                .maxRetries(0) // politique de nouvelles tentatives dans ChatModelLlmClient (quota)
                .build();
        log.info("LLM : Gemini {} (température {}, raisonnement {}, {} tokens de sortie max, délai {})",
                settings.model(), settings.temperature(), level, settings.maxOutputTokens(), settings.timeout());
        return new ChatModelLlmClient(LlmProvider.GEMINI, chatModel, settings.model());
    }

    /** Groq par son adresse compatible OpenAI : structured outputs avec schéma strict. */
    static ChatModelLlmClient groq(AssistantProperties.Groq settings) {
        requireKey(settings.hasApiKey(), "groq", "GROQ_API_KEY");
        var builder = OpenAiChatModel.builder()
                .baseUrl(settings.baseUrl())
                .apiKey(settings.apiKey())
                .modelName(settings.model())
                .temperature(settings.temperature())
                .maxCompletionTokens(settings.maxOutputTokens())
                .supportedCapabilities(Capability.RESPONSE_FORMAT_JSON_SCHEMA)
                .strictJsonSchema(true)
                .returnThinking(false)
                .timeout(settings.timeout())
                .maxRetries(0); // politique de nouvelles tentatives dans ChatModelLlmClient (quota)
        var effort = settings.reasoningEffort() == null ? "" : settings.reasoningEffort().strip();
        if (!effort.isEmpty()) {
            builder.reasoningEffort(effort.toLowerCase(Locale.ROOT));
        }
        log.info("LLM : Groq {} (température {}, raisonnement {}, {} tokens de sortie max, délai {})",
                settings.model(), settings.temperature(), effort.isEmpty() ? "par défaut" : effort,
                settings.maxOutputTokens(), settings.timeout());
        return new ChatModelLlmClient(LlmProvider.GROQ, builder.build(), settings.model());
    }

    private static void requireKey(boolean present, String provider, String variable) {
        if (!present) {
            throw new IllegalStateException("LLM_PROVIDER=" + provider + " mais " + variable + " est vide : définir"
                    + " la clé (set " + variable + "=...) ou revenir au mock (set LLM_PROVIDER=mock)");
        }
    }
}
