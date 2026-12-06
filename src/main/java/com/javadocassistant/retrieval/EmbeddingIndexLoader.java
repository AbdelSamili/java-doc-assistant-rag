package com.javadocassistant.retrieval;

import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.ingestion.index.ManifestStore;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import java.nio.file.Files;

/**
 * Charge un index construit par l'ingestion et vérifie qu'il a été calculé avec le modèle
 * utilisé pour les questions (sinon les vecteurs ne sont pas comparables).
 */
public final class EmbeddingIndexLoader {

    public InMemoryEmbeddingStore<TextSegment> load(IndexPaths paths, EmbeddingModelKind model) {
        if (!Files.isRegularFile(paths.embeddings())) {
            throw new IllegalStateException("Index introuvable : " + paths.embeddings()
                    + ". Construisez-le avec : mvn spring-boot:run -Dspring-boot.run.profiles=ingest");
        }
        var manifest = new ManifestStore(paths.manifest()).load().orElseThrow(() -> new IllegalStateException(
                "Manifeste illisible ou absent : " + paths.manifest() + ". Reconstruisez l'index."));
        if (!manifest.embeddingModel().equals(model.displayName())) {
            throw new IllegalStateException("L'index " + paths.embeddings() + " a été construit avec "
                    + manifest.embeddingModel() + ", mais le modèle configuré est " + model.displayName()
                    + " (assistant.embedding.model). Reconstruisez l'index ou changez de modèle.");
        }
        return InMemoryEmbeddingStore.fromFile(paths.embeddings());
    }
}
