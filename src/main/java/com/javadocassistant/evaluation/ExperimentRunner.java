package com.javadocassistant.evaluation;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.AssistantProperties.Experiment;
import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.config.StoreKind;
import com.javadocassistant.ingestion.CorpusLayout;
import com.javadocassistant.ingestion.IngestionService;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.config.AssistantProperties.Refusal;
import com.javadocassistant.config.AssistantProperties.Retrieval;
import com.javadocassistant.retrieval.CrossEncoderReranker;
import com.javadocassistant.retrieval.EmbeddingIndexLoader;
import com.javadocassistant.retrieval.Reranker;
import com.javadocassistant.retrieval.RetrievalPipeline;
import com.javadocassistant.retrieval.TextSearch;
import com.javadocassistant.retrieval.VectorSearchService;
import com.javadocassistant.store.FullTextSearch;
import com.javadocassistant.store.PgVectorIndexLoader;
import com.javadocassistant.store.PgVectorStoreFactory;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.HuggingFaceTokenCountEstimator;
import dev.langchain4j.store.embedding.EmbeddingStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Compare les réglages de {@code assistant.experiments} avec le profil {@code experiment} :
 * pour chacun, construit (si besoin) l'index {@code data/index/<index>/}, mesure sa taille et ses chunks,
 * l'évalue sur le jeu de questions (avec la chaîne de recherche du réglage et la latence par question),
 * puis écrit les résultats détaillés et le tableau comparatif.
 *
 * <p>Avec {@code assistant.evaluation.store=pgvector}, chaque index est chargé dans sa propre table
 * {@code <table>_exp_<index>} (rechargée seulement si son manifeste change) ; la table principale
 * n'est pas touchée. La recherche hybride exige PGVector.
 *
 * <pre>
 * mvn spring-boot:run -Dspring-boot.run.profiles=experiment
 * mvn spring-boot:run -Dspring-boot.run.profiles=experiment "-Dspring-boot.run.arguments=--experiments=A,C"
 * </pre>
 */
@Component
@Profile("experiment")
class ExperimentRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ExperimentRunner.class);
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    private static final String BUILD_TIME_FILE = "build-seconds.txt";

    private final AssistantProperties properties;
    private final Map<EmbeddingModelKind, EmbeddingModel> models = new EnumMap<>(EmbeddingModelKind.class);
    private final Map<String, Duration> builtIndexes = new HashMap<>();
    private Reranker reranker;

    ExperimentRunner(AssistantProperties properties) {
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        var selected = selectedExperiments(args);
        if (selected.isEmpty()) {
            throw new IllegalStateException("Aucun réglage à comparer (assistant.experiments, option --experiments)");
        }
        var dataset = EvalDataset.load(Path.of(properties.evaluation().dataset()));
        var outputDir = Path.of(properties.evaluation().outputDir());
        var indexRoot = Path.of(properties.index().path()).toAbsolutePath().getParent();
        var tokens = new HuggingFaceTokenCountEstimator();

        checkSharedIndexes(selected);
        var store = properties.evaluation().store();
        var summaries = new ArrayList<ExperimentSummary>();
        for (Experiment experiment : selected) {
            log.info("=== Réglage {} : index {}, {}-{} mots, chevauchement {}, {}, style guide {} ===",
                    experiment.name(), experiment.index(), experiment.chunkMinWords(), experiment.chunkMaxWords(),
                    experiment.overlapRatio(), experiment.model().displayName(),
                    experiment.mergeStyleGuideSections() ? "fusionné" : "séparé");
            var paths = IndexPaths.forEmbeddingsFile(indexRoot.resolve(experiment.index()).resolve("embeddings.json"));
            var model = models.computeIfAbsent(experiment.model(), EmbeddingModelKind::create);
            var buildTime = buildIndex(experiment, paths, model);
            var statistics = IndexStatistics.read(paths.chunks(), tokens, experiment.model().maxTokens());

            var pipeline = pipeline(experiment, paths, model, store);
            log.info("Recherche : {} ({})", pipeline.describe(), store);
            var result = new RetrievalEvaluator((question, k) -> pipeline.search(question, k, -1.0),
                    properties.retrieval().minScore()).evaluate(dataset);
            var summary = new ExperimentSummary(experiment, statistics, buildTime, Files.size(paths.embeddings()),
                    store.name().toLowerCase(Locale.ROOT), pipeline.describe(), result);
            writeDetails(outputDir.resolve(experiment.name()).resolve("results.json"), summary);
            summaries.add(summary);
            var total = result.total();
            log.info("Réglage {} : {} chunks, Hit@1 {} Hit@5 {} MRR {}, {} ms en moyenne", experiment.name(),
                    statistics.chunks(), total.hitAt1(), total.hitAt5(), total.mrr(),
                    Math.round(result.latency().meanMillis()));
        }

        var comparison = outputDir.resolve("comparison.md");
        Files.createDirectories(outputDir);
        Files.writeString(comparison, new ComparisonReportWriter().format(summaries));
        log.info("Comparaison écrite dans {}", comparison.toAbsolutePath());
    }

    private List<Experiment> selectedExperiments(ApplicationArguments args) {
        if (!args.containsOption("experiments")) {
            return properties.experiments();
        }
        Set<String> names = args.getOptionValues("experiments").stream()
                .flatMap(value -> Arrays.stream(value.split(",")))
                .map(String::strip).collect(Collectors.toSet());
        return properties.experiments().stream().filter(experiment -> names.contains(experiment.name())).toList();
    }

    /** Des réglages qui partagent un index doivent le construire à l'identique, sinon il serait reconstruit à chaque fois. */
    static void checkSharedIndexes(List<Experiment> experiments) {
        var first = new HashMap<String, Experiment>();
        for (Experiment experiment : experiments) {
            var other = first.putIfAbsent(experiment.index(), experiment);
            if (other != null && !sameIndexInputs(other, experiment)) {
                throw new IllegalStateException("Les réglages " + other.name() + " et " + experiment.name()
                        + " partagent l'index " + experiment.index() + " avec des paramètres d'ingestion différents");
            }
        }
    }

    private static boolean sameIndexInputs(Experiment a, Experiment b) {
        return a.chunkMinWords() == b.chunkMinWords() && a.chunkMaxWords() == b.chunkMaxWords()
                && a.overlapRatio() == b.overlapRatio() && a.model() == b.model()
                && Objects.equals(a.mergeStyleGuideSections(), b.mergeStyleGuideSections());
    }

    /** Chaîne de recherche du réglage, sur l'index en mémoire ou sur sa table PGVector. */
    private RetrievalPipeline pipeline(Experiment experiment, IndexPaths paths, EmbeddingModel model, StoreKind store) {
        var kind = experiment.model();
        Supplier<EmbeddingStore<TextSegment>> storeLoader;
        TextSearch textSearch = null;
        switch (store) {
            case MEMORY -> {
                if (experiment.hybrid().enabled()) {
                    throw new IllegalStateException("Le réglage " + experiment.name() + " demande la recherche"
                            + " hybride : lancez l'expérience avec assistant.evaluation.store=pgvector");
                }
                storeLoader = () -> new EmbeddingIndexLoader().load(paths, kind);
            }
            case PGVECTOR -> {
                var settings = properties.pgvector().withTable(
                        properties.pgvector().table() + "_exp_" + experiment.index().toLowerCase(Locale.ROOT));
                var dataSource = PgVectorStoreFactory.dataSource(settings);
                var schema = PgVectorStoreFactory.schema(settings, kind);
                var load = new PgVectorIndexLoader(dataSource, schema, settings.batchSize()).load(paths, kind, false);
                log.info("Table {} : {} lignes, {}", schema.table(), load.rows(),
                        load.reloaded() ? "rechargée en " + load.duration().toSeconds() + " s" : "déjà à jour");
                storeLoader = () -> PgVectorStoreFactory.openForSearch(settings, kind);
                textSearch = new FullTextSearch(dataSource, schema);
            }
            default -> throw new IllegalStateException("Stockage inconnu : " + store);
        }
        var vectorSearch = new VectorSearchService(storeLoader, model, kind, 0.0);
        var settings = new Retrieval(RetrievalEvaluator.DEPTH, 0.0, experiment.hybrid(), experiment.diversity(),
                experiment.rerank(), Refusal.NEVER);
        return new RetrievalPipeline(vectorSearch, textSearch, experiment.rerank().enabled() ? reranker() : null,
                settings);
    }

    /** Cross-encoder chargé une seule fois, au premier réglage qui le demande. */
    private Reranker reranker() {
        if (reranker == null) {
            var settings = properties.reranker();
            reranker = CrossEncoderReranker.load(Path.of(settings.modelPath()), Path.of(settings.tokenizerPath()),
                    settings.maxLength());
        }
        return reranker;
    }

    /** Construit l'index s'il n'est pas à jour ; renvoie la durée de la dernière construction. */
    private Duration buildIndex(Experiment experiment, IndexPaths paths, EmbeddingModel model) throws IOException {
        var known = builtIndexes.get(experiment.index());
        if (known != null) {
            return known;
        }
        var duration = buildIndexOnce(experiment, paths, model);
        builtIndexes.put(experiment.index(), duration);
        return duration;
    }

    private Duration buildIndexOnce(Experiment experiment, IndexPaths paths, EmbeddingModel model) throws IOException {
        var settings = properties.ingestion()
                .withChunking(experiment.chunkMinWords(), experiment.chunkMaxWords(), experiment.overlapRatio())
                .withMergeStyleGuideSections(experiment.mergeStyleGuideSections());
        var report = new IngestionService(settings, CorpusLayout.from(properties), paths, experiment.model(), model).run();
        var timeFile = paths.manifest().resolveSibling(BUILD_TIME_FILE);
        if (report.rebuilt()) {
            Files.writeString(timeFile, Long.toString(report.total().toSeconds()));
            return report.total();
        }
        return Files.isRegularFile(timeFile)
                ? Duration.ofSeconds(Long.parseLong(Files.readString(timeFile).strip()))
                : Duration.ZERO;
    }

    private static void writeDetails(Path file, ExperimentSummary summary) throws IOException {
        var details = new LinkedHashMap<String, Object>();
        details.put("experiment", summary.experiment());
        details.put("statistics", summary.statistics());
        details.put("buildSeconds", summary.buildTime().toSeconds());
        details.put("indexBytes", summary.indexBytes());
        details.put("store", summary.store());
        details.put("pipeline", summary.pipeline());
        details.put("latency", summary.result().latency());
        details.put("total", summary.result().total());
        details.put("paraphrasedVersusOthers", summary.result().paraphrasedVersusOthers());
        details.put("byCategory", summary.result().byCategory());
        details.put("bySourceType", summary.result().bySourceType());
        details.put("bySource", summary.result().bySource());
        details.put("questions", summary.result().outcomes());
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, JSON.writeValueAsString(details));
    }
}
