package com.javadocassistant.ingestion.pdf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Supprime les en-têtes et pieds de page répétés ainsi que les numéros de page seuls.
 *
 * <p>Seules les {@value #WINDOW} premières et dernières lignes de chaque page sont candidates.
 * Une ligne est un en-tête si sa forme normalisée (chiffres remplacés par #) se retrouve
 * sur assez de pages : cela couvre « 70 Chapter 4: Comments » comme les titres courants
 * propres à un chapitre. Une ligne courte qui commence ou finit par le numéro imprimé
 * de la page est aussi un en-tête (titre courant d'une section qui ne revient que sur deux pages).
 */
public final class HeaderFooterRemover {

    static final int WINDOW = 3;
    private static final int MIN_REPEATS = 3;
    private static final double MIN_REPEAT_RATIO = 0.01;
    private static final Pattern PAGE_NUMBER_ONLY =
            Pattern.compile("(?i)^\\s*(page\\s+)?(\\d{1,4}|[ivxlcdm]{1,7})\\s*$");
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern NOT_KEPT = Pattern.compile("[^\\p{L}# ]");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final int MAX_HEADER_WORDS = 15;

    /**
     * @param printedPageNumbers numéro imprimé de chaque page, indexé par numéro physique
     */
    public List<PdfPage> clean(List<PdfPage> pages, Map<Integer, String> printedPageNumbers) {
        var repeated = findRepeatedLines(pages);
        var cleaned = new ArrayList<PdfPage>(pages.size());
        for (PdfPage page : pages) {
            var lines = page.lines();
            var kept = new ArrayList<PdfLine>(lines.size());
            for (int i = 0; i < lines.size(); i++) {
                var line = lines.get(i);
                boolean inWindow = i < WINDOW || i >= lines.size() - WINDOW;
                if (inWindow && !line.code()
                        && (isPageNumber(line.text())
                        || repeated.contains(normalize(line.text()))
                        || carriesPageNumber(line.text(), printedPageNumbers.get(page.pdfPage())))) {
                    continue;
                }
                kept.add(line);
            }
            cleaned.add(page.withLines(kept));
        }
        return cleaned;
    }

    static boolean isPageNumber(String line) {
        return PAGE_NUMBER_ONLY.matcher(line).matches();
    }

    /** Vrai pour une ligne courte qui commence ou finit par le numéro imprimé de la page (« 70 Chapter 4 »). */
    static boolean carriesPageNumber(String line, String printedNumber) {
        if (printedNumber == null || printedNumber.isBlank()) {
            return false;
        }
        var text = line.strip();
        if (SPACES.split(text).length > MAX_HEADER_WORDS) {
            return false;
        }
        var number = Pattern.quote(printedNumber.strip());
        // « 70 Chapter 4 », « CHAPTER 4 CLASSES AND INTERFACES80 », « you are here 4 63 »
        return Pattern.compile("(?i)^\\W{0,3}" + number + "(?!\\p{Alnum})").matcher(text).find()
                || Pattern.compile("(?i)(?<!\\d)" + number + "\\W{0,3}$").matcher(text).find();
    }

    /** Forme comparable d'une ligne : minuscules, nombres remplacés par #, ponctuation retirée. */
    static String normalize(String line) {
        var lower = line.toLowerCase(Locale.ROOT).replace('\t', ' ');
        var withoutDigits = DIGITS.matcher(lower).replaceAll("#");
        var lettersOnly = NOT_KEPT.matcher(withoutDigits).replaceAll(" ");
        return SPACES.matcher(lettersOnly).replaceAll(" ").strip();
    }

    private Set<String> findRepeatedLines(List<PdfPage> pages) {
        Map<String, Integer> pagesPerLine = new HashMap<>();
        for (PdfPage page : pages) {
            var seenOnPage = new HashSet<String>();
            var lines = page.lines();
            for (int i = 0; i < lines.size(); i++) {
                if (i >= WINDOW && i < lines.size() - WINDOW) {
                    continue;
                }
                var line = lines.get(i);
                var key = normalize(line.text());
                if (!line.code() && key.chars().anyMatch(Character::isLetter) && seenOnPage.add(key)) {
                    pagesPerLine.merge(key, 1, Integer::sum);
                }
            }
        }
        int threshold = Math.max(MIN_REPEATS, (int) Math.ceil(pages.size() * MIN_REPEAT_RATIO));
        var repeated = new HashSet<String>();
        pagesPerLine.forEach((key, count) -> {
            if (count >= threshold) {
                repeated.add(key);
            }
        });
        return repeated;
    }
}
