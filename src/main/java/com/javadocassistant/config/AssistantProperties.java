package com.javadocassistant.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Propriétés {@code assistant.*} lues depuis application.yml et les variables d'environnement.
 */
@Validated
@ConfigurationProperties(prefix = "assistant")
public record AssistantProperties(
        @NotNull Llm llm,
        @NotNull Gemini gemini,
        @NotNull Index index,
        @NotNull StoreKind store,
        @NotNull Pgvector pgvector,
        @NotNull Corpus corpus,
        @NotNull Ingestion ingestion,
        @NotNull Embedding embedding,
        @NotNull Retrieval retrieval,
        @NotNull Evaluation evaluation,
        List<Experiment> experiments) {

    public AssistantProperties {
        experiments = experiments == null ? List.of() : List.copyOf(experiments);
    }

    public enum LlmProvider { MOCK, GEMINI }

    public record Llm(@NotNull LlmProvider provider) {
    }

    /** La clé vient uniquement de GEMINI_API_KEY ; elle peut être vide en mode mock. */
    public record Gemini(String apiKey, @NotBlank String model) {

        @Override
        public String toString() {
            return "Gemini[apiKey=" + (apiKey == null || apiKey.isBlank() ? "<absente>" : "<masquée>")
                    + ", model=" + model + "]";
        }
    }

    public record Index(@NotBlank String path) {
    }

    public record Corpus(@NotBlank String path) {
    }

    /**
     * Connexion et réglages PGVector ({@code assistant.store=pgvector}). Le mot de passe vient de
     * {@code POSTGRES_PASSWORD} (variable d'environnement ou fichier .env non versionné).
     *
     * @param table     table des chunks ; une table {@code <table>_info} décrit l'index chargé
     * @param efSearch  candidats explorés par l'index HNSW à chaque recherche ({@code hnsw.ef_search})
     * @param reload    vider la table et la recharger depuis l'index JSON, même s'il n'a pas changé
     * @param batchSize lignes insérées par lot
     */
    public record Pgvector(
            @NotBlank String host,
            @Positive int port,
            @NotBlank String database,
            @NotBlank String user,
            String password,
            @NotBlank @Pattern(regexp = "[a-z_][a-z0-9_]*",
                    message = "nom de table : minuscules, chiffres et _") String table,
            @Positive int efSearch,
            boolean reload,
            @Positive int batchSize) {

        @Override
        public String toString() {
            return "Pgvector[" + user + "@" + host + ":" + port + "/" + database + ", table=" + table
                    + ", password=" + (password == null || password.isBlank() ? "<absent>" : "<masqué>")
                    + ", efSearch=" + efSearch + ", reload=" + reload + ", batchSize=" + batchSize + "]";
        }
    }

    /**
     * Paramètres de l'ingestion : découpage, seuil de qualité des pages PDF, lots d'embeddings.
     *
     * @param bookTitles      titre lisible de chaque livre, indexé par nom de fichier sans extension
     * @param excludedSources fichiers du corpus ignorés par l'ingestion (nom de fichier ou chemin relatif au corpus)
     * @param minSectionWords une section plus courte est fusionnée avec la section suivante du même chapitre
     * @param ignoredSections titres de chapitre ou de section sans intérêt pour répondre (index, bibliographie...)
     * @param maxCodeBlockWords un bloc de code plus long est coupé aux lignes vides (voir ChunkingParameters)
     */
    public record Ingestion(
            @Positive int chunkMinWords,
            @Positive int chunkMaxWords,
            @DecimalMin("0.0") @DecimalMax("0.5") double overlapRatio,
            @DecimalMin("0.0") @DecimalMax("1.0") double maxUnreadableRatio,
            @Positive int embeddingBatchSize,
            boolean forceRebuild,
            Map<String, String> bookTitles,
            List<String> excludedSources,
            @PositiveOrZero int minSectionWords,
            List<String> ignoredSections,
            @Positive int maxCodeBlockWords) {

        public Ingestion {
            bookTitles = bookTitles == null ? Map.of() : Map.copyOf(bookTitles);
            excludedSources = excludedSources == null ? List.of() : List.copyOf(excludedSources);
            ignoredSections = ignoredSections == null ? List.of() : List.copyOf(ignoredSections);
        }

        @AssertTrue(message = "chunk-min-words doit être inférieur ou égal à chunk-max-words")
        public boolean isChunkRangeValid() {
            return chunkMinWords <= chunkMaxWords;
        }

        /** Copie avec d'autres paramètres de découpage (comparaison de réglages). */
        public Ingestion withChunking(int minWords, int maxWords, double overlap) {
            return new Ingestion(minWords, maxWords, overlap, maxUnreadableRatio, embeddingBatchSize, forceRebuild,
                    bookTitles, excludedSources, minSectionWords, ignoredSections, maxCodeBlockWords);
        }
    }

    /** Modèle d'embedding local utilisé pour l'index et pour les questions. */
    public record Embedding(@NotNull EmbeddingModelKind model) {
    }

    /**
     * @param defaultK nombre de passages renvoyés par défaut
     * @param minScore score de similarité cosinus minimal (0 : pas de filtre)
     */
    public record Retrieval(@Positive int defaultK, @DecimalMin("0.0") @DecimalMax("1.0") double minScore) {
    }

    /**
     * @param dataset   jeu de questions versionné
     * @param outputDir dossier des résultats (non versionné)
     */
    public record Evaluation(@NotBlank String dataset, @NotBlank String outputDir) {
    }

    /** Réglage comparé par le profil experiment ; son index va dans {@code data/index/<name>/}. */
    public record Experiment(
            @NotBlank String name,
            @Positive int chunkMinWords,
            @Positive int chunkMaxWords,
            @DecimalMin("0.0") @DecimalMax("0.5") double overlapRatio,
            @NotNull EmbeddingModelKind model) {
    }
}
