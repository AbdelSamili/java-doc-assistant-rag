package com.javadocassistant.service;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.StoreKind;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.store.PgVectorConnectionCheck;
import com.javadocassistant.store.PgVectorUnavailableException;
import java.util.Locale;

/** Résumé de l'état pour {@code GET /health} : stockage, index, fournisseur LLM, reranker. */
public class SystemStatusService {

    private final AssistantProperties properties;
    private final LlmClient llm;
    private final CorpusCatalog catalog;

    public SystemStatusService(AssistantProperties properties, LlmClient llm, CorpusCatalog catalog) {
        this.properties = properties;
        this.llm = llm;
        this.catalog = catalog;
    }

    public SystemStatus status() {
        boolean reachable = true;
        if (properties.store() == StoreKind.PGVECTOR) {
            try {
                PgVectorConnectionCheck.verify(properties.pgvector());
            } catch (PgVectorUnavailableException e) {
                reachable = false;
            }
        }
        Integer chunks;
        try {
            chunks = catalog.chunkCount();
        } catch (IndexNotAvailableException e) {
            chunks = null;
        }
        return new SystemStatus(reachable && chunks != null, properties.store().name().toLowerCase(Locale.ROOT),
                reachable, chunks, properties.llm().provider().name().toLowerCase(Locale.ROOT), llm.model(),
                properties.retrieval().rerank().enabled());
    }
}
