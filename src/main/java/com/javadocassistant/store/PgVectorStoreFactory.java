package com.javadocassistant.store;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.EmbeddingModelKind;
import dev.langchain4j.store.embedding.pgvector.DefaultMetadataStorageConfig;
import dev.langchain4j.store.embedding.pgvector.MetadataStorageMode;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;

/** Connexion PostgreSQL et {@link PgVectorEmbeddingStore} branché sur les tables de {@link PgVectorSchema}. */
public final class PgVectorStoreFactory {

    /** Délai de connexion : une base arrêtée doit être signalée vite, pas après le délai par défaut. */
    static final int CONNECT_TIMEOUT_SECONDS = 5;

    private PgVectorStoreFactory() {
    }

    /**
     * Source de connexions simple (une connexion par opération : le chargement et la recherche en console
     * n'ont pas besoin de pool). {@code hnsw.ef_search} est fixé pour chaque session.
     */
    public static DataSource dataSource(AssistantProperties.Pgvector settings) {
        if (settings.password() == null || settings.password().isBlank()) {
            throw new PgVectorUnavailableException(PgVectorUnavailableException.Reason.MISSING_PASSWORD,
                    PgVectorConnectionCheck.target(settings), "définissez POSTGRES_PASSWORD (fichier .env copié"
                    + " de .env.example, ou set POSTGRES_PASSWORD=... dans cmd)", null);
        }
        var source = new PGSimpleDataSource();
        source.setServerNames(new String[] {settings.host()});
        source.setPortNumbers(new int[] {settings.port()});
        source.setDatabaseName(settings.database());
        source.setUser(settings.user());
        source.setPassword(settings.password());
        source.setApplicationName("java-doc-assistant");
        source.setOptions("-c hnsw.ef_search=" + settings.efSearch());
        source.setConnectTimeout(CONNECT_TIMEOUT_SECONDS);
        source.setLoginTimeout(CONNECT_TIMEOUT_SECONDS);
        return source;
    }

    public static PgVectorSchema schema(AssistantProperties.Pgvector settings, EmbeddingModelKind model) {
        return new PgVectorSchema(settings.table(), model.dimension());
    }

    /**
     * Store LangChain4j sur une table déjà créée par {@link PgVectorSchema} : il ne crée ni table, ni index,
     * ni extension ; chaque métadonnée a sa colonne.
     */
    public static PgVectorEmbeddingStore embeddingStore(DataSource dataSource, PgVectorSchema schema) {
        var metadataConfig = DefaultMetadataStorageConfig.builder()
                .storageMode(MetadataStorageMode.COLUMN_PER_KEY)
                .columnDefinitions(schema.metadataColumnDefinitions())
                .build();
        return PgVectorEmbeddingStore.datasourceBuilder()
                .datasource(dataSource)
                .table(schema.table())
                .dimension(schema.dimension())
                .createTable(false)
                .useIndex(false)
                .dropTableFirst(false)
                .skipCreateVectorExtension(true)
                .metadataStorageConfig(metadataConfig)
                .build();
    }

    /**
     * Store prêt pour la recherche : refuse une table vide ou chargée avec un autre modèle d'embedding
     * (les vecteurs ne seraient pas comparables).
     */
    public static PgVectorEmbeddingStore openForSearch(AssistantProperties.Pgvector settings,
            EmbeddingModelKind model) {
        var dataSource = dataSource(settings);
        var schema = schema(settings, model);
        var info = new LoadedIndexInfoRepository(dataSource, schema).read().orElseThrow(() ->
                new IllegalStateException("La table PGVector " + schema.table() + " est absente ou vide. Chargez-la"
                        + " avec : mvn spring-boot:run -Dspring-boot.run.profiles=ingest"
                        + " \"-Dspring-boot.run.arguments=--assistant.store=pgvector\""));
        if (!info.embeddingModel().equals(model.displayName())) {
            throw new IllegalStateException("La table " + schema.table() + " a été chargée avec "
                    + info.embeddingModel() + ", mais le modèle configuré est " + model.displayName()
                    + ". Rechargez-la (--assistant.pgvector.reload=true) ou changez de modèle.");
        }
        return embeddingStore(dataSource, schema);
    }
}
