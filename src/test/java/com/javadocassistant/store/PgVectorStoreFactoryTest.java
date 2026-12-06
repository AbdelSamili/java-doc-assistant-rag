package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.config.AssistantProperties.Pgvector;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;

/** Le pool est créé sans se connecter : ces tests n'ont pas besoin de PostgreSQL. */
class PgVectorStoreFactoryTest {

    private static Pgvector settings(String database, String table) {
        return new Pgvector("localhost", 5999, database, "widget", "secret", table, 100, false, 500);
    }

    @Test
    void tablesOfTheSameDatabaseShareOnePool() {
        var main = PgVectorStoreFactory.dataSource(settings("factory_test", "java_chunks"));
        var experiment = PgVectorStoreFactory.dataSource(settings("factory_test", "java_chunks_exp_d1"));

        assertThat(main).isInstanceOf(HikariDataSource.class).isSameAs(experiment);
        assertThat(((HikariDataSource) main).getMaximumPoolSize()).isEqualTo(PgVectorStoreFactory.MAX_POOL_SIZE);
    }

    @Test
    void anotherDatabaseGetsItsOwnPool() {
        assertThat(PgVectorStoreFactory.dataSource(settings("factory_test_a", "java_chunks")))
                .isNotSameAs(PgVectorStoreFactory.dataSource(settings("factory_test_b", "java_chunks")));
    }

    @Test
    void startupCheckUsesAnUnpooledSourceAndAMissingPasswordIsStillExplained() {
        assertThat(PgVectorStoreFactory.unpooledDataSource(settings("factory_test", "java_chunks")))
                .isNotInstanceOf(HikariDataSource.class);
        var noPassword = new Pgvector("localhost", 5999, "factory_test_c", "widget", "", "java_chunks", 100, false, 500);
        assertThatThrownBy(() -> PgVectorStoreFactory.dataSource(noPassword))
                .isInstanceOf(PgVectorUnavailableException.class);
    }

    @Test
    void poolKeyDoesNotPrintThePassword() {
        assertThat(PgVectorStoreFactory.PoolKey.of(settings("factory_test", "t")).toString()).doesNotContain("secret");
    }
}
