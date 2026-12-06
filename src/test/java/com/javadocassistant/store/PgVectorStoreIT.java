package com.javadocassistant.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.retrieval.VectorSearchService;
import com.pgvector.PGvector;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Test d'intégration sur un vrai PostgreSQL + pgvector (Testcontainers). Ignoré, sans échec, si Docker
 * n'est pas lancé. Données : petit index factice ({@link FakeIndex}), aucun extrait de livre.
 */
@Testcontainers(disabledWithoutDocker = true)
class PgVectorStoreIT {

    private static final Instant BUILT = Instant.parse("2026-12-06T10:00:00.227199200Z"); // nanosecondes, comme le manifeste

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

    @TempDir
    private Path directory;

    private AssistantProperties.Pgvector settings;
    private PgVectorSchema schema;
    private PgVectorIndexLoader loader;

    @BeforeEach
    void connect() {
        // Lots de 3 pour 4 chunks : deux lots, le dernier incomplet.
        settings = new AssistantProperties.Pgvector(POSTGRES.getHost(), POSTGRES.getFirstMappedPort(),
                POSTGRES.getDatabaseName(), POSTGRES.getUsername(), POSTGRES.getPassword(), "test_chunks", 100,
                false, 3);
        schema = PgVectorStoreFactory.schema(settings, FakeIndex.MODEL);
        var dataSource = PgVectorStoreFactory.dataSource(settings);
        schema.drop(dataSource);
        loader = new PgVectorIndexLoader(dataSource, schema, settings.batchSize());
    }

    @Test
    void vectorSearchGivesTheSameRankingAsTheInMemoryIndex() throws Exception {
        var paths = FakeIndex.write(directory, BUILT);
        assertThat(loader.load(paths, FakeIndex.MODEL, false).rows()).isEqualTo(4);

        var memory = new VectorSearchService(FakeIndex::store, FakeIndex.axisModel(), FakeIndex.MODEL, 0.0);
        var pgvector = new VectorSearchService(() -> PgVectorStoreFactory.openForSearch(settings, FakeIndex.MODEL),
                FakeIndex.axisModel(), FakeIndex.MODEL, 0.0);
        for (String query : List.of("x", "y", "z", "diagonal")) {
            var expected = memory.search(query, 4, -1.0);
            var actual = pgvector.search(query, 4, -1.0);
            assertThat(actual).extracting(SearchResult::id)
                    .as(query).containsExactlyElementsOf(expected.stream().map(SearchResult::id).toList());
            assertThat(StoreCheckRunner.sameRanking(expected, actual)).as(query).isTrue();
        }
    }

    @Test
    void hnswIndexServesNearestNeighbourQueriesAndTheStoreAppliesTheMinimumScore() throws Exception {
        loader.load(FakeIndex.write(directory, BUILT), FakeIndex.MODEL, false);
        var vector = new PGvector(FakeIndex.vector(1, 0, 0)).getValue();
        // Table minuscule : on interdit le parcours complet pour vérifier que l'index peut servir la requête
        // (sur une petite table, PostgreSQL préfère à raison un parcours exact, plus rapide).
        try (var connection = PgVectorStoreFactory.dataSource(settings).getConnection();
                var setting = connection.createStatement();
                var statement = connection.prepareStatement("EXPLAIN (COSTS OFF) SELECT chunk_id FROM "
                        + schema.table() + " ORDER BY embedding <=> CAST(? AS vector) LIMIT 5")) {
            setting.execute("SET enable_seqscan = off");
            statement.setString(1, vector);
            var plan = new StringBuilder();
            try (var rs = statement.executeQuery()) {
                while (rs.next()) {
                    plan.append(rs.getString(1)).append('\n');
                }
            }
            assertThat(plan).contains("Index Scan using test_chunks_embedding_hnsw");
        }

        var pgvector = new VectorSearchService(() -> PgVectorStoreFactory.openForSearch(settings, FakeIndex.MODEL),
                FakeIndex.axisModel(), FakeIndex.MODEL, 0.0);
        assertThat(pgvector.search("x", 4, 0.9)).extracting(SearchResult::id).containsExactly("widgets.pdf#0");
    }

    @Test
    void metadataColumnsAreReadBackForCitations() throws Exception {
        loader.load(FakeIndex.write(directory, BUILT), FakeIndex.MODEL, false);
        var pgvector = new VectorSearchService(() -> PgVectorStoreFactory.openForSearch(settings, FakeIndex.MODEL),
                FakeIndex.axisModel(), FakeIndex.MODEL, 0.0);

        var book = pgvector.search("x", 1).getFirst();
        assertThat(book.id()).isEqualTo("widgets.pdf#0");
        assertThat(book.source().citation()).isEqualTo("The Widget Book › 2 Widgets › Item 1: Build widgets, p. 10-12");

        var doc = pgvector.search("z", 1).getFirst().source();
        assertThat(doc.sourceType()).isEqualTo("official-doc");
        assertThat(doc.url()).isEqualTo("https://dev.java/learn/gadgets/#creating");
        assertThat(doc.pageStart()).isNull();
    }

    @Test
    void fullTextSearchUsesEnglishStemming() throws Exception {
        loader.load(FakeIndex.write(directory, BUILT), FakeIndex.MODEL, false);
        var fullText = new FullTextSearch(PgVectorStoreFactory.dataSource(settings), schema);

        assertThat(fullText.search("builder", 5)).extracting(FullTextSearch.Hit::chunkId)
                .containsExactly("widgets.pdf#0");
        assertThat(fullText.search("immutable", 5)).extracting(FullTextSearch.Hit::chunkId)
                .containsExactlyInAnyOrder("widgets.pdf#0", "gadgets.md#0");
        assertThat(fullText.search("zebra", 5)).isEmpty();
        assertThat(fullText.search("record", 5).getFirst().source().citation())
                .isEqualTo("Gadgets › Basics › Creating gadgets (https://dev.java/learn/gadgets/#creating)");
    }

    @Test
    void fullTextSearchMatchesAnyWordAndReturnsTextAndEmbedding() throws Exception {
        loader.load(FakeIndex.write(directory, BUILT), FakeIndex.MODEL, false);
        var fullText = new FullTextSearch(PgVectorStoreFactory.dataSource(settings), schema);

        // OU : un passage qui n'a qu'une partie des mots est trouvé ; celui qui les a tous passe devant.
        var hits = fullText.search("How do immutable builders work with zebras?", 5);
        assertThat(hits).extracting(FullTextSearch.Hit::chunkId).containsExactly("widgets.pdf#0", "gadgets.md#0");
        assertThat(hits.getFirst().text()).startsWith("Builders help");
        assertThat(hits.getFirst().embedding().vector()).startsWith(1f, 0.05f, 0f);
        assertThat(fullText.candidates("records", 5)).extracting(com.javadocassistant.retrieval.Candidate::id)
                .containsExactly("gadgets.md#0");
        // Les titres de chapitre et de section sont indexés : « widgets » n'apparaît que dans le chapitre.
        assertThat(fullText.search("widgets", 5)).extracting(FullTextSearch.Hit::chunkId)
                .containsExactlyInAnyOrder("widgets.pdf#0", "widgets.pdf#1");
    }

    @Test
    void reloadsATableBuiltWithAnOlderStructure() throws Exception {
        var paths = FakeIndex.write(directory, BUILT);
        loader.load(paths, FakeIndex.MODEL, false);
        var dataSource = PgVectorStoreFactory.dataSource(settings);
        try (var connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("COMMENT ON TABLE " + schema.table() + " IS 'old structure'");
        }

        assertThat(schema.hasCurrentVersion(dataSource)).isFalse();
        assertThat(loader.load(paths, FakeIndex.MODEL, false).reloaded()).isTrue();
        assertThat(schema.hasCurrentVersion(dataSource)).isTrue();
    }

    @Test
    void reloadsOnlyWhenAskedOrWhenTheIndexChanged() throws Exception {
        var paths = FakeIndex.write(directory, BUILT);
        assertThat(loader.load(paths, FakeIndex.MODEL, false).reloaded()).isTrue();
        assertThat(loader.load(paths, FakeIndex.MODEL, false).reloaded()).isFalse();
        assertThat(loader.load(paths, FakeIndex.MODEL, true).reloaded()).isTrue();

        FakeIndex.write(directory, BUILT.plusSeconds(60));
        var reload = loader.load(paths, FakeIndex.MODEL, false);
        assertThat(reload.reloaded()).isTrue();
        assertThat(reload.rows()).isEqualTo(4);
        assertThat(new LoadedIndexInfoRepository(PgVectorStoreFactory.dataSource(settings), schema).rowCount())
                .isEqualTo(4);
    }

    @Test
    void searchRefusesAnEmptyTable() {
        assertThatThrownBy(() -> PgVectorStoreFactory.openForSearch(settings, FakeIndex.MODEL))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("absente ou vide");
    }
}
