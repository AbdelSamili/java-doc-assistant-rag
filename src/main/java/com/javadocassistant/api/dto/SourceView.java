package com.javadocassistant.api.dto;

import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.service.ExcerptPolicy;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Source d'un passage. Jamais le texte complet d'un chunk : un court extrait pour un livre, l'URL pour dev.java
 * et le style guide.
 */
public record SourceView(
        @Schema(description = "Numéro [n] du passage dans la réponse (rang pour /search)") int number,
        @Schema(description = "book, official-doc ou style-guide") String sourceType,
        String title,
        String chapter,
        String section,
        @Schema(description = "Page imprimée de début (livres)", nullable = true) String pageStart,
        @Schema(description = "Page imprimée de fin (livres)", nullable = true) String pageEnd,
        @Schema(description = "Adresse de la page (dev.java, style guide)", nullable = true) String url,
        @Schema(description = "Citation lisible : titre › chapitre › section, pages ou URL") String citation,
        @Schema(description = "Similarité cosinus avec la question") double score,
        @Schema(description = "Score du reranker (logit), absent si le reranker n'est pas actif", nullable = true)
        Double rerankScore,
        @Schema(description = "Extrait de 250 caractères au plus, livres seulement", nullable = true)
        String excerpt) {

    public static SourceView from(int number, SearchResult result) {
        var source = result.source();
        return new SourceView(number, source.sourceType(), source.title(), source.chapter(), source.section(),
                source.pageStart(), source.pageEnd(), source.url(), source.citation(), result.score(),
                result.hasRerankScore() ? result.rerankScore() : null,
                ExcerptPolicy.excerpt(source.sourceType(), result.text()));
    }
}
