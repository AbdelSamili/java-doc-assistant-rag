package com.javadocassistant.evaluation.answers;

import com.javadocassistant.config.AssistantProperties;
import com.javadocassistant.config.LlmProvider;
import com.javadocassistant.evaluation.EvalDataset;
import com.javadocassistant.evaluation.EvalQuestion;
import com.javadocassistant.generation.AnswerCache;
import com.javadocassistant.generation.LlmClient;
import com.javadocassistant.retrieval.RetrievalPipeline;
import com.javadocassistant.service.AnswerService;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Évaluation de bout en bout des réponses, profil {@code evaluate-answers}.
 *
 * <p>Sans option : estimation du coût seulement (recherche et prompts, <b>aucun appel au LLM</b>).
 * {@code --execute} pose les questions au LLM configuré ({@code LLM_PROVIDER}), avec le cache et une pause entre
 * deux appels réels. {@code --questions=jbg-01,off-08} limite le run à quelques questions.
 * {@code --export-ragas=<run1>,<run2>} exporte les réponses de runs déjà faits ({@code data/eval/<run>/}, le dernier
 * l'emporte) pour l'outil RAGAS ({@code eval/ragas/}) : recherche seule, <b>aucun appel au LLM</b>.
 *
 * <pre>
 * mvn spring-boot:run -Dspring-boot.run.profiles=evaluate-answers
 * mvn spring-boot:run -Dspring-boot.run.profiles=evaluate-answers "-Dspring-boot.run.arguments=--execute"
 * </pre>
 */
@Component
@Profile("evaluate-answers")
class AnswerEvaluationRunner implements ApplicationRunner {

    static final String EXECUTE = "execute";
    static final String QUESTIONS = "questions";
    static final String EXPORT_RAGAS = "export-ragas";

    private static final Logger log = LoggerFactory.getLogger(AnswerEvaluationRunner.class);
    private static final DateTimeFormatter RUN_NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final AssistantProperties properties;
    private final RetrievalPipeline pipeline;
    private final AnswerService answerService;
    private final LlmClient llm;

    AnswerEvaluationRunner(AssistantProperties properties, RetrievalPipeline pipeline, AnswerService answerService,
            LlmClient llm) {
        this.properties = properties;
        this.pipeline = pipeline;
        this.answerService = answerService;
        this.llm = llm;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        var dataset = EvalDataset.load(Path.of(properties.evaluation().dataset()));
        if (args.containsOption(EXPORT_RAGAS)) {
            exportRagas(dataset.questions(), args.getOptionValues(EXPORT_RAGAS));
            return;
        }
        var questions = select(dataset.questions(), args);
        var settings = properties.evaluation().answers();
        var generation = properties.generation();
        Optional<AnswerCache> cache = generation.cache().enabled() && llm.usesQuota()
                ? Optional.of(new AnswerCache(Path.of(generation.cache().dir())))
                : Optional.empty();
        var evaluation = new AnswerEvaluation(pipeline::search, answerService, llm, cache, generation.passages(),
                maxOutputTokens(), settings.pause(), duration -> Thread.sleep(duration),
                new AnswerEvaluator(new JavaSnippetCompiler()));

        var estimate = evaluation.estimate(questions);
        System.out.println(estimate.describe(llm.model()));
        if (!args.containsOption(EXECUTE)) {
            System.out.println("Aucun appel au LLM. Pour lancer l'évaluation : --execute (pause de "
                    + settings.pause().toSeconds() + " s entre deux appels réels, cache "
                    + (cache.isPresent() ? "activé" : "inactif") + ").");
            return;
        }

        var run = evaluation.execute(questions);
        var directory = Path.of(properties.evaluation().outputDir(),
                "answers-" + LocalDateTime.now().format(RUN_NAME) + "-" + safe(llm.model()));
        new AnswerReportWriter().write(directory, llm.model(), run);
        writeGrid(run, directory, settings, questions.size() == dataset.questions().size());
        System.out.println(new AnswerReportWriter().report(llm.model(), run, AnswerMetrics.of(run.checks()))
                .lines().takeWhile(line -> !line.startsWith("## Par question")).collect(Collectors.joining("\n")));
        System.out.println("Résultats : " + directory.toAbsolutePath());
    }

    private void exportRagas(List<EvalQuestion> questions, List<String> values) throws IOException {
        var outputDir = Path.of(properties.evaluation().outputDir());
        var runs = values.stream().flatMap(v -> Arrays.stream(v.split(","))).map(String::strip)
                .filter(run -> !run.isEmpty()).map(outputDir::resolve).toList();
        if (runs.isEmpty()) {
            throw new IllegalArgumentException("--export-ragas : donner au moins un dossier de run de " + outputDir);
        }
        var cache = new AnswerCache(Path.of(properties.generation().cache().dir()));
        var exporter = new RagasExporter(pipeline::search, properties.generation().passages(), cache.entries());
        var lines = exporter.export(questions, runs);
        var file = outputDir.resolve("ragas").resolve(RagasExporter.OUTPUT_FILE);
        exporter.write(file, lines);
        long verified = lines.stream().filter(RagasExporter.Line::passagesVerified).count();
        lines.stream().filter(line -> !line.passagesVerified()).forEach(line ->
                System.out.println("Passages non vérifiés " + line.id() + " : " + line.verificationIssues()));
        System.out.println("Export RAGAS : " + lines.size() + " questions, passages vérifiés " + verified + "/"
                + lines.size() + ", aucun appel au LLM : " + file.toAbsolutePath());
    }

    private void writeGrid(AnswerEvaluation.Run run, Path directory, AssistantProperties.Answers settings,
            boolean fullRun) throws IOException {
        var gridWriter = new EvaluationGridWriter();
        var picked = gridWriter.pick(run.checks(), settings.gridSize(), settings.gridSeed());
        var answersFile = directory.resolve(AnswerReportWriter.ANSWERS_FILE).toString().replace('\\', '/');
        var content = gridWriter.grid(llm.model(), answersFile, picked, settings.gridSeed());
        gridWriter.write(directory.resolve("eval-grid.md"), content);
        // La grille versionnée n'est remplacée que par un run complet d'un vrai fournisseur : ni en mock (réponses
        // simulées), ni après un arrêt (quota), ni pour une relance ciblée (--questions : tirage biaisé).
        if (replacesVersionedGrid(properties.llm().provider(), run.interruption() == null, fullRun)) {
            gridWriter.write(Path.of(settings.gridPath()), content);
            log.info("Grille d'évaluation manuelle : {}", settings.gridPath());
        }
    }

    static boolean replacesVersionedGrid(LlmProvider provider, boolean completed, boolean fullRun) {
        return provider != LlmProvider.MOCK && completed && fullRun;
    }

    static List<EvalQuestion> select(List<EvalQuestion> questions, ApplicationArguments args) {
        var values = args.getOptionValues(QUESTIONS);
        if (values == null || values.isEmpty()) {
            return questions;
        }
        Set<String> ids = values.stream().flatMap(v -> Arrays.stream(v.split(","))).map(String::strip)
                .filter(id -> !id.isEmpty()).collect(Collectors.toSet());
        var selected = questions.stream().filter(q -> ids.contains(q.id())).toList();
        if (selected.size() != ids.size()) {
            var known = questions.stream().map(EvalQuestion::id).collect(Collectors.toSet());
            ids.removeAll(known);
            throw new IllegalArgumentException("Questions inconnues : " + ids);
        }
        return selected;
    }

    private int maxOutputTokens() {
        return switch (properties.llm().provider()) {
            case GEMINI -> properties.gemini().maxOutputTokens();
            case GROQ -> properties.groq().maxOutputTokens();
            case MOCK -> 0;
        };
    }

    private static String safe(String model) {
        return model.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
