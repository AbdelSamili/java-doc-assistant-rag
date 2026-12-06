/**
 * Stockage PGVector ({@code assistant.store=pgvector}) : schéma de la table des chunks (index HNSW, colonne
 * {@code tsvector}), chargement depuis l'index JSON déjà calculé, recherche plein texte simple et contrôle
 * de cohérence avec le stockage en mémoire.
 */
package com.javadocassistant.store;
