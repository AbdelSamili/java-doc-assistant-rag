package com.javadocassistant.ingestion.pdf;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;

/** Lit les signets du PDF : titre, profondeur et page de destination de chacun, dans l'ordre du livre. */
public final class OutlineResolver {

    /**
     * Signet résolu.
     *
     * @param level   profondeur (0 = chapitre)
     * @param pdfPage page physique de destination (à partir de 1)
     */
    public record OutlineEntry(String title, int level, int pdfPage) {
    }

    public List<OutlineEntry> entries(PDDocument document) throws IOException {
        var result = new ArrayList<OutlineEntry>();
        var outline = document.getDocumentCatalog().getDocumentOutline();
        if (outline != null) {
            walk(document, outline, 0, result);
        }
        return result;
    }

    private void walk(PDDocument document, PDOutlineNode node, int level, List<OutlineEntry> result)
            throws IOException {
        for (PDOutlineItem item : node.children()) {
            PDPage page = item.findDestinationPage(document);
            var title = item.getTitle() == null ? "" : normalizeTitle(item.getTitle());
            if (page != null && !title.isEmpty()) {
                int index = document.getPages().indexOf(page);
                if (index >= 0) {
                    result.add(new OutlineEntry(title, level, index + 1));
                }
            }
            walk(document, item, level + 1, result);
        }
    }

    /** Espaces (y compris insécables) réduits à une seule, caractères de contrôle retirés. */
    static String normalizeTitle(String title) {
        return title.replaceAll("[\\s\\u00A0\\u2000-\\u200B]+", " ").replaceAll("\\p{Cc}", "").strip();
    }

    /** Vrai si la ligne est (le début de) le titre du signet, à la casse et à la ponctuation près. */
    public static boolean lineMatchesTitle(String line, String title) {
        var normalizedLine = lettersAndDigits(line);
        var normalizedTitle = lettersAndDigits(title);
        if (normalizedLine.length() < 4 || normalizedTitle.isEmpty()) {
            return false;
        }
        return normalizedLine.equals(normalizedTitle)
                || (normalizedLine.length() >= 8 && normalizedTitle.startsWith(normalizedLine))
                || (normalizedTitle.length() >= 8 && normalizedLine.startsWith(normalizedTitle));
    }

    private static String lettersAndDigits(String text) {
        var builder = new StringBuilder();
        text.toLowerCase(Locale.ROOT).codePoints()
                .filter(Character::isLetterOrDigit)
                .forEach(builder::appendCodePoint);
        return builder.toString();
    }
}
