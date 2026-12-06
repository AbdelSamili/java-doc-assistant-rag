package com.javadocassistant.generation;

/** Sortie du LLM qui n'est pas un JSON conforme au schéma de réponse. */
public class InvalidAnswerException extends RuntimeException {

    public InvalidAnswerException(String message) {
        super(message);
    }

    public InvalidAnswerException(String message, Throwable cause) {
        super(message, cause);
    }
}
