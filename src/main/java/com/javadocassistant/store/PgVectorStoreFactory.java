package com.javadocassistant.store;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.EmbeddingModelKind;
import dev.langchain4j.store.embedding.pgvector.DefaultMetadataStorageConfig;
import dev.langchain4j.store.embedding.pgvector.MetadataStorageMode;
import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;

/** Connexion PostgreSQL et {@link PgVectorEmbeddingStore} branché sur les tables de {@link PgVectorSchema}. */
public final class PgVectorStoreFactory {

    /** Délai de connexion : une base arrêtée doit être signalée vite, pas après le délai par défaut. */
    static final int CONNECT_TIMEOUT_SECONDS = 5;

    private PgVectorStoreFactory() {
    }

    /** Taille du pool : la recherche fait une ou deux requêtes à la fois, le chargement une seule. */
    static final int MAX_POOL_SIZE = 4;

    private static final Map<PoolKey, HikariDataSource> POOLS = new ConcurrentHashMap<>();

    /**
     * Pool de connexions (HikariCP), partagé par toutes les tables d'une même base : la recherche vectorielle,
     * le plein texte, le chargeur et les tables d'expérience réutilisent les mêmes connexions. Sans pool,
     * chaque requête ouvrait une connexion, ce qui pesait sur la latence mesurée. Aucune connexion n'est
     * ouverte à la création du pool.
     */
    public static DataSource dataSource(AssistantProperties.Pgvector settings) {
        var key = PoolKey.of(settings);
        return POOLS.computeIfAbsent(key, ignored -> newPool(settings));
    }

    private static HikariDataSource newPool(AssistantProperties.Pgvector settings) {
        var config = new HikariConfig();
        config.setDataSource(unpooledDataSource(settings));
        config.setPoolName("pgvector-" + settings.database());
        config.setMaximumPoolSize(MAX_POOL_SIZE);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(CONNECT_TIMEOUT_SECONDS * 1000L);
        config.setInitializationFailTimeout(-1);
        return new HikariDataSource(config);
    }

    /** Ce qui distingue deux bases : la table n'en fait pas partie (une table = une requête, pas une connexion). */
    record PoolKey(String host, int port, String database, String user, String password, int efSearch) {

        static PoolKey of(AssistantProperties.Pgvector settings) {
            return new PoolKey(settings.host(), settings.port(), settings.database(), settings.user(),
                    settings.password(), settings.efSearch());
        }

        @Override
        public String toString() {
            return "PoolKey[" + user + "@" + host + ":" + port + "/" + database + ", efSearch=" + efSearch + "]";
        }
    }

    /**
     * Source de connexions sans pool (une connexion par opération), pour le contrôle de démarrage : l'erreur
     * PostgreSQL d'origine (SQLSTATE) remonte telle quelle. {@code hnsw.ef_search} est fixé pour chaque session.
     */
    public static DataSource unpooledDataSource(AssistantProperties.Pgvector settings) {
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
