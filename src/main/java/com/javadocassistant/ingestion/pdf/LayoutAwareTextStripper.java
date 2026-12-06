package com.javadocassistant.ingestion.pdf;

import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Extrait le texte page par page et ligne par ligne, en marquant les lignes écrites
 * dans une police à chasse fixe (le code dans les livres).
 */
public class LayoutAwareTextStripper extends PDFTextStripper {

    /** Polices de code courantes ; American Typewriter est une police proportionnelle décorative. */
    private static final Pattern MONOSPACE_NAME =
            Pattern.compile("(?i)(courier|mono|consol|typewriter|menlo|inconsolata|letter ?gothic)");
    private static final Pattern NOT_MONOSPACE_NAME = Pattern.compile("(?i)americantypewriter");

    private final Map<PDFont, Boolean> monospaceByFont = new IdentityHashMap<>();
    private final List<PdfPage> pages = new ArrayList<>();
    private List<PdfLine> currentLines = new ArrayList<>();
    private final StringBuilder currentLine = new StringBuilder();
    private int monospaceGlyphs;
    private int totalGlyphs;
    private boolean paragraphPending;

    public LayoutAwareTextStripper() {
        setSortByPosition(false);
    }

    /** Toutes les pages du document, dans l'ordre. */
    public List<PdfPage> extract(PDDocument document) throws IOException {
        pages.clear();
        writeText(document, Writer.nullWriter());
        return List.copyOf(pages);
    }

    @Override
    protected void startPage(PDPage page) {
        currentLines = new ArrayList<>();
        resetLine();
    }

    @Override
    protected void endPage(PDPage page) {
        flushLine();
        pages.add(new PdfPage(getCurrentPageNo(), currentLines));
    }

    @Override
    protected void writeString(String text, List<TextPosition> textPositions) {
        currentLine.append(text);
        for (TextPosition position : textPositions) {
            totalGlyphs++;
            if (isMonospace(position.getFont())) {
                monospaceGlyphs++;
            }
        }
    }

    @Override
    protected void writeWordSeparator() {
        currentLine.append(' ');
    }

    @Override
    protected void writeLineSeparator() {
        flushLine();
    }

    @Override
    protected void writeParagraphStart() {
        flushLine();
        paragraphPending = true;
    }

    @Override
    protected void writeParagraphEnd() {
        flushLine();
    }

    @Override
    protected void writePageStart() {
        // pas de séparateur : les pages sont collectées séparément
    }

    @Override
    protected void writePageEnd() {
        // idem
    }

    private void flushLine() {
        var text = currentLine.toString().stripTrailing();
        if (!text.isBlank()) {
            boolean code = totalGlyphs > 0 && monospaceGlyphs * 2 > totalGlyphs;
            currentLines.add(new PdfLine(text, code, paragraphPending));
            paragraphPending = false;
        }
        resetLine();
    }

    private void resetLine() {
        currentLine.setLength(0);
        monospaceGlyphs = 0;
        totalGlyphs = 0;
    }

    private boolean isMonospace(PDFont font) {
        return monospaceByFont.computeIfAbsent(font, LayoutAwareTextStripper::detectMonospace);
    }

    private static boolean detectMonospace(PDFont font) {
        String name = font.getName() == null ? "" : font.getName();
        if (NOT_MONOSPACE_NAME.matcher(name).find()) {
            return false;
        }
        PDFontDescriptor descriptor = font.getFontDescriptor();
        return MONOSPACE_NAME.matcher(name).find() || (descriptor != null && descriptor.isFixedPitch());
    }
}
