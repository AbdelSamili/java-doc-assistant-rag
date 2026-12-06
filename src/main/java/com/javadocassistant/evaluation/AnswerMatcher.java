package com.javadocassistant.evaluation;

import com.javadocassistant.retrieval.SourceReference;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Décide si un passage retrouvé correspond à une réponse attendue.
 *
 * <p>La source doit correspondre (nom de fichier, ou préfixe d'URL pour dev.java), puis :
 * <ul>
 *   <li>si une section est attendue : une des parties du nom de section du passage (les sections
 *       fusionnées sont jointes par « ; ») commence par elle ; ou, pour un livre, le chapitre
 *       correspond et les pages du passage recoupent la plage attendue ;</li>
 *   <li>sinon : le chapitre correspond (s'il est donné) et les pages recoupent la plage (si elle est donnée).</li>
 * </ul>
 * Les comparaisons ignorent la casse et les apostrophes typographiques ; « Item 1 » ne correspond pas
 * à « Item 10 », mais « 4.8.4 » correspond à « 4.8.4.1 ».
 */
public final class AnswerMatcher {

    private static final String MERGED_SECTIONS_SEPARATOR = " ; ";

    public boolean matchesAny(List<ExpectedAnswer> expected, SourceReference found) {
        return expected.stream().anyMatch(answer -> matches(answer, found));
    }

    public boolean matches(ExpectedAnswer expected, SourceReference found) {
        if (!sameSource(expected, found)) {
            return false;
        }
        boolean chapterMatches = expected.chapter() == null || startsWithWord(found.chapter(), expected.chapter());
        boolean pagesOverlap = pagesOverlap(expected, found);
        if (expected.section() != null) {
            boolean sectionMatches = sectionParts(found).stream()
                    .anyMatch(part -> startsWithWord(part, expected.section()));
            boolean samePlaceInBook = expected.chapter() != null && expected.pages() != null
                    && chapterMatches && pagesOverlap;
            return sectionMatches || samePlaceInBook;
        }
        return chapterMatches && (expected.pages() == null || pagesOverlap);
    }

    private static boolean sameSource(ExpectedAnswer expected, SourceReference found) {
        if (expected.isUrl()) {
            return found.url() != null && found.url().startsWith(expected.source());
        }
        return expected.source().equalsIgnoreCase(found.sourceId());
    }

    private static List<String> sectionParts(SourceReference found) {
        return Arrays.stream(found.section().split(MERGED_SECTIONS_SEPARATOR)).map(String::strip).toList();
    }

    private static boolean pagesOverlap(ExpectedAnswer expected, SourceReference found) {
        var expectedRange = expected.pageRange();
        var foundRange = PageRange.of(found.pageStart(), found.pageEnd());
        return expectedRange.isPresent() && foundRange.isPresent() && expectedRange.get().overlaps(foundRange.get());
    }

    /** Vrai si {@code text} commence par {@code prefix}, suivi d'une fin ou d'un caractère qui n'est ni lettre ni chiffre. */
    static boolean startsWithWord(String text, String prefix) {
        var normalizedText = normalize(text);
        var normalizedPrefix = normalize(prefix);
        if (!normalizedText.startsWith(normalizedPrefix)) {
            return false;
        }
        if (normalizedText.length() == normalizedPrefix.length()) {
            return true;
        }
        return !Character.isLetterOrDigit(normalizedText.charAt(normalizedPrefix.length()));
    }

    private static String normalize(String text) {
        return text == null ? "" : text.strip().replace('’', '\'').toLowerCase(Locale.ROOT);
    }
}
