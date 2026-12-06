package com.javadocassistant.retrieval;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.AssistantProperties.Hybrid;
import com.javadocassistant.config.AssistantProperties.Retrieval;
import com.javadocassistant.config.StoreKind;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.store.FullTextSearch;
import com.javadocassistant.store.PgVectorStoreFactory;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import java.nio.file.Path;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * Recherche sur le stockage choisi par {@code assistant.store} (index JSON en mémoire ou PGVector), avec
 * les étapes de {@code assistant.retrieval} (hybride, dédoublonnage, MMR).
 */
@Configuration
class RetrievalConfig {

    private static final Logger log = LoggerFactory.getLogger(RetrievalConfig.class);

    @Bean
    @Lazy
    VectorSearchService vectorSearchService(AssistantProperties properties, @Lazy EmbeddingModel embeddingModel) {
        var model = properties.embedding().model();
        Supplier<EmbeddingStore<TextSegment>> storeLoader = switch (properties.store()) {
            case MEMORY -> {
                var paths = IndexPaths.forEmbeddingsFile(Path.of(properties.index().path()));
                yield () -> new EmbeddingIndexLoader().load(paths, model);
            }
            case PGVECTOR -> () -> PgVectorStoreFactory.openForSearch(properties.pgvector(), model);
        };
        return new VectorSearchService(storeLoader, embeddingModel, model, properties.retrieval().minScore());
    }

    @Bean
    @Lazy
    RetrievalPipeline retrievalPipeline(AssistantProperties properties, VectorSearchService vectorSearchService) {
        var retrieval = properties.retrieval();
        TextSearch textSearch = null;
        if (properties.store() == StoreKind.PGVECTOR) {
            var settings = properties.pgvector();
            textSearch = new FullTextSearch(PgVectorStoreFactory.dataSource(settings),
                    PgVectorStoreFactory.schema(settings, properties.embedding().model()));
        } else if (retrieval.hybrid().enabled()) {
            log.warn("Recherche hybride désactivée : le stockage en mémoire n'a pas de recherche plein texte"
                    + " (assistant.store=pgvector pour l'activer)");
            var hybrid = retrieval.hybrid();
            retrieval = new Retrieval(retrieval.defaultK(), retrieval.minScore(),
                    new Hybrid(false, hybrid.vectorCandidates(), hybrid.textCandidates(), hybrid.rrfK()),
                    retrieval.diversity(), retrieval.rerank(), retrieval.refusal());
        }
        Reranker reranker = retrieval.rerank().enabled() ? loadReranker(properties.reranker()) : null;
        var pipeline = new RetrievalPipeline(vectorSearchService, textSearch, reranker, retrieval);
        log.info("Chaîne de recherche : {} ; {}", pipeline.describe(), pipeline.describeRefusal());
        return pipeline;
    }

    static CrossEncoderReranker loadReranker(AssistantProperties.Reranker settings) {
        return CrossEncoderReranker.load(Path.of(settings.modelPath()), Path.of(settings.tokenizerPath()),
                settings.maxLength());
    }
}
