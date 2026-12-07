package com.javadocassistant.evaluation.answers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Grille d'évaluation manuelle : {@code size} réponses (ANSWERED ou PARTIAL, hors pièges) tirées au hasard avec
 * une graine fixe. La grille ne contient que des métadonnées (question, statut, sources citées) : le texte des
 * réponses reste dans {@code answers.md}, hors dépôt, car il peut reformuler les livres.
 */
public final class EvaluationGridWriter {

    static final List<String> CRITERIA = List.of("Fidélité aux sources", "Bonne pratique correcte", "Code utile",
            "Erreurs à éviter pertinentes");

    public List<AnswerCheck> pick(List<AnswerCheck> checks, int size, long seed) {
        var candidates = new ArrayList<>(AnswerReportWriter.gradable(checks));
        Collections.shuffle(candidates, new Random(seed));
        var picked = new ArrayList<>(candidates.subList(0, Math.min(size, candidates.size())));
        picked.sort((a, b) -> Integer.compare(checks.indexOf(a), checks.indexOf(b)));
        return picked;
    }

    /**
     * @param answersFile chemin du fichier des réponses complètes, tel qu'il s'affiche dans la grille
     */
    public String grid(String model, String answersFile, List<AnswerCheck> picked, long seed) {
        var text = new StringBuilder();
        text.append("# Grille d'évaluation manuelle des réponses (étape 7)\n\n")
                .append("Modèle : `").append(model).append("` · ").append(picked.size())
                .append(" réponses tirées au hasard (graine ").append(seed)
                .append(") parmi les réponses ANSWERED ou PARTIAL aux vraies questions.\n\n")
                .append("Texte complet des réponses : `").append(answersFile)
                .append("` (non versionné : il peut reformuler les livres), une section par id.\n\n")
                .append("Notes de 1 à 5 :\n\n")
                .append("- **Fidélité aux sources** : 5 = chaque affirmation vient d'un passage cité ; 1 = inventé ou contredit les sources.\n")
                .append("- **Bonne pratique correcte** : 5 = la recommandation des sources (Item, règle, principe), bien appliquée et justifiée ; 1 = absente ou fausse.\n")
                .append("- **Code utile** : 5 = idiomatique, compile, applique la bonne pratique ; 1 = faux ou hors sujet.\n")
                .append("- **Erreurs à éviter pertinentes** : 5 = les vraies erreurs et limites, avec les raisons des sources ; 1 = génériques ou fausses.\n\n");
        text.append("## Synthèse\n\n| Id | ").append(String.join(" | ", CRITERIA)).append(" | Commentaire |\n|---|")
                .append("---|".repeat(CRITERIA.size() + 1)).append('\n');
        picked.forEach(c -> text.append("| ").append(c.id()).append(" |").append("   |".repeat(CRITERIA.size() + 1))
                .append('\n'));
        text.append("| **Moyenne** |").append("   |".repeat(CRITERIA.size() + 1)).append("\n\n");
        for (AnswerCheck c : picked) {
            text.append("## ").append(c.id()).append(" — ").append(c.question()).append("\n\n")
                    .append("- Catégorie : ").append(c.category()).append('\n')
                    .append("- Statut : ").append(c.status()).append('\n')
                    .append("- Vérifications automatiques : citations ").append(c.citationsValid() ? "valides" : "invalides")
                    .append(", source attendue ").append(Boolean.TRUE.equals(c.expectedSourceCited()) ? "citée" : "non citée")
                    .append(", code ").append(AnswerReportWriter.code(c.compilation()).replace("**", ""))
                    .append(c.missingBlocks().isEmpty() ? "" : ", blocs vides : " + String.join(", ", c.missingBlocks()))
                    .append('\n')
                    .append("- Sources citées :\n");
            c.citedSources().forEach(s -> text.append("  - ").append(s).append('\n'));
            text.append("\n| Critère | Note (1-5) | Commentaire |\n|---|---|---|\n");
            CRITERIA.forEach(criterion -> text.append("| ").append(criterion).append(" |  |  |\n"));
            text.append('\n');
        }
        return text.toString();
    }

    public void write(Path file, String content) throws IOException {
        var parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(file, content);
    }
}
