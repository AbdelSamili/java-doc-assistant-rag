package com.javadocassistant.ingestion.model;

/** Nature d'une source du corpus, telle qu'elle apparaît dans les métadonnées des chunks. */
public enum SourceType {
    BOOK("book"),
    OFFICIAL_DOC("official-doc"),
    STYLE_GUIDE("style-guide");

    private final String label;

    SourceType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
