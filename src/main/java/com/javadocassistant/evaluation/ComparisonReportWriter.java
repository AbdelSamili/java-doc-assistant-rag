package com.javadocassistant.evaluation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Function;

/** Met en forme la comparaison des réglages en Markdown (tableaux), sans texte des sources. */
public final class ComparisonReportWriter {

    public String format(List<ExperimentSummary> summaries) {
        var md = new StringBuilder("# Comparaison des réglages de recherche\n\n");
        settingsTable(md, summaries);
        metricsTable(md, summaries);
        groupTable(md, summaries, "Paraphrasées contre le reste", summary -> summary.result().paraphrasedVersusOthers());
        groupTable(md, summaries, "Par catégorie", summary -> summary.result().byCategory());
        groupTable(md, summaries, "Par type de source", summary -> summary.result().bySourceType());
        groupTable(md, summaries, "Par source", summary -> summary.result().bySource());
        scoreTable(md, summaries);
        offTopicTable(md, summaries);
        thresholdTable(md, summaries);
        rankTable(md, summaries);
        return md.toString();
    }

    private static void settingsTable(StringBuilder md, List<ExperimentSummary> summaries) {
        md.append("## Index\n\n| Réglage | Index | Mots | Chevauchement | Modèle | Style guide | Chunks | Indexation | Taille | Mots médian / max | > limite du modèle |\n")
                .append("|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (ExperimentSummary summary : summaries) {
            var experiment = summary.experiment();
            var stats = summary.statistics();
            md.append(String.format(Locale.ROOT, "| %s | %s | %d-%d | %.0f %% | %s | %s | %d | %d s | %.1f Mo | %d / %d | %.1f %% (> %d tokens) |%n",
                    experiment.name(), experiment.index(), experiment.chunkMinWords(), experiment.chunkMaxWords(),
                    experiment.overlapRatio() * 100, experiment.model().displayName(),
                    Boolean.TRUE.equals(experiment.mergeStyleGuideSections()) ? "fusionné" : "séparé", stats.chunks(),
                    summary.buildTime().toSeconds(), summary.indexBytes() / 1_048_576.0, stats.medianWords(),
                    stats.maxWords(), stats.overLimitShare() * 100, stats.maxTokens()));
        }
        md.append('\n');
    }

    private static void metricsTable(StringBuilder md, List<ExperimentSummary> summaries) {
        md.append("## Métriques globales (questions avec réponse)\n\n")
                .append("| Réglage | Stockage | Recherche | Questions | Hit@1 | Hit@3 | Hit@5 | MRR@10 | Latence moy. / méd. / max |\n")
                .append("|---|---|---|---|---|---|---|---|---|\n");
        for (ExperimentSummary summary : summaries) {
            var metrics = summary.result().total();
            var latency = summary.result().latency();
            md.append(String.format(Locale.ROOT, "| %s | %s | %s | %d | %s | %s | %s | %.3f | %.0f / %.0f / %.0f ms |%n",
                    summary.experiment().name(), summary.store(), summary.pipeline(), metrics.questions(),
                    percent(metrics.hitAt1()), percent(metrics.hitAt3()), percent(metrics.hitAt5()), metrics.mrr(),
                    latency.meanMillis(), latency.medianMillis(), latency.maxMillis()));
        }
        md.append('\n');
    }

    private static void groupTable(StringBuilder md, List<ExperimentSummary> summaries, String title,
            Function<ExperimentSummary, Map<String, RetrievalMetrics>> groups) {
        var keys = new TreeSet<String>();
        summaries.forEach(summary -> keys.addAll(groups.apply(summary).keySet()));
        md.append("## ").append(title).append(" (Hit@1 / Hit@3 / Hit@5 / MRR)\n\n| Groupe | n |");
        summaries.forEach(summary -> md.append(' ').append(summary.experiment().name()).append(" |"));
        md.append("\n|---|---|").append("---|".repeat(summaries.size())).append('\n');
        for (String key : keys) {
            int count = summaries.stream().map(groups).map(map -> map.get(key))
                    .filter(Objects::nonNull).mapToInt(RetrievalMetrics::questions).max().orElse(0);
            md.append("| ").append(key).append(" | ").append(count).append(" |");
            for (ExperimentSummary summary : summaries) {
                var metrics = groups.apply(summary).get(key);
                md.append(metrics == null ? " – |" : String.format(Locale.ROOT, " %s / %s / %s / %.2f |",
                        percent(metrics.hitAt1()), percent(metrics.hitAt3()), percent(metrics.hitAt5()), metrics.mrr()));
            }
            md.append('\n');
        }
        md.append('\n');
    }

    private static void scoreTable(StringBuilder md, List<ExperimentSummary> summaries) {
        md.append("## Meilleur score par question (similarité cosinus ; reranker : logit du cross-encoder)\n\n")
                .append("| Réglage | Score | Groupe | n | min | Q1 | médiane | Q3 | max |\n|---|---|---|---|---|---|---|---|---|\n");
        for (ExperimentSummary summary : summaries) {
            var name = summary.experiment().name();
            var result = summary.result();
            distributionRow(md, name + " | cosinus", "avec réponse", result.answerableTopScores());
            distributionRow(md, name + " | cosinus", "hors sujet", result.offTopicTopScores());
            if (result.hasRerankScores()) {
                distributionRow(md, name + " | reranker", "avec réponse", result.answerableTopRerankScores());
                distributionRow(md, name + " | reranker", "hors sujet", result.offTopicTopRerankScores());
            }
        }
        md.append('\n');
    }

    private static void offTopicTable(StringBuilder md, List<ExperimentSummary> summaries) {
        var offTopic = summaries.getFirst().result().outcomes().stream().filter(QuestionOutcome::offTopic)
                .map(QuestionOutcome::id).toList();
        var reranked = summaries.stream().filter(summary -> summary.result().hasRerankScores()).toList();
        md.append("## Questions hors sujet : meilleur score (cosinus des 5 premiers passages, puis reranker sur ceux ")
                .append("que l'application garde, cosinus ≥ min-score ; « filtré » : aucun)\n\n| Question |");
        summaries.forEach(summary -> md.append(' ').append(summary.experiment().name()).append(" |"));
        reranked.forEach(summary -> md.append(' ').append(summary.experiment().name()).append(" (reranker) |"));
        md.append("\n|---|").append("---|".repeat(summaries.size() + reranked.size())).append('\n');
        for (String id : offTopic) {
            md.append("| ").append(id).append(" |");
            for (ExperimentSummary summary : summaries) {
                md.append(outcome(summary, id).map(o -> String.format(Locale.ROOT, " %.3f |", o.topScore())).orElse(" – |"));
            }
            for (ExperimentSummary summary : reranked) {
                md.append(outcome(summary, id).map(o -> " " + score(o.keptRerankScore()) + " |").orElse(" – |"));
            }
            md.append('\n');
        }
        md.append('\n');
    }

    /** Séparation vraies questions / pièges et effet de deux seuils, pour chaque réglage et chaque score. */
    private static void thresholdTable(StringBuilder md, List<ExperimentSummary> summaries) {
        md.append("## Seuil de refus (question acceptée si meilleur score ≥ seuil)\n\n")
                .append("| Réglage | Score | min vraies | max pièges | marge | seuil 0 piège : seuil / perdues (réponse trouvée) / pièges acceptés")
                .append(" | seuil erreurs min. : seuil / perdues (réponse trouvée) / pièges acceptés |\n")
                .append("|---|---|---|---|---|---|---|\n");
        for (ExperimentSummary summary : summaries) {
            var outcomes = summary.result().outcomes();
            thresholdRow(md, summary.experiment().name(), "cosinus",
                    outcomes.stream().map(ThresholdAnalysis.Point::cosine).toList());
            if (summary.result().hasRerankScores()) {
                thresholdRow(md, summary.experiment().name(), "reranker",
                        outcomes.stream().map(ThresholdAnalysis.Point::reranker).toList());
            }
        }
        md.append('\n');
    }

    private static void thresholdRow(StringBuilder md, String name, String score, List<ThresholdAnalysis.Point> points) {
        var analysis = new ThresholdAnalysis(points);
        md.append(String.format(Locale.ROOT, "| %s | %s | %s | %s | %s | %s | %s |%n", name, score,
                score(analysis.minAnswerable()), score(analysis.maxOffTopic()),
                Double.isInfinite(analysis.margin()) ? "–" : String.format(Locale.ROOT, "%+.3f", analysis.margin()),
                describe(analysis.zeroTrapThreshold()), describe(analysis.minimumErrorThreshold())));
    }

    private static String describe(ThresholdAnalysis.Outcome outcome) {
        return String.format(Locale.ROOT, "%.3f / %d (%d) / %d%s", outcome.threshold(), outcome.lost(),
                outcome.lostWithAnswer(), outcome.acceptedTraps().size(),
                outcome.acceptedTraps().isEmpty() ? "" : " " + outcome.acceptedTraps());
    }

    private static void rankTable(StringBuilder md, List<ExperimentSummary> summaries) {
        md.append("## Rang du premier passage correct (– : absent du top 10)\n\n| Question |");
        summaries.forEach(summary -> md.append(' ').append(summary.experiment().name()).append(" |"));
        md.append("\n|---|").append("---|".repeat(summaries.size())).append('\n');
        for (QuestionOutcome first : summaries.getFirst().result().outcomes()) {
            if (first.offTopic()) {
                continue;
            }
            md.append("| ").append(first.id()).append(" |");
            for (ExperimentSummary summary : summaries) {
                md.append(outcome(summary, first.id())
                        .map(o -> o.rank() == 0 ? " – |" : " " + o.rank() + " |").orElse(" – |"));
            }
            md.append('\n');
        }
        md.append('\n');
    }

    /** Score à 3 décimales ; « filtré » quand le filtre cosinus de l'application écarte tous les passages. */
    private static String score(double value) {
        return value == Double.NEGATIVE_INFINITY ? "filtré" : String.format(Locale.ROOT, "%.3f", value);
    }

    private static Optional<QuestionOutcome> outcome(ExperimentSummary summary, String id) {
        return summary.result().outcomes().stream().filter(o -> o.id().equals(id)).findFirst();
    }

    private static void distributionRow(StringBuilder md, String name, String group, List<Double> scores) {
        double[] sorted = scores.stream().filter(score -> !score.isNaN()).mapToDouble(Double::doubleValue).sorted().toArray();
        if (sorted.length == 0) {
            md.append("| ").append(name).append(" | ").append(group).append(" | 0 | – | – | – | – | – |\n");
            return;
        }
        var cells = new ArrayList<String>();
        for (double q : new double[] {0, 0.25, 0.5, 0.75, 1}) {
            cells.add(String.format(Locale.ROOT, "%.3f", quantile(sorted, q)));
        }
        md.append("| ").append(name).append(" | ").append(group).append(" | ").append(sorted.length).append(" | ")
                .append(String.join(" | ", cells)).append(" |\n");
    }

    /** Quantile par interpolation linéaire sur des valeurs triées. */
    static double quantile(double[] sorted, double q) {
        double position = q * (sorted.length - 1);
        int lower = (int) Math.floor(position);
        int upper = Math.min(lower + 1, sorted.length - 1);
        return sorted[lower] + (position - lower) * (sorted[upper] - sorted[lower]);
    }

    private static String percent(double share) {
        return String.format(Locale.ROOT, "%.0f %%", share * 100);
    }
}
