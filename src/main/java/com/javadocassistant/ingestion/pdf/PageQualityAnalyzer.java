package com.javadocassistant.ingestion.pdf;

/**
 * Mesure la lisibilité du texte extrait d'une page : part de caractères de contrôle,
 * de remplacement (U+FFFD), de zone privée ou non assignés parmi les caractères non blancs.
 * Ces caractères apparaissent quand une police n'a pas de table Unicode.
 */
public final class PageQualityAnalyzer {

    private final double maxUnreadableRatio;

    public PageQualityAnalyzer(double maxUnreadableRatio) {
        if (maxUnreadableRatio < 0 || maxUnreadableRatio > 1) {
            throw new IllegalArgumentException("Seuil invalide : " + maxUnreadableRatio);
        }
        this.maxUnreadableRatio = maxUnreadableRatio;
    }

    public double unreadableRatio(String text) {
        int total = 0;
        int unreadable = 0;
        for (int codePoint : text.codePoints().toArray()) {
            if (Character.isWhitespace(codePoint) && !isUnreadable(codePoint)) {
                continue;
            }
            total++;
            if (isUnreadable(codePoint)) {
                unreadable++;
            }
        }
        return total == 0 ? 0.0 : (double) unreadable / total;
    }

    /** Vrai si la page est gardée (ratio inférieur ou égal au seuil). */
    public boolean isReadable(String text) {
        return unreadableRatio(text) <= maxUnreadableRatio;
    }

    /** Retire les caractères illisibles résiduels d'une page gardée. */
    public static String stripUnreadable(String text) {
        var result = new StringBuilder(text.length());
        text.codePoints().filter(codePoint -> !isUnreadable(codePoint)).forEach(result::appendCodePoint);
        return result.toString();
    }

    static boolean isUnreadable(int codePoint) {
        if (codePoint == '\n' || codePoint == '\r' || codePoint == '\t') {
            return false;
        }
        return Character.getType(codePoint) == Character.CONTROL
                || codePoint == 0xFFFD
                || (codePoint >= 0xE000 && codePoint <= 0xF8FF)
                || !Character.isDefined(codePoint);
    }
}
