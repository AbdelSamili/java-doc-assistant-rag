package com.javadocassistant.generation;

import com.javadocassistant.ingestion.model.SourceType;
import com.javadocassistant.retrieval.SearchResult;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Repère les passages qui portent une recommandation : Item d'Effective Java, règle ou heuristique de Clean Code,
 * règle du style guide, « Design Principle » de Head First Design Patterns, titre à l'impératif (Prefer…, Avoid…).
 * Le prompt les signale au modèle, qui doit les reprendre dans {@code bestPractice}.
 */
public final class Recommendations {

    /** « Item 24: … », « G35: … », « N1: … » (heuristiques de Clean Code : C, E, F, G, J, N, T). */
    private static final Pattern NUMBERED_RULE = Pattern.compile("^(Item \\d+|[CEFGJNT]\\d+)\\s*[:.]");

    /** Titres à l'impératif ou en forme de règle. */
    private static final Pattern IMPERATIVE = Pattern.compile("^(Prefer|Favor|Favour|Avoid|Use|Don'?t|Do not|Do One"
            + "|Never|Always|Consider|Minimize|Make|Keep|Design|Obey|Override|Return|Refer|Beware|Limit|Eliminate"
            + "|Enforce|Write|Program to|Encapsulate|Strive|Have No|Extract|Separate|Choose|Adhere"
            + "|Classes Should|Functions Should|Methods Should)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern DESIGN_PRINCIPLE = Pattern.compile("\\bDesign Principle\\b");

    private Recommendations() {
    }

    public static boolean isRecommendation(SearchResult passage) {
        var source = passage.source();
        if (SourceType.STYLE_GUIDE.label().equals(source.sourceType())) {
            return true; // chaque section du style guide est une règle
        }
        var section = source.section().strip();
        return NUMBERED_RULE.matcher(section).find()
                || IMPERATIVE.matcher(section).find()
                || DESIGN_PRINCIPLE.matcher(passage.text()).find();
    }

    public static boolean anyRecommendation(List<NumberedPassage> passages) {
        return passages.stream().anyMatch(p -> isRecommendation(p.result()));
    }
}
