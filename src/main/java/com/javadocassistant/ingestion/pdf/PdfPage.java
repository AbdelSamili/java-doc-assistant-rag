package com.javadocassistant.ingestion.pdf;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Page extraite d'un PDF.
 *
 * @param pdfPage numéro physique de la page (à partir de 1)
 */
public record PdfPage(int pdfPage, List<PdfLine> lines) {

    public PdfPage {
        lines = List.copyOf(lines);
    }

    public String text() {
        return lines.stream().map(PdfLine::text).collect(Collectors.joining("\n"));
    }

    public PdfPage withLines(List<PdfLine> newLines) {
        return new PdfPage(pdfPage, newLines);
    }
}
