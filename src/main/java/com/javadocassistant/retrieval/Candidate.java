package com.javadocassistant.retrieval;

import dev.langchain4j.data.embedding.Embedding;
import java.util.Objects;

/**
 * Passage candidat, venant de la recherche vectorielle ou plein texte, avant fusion et reclassement.
 * Son embedding sert au calcul du cosinus avec la question et de la diversité (MMR).
 *
 * @param id identifiant lisible du chunk ({@code chunk_id}), commun aux deux recherches
 */
public record Candidate(String id, String text, SourceReference source, Embedding embedding) {

    public Candidate {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(embedding, "embedding");
    }

    /** Clé de section : deux passages de même clé viennent de la même section d'une même source. */
    public String sectionKey() {
        return source.sourceId() + "|" + source.chapter() + "|" + source.section();
    }
}
