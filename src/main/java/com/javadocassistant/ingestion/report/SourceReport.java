package com.javadocassistant.ingestion.report;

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
 */
public record SourceReport(
        String sourceId,
        SourceType sourceType,
        int unitsRead,
        int unitsDiscarded,
        int chunkCount,
        double averageWords,
        double codeShare,
        Duration elapsed) {

    public static SourceReport of(SourceDocument document, List<Chunk> chunks, Duration elapsed) {
        double averageWords = chunks.stream().mapToInt(chunk -> chunk.metadata().wordCount()).average().orElse(0);
        double codeShare = chunks.isEmpty() ? 0
                : (double) chunks.stream().filter(chunk -> chunk.metadata().hasCode()).count() / chunks.size();
        return new SourceReport(document.sourceId(), document.sourceType(), document.unitsRead(),
                document.unitsDiscarded(), chunks.size(), averageWords, codeShare, elapsed);
    }

    public String unitLabel() {
        return sourceType == SourceType.BOOK ? "pages" : "fichiers";
    }
}
