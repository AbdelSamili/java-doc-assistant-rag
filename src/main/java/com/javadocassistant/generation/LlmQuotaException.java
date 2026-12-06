package com.javadocassistant.generation;

/** Quota du LLM épuisé (HTTP 429) : on ne réessaie pas, pour ne pas aggraver le dépassement. */
public class LlmQuotaException extends GenerationException {

    public LlmQuotaException(String message, Throwable cause) {
        super(message, cause);
    }
}
