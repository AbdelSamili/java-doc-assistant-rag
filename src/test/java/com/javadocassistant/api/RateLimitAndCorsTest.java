package com.javadocassistant.api;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.javadocassistant.service.AnswerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(AskController.class)
@Import(ApiTestConfig.class)
@TestPropertySource(properties = "assistant.api.rate-limit.max-requests=2")
class RateLimitAndCorsTest {

    private static final String ORIGIN = "http://localhost:5173";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AnswerService answers;

    private ResultActions ask(String address) throws Exception {
        when(answers.ask(anyString(), anyInt())).thenReturn(ApiTestData.answered());
        return mvc.perform(post("/api/v1/ask").with(request -> {
            request.setRemoteAddr(address);
            return request;
        }).contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"How do I use a builder?\"}"));
    }

    @Test
    void thirdQuestionInTheWindowIs429WithRetryAfter() throws Exception {
        ask("10.0.0.1").andExpect(status().isOk());
        ask("10.0.0.1").andExpect(status().isOk());

        ask("10.0.0.1")
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.type").value("urn:javadocassistant:problem:rate-limit"))
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void anotherAddressKeepsItsOwnBudget() throws Exception {
        ask("10.0.0.2").andExpect(status().isOk());
        ask("10.0.0.2").andExpect(status().isOk());
        ask("10.0.0.2").andExpect(status().isTooManyRequests());

        ask("10.0.0.3").andExpect(status().isOk());
    }

    @Test
    void invalidRequestsStillCountAgainstTheBudget() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/ask").with(request -> {
                request.setRemoteAddr("10.0.0.4");
                return request;
            }).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        }

        ask("10.0.0.4").andExpect(status().isTooManyRequests());
    }

    @Test
    void forgedForwardedForHeaderDoesNotChangeTheCountedAddress() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/ask").with(request -> {
                request.setRemoteAddr("10.0.0.5");
                return request;
            }).header("X-Forwarded-For", "9.9.9." + i).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"question\":\"How do I use a builder?\"}"));
        }

        ask("10.0.0.5").andExpect(status().isTooManyRequests());
    }

    @Test
    void preflightFromTheReactAppIsAcceptedAndNotCounted() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(options("/api/v1/ask")
                            .header(HttpHeaders.ORIGIN, ORIGIN)
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN));
        }

        ask("10.0.0.6").andExpect(status().isOk());
    }

    @Test
    void answersCarryTheAllowedOrigin() throws Exception {
        when(answers.ask(anyString(), anyInt())).thenReturn(ApiTestData.answered());

        mvc.perform(post("/api/v1/ask").with(request -> {
                    request.setRemoteAddr("10.0.0.7");
                    return request;
                }).header(HttpHeaders.ORIGIN, ORIGIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How do I use a builder?\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN));
    }

    @Test
    void otherOriginsAreRefused() throws Exception {
        mvc.perform(options("/api/v1/ask")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }
}
