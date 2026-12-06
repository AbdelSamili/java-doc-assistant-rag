package com.javadocassistant.generation;

import java.util.List;

/**
 * Réponse après vérification des références.
 *
 * @param answer  réponse sans les références invalides
 * @param removed nombre de références retirées (numéro hors des passages fournis)
 * @param cited   numéros des passages réellement cités (texte ou liste {@code citations}), triés
 */
public record CitationCheck(StructuredAnswer answer, int removed, List<Integer> cited) {

    public CitationCheck {
        cited = List.copyOf(cited);
    }
}
