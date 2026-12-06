package com.javadocassistant.api.dto;

import com.javadocassistant.service.FoundPassages;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.stream.IntStream;

/** Passages trouvés par la recherche seule, sans appel au LLM. */
public record SearchResponse(
        String query,
        int k,
        @Schema(description = "Vide si la question est refusée (meilleur score sous le seuil)")
        List<SourceView> passages,
        long searchMs) {

    public static SearchResponse from(FoundPassages found) {
        var views = IntStream.range(0, found.passages().size())
                .mapToObj(i -> SourceView.from(i + 1, found.passages().get(i)))
                .toList();
        return new SearchResponse(found.query(), found.k(), views, found.searchMillis());
    }
}
