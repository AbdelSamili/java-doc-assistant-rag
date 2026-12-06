package com.javadocassistant.generation;

import com.javadocassistant.config.LlmProvider;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.RateLimitException;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.googleai.GoogleAiGeminiTokenUsage;
import dev.langchain4j.model.openai.OpenAiTokenUsage;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import java.util.Locale;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client LLM qui appelle un {@link ChatModel} LangChain4j : Gemini ({@code GoogleAiGeminiChatModel}) ou Groq
 * ({@code OpenAiChatModel} sur l'adresse compatible OpenAI). La sortie JSON est imposée par le schéma de la
 * requête. Le {@code ChatModel} est construit sans nouvelles tentatives ({@code maxRetries(0)}) : la politique
 * est ici, pour ménager le quota.
 *
 * <ul>
 *   <li>429 (quota) : aucune nouvelle tentative, {@link LlmQuotaException} ;</li>
 *   <li>503 (modèle surchargé) : une seule nouvelle tentative ;</li>
 *   <li>autre erreur : {@link GenerationException}.</li>
 * </ul>
 * Chaque appel est journalisé : durée, tokens d'entrée, de sortie et de raisonnement.
 */
public final class ChatModelLlmClient implements LlmClient {

    static final int MAX_ATTEMPTS_ON_UNAVAILABLE = 2;

    private static final Logger log = LoggerFactory.getLogger(ChatModelLlmClient.class);

    private final LlmProvider provider;
    private final ChatModel chatModel;
    private final String model;

    public ChatModelLlmClient(LlmProvider provider, ChatModel chatModel, String model) {
        this.provider = Objects.requireNonNull(provider, "provider");
        this.chatModel = Objects.requireNonNull(chatModel, "chatModel");
        this.model = Objects.requireNonNull(model, "model");
        if (provider == LlmProvider.MOCK) {
            throw new IllegalArgumentException("le mock n'a pas de ChatModel : utiliser MockLlmClient");
        }
    }

    @Override
    public LlmResponse generate(LlmRequest request) {
        var chatRequest = ChatRequest.builder()
                .messages(SystemMessage.from(request.systemPrompt()), UserMessage.from(request.userPrompt()))
                .responseFormat(ResponseFormat.builder().type(ResponseFormatType.JSON).jsonSchema(request.schema())
                        .build())
                .build();
        var name = provider.displayName() + " " + model;
        for (int attempt = 1; ; attempt++) {
            long start = System.nanoTime();
            try {
                var response = chatModel.chat(chatRequest);
                return toLlmResponse(name, response, elapsed(start));
            } catch (RateLimitException e) {
                log.warn("{} : quota épuisé (429) après {} ms, pas de nouvelle tentative", name, elapsed(start));
                throw new LlmQuotaException("Quota " + provider.displayName() + " épuisé (429) pour " + model
                        + " : réessayer plus tard, ou changer de modèle (" + provider.modelVariable() + "). "
                        + e.getMessage(), e);
            } catch (RuntimeException e) {
                boolean unavailable = isUnavailable(e);
                if (unavailable && attempt < MAX_ATTEMPTS_ON_UNAVAILABLE) {
                    log.warn("{} : modèle indisponible (503) après {} ms, nouvelle tentative", name, elapsed(start));
                    continue;
                }
                log.warn("{} : échec après {} ms ({})", name, elapsed(start), e.getMessage());
                throw new GenerationException("Appel à " + name + " en échec"
                        + (unavailable ? " (503, modèle indisponible, après une nouvelle tentative)" : "")
                        + " : " + e.getMessage(), e);
            }
        }
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public boolean usesQuota() {
        return true;
    }

    public LlmProvider provider() {
        return provider;
    }

    private LlmResponse toLlmResponse(String name, ChatResponse response, long millis) {
        var usage = response.tokenUsage();
        int input = usage == null || usage.inputTokenCount() == null ? 0 : usage.inputTokenCount();
        int output = usage == null || usage.outputTokenCount() == null ? 0 : usage.outputTokenCount();
        int reasoning = reasoningTokens(usage);
        boolean truncated = response.finishReason() == FinishReason.LENGTH;
        log.info("{} : {} ms, tokens entrée {}, sortie {}, raisonnement {}{}", name, millis, input, output, reasoning,
                truncated ? " (sortie coupée : augmenter le plafond de tokens de sortie)" : "");
        var text = response.aiMessage() == null || response.aiMessage().text() == null ? ""
                : response.aiMessage().text();
        return new LlmResponse(text, model, input, output, reasoning, millis, truncated);
    }

    /** Gemini : {@code thoughtsTokenCount} ; API OpenAI (Groq) : {@code completion_tokens_details.reasoning_tokens}. */
    static int reasoningTokens(TokenUsage usage) {
        if (usage instanceof GoogleAiGeminiTokenUsage gemini && gemini.thoughtsTokenCount() != null) {
            return gemini.thoughtsTokenCount();
        }
        if (usage instanceof OpenAiTokenUsage openAi && openAi.outputTokensDetails() != null
                && openAi.outputTokensDetails().reasoningTokens() != null) {
            return openAi.outputTokensDetails().reasoningTokens();
        }
        return 0;
    }

    /** 503 : statut HTTP dans la chaîne des causes, ou message de l'API (« UNAVAILABLE », « overloaded »). */
    static boolean isUnavailable(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof HttpException http) {
                return http.statusCode() == 503;
            }
            var message = t.getMessage() == null ? "" : t.getMessage().toLowerCase(Locale.ROOT);
            if (message.contains("503") || message.contains("unavailable") || message.contains("overloaded")) {
                return true;
            }
        }
        return false;
    }

    private static long elapsed(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
