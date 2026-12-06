package com.javadocassistant.generation;

import java.util.List;

/**
 * Réponse après vérification des références.
 *
 * @param answer  réponse sans les références invalides
 * @param removed nombre de références retirées (numéro hors des passages fournis)
 * @param cited   numéros des passages réellement cités : ordre de la liste {@code citations} du modèle (le plus
 *                pertinent d'abord), puis références du texte absentes de cette liste
 */
public record CitationCheck(StructuredAnswer answer, int removed, List<Integer> cited) {

    public CitationCheck {
        cited = List.copyOf(cited);
    }
}
