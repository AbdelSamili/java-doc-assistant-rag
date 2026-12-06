package com.javadocassistant.ingestion.report;

import com.javadocassistant.ingestion.chunking.SectionPreparer.PreparedSections;
import com.javadocassistant.ingestion.model.Chunk;
import com.javadocassistant.ingestion.model.SourceDocument;
import com.javadocassistant.ingestion.model.SourceType;
import java.time.Duration;
import java.util.List;

/**
 * Bilan de l'ingestion d'une source.
 *
 * @param unitsRead      pages (livre) ou fichiers (documentation) lus
 * @param unitsDiscarded pages écartées car illisibles
 * @param codeShare      part des chunks contenant du code, entre 0 et 1
 * @param sectionsIgnored sections écartées (index, bibliographie, table des matières...)
 * @param sectionsMerged  sections trop courtes fusionnées avec une voisine du même chapitre
 */
public record SourceReport(
        String sourceId,
        SourceType sourceType,
        int unitsRead,
        int unitsDiscarded,
        int chunkCount,
        double averageWords,
        double codeShare,
        int sectionsIgnored,
        int sectionsMerged,
        Duration elapsed) {

    public static SourceReport of(SourceDocument document, PreparedSections prepared, List<Chunk> chunks,
            Duration elapsed) {
        double averageWords = chunks.stream().mapToInt(chunk -> chunk.metadata().wordCount()).average().orElse(0);
        double codeShare = chunks.isEmpty() ? 0
                : (double) chunks.stream().filter(chunk -> chunk.metadata().hasCode()).count() / chunks.size();
        return new SourceReport(document.sourceId(), document.sourceType(), document.unitsRead(),
                document.unitsDiscarded(), chunks.size(), averageWords, codeShare, prepared.ignored(),
                prepared.merged(), elapsed);
    }

    public String unitLabel() {
        return sourceType == SourceType.BOOK ? "pages" : "fichiers";
    }
}
