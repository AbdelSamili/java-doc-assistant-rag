package com.javadocassistant.generation;

/** La génération a échoué : appel au LLM en erreur, ou réponse invalide après la nouvelle tentative. */
public class GenerationException extends RuntimeException {

    public GenerationException(String message) {
        super(message);
    }

    public GenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
