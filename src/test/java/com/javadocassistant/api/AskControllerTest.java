package com.javadocassistant.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.javadocassistant.generation.AnswerStatus;
import com.javadocassistant.generation.GenerationException;
import com.javadocassistant.generation.LlmQuotaException;
import com.javadocassistant.generation.StructuredAnswer;
import com.javadocassistant.service.AnswerService;
import com.javadocassistant.service.AssistantAnswer;
import com.javadocassistant.service.GenerationStats;
import com.javadocassistant.store.PgVectorUnavailableException;
import java.net.http.HttpTimeoutException;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(AskController.class)
@Import(ApiTestConfig.class)
@TestPropertySource(properties = "assistant.api.rate-limit.enabled=false") // la limite a son propre test
class AskControllerTest {

    private static final String QUESTION = "{\"question\":\"How do I use a builder?\",\"k\":3}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AnswerService answers;

    private ResultActions ask(String body) throws Exception {
        return mvc.perform(post("/api/v1/ask").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void answersWithTheFiveParts() throws Exception {
        when(answers.ask("How do I use a builder?", 3)).thenReturn(ApiTestData.answered());

        ask(QUESTION)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANSWERED"))
                .andExpect(jsonPath("$.answer.explanation").value("A builder gathers optional settings [1]."))
                .andExpect(jsonPath("$.answer.bestPractice").value("Immutability [1]."))
                .andExpect(jsonPath("$.answer.codeExample").exists())
                .andExpect(jsonPath("$.answer.pitfalls[0]").exists())
                .andExpect(jsonPath("$.answer.caveats[0]").exists())
                .andExpect(jsonPath("$.sources.length()").value(2))
                .andExpect(jsonPath("$.sources[0].number").value(1))
                .andExpect(jsonPath("$.sources[0].title").value("The Widget Book"))
                .andExpect(jsonPath("$.sources[0].chapter").value("2 Widgets"))
                .andExpect(jsonPath("$.sources[0].section").value("Item 1: Build widgets"))
                .andExpect(jsonPath("$.sources[0].pageStart").value("10"))
                .andExpect(jsonPath("$.sources[0].pageEnd").value("12"))
                .andExpect(jsonPath("$.sources[0].score").value(0.71))
                .andExpect(jsonPath("$.sources[0].rerankScore").value(3.2))
                .andExpect(jsonPath("$.sources[1].url").value("https://dev.java/learn/gadgets/#creating"))
                .andExpect(jsonPath("$.removedCitations").value(1))
                .andExpect(jsonPath("$.model").value("mock"))
                .andExpect(jsonPath("$.timings.searchMs").value(12))
                .andExpect(jsonPath("$.timings.llmMs").value(34))
                .andExpect(jsonPath("$.usage.inputTokens").value(100))
                .andExpect(jsonPath("$.usage.outputTokens").value(200))
                .andExpect(jsonPath("$.usage.thoughtTokens").value(5));
    }

    @Test
    void usesTheConfiguredNumberOfPassagesWhenKIsAbsent() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenReturn(ApiTestData.answered());

        ask("{\"question\":\"How do I use a builder?\"}").andExpect(status().isOk());

        verify(answers).ask("How do I use a builder?", 5);
    }

    @Test
    void neverReturnsMoreThanAShortExcerptOfABook() throws Exception {
        var passages = com.javadocassistant.generation.NumberedPassage.number(ApiTestData.passages());
        when(answers.ask(anyString(), anyInt())).thenReturn(new AssistantAnswer("q",
                com.javadocassistant.generation.TestPassages.answer(), passages, passages,
                0, false, new GenerationStats("mock", 1, false, 1, 1, 0, 0, 0)));

        var body = ask(QUESTION).andExpect(status().isOk())
                .andExpect(jsonPath("$.sources[0].excerpt").isString())
                .andExpect(jsonPath("$.sources[1].excerpt").doesNotExist())
                .andExpect(jsonPath("$.sources[2].excerpt").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(ApiTestData.LONG_BOOK_TEXT.strip());
        var excerpt = com.jayway.jsonpath.JsonPath.<String>read(body, "$.sources[0].excerpt");
        assertThat(excerpt).hasSizeLessThanOrEqualTo(250);
        assertThat(body).doesNotContain("\"text\"");
    }

    @Test
    void aRefusalIsAnAnswerNotAnError() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenReturn(new AssistantAnswer("How do I configure Hibernate?",
                StructuredAnswer.refusal(AnswerService.NOT_FOUND), List.of(), List.of(), 0, false,
                GenerationStats.searchOnly(7)));

        ask("{\"question\":\"How do I configure Hibernate?\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(AnswerStatus.REFUSED.name()))
                .andExpect(jsonPath("$.sources").isEmpty())
                .andExpect(jsonPath("$.model").value("none"))
                .andExpect(jsonPath("$.usage.llmCalls").value(0));
    }

    // --- 400 -------------------------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"question\":\"\"}",
            "{\"question\":\"   \"}",
            "{\"question\":\"ab\"}",
            "{}",
            "{\"question\":\"How do I use a builder?\",\"k\":0}",
            "{\"question\":\"How do I use a builder?\",\"k\":11}",
            "{\"question\":\"How do I use a builder?\",\"k\":\"many\"}",
            "{\"question\": ",
            "not json"})
    void rejectsInvalidRequests(String body) throws Exception {
        ask(body)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Requête invalide"))
                .andExpect(jsonPath("$.errors").isNotEmpty());
    }

    @Test
    void rejectsAQuestionOfMoreThan500Characters() throws Exception {
        ask("{\"question\":\"" + "a".repeat(501) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value("question : la question doit faire de 3 à 500 caractères"));
    }

    @Test
    void acceptsTheBoundaryLengths() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenReturn(ApiTestData.answered());

        ask("{\"question\":\"abc\",\"k\":1}").andExpect(status().isOk());
        ask("{\"question\":\"" + "a".repeat(500) + "\",\"k\":10}").andExpect(status().isOk());
    }

    @Test
    void rejectsAMissingBodyAndAWrongContentType() throws Exception {
        mvc.perform(post("/api/v1/ask").contentType(MediaType.APPLICATION_JSON)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/ask").contentType(MediaType.TEXT_PLAIN).content("question"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    // --- erreurs du LLM et de la base ------------------------------------------------------------------

    @Test
    void quotaExhaustedIs429WithoutLeakingTheProviderMessage() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenThrow(new LlmQuotaException(
                "Quota Gemini épuisé key=AIzaSECRET123 https://provider.example/v1?key=AIzaSECRET123",
                new RuntimeException("raw")));

        var body = ask(QUESTION)
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:javadocassistant:problem:llm-quota"))
                .andExpect(jsonPath("$.status").value(429))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("AIzaSECRET123", "provider.example");
    }

    @Test
    void llmFailureIs502() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenThrow(new GenerationException(
                "Appel à Groq en échec : 401 Authorization: Bearer gsk_SECRET", new RuntimeException("gsk_SECRET")));

        var body = ask(QUESTION)
                .andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:javadocassistant:problem:llm-error"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("gsk_SECRET", "Bearer");
    }

    @Test
    void invalidModelAnswerAfterRetryIs502() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenThrow(new GenerationException("JSON non conforme"));

        ask(QUESTION).andExpect(status().isBadGateway());
    }

    @Test
    void llmTimeoutIs504() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenThrow(new GenerationException("Appel en échec",
                new RuntimeException(new HttpTimeoutException("request timed out"))));

        ask(QUESTION)
                .andExpect(status().isGatewayTimeout())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:javadocassistant:problem:timeout"));
    }

    @Test
    void unreachableVectorStoreIs503WithoutLeakingTheConnectionDetails() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenThrow(new PgVectorUnavailableException(
                PgVectorUnavailableException.Reason.UNREACHABLE, "javadoc@localhost:5432/javadoc",
                "Connection refused password=hunter2", new SQLException("refused")));

        var body = ask(QUESTION)
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:javadocassistant:problem:vector-store-unavailable"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("hunter2", "localhost:5432");
    }

    @Test
    void sqlErrorDuringSearchIs503() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenThrow(
                new IllegalStateException("search failed", new SQLException("connection closed")));

        ask(QUESTION).andExpect(status().isServiceUnavailable());
    }

    @Test
    void unexpectedErrorIs500WithoutStackTrace() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenThrow(new IllegalStateException("boom at com.javadocassistant"));

        var body = ask(QUESTION)
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("boom", "com.javadocassistant", "Exception", "trace");
    }
}
