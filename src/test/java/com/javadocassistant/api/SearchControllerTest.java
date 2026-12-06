package com.javadocassistant.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.javadocassistant.service.FoundPassages;
import com.javadocassistant.service.IndexNotAvailableException;
import com.javadocassistant.service.PassageSearchService;
import com.javadocassistant.store.PgVectorUnavailableException;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SearchController.class)
@Import(ApiTestConfig.class)
class SearchControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PassageSearchService search;

    @Test
    void returnsPassagesWithScoresAndNoFullBookText() throws Exception {
        when(search.find("builder pattern", 3)).thenReturn(new FoundPassages("builder pattern", 3,
                ApiTestData.passages(), 42));

        var body = mvc.perform(get("/api/v1/search").param("q", "builder pattern").param("k", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.query").value("builder pattern"))
                .andExpect(jsonPath("$.k").value(3))
                .andExpect(jsonPath("$.searchMs").value(42))
                .andExpect(jsonPath("$.passages.length()").value(3))
                .andExpect(jsonPath("$.passages[0].number").value(1))
                .andExpect(jsonPath("$.passages[0].score").value(0.8))
                .andExpect(jsonPath("$.passages[0].rerankScore").doesNotExist())
                .andExpect(jsonPath("$.passages[0].excerpt").isString())
                .andExpect(jsonPath("$.passages[1].rerankScore").value(1.1))
                .andExpect(jsonPath("$.passages[1].url").value("https://dev.java/learn/gadgets/#creating"))
                .andExpect(jsonPath("$.passages[1].excerpt").doesNotExist())
                .andExpect(jsonPath("$.passages[2].url").value("https://example.org/style#limit"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(ApiTestData.LONG_BOOK_TEXT.strip());
    }

    @Test
    void kIsOptional() throws Exception {
        when(search.find("builder", null)).thenReturn(new FoundPassages("builder", 5, List.of(), 1));

        mvc.perform(get("/api/v1/search").param("q", "builder"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passages").isEmpty());

        verify(search).find("builder", null);
    }

    @ParameterizedTest
    @CsvSource(value = {"q,ab,", "q,,", "q,'   ',", "q,builder,0", "q,builder,11", "q,builder,abc"})
    void rejectsInvalidParameters(String name, String q, String k) throws Exception {
        var request = get("/api/v1/search").param(name, q == null ? "" : q);
        if (k != null && !k.isEmpty()) {
            request.param("k", k);
        }

        mvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors").isNotEmpty());
    }

    @Test
    void rejectsAMissingQuery() throws Exception {
        mvc.perform(get("/api/v1/search"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0]").value("q : paramètre obligatoire"));
    }

    @Test
    void rejectsAQueryOfMoreThan500Characters() throws Exception {
        mvc.perform(get("/api/v1/search").param("q", "a".repeat(501))).andExpect(status().isBadRequest());
    }

    @Test
    void unreachableVectorStoreIs503() throws Exception {
        when(search.find(any(), any())).thenThrow(new PgVectorUnavailableException(
                PgVectorUnavailableException.Reason.UNREACHABLE, "javadoc@localhost:5432/javadoc", "refused",
                new SQLException("refused")));

        mvc.perform(get("/api/v1/search").param("q", "builder"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("urn:javadocassistant:problem:vector-store-unavailable"));
    }

    @Test
    void missingIndexIs503() throws Exception {
        when(search.find(any(), any())).thenThrow(new IndexNotAvailableException("Index introuvable"));

        mvc.perform(get("/api/v1/search").param("q", "builder"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("urn:javadocassistant:problem:index-unavailable"));
    }

    @Test
    void searchIsNotRateLimited() throws Exception {
        when(search.find(any(), any())).thenReturn(new FoundPassages("builder", 5, List.of(), 1));

        for (int i = 0; i < 15; i++) {
            mvc.perform(get("/api/v1/search").param("q", "builder")).andExpect(status().isOk());
        }
    }
}
