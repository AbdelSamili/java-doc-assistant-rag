package com.javadocassistant.retrieval;

import com.javadocassistant.config.AssistantProperties.Diversity;
import com.javadocassistant.config.AssistantProperties.Hybrid;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.store.embedding.CosineSimilarity;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Chaîne de recherche, chaque étape activable par configuration :
 *
 * <ol>
 *   <li>candidats de la recherche vectorielle ;</li>
 *   <li>hybride : candidats plein texte, puis fusion RRF des deux classements ;</li>
 *   <li>dédoublonnage : au plus N passages par section ;</li>
 *   <li>MMR : choix des k passages en équilibrant pertinence et diversité ;</li>
 *   <li>filtre : similarité cosinus avec la question au moins égale au score minimal.</li>
 * </ol>
 *
 * Le score renvoyé reste la similarité cosinus (calculée aussi pour les passages trouvés par le plein
 * texte), pour que le seuil {@code min-score} garde le même sens quelle que soit la chaîne.
 * Sans hybride ni diversité, c'est exactement la recherche vectorielle seule.
 */
public final class RetrievalPipeline {

    private final VectorSearchService vectorSearch;
    private final TextSearch textSearch;
    private final Hybrid hybrid;
    private final Diversity diversity;
    private final double minScore;

    /**
     * @param textSearch recherche plein texte, ou {@code null} si le stockage n'en offre pas (hybride alors refusé)
     */
    public RetrievalPipeline(VectorSearchService vectorSearch, TextSearch textSearch, Hybrid hybrid,
            Diversity diversity, double minScore) {
        this.vectorSearch = Objects.requireNonNull(vectorSearch, "vectorSearch");
        this.hybrid = Objects.requireNonNull(hybrid, "hybrid");
        this.diversity = Objects.requireNonNull(diversity, "diversity");
        if (hybrid.enabled() && textSearch == null) {
            throw new IllegalArgumentException("Recherche hybride demandée sans recherche plein texte");
        }
        this.textSearch = textSearch;
        this.minScore = minScore;
    }

    /** Les {@code k} meilleurs passages au-dessus du score minimal configuré. */
    public List<SearchResult> search(String question, int k) {
        return search(question, k, minScore);
    }

    /** Variante avec un score minimal explicite (l'évaluation demande les résultats sans filtre). */
    public List<SearchResult> search(String question, int k, double minCosine) {
        if (k <= 0) {
            throw new IllegalArgumentException("k doit être > 0 : " + k);
        }
        if (!hybrid.enabled() && diversity.maxPerSection() == 0 && !diversity.mmrEnabled()) {
            return vectorSearch.search(question, k, minCosine);
        }
        var query = vectorSearch.embedQuestion(question);
        var vectorCandidates = vectorSearch.candidates(query, Math.max(k, hybrid.vectorCandidates()));
        List<RankedCandidate> ranked = hybrid.enabled()
                ? new ReciprocalRankFusion(hybrid.rrfK()).fuse(List.of(vectorCandidates,
                        textSearch.candidates(question.strip(), Math.max(k, hybrid.textCandidates()))))
                : byCosine(query, vectorCandidates);
        ranked = new SectionDeduplicator(diversity.maxPerSection()).limit(ranked);
        var chosen = diversity.mmrEnabled()
                ? new MaximalMarginalRelevance(diversity.mmrLambda()).select(ranked, k)
                : ranked.subList(0, Math.min(k, ranked.size()));

        var results = new ArrayList<SearchResult>();
        for (RankedCandidate r : chosen) {
            var candidate = r.candidate();
            double cosine = CosineSimilarity.between(query, candidate.embedding());
            if (cosine >= minCosine) {
                results.add(new SearchResult(candidate.id(), cosine, candidate.text(), candidate.source()));
            }
        }
        return List.copyOf(results);
    }

    public String describe() {
        var steps = new ArrayList<String>();
        steps.add(hybrid.enabled()
                ? "hybride RRF (k=%d, %d vecteur + %d plein texte)".formatted(hybrid.rrfK(), hybrid.vectorCandidates(),
                        hybrid.textCandidates())
                : "vectorielle");
        if (diversity.maxPerSection() > 0) {
            steps.add("max %d/section".formatted(diversity.maxPerSection()));
        }
        if (diversity.mmrEnabled()) {
            steps.add("MMR λ=%.2f".formatted(diversity.mmrLambda()));
        }
        return String.join(" → ", steps);
    }

    private static List<RankedCandidate> byCosine(Embedding query, List<Candidate> candidates) {
        return candidates.stream()
                .map(candidate -> new RankedCandidate(candidate, CosineSimilarity.between(query, candidate.embedding())))
                .toList();
    }
}
