package com.javadocassistant.evaluation.answers;

import com.javadocassistant.evaluation.AnswerMatcher;
import com.javadocassistant.evaluation.EvalQuestion;
import com.javadocassistant.evaluation.ExpectedAnswer;
import com.javadocassistant.generation.AnswerCache;
import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.service.PassageSearch;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

/**
 * Export des réponses déjà générées au format attendu par RAGAS (outil Python {@code eval/ragas/}), sans appel
 * au LLM.
 *
 * <p>Les passages fournis au LLM ne sont pas enregistrés par l'évaluation : ils sont recalculés par la recherche
 * (déterministe : même index, même pipeline), puis vérifiés contre les sources citées du run ({@code [n] citation}
 * doit désigner le passage n recalculé) et, quand le cache en a une trace, contre les identifiants des passages de
 * l'ancienne réponse. Plusieurs runs peuvent être donnés : pour chaque question, le dernier run qui la contient
 * l'emporte (run complet, puis relance ciblée).
 *
 * <p>Identifiants pour les métriques sans LLM : une réponse attendue i de {@code eval/questions.json} a l'id
 * {@code exp-i} ; un passage retrouvé prend l'id {@code exp-i} de la première réponse attendue qu'il recoupe
 * ({@link AnswerMatcher}), sinon l'id de son chunk.
 */
public final class RagasExporter {

    public static final String OUTPUT_FILE = "dataset.jsonl";

    private static final Pattern CITED = Pattern.compile("^\\[(\\d+)] (.*)$");
    private static final JsonMapper JSON = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).build();

    /**
     * Une question exportée (champs en snake_case dans le JSONL).
     *
     * @param retrievedContexts  passages fournis au LLM : citation, puis texte
     * @param passagesVerified   passages recalculés conformes aux traces du run et du cache
     * @param expectedCited      source attendue citée, d'après l'évaluation de l'étape 7 ({@code null} : refus)
     */
    public record Line(String id, String category, String userInput, String response, List<String> retrievedContexts,
                       List<String> retrievedContextIds, List<String> referenceContextIds, List<String> chunkIds,
                       String status, String run, String model, List<String> expectedSources, Boolean expectedCited,
                       boolean passagesVerified, List<String> verificationIssues) {
    }

    private record RunAnswer(String run, String model, AnswersMarkdownReader.ParsedAnswer answer,
                             List<String> citedSources, Boolean expectedCited) {
    }

    private final PassageSearch search;
    private final int passageCount;
    private final List<AnswerCache.Entry> cacheEntries;
    private final AnswerMatcher matcher = new AnswerMatcher();
    private final AnswersMarkdownReader reader = new AnswersMarkdownReader();

    public RagasExporter(PassageSearch search, int passageCount, List<AnswerCache.Entry> cacheEntries) {
        this.search = Objects.requireNonNull(search, "search");
        this.passageCount = passageCount;
        this.cacheEntries = List.copyOf(cacheEntries);
    }

    /** Exporte les vraies questions (les pièges sont ignorés) présentes dans au moins un des runs. */
    public List<Line> export(List<EvalQuestion> questions, List<Path> runDirectories) throws IOException {
        var answers = new HashMap<String, RunAnswer>();
        for (Path directory : runDirectories) {
            answers.putAll(readRun(directory));
        }
        var lines = new ArrayList<Line>();
        for (EvalQuestion question : questions) {
            var answer = answers.get(question.id());
            if (!question.offTopic() && answer != null) {
                lines.add(line(question, answer));
            }
        }
        return lines;
    }

    public void write(Path file, List<Line> lines) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, lines.stream().map(JSON::writeValueAsString).collect(Collectors.joining("\n", "", "\n")));
    }

    private Map<String, RunAnswer> readRun(Path directory) throws IOException {
        var run = directory.getFileName().toString();
        var root = JSON.readTree(directory.resolve("results.json").toFile());
        var model = root.path("model").asString("");
        var parsed = reader.read(Files.readString(directory.resolve(AnswerReportWriter.ANSWERS_FILE)));
        var result = new HashMap<String, RunAnswer>();
        for (JsonNode check : root.path("checks")) {
            var id = check.path("id").asString();
            var answer = parsed.get(id);
            if (answer == null) {
                continue;
            }
            var cited = new ArrayList<String>();
            check.path("citedSources").forEach(node -> cited.add(node.asString()));
            var expectedCited = check.path("expectedSourceCited");
            result.put(id, new RunAnswer(run, model, answer, cited,
                    expectedCited.isBoolean() ? expectedCited.booleanValue() : null));
        }
        return result;
    }

    private Line line(EvalQuestion question, RunAnswer runAnswer) {
        var cleanQuestion = question.question().strip();
        List<SearchResult> passages = search.search(cleanQuestion, passageCount);
        var issues = verify(cleanQuestion, runAnswer, passages);
        var expected = question.expected();
        var retrievedIds = passages.stream().map(p -> contextId(expected, p)).toList();
        var referenceIds = IntStream.range(0, expected.size()).mapToObj(i -> "exp-" + i).toList();
        return new Line(question.id(), question.category(), cleanQuestion, runAnswer.answer().text(),
                passages.stream().map(p -> p.source().citation() + "\n" + p.text().strip()).toList(),
                retrievedIds, referenceIds, passages.stream().map(SearchResult::id).toList(),
                runAnswer.answer().status(), runAnswer.run(), runAnswer.model(),
                expected.stream().map(RagasExporter::label).toList(), runAnswer.expectedCited(), issues.isEmpty(),
                issues);
    }

    private List<String> verify(String question, RunAnswer runAnswer, List<SearchResult> passages) {
        var issues = new ArrayList<String>();
        var status = runAnswer.answer().status();
        boolean llmCalled = !status.equals(AnswersMarkdownReader.FAILED) && !runAnswer.citedSources().isEmpty();
        if (passages.isEmpty() && llmCalled) {
            issues.add("aucun passage recalculé, alors que la réponse en cite");
        }
        for (String cited : runAnswer.citedSources()) {
            var matcher = CITED.matcher(cited);
            if (!matcher.matches()) {
                issues.add("source citée illisible : " + cited);
                continue;
            }
            int number = Integer.parseInt(matcher.group(1));
            if (number < 1 || number > passages.size()) {
                issues.add("[" + number + "] hors des passages recalculés");
            } else if (!passages.get(number - 1).source().citation().equals(matcher.group(2))) {
                issues.add("[" + number + "] différent du passage recalculé");
            }
        }
        cachedPassageIds(question, runAnswer.model()).ifPresent(ids -> {
            if (!ids.equals(passages.stream().map(SearchResult::id).toList())) {
                issues.add("identifiants différents de ceux du cache");
            }
        });
        return issues;
    }

    private Optional<List<String>> cachedPassageIds(String question, String model) {
        return cacheEntries.stream()
                .filter(e -> model.equals(e.model()) && e.question() != null
                        && e.question().strip().equalsIgnoreCase(question))
                .max(Comparator.comparing(e -> e.createdAt() == null ? "" : e.createdAt()))
                .map(AnswerCache.Entry::passageIds);
    }

    private String contextId(List<ExpectedAnswer> expected, SearchResult passage) {
        return IntStream.range(0, expected.size())
                .filter(i -> matcher.matches(expected.get(i), passage.source()))
                .mapToObj(i -> "exp-" + i)
                .findFirst()
                .orElse(passage.id());
    }

    private static String label(ExpectedAnswer expected) {
        var parts = Stream.of(expected.sourceLabel(), expected.chapter(), expected.section())
                .filter(Objects::nonNull).collect(Collectors.joining(" › "));
        return expected.pages() == null ? parts : parts + ", p. " + expected.pages();
    }
}
