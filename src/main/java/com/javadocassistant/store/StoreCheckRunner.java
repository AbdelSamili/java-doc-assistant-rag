package com.javadocassistant.store;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.evaluation.EvalDataset;
import com.javadocassistant.evaluation.EvalQuestion;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.retrieval.EmbeddingIndexLoader;
import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.retrieval.VectorSearchService;
import dev.langchain4j.model.embedding.EmbeddingModel;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Contrôle de cohérence avec le profil {@code store-check} : pour les premières questions du jeu d'évaluation,
 * la recherche vectorielle doit donner les mêmes chunks, dans le même ordre, avec l'index en mémoire et avec
 * PGVector ; puis une recherche plein texte simple vérifie la colonne {@code tsvector}.
 *
 * <pre>
 * mvn spring-boot:run -Dspring-boot.run.profiles=store-check
 * </pre>
 */
@Component
@Profile("store-check")
class StoreCheckRunner implements ApplicationRunner {

    static final int QUESTIONS = 5;
    static final int TOP_K = 5;
    static final String FULL_TEXT_QUERY = "immutable builder";
    private static final double SCORE_TOLERANCE = 1e-4;

    private final AssistantProperties properties;
    private final EmbeddingModel embeddingModel;
    private final PrintStream out = System.out;

    StoreCheckRunner(AssistantProperties properties, @Lazy EmbeddingModel embeddingModel) {
        this.properties = properties;
        this.embeddingModel = embeddingModel;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        var model = properties.embedding().model();
        var paths = IndexPaths.forEmbeddingsFile(Path.of(properties.index().path()));
        var memory = new VectorSearchService(() -> new EmbeddingIndexLoader().load(paths, model), embeddingModel,
                model, 0.0);
        var pgvector = new VectorSearchService(() -> PgVectorStoreFactory.openForSearch(properties.pgvector(), model),
                embeddingModel, model, 0.0);

        var questions = EvalDataset.load(Path.of(properties.evaluation().dataset())).questions().stream()
                .filter(question -> !question.offTopic())
                .limit(QUESTIONS)
                .toList();
        int identical = 0;
        for (EvalQuestion question : questions) {
            // Sans filtre de score : on compare les classements bruts.
            var fromMemory = memory.search(question.question(), TOP_K, -1.0);
            var fromPgvector = pgvector.search(question.question(), TOP_K, -1.0);
            boolean same = sameRanking(fromMemory, fromPgvector);
            identical += same ? 1 : 0;
            print(question, fromMemory, fromPgvector, same);
        }
        out.printf("%nCohérence : %d/%d questions avec le même top-%d en mémoire et dans PGVector%n",
                identical, questions.size(), TOP_K);

        var settings = properties.pgvector();
        var fullText = new FullTextSearch(PgVectorStoreFactory.dataSource(settings),
                PgVectorStoreFactory.schema(settings, model));
        var hits = fullText.search(FULL_TEXT_QUERY, TOP_K);
        out.printf("%nPlein texte (to_tsvector('english'), index GIN) : « %s » -> %d résultat(s)%n",
                FULL_TEXT_QUERY, hits.size());
        hits.forEach(hit -> out.printf("    rank %.4f  %s  %s%n", hit.rank(), hit.chunkId(), hit.source().citation()));

        if (identical != questions.size()) {
            throw new IllegalStateException("Écart entre la recherche en mémoire et PGVector (voir ci-dessus)");
        }
        if (hits.isEmpty()) {
            throw new IllegalStateException("La recherche plein texte ne renvoie rien");
        }
    }

    /** Mêmes ids dans le même ordre, et scores égaux à l'arrondi près (float en mémoire, double en SQL). */
    static boolean sameRanking(List<SearchResult> expected, List<SearchResult> actual) {
        if (expected.size() != actual.size()) {
            return false;
        }
        for (int i = 0; i < expected.size(); i++) {
            if (!expected.get(i).id().equals(actual.get(i).id())
                    || Math.abs(expected.get(i).score() - actual.get(i).score()) > SCORE_TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    private void print(EvalQuestion question, List<SearchResult> fromMemory, List<SearchResult> fromPgvector,
            boolean same) {
        out.printf("%n[%s] %s  %s%n", same ? "OK" : "ÉCART", question.id(), question.question());
        for (int i = 0; i < Math.max(fromMemory.size(), fromPgvector.size()); i++) {
            out.printf("  #%d  mémoire %-45s  pgvector %s%n", i + 1, describe(fromMemory, i), describe(fromPgvector, i));
        }
    }

    private static String describe(List<SearchResult> results, int index) {
        if (index >= results.size()) {
            return "-";
        }
        var result = results.get(index);
        return "%.4f %s".formatted(result.score(), result.id());
    }
}
