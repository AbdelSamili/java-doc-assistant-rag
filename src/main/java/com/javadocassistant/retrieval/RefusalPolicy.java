package com.javadocassistant.retrieval;

import com.javadocassistant.config.AssistantProperties.Refusal;
import com.javadocassistant.config.AssistantProperties.RefusalScore;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Décide si une question sort du corpus : le meilleur score des passages trouvés (cosinus ou reranker)
 * est sous le seuil. Une question refusée ne renvoie aucun passage ; la génération répondra alors
 * qu'elle ne trouve pas la réponse dans les sources, plutôt que de broder sur des passages sans rapport.
 */
public final class RefusalPolicy {

    private final Refusal refusal;

    public RefusalPolicy(Refusal refusal) {
        this.refusal = Objects.requireNonNull(refusal, "refusal");
    }

    /** Les passages tels quels, ou une liste vide si la question est refusée. */
    public List<SearchResult> apply(List<SearchResult> results) {
        return refuses(results) ? List.of() : results;
    }

    /** Vrai si le meilleur score est sous le seuil (ou s'il n'y a aucun passage). */
    public boolean refuses(List<SearchResult> results) {
        if (refusal.score() == RefusalScore.NONE) {
            return false;
        }
        var best = bestScore(results, refusal.score());
        return best.isEmpty() || best.getAsDouble() < refusal.threshold();
    }

    /** Meilleur score des passages pour le score demandé ; vide si aucun passage ne le porte. */
    public static OptionalDouble bestScore(List<SearchResult> results, RefusalScore score) {
        return switch (score) {
            case NONE -> OptionalDouble.empty();
            case COSINE -> results.stream().mapToDouble(SearchResult::score).max();
            case RERANKER -> results.stream().filter(SearchResult::hasRerankScore)
                    .mapToDouble(SearchResult::rerankScore).max();
        };
    }

    public String describe() {
        return refusal.score() == RefusalScore.NONE ? "aucun refus"
                : "refus si meilleur score %s < %s".formatted(refusal.score().name().toLowerCase(java.util.Locale.ROOT),
                        refusal.threshold());
    }
}
