package com.javadocassistant.api;

import com.javadocassistant.generation.TestPassages;
import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.retrieval.SourceReference;
import com.javadocassistant.service.AssistantAnswer;
import com.javadocassistant.service.GenerationStats;
import java.util.List;

/** Réponses factices (textes écrits pour les tests) servies par les doublures des services. */
final class ApiTestData {

    static final String LONG_BOOK_TEXT = ("A long copyrighted looking sentence that must never leave the server"
            + " in full. ").repeat(12);

    private ApiTestData() {
    }

    static AssistantAnswer answered() {
        var passages = TestPassages.numbered();
        return new AssistantAnswer("How do I use a builder?", TestPassages.answer(), passages,
                passages.subList(0, 2), 1, false, new GenerationStats("mock", 1, false, 12, 34, 100, 200, 5));
    }

    /** Passage de livre dont le texte dépasse largement 250 caractères. */
    static SearchResult longBookPassage() {
        return new SearchResult("widgets.pdf#9", 0.8, LONG_BOOK_TEXT,
                new SourceReference("book", "widgets.pdf", "The Widget Book", "2 Widgets", "Item 9: Long", "30", "31",
                        null));
    }

    static List<SearchResult> passages() {
        return List.of(longBookPassage(), TestPassages.devJava(), TestPassages.styleGuide());
    }
}
