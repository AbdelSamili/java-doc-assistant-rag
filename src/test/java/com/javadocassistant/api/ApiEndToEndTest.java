package com.javadocassistant.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Bout en bout : vrai contexte Spring, stockage en mémoire (profil test), LLM mock, vraie recherche sur l'index
 * construit dans {@code data/index} (jamais versionné : le test est ignoré s'il n'existe pas). Aucun appel à
 * Gemini ni Groq.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiEndToEndTest {

    private static final int MAX_EXCERPT = 250;

    @Autowired
    private MockMvc mvc;

    @BeforeAll
    static void requireTheBuiltIndex() {
        assumeTrue(Files.isRegularFile(Path.of("data/index/embeddings.json"))
                        && Files.isRegularFile(Path.of("data/index/chunks.jsonl")),
                "index absent : lancer l'ingestion (profil ingest)");
    }

    @Test
    void healthDescribesTheRunningApplication() throws Exception {
        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.store").value("memory"))
                .andExpect(jsonPath("$.chunkCount").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.llm.provider").value("mock"))
                .andExpect(jsonPath("$.llm.model").value("mock"))
                .andExpect(jsonPath("$.rerankerActive").value(false));
    }

    @Test
    void sourcesAddUpToTheChunkCountOfHealth() throws Exception {
        var health = mvc.perform(get("/api/v1/health")).andReturn().getResponse().getContentAsString();
        var sources = mvc.perform(get("/api/v1/sources")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").isString()).andReturn().getResponse().getContentAsString();

        List<Integer> counts = JsonPath.read(sources, "$[*].chunkCount");
        assertThat(counts).isNotEmpty().allMatch(count -> count > 0);
        assertThat(counts.stream().mapToInt(Integer::intValue).sum())
                .isEqualTo(JsonPath.<Integer>read(health, "$.chunkCount"));
    }

    @Test
    void searchReturnsScoredPassagesWithoutTheirFullText() throws Exception {
        var body = mvc.perform(get("/api/v1/search").param("q", "How do I use a builder?").param("k", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passages.length()").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.greaterThan(0), org.hamcrest.Matchers.lessThanOrEqualTo(3))))
                .andExpect(jsonPath("$.passages[0].score").isNumber())
                .andReturn().getResponse().getContentAsString();

        assertNoFullText(body, "$.passages");
    }

    @Test
    void askAnswersInFivePartsWithCitedSourcesAndNoFullText() throws Exception {
        var body = mvc.perform(post("/api/v1/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How do I use a builder?\",\"k\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANSWERED"))
                .andExpect(jsonPath("$.answer.explanation").isNotEmpty())
                .andExpect(jsonPath("$.answer.pitfalls").isArray())
                .andExpect(jsonPath("$.sources").isNotEmpty())
                .andExpect(jsonPath("$.sources[0].title").isString())
                .andExpect(jsonPath("$.model").value("mock"))
                .andExpect(jsonPath("$.timings.searchMs").isNumber())
                .andExpect(jsonPath("$.usage.llmCalls").value(1))
                .andReturn().getResponse().getContentAsString();

        assertNoFullText(body, "$.sources");
    }

    @Test
    void invalidQuestionIsRejected() throws Exception {
        mvc.perform(post("/api/v1/ask").contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"ab\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Requête invalide"));
    }

    @Test
    void swaggerDocumentationIsServed() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/ask']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/search']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/sources']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/health']").exists());
    }

    /** Aucun champ « text », et chaque extrait tient dans la limite ; web : l'extrait est absent. */
    private static void assertNoFullText(String body, String listPath) {
        assertThat(body).doesNotContain("\"text\"");
        List<String> excerpts = JsonPath.read(body, listPath + "[*].excerpt");
        assertThat(excerpts).allSatisfy(excerpt -> assertThat(excerpt).hasSizeLessThanOrEqualTo(MAX_EXCERPT));
        List<String> types = JsonPath.read(body, listPath + "[*].sourceType");
        List<String> urls = JsonPath.read(body, listPath + "[*].url");
        for (int i = 0; i < types.size(); i++) {
            if (!"book".equals(types.get(i))) {
                assertThat(urls.get(i)).as("URL de la source %d", i).isNotBlank();
            }
        }
    }
}
