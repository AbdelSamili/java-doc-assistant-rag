package com.javadocassistant.api;

import com.javadocassistant.api.dto.SearchResponse;
import com.javadocassistant.service.PassageSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1")
@Tag(name = "Questions")
class SearchController {

    private final PassageSearchService search;

    SearchController(PassageSearchService search) {
        this.search = search;
    }

    @GetMapping("/search")
    @Operation(summary = "Passages trouvés pour une question, avec leurs scores, sans appel au LLM")
    SearchResponse search(
            @Parameter(description = "Question, de 3 à 500 caractères", example = "builder pattern")
            @RequestParam("q")
            @NotBlank(message = "la question ne doit pas être vide")
            @Size(min = 3, max = 500, message = "la question doit faire de 3 à 500 caractères") String q,
            @Parameter(description = "Nombre de passages, de 1 à 10 (5 par défaut)")
            @RequestParam(value = "k", required = false)
            @Min(value = 1, message = "k doit valoir au moins 1")
            @Max(value = 10, message = "k doit valoir au plus 10") Integer k) {
        return SearchResponse.from(search.find(q, k));
    }
}
