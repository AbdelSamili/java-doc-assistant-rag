package com.javadocassistant.retrieval;

import com.javadocassistant.config.AssistantProperties.Retrieval;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.store.embedding.CosineSimilarity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

/**
 * Chaîne de recherche, chaque étape activable par configuration :
 *
 * <ol>
 *   <li>candidats de la recherche vectorielle ;</li>
 *   <li>hybride : candidats plein texte, puis fusion RRF des deux classements ;</li>
 *   <li>reranker : le cross-encoder relit les meilleurs candidats avec la question et les reclasse ;</li>
 *   <li>dédoublonnage : au plus N passages par section ;</li>
 *   <li>MMR : choix des k passages en équilibrant pertinence et diversité ;</li>
 *   <li>filtre : similarité cosinus avec la question au moins égale au score minimal ;</li>
 *   <li>refus : aucun passage si le meilleur score (cosinus ou reranker) est sous le seuil.</li>
 * </ol>
 *
 * Le score renvoyé reste la similarité cosinus (calculée aussi pour les passages trouvés par le plein
 * texte) ; le score du reranker est fourni à part. Sans hybride, reranker ni diversité, c'est exactement
 * la recherche vectorielle seule.
 */
public final class RetrievalPipeline {

    private final VectorSearchService vectorSearch;
    private final TextSearch textSearch;
    private final Reranker reranker;
    private final Retrieval settings;
    private final RefusalPolicy refusal;

    /**
     * @param textSearch recherche plein texte, ou {@code null} si le stockage n'en offre pas (hybride alors refusé)
     * @param reranker   cross-encoder, ou {@code null} s'il n'est pas chargé (reranking alors refusé)
     */
    public RetrievalPipeline(VectorSearchService vectorSearch, TextSearch textSearch, Reranker reranker,
            Retrieval settings) {
        this.vectorSearch = Objects.requireNonNull(vectorSearch, "vectorSearch");
        this.settings = Objects.requireNonNull(settings, "settings");
        if (settings.hybrid().enabled() && textSearch == null) {
            throw new IllegalArgumentException("Recherche hybride demandée sans recherche plein texte");
        }
        if (settings.rerank().enabled() && reranker == null) {
            throw new IllegalArgumentException("Reranking demandé sans reranker chargé");
        }
        this.textSearch = textSearch;
        this.reranker = reranker;
        this.refusal = new RefusalPolicy(settings.refusal());
    }

    /**
     * Les {@code k} meilleurs passages au-dessus du score minimal configuré, ou aucun si la question est
     * refusée (meilleur score sous le seuil de refus).
     */
    public List<SearchResult> search(String question, int k) {
        return refusal.apply(search(question, k, settings.minScore()));
    }

    /** Variante sans refus, avec un score minimal explicite (l'évaluation demande les résultats sans filtre). */
    public List<SearchResult> search(String question, int k, double minCosine) {
        if (k <= 0) {
            throw new IllegalArgumentException("k doit être > 0 : " + k);
        }
        var hybrid = settings.hybrid();
        var diversity = settings.diversity();
        var rerank = settings.rerank();
        if (!hybrid.enabled() && !rerank.enabled() && diversity.maxPerSection() == 0 && !diversity.mmrEnabled()) {
            return vectorSearch.search(question, k, minCosine);
        }
        var query = vectorSearch.embedQuestion(question);
        boolean reorder = rerank.enabled() && rerank.reorder();
        int vectorCount = Math.max(k, reorder ? rerank.candidates() : hybrid.vectorCandidates());
        var vectorCandidates = vectorSearch.candidates(query, vectorCount);
        List<RankedCandidate> ranked = hybrid.enabled()
                ? new ReciprocalRankFusion(hybrid.rrfK()).fuse(List.of(vectorCandidates,
                        textSearch.candidates(question.strip(), Math.max(k, hybrid.textCandidates()))))
                : byCosine(query, vectorCandidates);
        Map<String, Double> rerankScores = Map.of();
        if (reorder) {
            ranked = rerank(question, ranked.subList(0, Math.min(Math.max(k, rerank.candidates()), ranked.size())));
            rerankScores = scoresById(ranked);
        }
        ranked = new SectionDeduplicator(diversity.maxPerSection()).limit(ranked);
        var chosen = diversity.mmrEnabled()
                ? new MaximalMarginalRelevance(diversity.mmrLambda()).select(ranked, k)
                : ranked.subList(0, Math.min(k, ranked.size()));
        if (rerank.enabled() && !reorder) {
            rerankScores = scoresById(rerank(question, chosen)); // score seul : l'ordre choisi est gardé
        }

        var results = new ArrayList<SearchResult>();
        for (RankedCandidate r : chosen) {
            var candidate = r.candidate();
            double cosine = CosineSimilarity.between(query, candidate.embedding());
            if (cosine >= minCosine) {
                results.add(new SearchResult(candidate.id(), cosine, candidate.text(), candidate.source(),
                        rerankScores.getOrDefault(candidate.id(), Double.NaN)));
            }
        }
        return List.copyOf(results);
    }

    /** Candidats reclassés par le reranker : score = score du cross-encoder, du plus au moins pertinent. */
    private List<RankedCandidate> rerank(String question, List<RankedCandidate> ranked) {
        var candidates = ranked.stream().map(RankedCandidate::candidate).toList();
        var scores = reranker.scores(question.strip(), candidates);
        if (scores.length != candidates.size()) {
            throw new IllegalStateException("Le reranker doit renvoyer un score par passage");
        }
        return IntStream.range(0, candidates.size())
                .mapToObj(i -> new RankedCandidate(candidates.get(i), scores[i]))
                .sorted(Comparator.comparingDouble(RankedCandidate::score).reversed())
                .toList();
    }

    private static Map<String, Double> scoresById(List<RankedCandidate> ranked) {
        var scores = new HashMap<String, Double>();
        ranked.forEach(r -> scores.put(r.candidate().id(), r.score()));
        return scores;
    }

    public String describe() {
        var hybrid = settings.hybrid();
        var diversity = settings.diversity();
        var steps = new ArrayList<String>();
        steps.add(hybrid.enabled()
                ? "hybride RRF (k=%d, %d vecteur + %d plein texte)".formatted(hybrid.rrfK(), hybrid.vectorCandidates(),
                        hybrid.textCandidates())
                : "vectorielle");
        if (settings.rerank().enabled() && settings.rerank().reorder()) {
            steps.add("reranker (%d candidats)".formatted(settings.rerank().candidates()));
        }
        if (diversity.maxPerSection() > 0) {
            steps.add("max %d/section".formatted(diversity.maxPerSection()));
        }
        if (diversity.mmrEnabled()) {
            steps.add("MMR λ=%.2f".formatted(diversity.mmrLambda()));
        }
        if (settings.rerank().enabled() && !settings.rerank().reorder()) {
            steps.add("score reranker (sans reclassement)");
        }
        return String.join(" → ", steps);
    }

    /** Description de la règle de refus appliquée par {@link #search(String, int)}. */
    public String describeRefusal() {
        return refusal.describe();
    }

    private static List<RankedCandidate> byCosine(Embedding query, List<Candidate> candidates) {
        return candidates.stream()
                .map(candidate -> new RankedCandidate(candidate, CosineSimilarity.between(query, candidate.embedding())))
                .toList();
    }
}
