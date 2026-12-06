package com.javadocassistant.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.javadocassistant.evaluation.ThresholdAnalysis.Point;
import java.util.List;
import org.junit.jupiter.api.Test;

class ThresholdAnalysisTest {

    private static Point real(String id, double score, boolean found) {
        return new Point(id, score, false, found);
    }

    private static Point trap(String id, double score) {
        return new Point(id, score, true, false);
    }

    @Test
    void separatedGroupsGetAThresholdInTheMiddleOfTheMargin() {
        var analysis = new ThresholdAnalysis(List.of(real("q1", 0.70, true), real("q2", 0.55, true),
                trap("bread", 0.20), trap("hibernate", 0.45)));

        assertThat(analysis.minAnswerable()).isEqualTo(0.55);
        assertThat(analysis.maxOffTopic()).isEqualTo(0.45);
        assertThat(analysis.margin()).isCloseTo(0.10, within(1e-12));
        var zero = analysis.zeroTrapThreshold();
        assertThat(zero.threshold()).isCloseTo(0.50, within(1e-12));
        assertThat(zero.lost()).isZero();
        assertThat(zero.acceptedTraps()).isEmpty();
        assertThat(analysis.minimumErrorThreshold().errors()).isZero();
    }

    @Test
    void overlappingGroupsCountLostQuestionsAndAcceptedTraps() {
        var analysis = new ThresholdAnalysis(List.of(real("q1", 0.80, true), real("q2", 0.48, true),
                real("q3", 0.40, false), trap("bread", 0.20), trap("spring", 0.50)));

        assertThat(analysis.margin()).isNegative();
        var zero = analysis.zeroTrapThreshold(); // entre 0,50 et 0,80
        assertThat(zero.threshold()).isCloseTo(0.65, within(1e-12));
        assertThat(zero.lost()).isEqualTo(2);
        assertThat(zero.lostWithAnswer()).isEqualTo(1);
        assertThat(zero.acceptedTraps()).isEmpty();

        // Le minimum d'erreurs (1) n'est atteint qu'en acceptant le piège : les deux seuils diffèrent.
        var best = analysis.minimumErrorThreshold();
        assertThat(best.errors()).isEqualTo(1);
        assertThat(best.acceptedTraps()).containsExactly("spring");
        assertThat(best.lost()).isZero();

        assertThat(analysis.evaluate(0.30).acceptedTraps()).containsExactly("spring");
        assertThat(analysis.offTopic("spring")).map(Point::score).hasValue(0.50);
    }

    @Test
    void minimumErrorPrefersRefusingWhenTheErrorCountIsTied() {
        // Seuil 0,375 : perd q2 (1 erreur) ; seuil 0,20 : accepte « spring » (1 erreur) -> on refuse plutôt.
        var analysis = new ThresholdAnalysis(List.of(real("q1", 0.80, true), real("q2", 0.30, true),
                trap("spring", 0.35), trap("bread", 0.10)));

        var best = analysis.minimumErrorThreshold();
        assertThat(best.errors()).isEqualTo(1);
        assertThat(best.acceptedTraps()).isEmpty();
        assertThat(best.lost()).isEqualTo(1);
    }

    @Test
    void ignoresMissingScoresAndRequiresBothGroups() {
        var analysis = new ThresholdAnalysis(List.of(real("q1", 0.7, true), real("q2", Double.NaN, true),
                trap("bread", 0.2)));
        assertThat(analysis.evaluate(0.5).answerable()).isEqualTo(1);
        assertThatThrownBy(() -> new ThresholdAnalysis(List.of(real("q1", 0.7, true))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
