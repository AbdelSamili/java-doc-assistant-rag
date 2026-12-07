package com.javadocassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.retrieval.SourceReference;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Calcul des rangs et des métriques avec une recherche simulée. */
class RetrievalEvaluatorTest {

    private static final Map<String, List<SearchResult>> ANSWERS = Map.of(
            "first", List.of(result("widgets.pdf", "Item 1", 0.8), result("widgets.pdf", "Item 2", 0.7)),
            "third", List.of(result("widgets.pdf", "Item 9", 0.6), result("widgets.pdf", "Item 8", 0.5),
                    result("guide.html", "4.2 Indentation", 0.4)),
            "missed", List.of(result("widgets.pdf", "Item 7", 0.5)),
            "off", List.of(result("widgets.pdf", "Item 3", 0.3)));

    private final RetrievalEvaluator evaluator = new RetrievalEvaluator((question, k) -> ANSWERS.get(question));

    @Test
    void computesHitRatesAndMeanReciprocalRank() {
        var dataset = new EvalDataset("factice", List.of(
                question("q1", "first", new ExpectedAnswer("widgets.pdf", null, "Item 1", null)),
                question("q2", "third", new ExpectedAnswer("guide.html", null, "4.2", null)),
                new EvalQuestion("q3", "paraphrased", "missed",
                        List.of(new ExpectedAnswer("widgets.pdf", null, "Item 5", null))),
                new EvalQuestion("q4", "off-topic", "off", List.of())));

        var result = evaluator.evaluate(dataset);

        assertThat(result.outcomes()).extracting(QuestionOutcome::rank).containsExactly(1, 3, 0, 0);
        var total = result.total();
        assertThat(total.questions()).isEqualTo(3);
        assertThat(total.hitAt1()).isCloseTo(1 / 3.0, within(1e-9));
        assertThat(total.hitAt3()).isCloseTo(2 / 3.0, within(1e-9));
        assertThat(total.hitAt5()).isCloseTo(2 / 3.0, within(1e-9));
        assertThat(total.mrr()).isCloseTo((1 + 1 / 3.0) / 3, within(1e-9));

        assertThat(result.bySourceType()).containsOnlyKeys("book", "style-guide");
        assertThat(result.bySourceType().get("style-guide").hitAt1()).isZero();
        assertThat(result.offTopicTopScores()).containsExactly(0.3);
        var phrasing = result.paraphrasedVersusOthers();
        assertThat(phrasing.get(EvaluationResult.PARAPHRASED).questions()).isEqualTo(1);
        assertThat(phrasing.get(EvaluationResult.PARAPHRASED).hitAt5()).isZero();
        assertThat(phrasing.get(EvaluationResult.OTHERS).hitAt3()).isEqualTo(1.0);
        assertThat(result.answerableTopScores()).containsExactly(0.8, 0.6, 0.5);
        assertThat(result.outcomes().get(1).firstCorrectScore()).isEqualTo(0.4);
    }

    @Test
    void refusalScoreOnlyCountsPassagesTheApplicationKeeps() {
        // Comme l'application : passages sous le cosinus minimal écartés, puis meilleur score du reranker.
        var reranked = Map.of(
                "mixed", List.of(reranked("widgets.pdf", "Item 1", 0.40, 3.0), reranked("widgets.pdf", "Item 2", 0.50, -0.5)),
                "low", List.of(reranked("widgets.pdf", "Item 3", 0.30, 2.0)));
        var filtered = new RetrievalEvaluator((question, k) -> reranked.get(question), 0.45);
        var dataset = new EvalDataset("factice", List.of(
                new EvalQuestion("t1", "off-topic", "mixed", List.of()),
                new EvalQuestion("t2", "off-topic", "low", List.of())));

        var outcomes = filtered.evaluate(dataset).outcomes();

        assertThat(outcomes.get(0).topRerankScore()).isEqualTo(3.0);
        assertThat(outcomes.get(0).keptRerankScore()).isEqualTo(-0.5);
        assertThat(outcomes.get(1).keptRerankScore()).isEqualTo(Double.NEGATIVE_INFINITY);
        assertThat(ThresholdAnalysis.Point.reranker(outcomes.get(1)).score()).isLessThan(-100);
    }

    @Test
    void quantilesInterpolateBetweenSortedValues() {
        double[] sorted = {0.1, 0.2, 0.3, 0.4, 0.5};
        assertThat(ComparisonReportWriter.quantile(sorted, 0.5)).isEqualTo(0.3);
        assertThat(ComparisonReportWriter.quantile(sorted, 0.25)).isCloseTo(0.2, within(1e-9));
        assertThat(ComparisonReportWriter.quantile(sorted, 1.0)).isEqualTo(0.5);
    }

    private static EvalQuestion question(String id, String text, ExpectedAnswer answer) {
        return new EvalQuestion(id, "test", text, List.of(answer));
    }

    private static SearchResult result(String source, String section, double score) {
        var reference = new SourceReference(source.endsWith(".html") ? "style-guide" : "book", source, "Title",
                "Chapter", section, null, null, null);
        return new SearchResult(source + "#" + section, score, "texte", reference);
    }

    private static SearchResult reranked(String source, String section, double cosine, double rerank) {
        var reference = new SourceReference("book", source, "Title", "Chapter", section, null, null, null);
        return new SearchResult(source + "#" + section, cosine, "texte", reference, rerank);
    }
}
