package com.javadocassistant.generation;

import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.retrieval.SourceReference;
import java.util.List;

/** Passages factices (textes écrits pour les tests) : un livre, une page dev.java, une règle du style guide. */
public final class TestPassages {

    private TestPassages() {
    }

    public static SearchResult book() {
        return new SearchResult("widgets.pdf#3", 0.71,
                "A widget builder collects optional settings, then creates an immutable widget.",
                new SourceReference("book", "widgets.pdf", "The Widget Book", "2 Widgets", "Item 1: Build widgets",
                        "10", "12", null), 3.2);
    }

    public static SearchResult devJava() {
        return new SearchResult("dev.java/gadgets.md#0", 0.64, "Records are transparent carriers for gadget data.",
                new SourceReference("official-doc", "dev.java/gadgets.md", "Gadgets", "Basics", "Creating gadgets",
                        null, null, "https://dev.java/learn/gadgets/#creating"), 1.1);
    }

    public static SearchResult styleGuide() {
        return new SearchResult("style.html#0", 0.52, "Each line holds at most one hundred characters.",
                new SourceReference("style-guide", "style.html", "Style Guide", "", "Column limit", null, null,
                        "https://example.org/style#limit"), 0.4);
    }

    public static List<SearchResult> three() {
        return List.of(book(), devJava(), styleGuide());
    }

    public static List<NumberedPassage> numbered() {
        return NumberedPassage.number(three());
    }

    /** Réponse valide citant les passages 1 et 2. */
    public static StructuredAnswer answer() {
        return new StructuredAnswer(AnswerStatus.ANSWERED, "A builder gathers optional settings [1].",
                "Immutability [1].", "record Widget(String name) {\n}", List.of("Do not use it for two fields [1]."),
                List.of("dev.java prefers records for plain data [2]."), List.of(1, 2));
    }
}
