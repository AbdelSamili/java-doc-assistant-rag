package com.javadocassistant.ingestion.report;

import com.javadocassistant.ingestion.model.ChunkMetadata;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

/** Met en forme le résumé d'ingestion. Aucun texte du corpus n'y figure, seulement des chiffres et des métadonnées. */
public final class IngestionReportPrinter {

    private static final String ROW = "%-34s %-12s %8s %9s %8s %10s %7s %9s%n";

    public String format(IngestionReport report) {
        var out = new StringBuilder();
        out.append(String.format(Locale.ROOT, ROW,
                "Source", "Type", "Lus", "Écartés", "Chunks", "Mots/chunk", "Code", "Temps"));
        out.append("-".repeat(104)).append('\n');
        for (SourceReport source : report.sources()) {
            out.append(String.format(Locale.ROOT, ROW,
                    source.sourceId(),
                    source.sourceType().label(),
                    source.unitsRead() + " " + abbreviation(source),
                    source.sourceType().label().equals("book") ? Integer.toString(source.unitsDiscarded()) : "-",
                    source.chunkCount(),
                    String.format(Locale.ROOT, "%.0f", source.averageWords()),
                    String.format(Locale.ROOT, "%.0f %%", source.codeShare() * 100),
                    seconds(source.elapsed())));
        }
        out.append("-".repeat(104)).append('\n');
        out.append(String.format(Locale.ROOT, "Total : %d chunks, durée totale %s%n",
                report.totalChunks(), seconds(report.total())));
        out.append(String.format(Locale.ROOT, "Sections ignorées : %d, sections courtes fusionnées : %d%n",
                report.sources().stream().mapToInt(SourceReport::sectionsIgnored).sum(),
                report.sources().stream().mapToInt(SourceReport::sectionsMerged).sum()));
        if (!report.excludedSources().isEmpty()) {
            out.append("Sources exclues par configuration : ")
                    .append(String.join(", ", report.excludedSources())).append('\n');
        }

        if (!report.samples().isEmpty()) {
            out.append("\nMétadonnées de ").append(report.samples().size()).append(" chunks pris au hasard (sans le texte) :\n");
            for (ChunkMetadata sample : report.samples()) {
                out.append("  {");
                var first = true;
                for (Map.Entry<String, Object> entry : sample.toMap().entrySet()) {
                    out.append(first ? "" : ", ").append(entry.getKey()).append('=').append(entry.getValue());
                    first = false;
                }
                out.append("}\n");
            }
        }
        return out.toString();
    }

    private static String abbreviation(SourceReport source) {
        return source.unitLabel().equals("pages") ? "p." : "fich.";
    }

    private static String seconds(Duration duration) {
        return String.format(Locale.ROOT, "%.1f s", duration.toMillis() / 1000.0);
    }
}
