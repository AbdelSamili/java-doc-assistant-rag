package com.javadocassistant.generation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.config.AssistantProperties.Groq;
import com.javadocassistant.config.LlmProvider;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Client Groq construit comme en production ({@code LlmConfig.groq}), face à un faux serveur compatible OpenAI
 * sur localhost : aucun appel à Groq. Vérifie la requête envoyée et la politique 429 / 503.
 */
class GroqLlmClientTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String COMPLETION = """
            {"id": "chatcmpl-1", "object": "chat.completion", "created": 1, "model": "openai/gpt-oss-120b",
             "choices": [{"index": 0, "finish_reason": "stop",
                          "message": {"role": "assistant", "content": "{\\"status\\": \\"ANSWERED\\"}"}}],
             "usage": {"prompt_tokens": 900, "completion_tokens": 300, "total_tokens": 1200,
                       "completion_tokens_details": {"reasoning_tokens": 120}}}""";

    private HttpServer server;
    private final Deque<int[]> statuses = new ArrayDeque<>();
    private final List<String> bodies = new ArrayList<>();
    private final List<String> authorizations = new ArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/openai/v1/chat/completions", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
            int status = statuses.isEmpty() ? 200 : statuses.poll()[0];
            var body = (status == 200 ? COMPLETION
                    : "{\"error\": {\"message\": \"status " + status + "\", \"type\": \"error\"}}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private ChatModelLlmClient client() {
        var baseUrl = "http://localhost:" + server.getAddress().getPort() + "/openai/v1";
        return LlmConfig.groq(new Groq("test-key", "openai/gpt-oss-120b", baseUrl, 0.2, 2048, "low",
                Duration.ofSeconds(10)));
    }

    private LlmRequest request() {
        return new PromptBuilder().build("How do I build a widget?", TestPassages.numbered());
    }

    @Test
    void sendsAStrictJsonSchemaAndReadsTokens() {
        var response = client().generate(request());

        assertThat(response.text()).isEqualTo("{\"status\": \"ANSWERED\"}");
        assertThat(response.model()).isEqualTo("openai/gpt-oss-120b");
        assertThat(response.inputTokens()).isEqualTo(900);
        assertThat(response.outputTokens()).isEqualTo(300);
        assertThat(response.thoughtTokens()).isEqualTo(120);
        assertThat(authorizations).containsExactly("Bearer test-key");

        JsonNode body = JSON.readTree(bodies.getFirst());
        assertThat(body.get("model").stringValue()).isEqualTo("openai/gpt-oss-120b");
        assertThat(body.get("temperature").doubleValue()).isEqualTo(0.2);
        assertThat(body.get("max_completion_tokens").intValue()).isEqualTo(2048);
        assertThat(body.get("reasoning_effort").stringValue()).isEqualTo("low");
        assertThat(body.get("messages")).hasSize(2);
        assertThat(body.get("messages").get(0).get("role").stringValue()).isEqualTo("system");
        var format = body.get("response_format");
        assertThat(format.get("type").stringValue()).isEqualTo("json_schema");
        assertThat(format.get("json_schema").get("strict").booleanValue()).isTrue();
        var schema = format.get("json_schema").get("schema");
        assertThat(schema.get("required")).hasSize(AnswerSchema.REQUIRED.size());
        assertThat(schema.get("properties").get("status").get("enum")).hasSize(3);
    }

    @Test
    void quotaErrorIsNotRetried() {
        statuses.add(new int[] {429});

        assertThatThrownBy(() -> client().generate(request()))
                .isInstanceOf(LlmQuotaException.class)
                .hasMessageContaining("Quota Groq épuisé (429)")
                .hasMessageContaining("GROQ_MODEL");
        assertThat(bodies).hasSize(1);
    }

    @Test
    void unavailableIsRetriedOnce() {
        statuses.add(new int[] {503});

        assertThat(client().generate(request()).inputTokens()).isEqualTo(900);
        assertThat(bodies).hasSize(2);
    }

    @Test
    void unavailableTwiceGivesAClearError() {
        statuses.add(new int[] {503});
        statuses.add(new int[] {503});

        assertThatThrownBy(() -> client().generate(request()))
                .isInstanceOf(GenerationException.class)
                .hasMessageContaining("Groq openai/gpt-oss-120b")
                .hasMessageContaining("503");
        assertThat(bodies).hasSize(2);
    }

    @Test
    void serverErrorOtherThan503IsNotRetried() {
        statuses.add(new int[] {500});

        assertThatThrownBy(() -> client().generate(request())).isInstanceOf(GenerationException.class)
                .isNotInstanceOf(LlmQuotaException.class);
        assertThat(bodies).hasSize(1);
    }

    @Test
    void missingKeyIsAClearStartupError() {
        var settings = new Groq("", "m", "http://localhost", 0.2, 10, "low", Duration.ofSeconds(1));

        assertThatThrownBy(() -> LlmConfig.groq(settings))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("GROQ_API_KEY");
    }

    @Test
    void groqClientUsesTheQuotaCache() {
        assertThat(client().usesQuota()).isTrue();
        assertThat(client().provider()).isEqualTo(LlmProvider.GROQ);
    }
}
