package com.javadocassistant.ingestion.model;

import java.util.Objects;

/**
 * Position d'un passage dans un PDF.
 *
 * @param pdfPage numéro de page physique dans le fichier (à partir de 1)
 * @param label   numéro imprimé sur la page (« 70 », « xii »…), ou le numéro physique à défaut
 */
public record PageRef(int pdfPage, String label) {

    public PageRef {
        if (pdfPage < 1) {
            throw new IllegalArgumentException("pdfPage doit être >= 1 : " + pdfPage);
        }
        Objects.requireNonNull(label, "label");
    }
}
