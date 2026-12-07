package com.javadocassistant.evaluation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Séparation entre questions avec réponse et questions hors sujet selon un score (meilleur score des
 * passages renvoyés pour chaque question), et choix d'un seuil de refus : une question est acceptée si
 * son meilleur score est au moins égal au seuil.
 *
 * <p>Seuils candidats : milieux entre deux scores observés consécutifs, ce qui laisse de la marge des deux
 * côtés au lieu de coller à une valeur du jeu.
 */
public final class ThresholdAnalysis {

    private final List<Point> answerable;
    private final List<Point> offTopic;

    /** Les points sans score (NaN) sont ignorés. */
    public ThresholdAnalysis(List<Point> points) {
        var valid = points.stream().filter(point -> !Double.isNaN(point.score())).toList();
        this.answerable = valid.stream().filter(point -> !point.offTopic()).toList();
        this.offTopic = valid.stream().filter(Point::offTopic).toList();
        if (answerable.isEmpty() || offTopic.isEmpty()) {
            throw new IllegalArgumentException("Il faut des questions avec réponse et des questions hors sujet");
        }
    }

    public double minAnswerable() {
        return answerable.stream().mapToDouble(Point::score).min().orElseThrow();
    }

    public double maxOffTopic() {
        return offTopic.stream().mapToDouble(Point::score).max().orElseThrow();
    }

    /** Écart entre la plus faible vraie question et le piège le plus fort ; positif si les groupes sont séparés. */
    public double margin() {
        return minAnswerable() - maxOffTopic();
    }

    /** Effet d'un seuil : vraies questions perdues (dont celles dont la réponse était trouvée) et pièges acceptés. */
    public Outcome evaluate(double threshold) {
        var lost = answerable.stream().filter(point -> point.score() < threshold).toList();
        var accepted = offTopic.stream().filter(point -> point.score() >= threshold).map(Point::id).toList();
        return new Outcome(threshold, lost.size(), (int) lost.stream().filter(Point::answerFound).count(),
                accepted, answerable.size(), offTopic.size());
    }

    /**
     * Seuil qui n'accepte aucun piège en perdant le moins de vraies questions : milieu entre le piège le plus
     * fort et la première vraie question au-dessus (si aucune n'est au-dessus, juste au-dessus du piège).
     */
    public Outcome zeroTrapThreshold() {
        double max = maxOffTopic();
        var above = answerable.stream().mapToDouble(Point::score).filter(score -> score > max).min();
        double threshold = above.isPresent() ? (max + above.getAsDouble()) / 2 : Math.nextUp(max);
        return evaluate(threshold);
    }

    /**
     * Seuil qui minimise les erreurs (vraies questions perdues + pièges acceptés) ; à égalité, celui qui
     * accepte le moins de pièges (mieux vaut refuser que répondre à côté), puis le plus bas.
     */
    public Outcome minimumErrorThreshold() {
        return candidates().stream().map(this::evaluate)
                .min(Comparator.comparingInt(Outcome::errors)
                        .thenComparingInt(outcome -> outcome.acceptedTraps().size())
                        .thenComparingDouble(Outcome::threshold))
                .orElseThrow();
    }

    /** Le piège portant cet id, s'il a un score. */
    public Optional<Point> offTopic(String id) {
        return offTopic.stream().filter(point -> point.id().equals(id)).findFirst();
    }

    private List<Double> candidates() {
        var scores = new TreeSet<Double>();
        answerable.forEach(point -> scores.add(point.score()));
        offTopic.forEach(point -> scores.add(point.score()));
        var sorted = new ArrayList<>(scores);
        var result = new ArrayList<Double>();
        result.add(Math.nextDown(sorted.getFirst())); // tout accepter
        for (int i = 0; i + 1 < sorted.size(); i++) {
            result.add((sorted.get(i) + sorted.get(i + 1)) / 2);
        }
        result.add(Math.nextUp(sorted.getLast())); // tout refuser
        return result;
    }

    /**
     * Une question du jeu.
     *
     * @param score       meilleur score des passages renvoyés (NaN : pas de score)
     * @param answerFound un passage correct figurait dans le top 10 (perdre cette question coûte une vraie réponse)
     */
    public record Point(String id, double score, boolean offTopic, boolean answerFound) {

        public static Point cosine(QuestionOutcome outcome) {
            return new Point(outcome.id(), outcome.topScore(), outcome.offTopic(), outcome.rank() > 0);
        }

        /** Score du reranker sur les passages que l'application garde (moins l'infini : refusée par le filtre). */
        public static Point reranker(QuestionOutcome outcome) {
            return new Point(outcome.id(), outcome.keptRerankScore(), outcome.offTopic(), outcome.rank() > 0);
        }
    }

    /**
     * Effet d'un seuil.
     *
     * @param lost           vraies questions refusées
     * @param lostWithAnswer parmi elles, celles dont un passage correct était dans le top 10
     * @param acceptedTraps  ids des questions hors sujet acceptées
     */
    public record Outcome(double threshold, int lost, int lostWithAnswer, List<String> acceptedTraps,
            int answerable, int offTopic) {

        public Outcome {
            acceptedTraps = List.copyOf(acceptedTraps);
        }

        public int errors() {
            return lost + acceptedTraps.size();
        }
    }
}
