package com.javadocassistant.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.config.AssistantProperties.Refusal;
import com.javadocassistant.config.AssistantProperties.RefusalScore;
import java.util.List;
import org.junit.jupiter.api.Test;

class RefusalPolicyTest {

    private static final SourceReference SOURCE =
            new SourceReference("book", "widgets.pdf", "The Widget Book", "2 Widgets", "Item 1", "10", "12", null);

    private static SearchResult result(double cosine, double rerank) {
        return new SearchResult("widgets.pdf#" + cosine, cosine, "text", SOURCE, rerank);
    }

    private final List<SearchResult> results = List.of(result(0.52, -3.0), result(0.61, 1.5), result(0.40, 4.2));

    @Test
    void cosineRefusalLooksAtTheBestCosineOfAllPassages() {
        assertThat(new RefusalPolicy(new Refusal(RefusalScore.COSINE, 0.60)).apply(results)).isEqualTo(results);
        assertThat(new RefusalPolicy(new Refusal(RefusalScore.COSINE, 0.61)).refuses(results)).isFalse(); // au seuil : accepté
        assertThat(new RefusalPolicy(new Refusal(RefusalScore.COSINE, 0.62)).apply(results)).isEmpty();
    }

    @Test
    void rerankerRefusalLooksAtTheBestRerankScore() {
        assertThat(new RefusalPolicy(new Refusal(RefusalScore.RERANKER, 4.0)).refuses(results)).isFalse();
        assertThat(new RefusalPolicy(new Refusal(RefusalScore.RERANKER, 4.5)).refuses(results)).isTrue();
        assertThat(RefusalPolicy.bestScore(results, RefusalScore.RERANKER)).hasValue(4.2);
    }

    @Test
    void passagesWithoutRerankScoreCannotPassARerankerThreshold() {
        var plain = List.of(new SearchResult("a", 0.9, "text", SOURCE));

        assertThat(new RefusalPolicy(new Refusal(RefusalScore.RERANKER, -100)).refuses(plain)).isTrue();
        assertThat(RefusalPolicy.bestScore(plain, RefusalScore.RERANKER)).isEmpty();
    }

    @Test
    void noneNeverRefusesAndEmptyResultsAreRefusedOtherwise() {
        assertThat(new RefusalPolicy(Refusal.NEVER).refuses(List.of())).isFalse();
        assertThat(new RefusalPolicy(Refusal.NEVER).apply(results)).isEqualTo(results);
        assertThat(new RefusalPolicy(new Refusal(RefusalScore.COSINE, 0.1)).refuses(List.of())).isTrue();
    }
}
