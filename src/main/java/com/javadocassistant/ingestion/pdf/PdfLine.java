package com.javadocassistant.ingestion.pdf;

/**
 * Ligne de texte extraite d'une page PDF.
 *
 * @param code           vrai si la majorité des glyphes sont dans une police à chasse fixe
 * @param paragraphStart vrai si PDFBox a détecté un début de paragraphe sur cette ligne
 */
public record PdfLine(String text, boolean code, boolean paragraphStart) {

    public PdfLine withText(String newText) {
        return new PdfLine(newText, code, paragraphStart);
    }
}
