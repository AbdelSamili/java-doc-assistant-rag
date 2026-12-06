package com.javadocassistant.service;

/** L'index (chunks.jsonl, manifest.json) n'existe pas ou est illisible : l'ingestion n'a pas été lancée. */
public class IndexNotAvailableException extends RuntimeException {

    public IndexNotAvailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public IndexNotAvailableException(String message) {
        super(message);
    }
}
