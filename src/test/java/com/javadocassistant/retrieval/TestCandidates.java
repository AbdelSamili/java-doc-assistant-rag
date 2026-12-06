package com.javadocassistant.retrieval;

import dev.langchain4j.data.embedding.Embedding;
import java.util.Arrays;
import java.util.List;

/** Candidats factices pour les tests de fusion et de diversité : source, section et vecteur choisis à la main. */
final class TestCandidates {

    private TestCandidates() {
    }

    static Candidate candidate(String id, String section, float... vector) {
        var source = new SourceReference("book", "widgets.pdf", "The Widget Book", "2 Widgets", section, "10", "12",
                null);
        return new Candidate(id, "text of " + id, source, Embedding.from(vector));
    }

    static Candidate candidate(String id) {
        return candidate(id, "Section " + id, 1, 0);
    }

    static List<Candidate> candidates(String... ids) {
        return Arrays.stream(ids).map(TestCandidates::candidate).toList();
    }

    static List<RankedCandidate> ranked(Candidate... candidates) {
        int n = candidates.length;
        return java.util.stream.IntStream.range(0, n)
                .mapToObj(i -> new RankedCandidate(candidates[i], n - i))
                .toList();
    }

    static List<String> ids(List<RankedCandidate> ranked) {
        return ranked.stream().map(r -> r.candidate().id()).toList();
    }
}
