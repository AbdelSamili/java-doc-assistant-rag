package com.javadocassistant.evaluation;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.AssistantProperties.Experiment;
import com.javadocassistant.config.EmbeddingModelKind;
import com.javadocassistant.ingestion.CorpusLayout;
import com.javadocassistant.ingestion.IngestionService;
import com.javadocassistant.ingestion.index.IndexPaths;
import com.javadocassistant.retrieval.EmbeddingIndexLoader;
import com.javadocassistant.retrieval.VectorSearchService;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.HuggingFaceTokenCountEstimator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * pour chacun, construit (si besoin) l'index {@code data/index/<nom>/}, mesure sa taille et ses chunks,
 * l'évalue sur le jeu de questions, puis écrit les résultats détaillés et le tableau comparatif.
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

        var summaries = new ArrayList<ExperimentSummary>();
        for (Experiment experiment : selected) {
            log.info("=== Réglage {} : {}-{} mots, chevauchement {}, {} ===", experiment.name(),
                    experiment.chunkMinWords(), experiment.chunkMaxWords(), experiment.overlapRatio(),
                    experiment.model().displayName());
            var paths = IndexPaths.forEmbeddingsFile(indexRoot.resolve(experiment.name()).resolve("embeddings.json"));
            var model = models.computeIfAbsent(experiment.model(), EmbeddingModelKind::create);
            var buildTime = buildIndex(experiment, paths, model);
            var statistics = IndexStatistics.read(paths.chunks(), tokens, experiment.model().maxTokens());

            var search = new VectorSearchService(() -> new EmbeddingIndexLoader().load(paths, experiment.model()),
                    model, experiment.model(), 0.0);
            var result = new RetrievalEvaluator((question, k) -> search.search(question, k, -1.0)).evaluate(dataset);
            var summary = new ExperimentSummary(experiment, statistics, buildTime, Files.size(paths.embeddings()), result);
            writeDetails(outputDir.resolve(experiment.name()).resolve("results.json"), summary);
            summaries.add(summary);
            var total = result.total();
            log.info("Réglage {} : {} chunks, Hit@1 {} Hit@5 {} MRR {}", experiment.name(), statistics.chunks(),
                    total.hitAt1(), total.hitAt5(), total.mrr());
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

    /** Construit l'index s'il n'est pas à jour ; renvoie la durée de la dernière construction. */
    private Duration buildIndex(Experiment experiment, IndexPaths paths, EmbeddingModel model) throws IOException {
        var settings = properties.ingestion().withChunking(experiment.chunkMinWords(), experiment.chunkMaxWords(),
                experiment.overlapRatio());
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
