package com.javadocassistant.generation;

import com.javadocassistant.retrieval.SearchResult;
import com.javadocassistant.retrieval.SourceReference;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

/** Passage donné au modèle sous le numéro {@code number} (référence [n] dans la réponse). */
public record NumberedPassage(int number, SearchResult result) {

    public NumberedPassage {
        if (number < 1) {
            throw new IllegalArgumentException("numéro de passage >= 1 : " + number);
        }
        Objects.requireNonNull(result, "result");
    }

    public SourceReference source() {
        return result.source();
    }

    /** Numérote les passages à partir de 1, dans l'ordre de la recherche. */
    public static List<NumberedPassage> number(List<SearchResult> results) {
        return IntStream.range(0, results.size())
                .mapToObj(i -> new NumberedPassage(i + 1, results.get(i)))
                .toList();
    }
}
