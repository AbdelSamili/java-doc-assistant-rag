package com.javadocassistant.retrieval;

import java.util.List;

/** Recherche lexicale (plein texte) : les passages qui partagent des mots avec la question, du plus au moins pertinent. */
@FunctionalInterface
public interface TextSearch {

    List<Candidate> candidates(String question, int limit);
}
