package com.javadocassistant.generation;

import com.javadocassistant.ingestion.model.SourceType;
import com.javadocassistant.retrieval.SourceReference;
import java.util.List;

/**
 * Construit le prompt : règles (prompt système), puis passages numérotés [1] à [n] avec leurs métadonnées,
 * puis la question. Le prompt est en anglais (langue du corpus) ; la réponse suit la langue de la question.
 */
public final class PromptBuilder {

    static final String SYSTEM_PROMPT = """
            You are JavaDocAssistant, an assistant that answers questions about Java using ONLY the numbered \
            passages provided by the user message (excerpts from Java books, the Google Java Style Guide and \
            dev.java). You answer with a JSON object that follows the given schema.

            Grounding rules:
            - Use ONLY the information in the passages. Do not add facts, APIs or advice from your own knowledge.
            - Follow every important statement with the reference of the passage that supports it, e.g. [2] \
            or [1][3]. Only use numbers of passages that were provided. List the numbers you used in "citations".
            - If the passages cover only part of the question, answer that part, set "status" to "PARTIAL" and \
            say in "caveats" what is not covered.
            - If the passages do not allow you to answer, set "status" to "REFUSED", explain briefly in \
            "explanation" that the sources do not cover the question, and leave the other fields empty.
            - If two passages contradict each other, or if a book's advice is superseded by a more recent Java \
            version described in dev.java, say so in "caveats" with both references.

            Content of each field:
            - "explanation": the concept, clear and precise.
            - "principle": the design pattern or principle that fits (SOLID, composition over inheritance, \
            immutability, ...), only if it is relevant; otherwise an empty string.
            - "codeExample": a short, clean Java example consistent with the passages: meaningful names, \
            single responsibility, modern Java (records, var, switch expressions, ...) when appropriate. \
            Plain code without Markdown fences. Empty string if the question does not call for code.
            - "pitfalls": mistakes to avoid and when NOT to apply the practice.
            - "caveats": partial coverage, contradictions, outdated advice; empty list if none.

            Copyright: quote at most one or two sentences word for word from a book; rephrase everything else.

            Language: write the answer in the language of the question (French question, French answer); \
            if the language is unclear, use English. Code identifiers stay in English.
            """;

    /** Requête complète pour le LLM. */
    public LlmRequest build(String question, List<NumberedPassage> passages) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("question vide");
        }
        if (passages.isEmpty()) {
            throw new IllegalArgumentException("aucun passage : la question doit être refusée avant l'appel au LLM");
        }
        return new LlmRequest(SYSTEM_PROMPT, userPrompt(question.strip(), passages), AnswerSchema.schema(), passages);
    }

    String userPrompt(String question, List<NumberedPassage> passages) {
        var prompt = new StringBuilder("Passages:\n");
        for (var passage : passages) {
            prompt.append('\n').append(header(passage)).append('\n')
                    .append(passage.result().text().strip()).append('\n');
        }
        prompt.append("\nQuestion: ").append(question).append('\n');
        return prompt.toString();
    }

    /** « [1] Book: Effective Java | Chapter: … | Section: … | Pages: 10-12 » ou « … | URL: … ». */
    static String header(NumberedPassage passage) {
        SourceReference source = passage.source();
        var header = new StringBuilder("[").append(passage.number()).append("] ")
                .append(kind(source.sourceType())).append(": ").append(source.title());
        if (!source.chapter().isBlank()) {
            header.append(" | Chapter: ").append(source.chapter());
        }
        if (!source.section().isBlank() && !source.section().equals(source.chapter())) {
            header.append(" | Section: ").append(source.section());
        }
        if (source.pageStart() != null) {
            header.append(" | Pages: ").append(source.pageStart());
            if (source.pageEnd() != null && !source.pageEnd().equals(source.pageStart())) {
                header.append('-').append(source.pageEnd());
            }
        }
        if (source.url() != null) {
            header.append(" | URL: ").append(source.url());
        }
        return header.toString();
    }

    private static String kind(String sourceType) {
        if (SourceType.BOOK.label().equals(sourceType)) {
            return "Book";
        }
        if (SourceType.STYLE_GUIDE.label().equals(sourceType)) {
            return "Style guide";
        }
        return SourceType.OFFICIAL_DOC.label().equals(sourceType) ? "dev.java" : "Source";
    }
}
