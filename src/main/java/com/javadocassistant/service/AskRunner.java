package com.javadocassistant.service;

import com.javadocassistant.generation.GenerationException;
import com.javadocassistant.generation.NumberedPassage;
import java.io.PrintStream;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Question en console avec le profil {@code ask} : les arguments qui ne sont pas des options forment la question.
 *
 * <pre>
 * mvn spring-boot:run -Dspring-boot.run.profiles=ask "-Dspring-boot.run.arguments=How do I use a builder?"
 * </pre>
 */
@Component
@Profile("ask")
class AskRunner implements ApplicationRunner {

    private final AnswerService answerService;
    private final PrintStream out = System.out;

    AskRunner(AnswerService answerService) {
        this.answerService = answerService;
    }

    @Override
    public void run(ApplicationArguments args) {
        var question = String.join(" ", args.getNonOptionArgs()).strip();
        if (question.isEmpty()) {
            out.println("Aucune question. Exemple : \"-Dspring-boot.run.arguments=How do I use a builder?\"");
            return;
        }
        try {
            print(answerService.ask(question));
        } catch (GenerationException e) {
            out.printf("%nQuestion : %s%nÉchec de la génération : %s%n", question, e.getMessage());
        }
    }

    private void print(AssistantAnswer result) {
        var answer = result.answer();
        out.printf("%nQuestion : %s%nStatut   : %s%n", result.question(), answer.status());
        section("1. Explication", answer.explanation());
        if (!result.refused()) {
            section("2. Bonne pratique / principe", answer.bestPractice().isBlank()
                    ? "(aucune recommandation dans les passages)" : answer.bestPractice());
            if (result.bestPracticeMissing()) {
                out.println("[!] Un passage fourni porte une recommandation, mais le modèle ne l'a pas reprise.");
            }
            section("3. Exemple de code", answer.codeExample().isBlank() ? "(aucun)" : answer.codeExample());
            list("4. Erreurs à éviter / quand ne pas l'utiliser", answer.pitfalls());
        }
        if (!answer.caveats().isEmpty()) {
            list("Remarques (couverture partielle, contradictions, version de Java)", answer.caveats());
        }
        sources(result);
        var stats = result.stats();
        out.printf("%n---%nModèle %s | appels LLM %d%s | recherche %d ms | LLM %d ms | tokens entrée %d, sortie %d,"
                        + " raisonnement %d | références retirées %d%n",
                stats.model(), stats.llmCalls(), stats.fromCache() ? " (cache)" : "", stats.searchMillis(),
                stats.llmMillis(), stats.inputTokens(), stats.outputTokens(), stats.thoughtTokens(),
                result.removedCitations());
    }

    private void sources(AssistantAnswer result) {
        out.printf("%n== 5. Sources (la plus pertinente d'abord) ==%n");
        if (result.passages().isEmpty()) {
            out.println("(aucun passage assez proche : la question sort des sources)");
            return;
        }
        if (result.cited().isEmpty()) {
            out.println("(aucun passage cité)");
        }
        result.cited().forEach(passage -> out.printf("[%d] %s%n", passage.number(), passage.source().citation()));
        List<NumberedPassage> unused = result.passages().stream().filter(p -> !result.cited().contains(p)).toList();
        if (!unused.isEmpty()) {
            out.println("Passages fournis mais non cités :");
            unused.forEach(passage -> out.printf("  [%d] %s%n", passage.number(), passage.source().citation()));
        }
    }

    private void section(String title, String text) {
        out.printf("%n== %s ==%n%s%n", title, text);
    }

    private void list(String title, List<String> items) {
        out.printf("%n== %s ==%n", title);
        if (items.isEmpty()) {
            out.println("(aucune)");
        }
        items.forEach(item -> out.println("- " + item));
    }
}
