package com.javadocassistant.retrieval;

import com.javadocassistant.config.AssistantProperties;
import java.io.PrintStream;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Recherche en console avec le profil {@code search} : les arguments qui ne sont pas des options
 * forment la question, {@code --k=5} fixe le nombre de passages.
 *
 * <pre>
 * mvn spring-boot:run -Dspring-boot.run.profiles=search "-Dspring-boot.run.arguments=How do I use a builder --k=5"
 * </pre>
 */
@Component
@Profile("search")
class SearchRunner implements ApplicationRunner {

    private static final int PREVIEW_CHARS = 220;

    private final RetrievalPipeline searchService;
    private final int defaultK;
    private final PrintStream out = System.out;

    SearchRunner(RetrievalPipeline searchService, AssistantProperties properties) {
        this.searchService = searchService;
        this.defaultK = properties.retrieval().defaultK();
    }

    @Override
    public void run(ApplicationArguments args) {
        var question = String.join(" ", args.getNonOptionArgs()).strip();
        if (question.isEmpty()) {
            out.println("Aucune question. Exemple : \"-Dspring-boot.run.arguments=How do I use a builder --k=5\"");
            return;
        }
        int k = args.containsOption("k") ? Integer.parseInt(args.getOptionValues("k").getFirst()) : defaultK;
        long start = System.nanoTime();
        List<SearchResult> results = searchService.search(question, k);
        long millis = (System.nanoTime() - start) / 1_000_000;

        out.printf("%nQuestion : %s%n%d résultat(s) en %d ms%n", question, results.size(), millis);
        if (results.isEmpty()) {
            out.println("Aucun passage assez proche : la question semble sortir des sources (seuil de refus).");
        }
        for (int i = 0; i < results.size(); i++) {
            var result = results.get(i);
            var rerank = result.hasRerankScore() ? "  reranker %.2f".formatted(result.rerankScore()) : "";
            out.printf("%n#%d  score %.3f%s  [%s]  %s%n", i + 1, result.score(), rerank, result.source().sourceType(),
                    result.id());
            out.printf("    %s%n", result.source().citation());
            out.printf("    %s%n", preview(result.text()));
        }
    }

    private static String preview(String text) {
        var flat = text.replaceAll("\\s+", " ").strip();
        return flat.length() <= PREVIEW_CHARS ? flat : flat.substring(0, PREVIEW_CHARS) + "…";
    }
}
