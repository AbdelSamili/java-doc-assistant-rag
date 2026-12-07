package com.javadocassistant.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Duration;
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
        @NotNull @Valid Gemini gemini,
        @NotNull @Valid Groq groq,
        @NotNull Index index,
        @NotNull StoreKind store,
        @NotNull Pgvector pgvector,
        @NotNull Corpus corpus,
        @NotNull Ingestion ingestion,
        @NotNull Embedding embedding,
        @NotNull Retrieval retrieval,
        @NotNull Evaluation evaluation,
        List<Experiment> experiments,
        @NotNull @Valid Reranker reranker,
        @NotNull @Valid Generation generation,
        @Valid Api api) {

    public AssistantProperties {
        experiments = experiments == null ? List.of() : List.copyOf(experiments);
        api = api == null ? Api.DEFAULT : api;
    }

    /**
     * API REST.
     *
     * @param corsAllowedOrigins origines autorisées (interface React en développement : http://localhost:5173)
     * @param rateLimit          limite de requêtes de {@code POST /api/v1/ask} par adresse IP
     */
    public record Api(@NotNull List<String> corsAllowedOrigins, @NotNull @Valid RateLimit rateLimit) {

        public static final Api DEFAULT = new Api(List.of("http://localhost:5173"),
                new RateLimit(true, 10, Duration.ofMinutes(1)));

        public Api {
            corsAllowedOrigins = corsAllowedOrigins == null ? List.of() : List.copyOf(corsAllowedOrigins);
            rateLimit = rateLimit == null ? DEFAULT.rateLimit() : rateLimit;
        }
    }

    /** Au plus {@code maxRequests} requêtes par adresse IP sur une fenêtre glissante de {@code window}. */
    public record RateLimit(boolean enabled, @Positive int maxRequests, @NotNull Duration window) {
    }

    public record Llm(@NotNull LlmProvider provider) {
    }

    /**
     * Client Gemini. La clé vient uniquement de GEMINI_API_KEY ; elle peut être vide en mode mock.
     *
     * @param temperature     basse : réponses stables, fidèles aux passages
     * @param maxOutputTokens plafond de la sortie, raisonnement compris
     * @param thinkingLevel   niveau de raisonnement (low, medium, high ; Gemini 3.x refuse minimal)
     * @param timeout         délai maximal d'un appel
     */
    public record Gemini(
            String apiKey,
            @NotBlank String model,
            @DecimalMin("0.0") @DecimalMax("2.0") double temperature,
            @Positive int maxOutputTokens,
            @NotBlank String thinkingLevel,
            @NotNull Duration timeout) {

        public boolean hasApiKey() {
            return apiKey != null && !apiKey.isBlank();
        }

        @Override
        public String toString() {
            return "Gemini[apiKey=" + (hasApiKey() ? "<masquée>" : "<absente>") + ", model=" + model
                    + ", temperature=" + temperature + ", maxOutputTokens=" + maxOutputTokens
                    + ", thinkingLevel=" + thinkingLevel + ", timeout=" + timeout + "]";
        }
    }

    /**
     * Client Groq, par son adresse compatible OpenAI. La clé vient uniquement de GROQ_API_KEY.
     *
     * @param baseUrl         adresse compatible OpenAI ({@code https://api.groq.com/openai/v1})
     * @param maxOutputTokens plafond de la sortie ({@code max_completion_tokens}), raisonnement compris
     * @param reasoningEffort effort de raisonnement des modèles gpt-oss (low, medium, high)
     * @param timeout         délai maximal d'un appel
     */
    public record Groq(
            String apiKey,
            @NotBlank String model,
            @NotBlank String baseUrl,
            @DecimalMin("0.0") @DecimalMax("2.0") double temperature,
            @Positive int maxOutputTokens,
            String reasoningEffort,
            @NotNull Duration timeout) {

        public boolean hasApiKey() {
            return apiKey != null && !apiKey.isBlank();
        }

        @Override
        public String toString() {
            return "Groq[apiKey=" + (hasApiKey() ? "<masquée>" : "<absente>") + ", model=" + model
                    + ", baseUrl=" + baseUrl + ", temperature=" + temperature + ", maxOutputTokens=" + maxOutputTokens
                    + ", reasoningEffort=" + reasoningEffort + ", timeout=" + timeout + "]";
        }
    }

    /**
     * Génération des réponses.
     *
     * @param passages nombre de passages donnés au LLM, numérotés [1] à [n]
     * @param cache    cache disque des réponses valides (ménage le quota Gemini)
     */
    public record Generation(@Positive int passages, @NotNull @Valid Cache cache) {
    }

    /**
     * @param enabled faux : chaque question appelle le LLM
     * @param dir     un fichier JSON par réponse (non versionné)
     */
    public record Cache(boolean enabled, @NotBlank String dir) {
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

        /** Mêmes réglages sur une autre table (une table par index comparé). */
        public Pgvector withTable(String otherTable) {
            return new Pgvector(host, port, database, user, password, otherTable, efSearch, reload, batchSize);
        }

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
     * @param mergeStyleGuideSections fusionner aussi les sections courtes du style guide (faux : une règle = une section)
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
            @Positive int maxCodeBlockWords,
            boolean mergeStyleGuideSections) {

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
                    bookTitles, excludedSources, minSectionWords, ignoredSections, maxCodeBlockWords,
                    mergeStyleGuideSections);
        }

        /** Copie qui fusionne ou non les sections courtes du style guide (comparaison de réglages). */
        public Ingestion withMergeStyleGuideSections(boolean merge) {
            return new Ingestion(chunkMinWords, chunkMaxWords, overlapRatio, maxUnreadableRatio, embeddingBatchSize,
                    forceRebuild, bookTitles, excludedSources, minSectionWords, ignoredSections, maxCodeBlockWords,
                    merge);
        }
    }

    /** Modèle d'embedding local utilisé pour l'index et pour les questions. */
    public record Embedding(@NotNull EmbeddingModelKind model) {
    }

    /**
     * @param defaultK  nombre de passages renvoyés par défaut
     * @param minScore  score de similarité cosinus minimal (0 : pas de filtre)
     * @param hybrid    recherche hybride vecteur + plein texte (absente : désactivée)
     * @param diversity dédoublonnage par section et MMR (absente : désactivés)
     * @param rerank    reclassement des candidats par le cross-encoder (absent : désactivé)
     * @param refusal   refus de répondre si le meilleur passage est trop faible (absent : jamais)
     */
    public record Retrieval(
            @Positive int defaultK,
            @DecimalMin("0.0") @DecimalMax("1.0") double minScore,
            @Valid Hybrid hybrid,
            @Valid Diversity diversity,
            @Valid Rerank rerank,
            @Valid Refusal refusal) {

        public Retrieval {
            hybrid = hybrid == null ? Hybrid.DISABLED : hybrid;
            diversity = diversity == null ? Diversity.DISABLED : diversity;
            rerank = rerank == null ? Rerank.DISABLED : rerank;
            refusal = refusal == null ? Refusal.NEVER : refusal;
        }

        @AssertTrue(message = "le refus sur le score du reranker exige assistant.retrieval.rerank.enabled=true")
        public boolean isRefusalConsistent() {
            return refusal.score() != RefusalScore.RERANKER || rerank.enabled();
        }
    }

    /**
     * Reranker cross-encoder.
     *
     * @param candidates avec {@code reorder} : les N meilleurs passages de la recherche sont relus par le
     *                   cross-encoder avec la question, puis reclassés selon son score (avant dédoublonnage et MMR)
     * @param reorder    faux : l'ordre de la recherche est gardé ; seuls les k passages finaux reçoivent un score
     *                   du cross-encoder, qui sert au refus (k paires au lieu de N)
     */
    public record Rerank(boolean enabled, @Positive int candidates, Boolean reorder) {

        public static final Rerank DISABLED = new Rerank(false, 20, true);

        public Rerank {
            reorder = reorder == null || reorder;
        }
    }

    /** Score utilisé pour décider qu'une question est hors du corpus. */
    public enum RefusalScore { NONE, COSINE, RERANKER }

    /**
     * Refus : si le meilleur score des passages trouvés (cosinus ou reranker) est sous le seuil, la recherche
     * ne renvoie rien et la génération répondra que la question sort des sources.
     *
     * @param threshold seuil propre au score choisi (le score du reranker est un logit, sans bornes)
     */
    public record Refusal(@NotNull RefusalScore score, double threshold) {

        public static final Refusal NEVER = new Refusal(RefusalScore.NONE, 0.0);
    }

    /**
     * Fichiers du cross-encoder ONNX (téléchargés, non versionnés).
     *
     * @param maxLength longueur maximale question + passage, en tokens (512 pour ms-marco-MiniLM-L-6-v2)
     */
    public record Reranker(@NotBlank String modelPath, @NotBlank String tokenizerPath, @Positive int maxLength) {
    }

    /**
     * Recherche hybride : fusion RRF des classements vectoriel et plein texte (PostgreSQL, colonne text_tsv).
     *
     * @param vectorCandidates candidats pris dans la recherche vectorielle (aussi utilisé sans hybride, avant
     *                         dédoublonnage et MMR)
     * @param textCandidates   candidats pris dans la recherche plein texte
     * @param rrfK             constante k de Reciprocal Rank Fusion : score = somme de 1 / (k + rang)
     */
    public record Hybrid(boolean enabled, @Positive int vectorCandidates, @Positive int textCandidates,
                         @Positive int rrfK) {

        public static final Hybrid DISABLED = new Hybrid(false, 30, 30, 60);
    }

    /**
     * Diversité des résultats.
     *
     * @param maxPerSection au plus N passages d'une même section (0 : pas de limite)
     * @param mmrEnabled    reclasser par Maximal Marginal Relevance
     * @param mmrLambda     poids de la pertinence face à la diversité (1 : pertinence seule)
     */
    public record Diversity(@PositiveOrZero int maxPerSection, boolean mmrEnabled,
                            @DecimalMin("0.0") @DecimalMax("1.0") double mmrLambda) {

        public static final Diversity DISABLED = new Diversity(0, false, 1.0);
    }

    /**
     * @param dataset   jeu de questions versionné
     * @param outputDir dossier des résultats (non versionné)
     * @param store     stockage interrogé par le profil experiment (pgvector : une table par index)
     * @param answers   évaluation des réponses générées (profil evaluate-answers, étape 7)
     */
    public record Evaluation(@NotBlank String dataset, @NotBlank String outputDir, StoreKind store,
                             @Valid Answers answers) {

        public Evaluation {
            store = store == null ? StoreKind.MEMORY : store;
            answers = answers == null ? Answers.DEFAULT : answers;
        }
    }

    /**
     * Évaluation de bout en bout des réponses (profil {@code evaluate-answers}).
     *
     * @param pause    attente entre deux appels réels au LLM (limite de requêtes et de tokens par minute)
     * @param gridSize réponses tirées au hasard pour la grille d'évaluation manuelle
     * @param gridSeed graine du tirage (grille reproductible)
     * @param gridPath grille écrite pour un vrai fournisseur (en mock : dans le dossier du run seulement)
     */
    public record Answers(@NotNull Duration pause, @Positive int gridSize, long gridSeed, @NotBlank String gridPath) {

        public static final Answers DEFAULT = new Answers(Duration.ofSeconds(30), 10, 7L, "docs/eval-grid.md");
    }

    /**
     * Réglage comparé par le profil experiment ; son index va dans {@code data/index/<index>/}.
     *
     * @param index                   dossier d'index (et table PGVector) partagé entre réglages ; défaut : le nom
     * @param mergeStyleGuideSections défaut vrai (comportement de l'étape 3a)
     * @param hybrid                  défaut : désactivé
     * @param diversity               défaut : désactivée
     * @param rerank                  défaut : désactivé (modèle : {@code assistant.reranker})
     */
    public record Experiment(
            @NotBlank String name,
            @Positive int chunkMinWords,
            @Positive int chunkMaxWords,
            @DecimalMin("0.0") @DecimalMax("0.5") double overlapRatio,
            @NotNull EmbeddingModelKind model,
            @Pattern(regexp = "[A-Za-z0-9_]+", message = "nom d'index : lettres, chiffres et _") String index,
            Boolean mergeStyleGuideSections,
            @Valid Hybrid hybrid,
            @Valid Diversity diversity,
            @Valid Rerank rerank) {

        public Experiment {
            index = index == null || index.isBlank() ? name : index;
            mergeStyleGuideSections = mergeStyleGuideSections == null || mergeStyleGuideSections;
            hybrid = hybrid == null ? Hybrid.DISABLED : hybrid;
            diversity = diversity == null ? Diversity.DISABLED : diversity;
            rerank = rerank == null ? Rerank.DISABLED : rerank;
        }
    }
}
