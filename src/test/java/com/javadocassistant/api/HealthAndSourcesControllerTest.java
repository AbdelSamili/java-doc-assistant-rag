package com.javadocassistant.api;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.javadocassistant.service.CorpusCatalog;
import com.javadocassistant.service.IndexNotAvailableException;
import com.javadocassistant.service.SourceSummary;
import com.javadocassistant.service.SystemStatus;
import com.javadocassistant.service.SystemStatusService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({HealthController.class, SourcesController.class})
@Import(ApiTestConfig.class)
class HealthAndSourcesControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SystemStatusService systemStatus;

    @MockitoBean
    private CorpusCatalog catalog;

    @Test
    void healthDescribesStoreIndexLlmAndReranker() throws Exception {
        when(systemStatus.status()).thenReturn(new SystemStatus(true, "pgvector", true, 4318, "groq",
                "openai/gpt-oss-120b", true));

        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.store").value("pgvector"))
                .andExpect(jsonPath("$.storeReachable").value(true))
                .andExpect(jsonPath("$.chunkCount").value(4318))
                .andExpect(jsonPath("$.llm.provider").value("groq"))
                .andExpect(jsonPath("$.llm.model").value("openai/gpt-oss-120b"))
                .andExpect(jsonPath("$.rerankerActive").value(true));
    }

    @Test
    void healthReportsADegradedStateInsteadOfFailing() throws Exception {
        when(systemStatus.status()).thenReturn(new SystemStatus(false, "pgvector", false, null, "mock", "mock",
                false));

        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.storeReachable").value(false))
                .andExpect(jsonPath("$.chunkCount").doesNotExist())
                .andExpect(jsonPath("$.rerankerActive").value(false));
    }

    @Test
    void sourcesListTheCorpus() throws Exception {
        when(catalog.sources()).thenReturn(List.of(
                new SourceSummary("clean-code.pdf", "Clean Code", "book", 900),
                new SourceSummary("style.html", "Google Java Style Guide", "style-guide", 120)));

        mvc.perform(get("/api/v1/sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].sourceId").value("clean-code.pdf"))
                .andExpect(jsonPath("$[0].title").value("Clean Code"))
                .andExpect(jsonPath("$[0].sourceType").value("book"))
                .andExpect(jsonPath("$[0].chunkCount").value(900))
                .andExpect(jsonPath("$[1].sourceType").value("style-guide"));
    }

    @Test
    void sourcesWithoutIndexIs503() throws Exception {
        when(catalog.sources()).thenThrow(new IndexNotAvailableException("Index introuvable : C:\\secret\\path"));

        mvc.perform(get("/api/v1/sources"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("L'index du corpus est absent ou illisible : lancer l'ingestion."));
    }

    @Test
    void unknownPathAndWrongMethodAreProblemDetails() throws Exception {
        mvc.perform(get("/api/v1/nothing")).andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/health"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
