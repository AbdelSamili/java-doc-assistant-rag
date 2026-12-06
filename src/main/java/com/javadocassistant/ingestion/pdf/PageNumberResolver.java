package com.javadocassistant.ingestion.pdf;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.common.PDPageLabels;

/**
 * Détermine le numéro imprimé de chaque page, pour citer la page telle que le lecteur la voit.
 *
 * <ol>
 *   <li>les étiquettes de page du PDF ({@code /PageLabels}) quand elles existent ;</li>
 *   <li>sinon le décalage le plus fréquent entre les nombres lus en haut ou en bas de page
 *       et le numéro physique (« 70 Chapter 4 » sur la page physique 101 donne -31) ;</li>
 *   <li>à défaut, le numéro physique.</li>
 * </ol>
 */
public final class PageNumberResolver {

    private static final Pattern LEADING_NUMBER = Pattern.compile("^\\D{0,3}?(\\d{1,4})(?!\\d)");
    private static final Pattern TRAILING_NUMBER = Pattern.compile("(?<!\\d)(\\d{1,4})\\D{0,3}$");
    private static final double MIN_OFFSET_SUPPORT = 0.10;

    /** Numéro imprimé, indexé par numéro de page physique. */
    public Map<Integer, String> resolve(List<PdfPage> pages, PDPageLabels labels) {
        var result = new HashMap<Integer, String>();
        String[] byIndex = labels == null ? null : labels.getLabelsByPageIndices();
        Integer offset = byIndex == null ? detectOffset(pages) : null;
        for (PdfPage page : pages) {
            int physical = page.pdfPage();
            String label = null;
            if (byIndex != null && physical - 1 < byIndex.length) {
                label = byIndex[physical - 1];
            } else if (offset != null && physical + offset >= 1) {
                label = Integer.toString(physical + offset);
            }
            result.put(physical, label == null || label.isBlank() ? Integer.toString(physical) : label.strip());
        }
        return result;
    }

    static Integer detectOffset(List<PdfPage> pages) {
        Map<Integer, Integer> votes = new HashMap<>();
        for (PdfPage page : pages) {
            var lines = page.lines();
            var offsetsOnPage = new java.util.HashSet<Integer>();
            for (int i = 0; i < lines.size(); i++) {
                if (i >= HeaderFooterRemover.WINDOW && i < lines.size() - HeaderFooterRemover.WINDOW) {
                    continue;
                }
                var text = lines.get(i).text().strip();
                collect(LEADING_NUMBER.matcher(text), page.pdfPage(), offsetsOnPage);
                collect(TRAILING_NUMBER.matcher(text), page.pdfPage(), offsetsOnPage);
            }
            offsetsOnPage.forEach(offset -> votes.merge(offset, 1, Integer::sum));
        }
        return votes.entrySet().stream()
                .filter(entry -> entry.getValue() >= Math.max(2, pages.size() * MIN_OFFSET_SUPPORT))
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private static void collect(Matcher matcher, int physical, java.util.Set<Integer> offsets) {
        if (matcher.find()) {
            offsets.add(Integer.parseInt(matcher.group(1)) - physical);
        }
    }
}
