package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.config.LlmProvider;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.InternalServerException;
import dev.langchain4j.exception.RateLimitException;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.googleai.GoogleAiGeminiTokenUsage;
import dev.langchain4j.model.output.FinishReason;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** Politique de nouvelles tentatives avec un faux {@link ChatModel} : aucun appel réseau, aucun appel Gemini. */
class ChatModelLlmClientTest {

    private final LlmRequest request = new PromptBuilder().build("q", TestPassages.numbered());

    @Test
    void sendsTheSchemaAndReportsTokens() {
        var model = new ScriptedChatModel(ChatModelLlmClientTest::success);
        var client = new ChatModelLlmClient(LlmProvider.GEMINI, model, "gemini-test");

        var response = client.generate(request);

        assertThat(response.text()).isEqualTo("{}");
        assertThat(response.inputTokens()).isEqualTo(120);
        assertThat(response.outputTokens()).isEqualTo(80);
        assertThat(response.thoughtTokens()).isEqualTo(15);
        assertThat(response.truncated()).isFalse();
        var sent = model.requests.getFirst();
        assertThat(sent.messages()).hasSize(2);
        assertThat(sent.responseFormat().type()).isEqualTo(ResponseFormatType.JSON);
        assertThat(sent.responseFormat().jsonSchema()).isSameAs(AnswerSchema.schema());
    }

    @Test
    void quotaErrorIsNotRetried() {
        var model = new ScriptedChatModel(() -> {
            throw new RateLimitException("429 RESOURCE_EXHAUSTED");
        });

        assertThatThrownBy(() -> new ChatModelLlmClient(LlmProvider.GEMINI, model, "m").generate(request))
                .isInstanceOf(LlmQuotaException.class).hasMessageContaining("429");
        assertThat(model.requests).hasSize(1);
    }

    @Test
    void unavailableModelIsRetriedOnce() {
        var model = new ScriptedChatModel(ChatModelLlmClientTest::unavailable, ChatModelLlmClientTest::success);

        var response = new ChatModelLlmClient(LlmProvider.GEMINI, model, "m").generate(request);

        assertThat(response.text()).isEqualTo("{}");
        assertThat(model.requests).hasSize(2);
    }

    @Test
    void unavailableTwiceGivesAClearError() {
        var model = new ScriptedChatModel(ChatModelLlmClientTest::unavailable, ChatModelLlmClientTest::unavailable,
                ChatModelLlmClientTest::success);

        assertThatThrownBy(() -> new ChatModelLlmClient(LlmProvider.GEMINI, model, "m").generate(request))
                .isInstanceOf(GenerationException.class).hasMessageContaining("503");
        assertThat(model.requests).hasSize(2);
    }

    @Test
    void otherErrorsAreNotRetried() {
        var model = new ScriptedChatModel(() -> {
            throw new InternalServerException(new HttpException(400, "INVALID_ARGUMENT"));
        });

        assertThatThrownBy(() -> new ChatModelLlmClient(LlmProvider.GEMINI, model, "m").generate(request))
                .isInstanceOf(GenerationException.class).isNotInstanceOf(LlmQuotaException.class);
        assertThat(model.requests).hasSize(1);
    }

    @Test
    void truncatedOutputIsFlagged() {
        var model = new ScriptedChatModel(() -> ChatResponse.builder().aiMessage(AiMessage.from("{\"status\""))
                .finishReason(FinishReason.LENGTH).build());

        assertThat(new ChatModelLlmClient(LlmProvider.GEMINI, model, "m").generate(request).truncated()).isTrue();
    }

    private static ChatResponse success() {
        return ChatResponse.builder()
                .aiMessage(AiMessage.from("{}"))
                .tokenUsage(GoogleAiGeminiTokenUsage.builder().inputTokenCount(120).outputTokenCount(80)
                        .thoughtsTokenCount(15).build())
                .finishReason(FinishReason.STOP)
                .build();
    }

    private static ChatResponse unavailable() {
        throw new InternalServerException(new HttpException(503, "The model is overloaded"));
    }

    /** Renvoie les réponses prévues dans l'ordre et garde les requêtes reçues. */
    private static final class ScriptedChatModel implements ChatModel {

        private final Deque<Supplier<ChatResponse>> script;
        private final List<ChatRequest> requests = new ArrayList<>();

        @SafeVarargs
        ScriptedChatModel(Supplier<ChatResponse>... responses) {
            this.script = new ArrayDeque<>(List.of(responses));
        }

        @Override
        public ChatResponse chat(ChatRequest chatRequest) {
            requests.add(chatRequest);
            return script.size() > 1 ? script.poll().get() : script.peek().get();
        }
    }
}
