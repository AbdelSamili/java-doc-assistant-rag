# CLAUDE.md — JavaDocAssistant

## Consigne (devoir 4)

Application RAG en Java : un assistant qui répond aux questions sur Java à partir d'un corpus
de livres et de documentation. Il ne donne pas une simple réponse : chaque réponse suit les
bonnes pratiques et a cette structure :

1. explication du concept
2. design pattern ou principe adapté, si pertinent
3. exemple de code Java propre (nommage, responsabilité unique, Java moderne)
4. erreurs à éviter / quand ne pas l'utiliser
5. sources citées (livre + chapitre + page, ou URL)

Projet entièrement indépendant : ne réutiliser, copier ni lire aucun code d'autres dossiers du PC.
Répondre en français. Environnement Windows : donner les commandes pour cmd.

## Stack

Java 21 (`maven.compiler.release=21`, le JDK installé est le 25), Spring Boot 4.1, Maven,
LangChain4j 1.24, Groq (défaut) ou Gemini pour la génération, React 19 + Vite 8 + TypeScript 7 pour l'interface.

- Embeddings : `AllMiniLmL6V2QuantizedEmbeddingModel` (ONNX local, 384 dim), choisi par
  `assistant.embedding.model` (`EmbeddingModelKind` ; `bge-small-en-v15` disponible, sa DLL se charge aussi). La DLL ONNX Runtime
  se charge malgré Smart App Control (vérifié par `OnnxEmbeddingSmokeTest`). Ne **jamais**
  désactiver Smart App Control : en cas de blocage, essayer une version plus ancienne
  d'onnxruntime, sinon proposer les embeddings Gemini avec cache disque et attendre la validation.
- Stockage : PostgreSQL + pgvector (`assistant.store=pgvector`, **défaut** : Docker requis pour lancer
  l'application), chargé depuis `InMemoryEmbeddingStore<TextSegment>` sérialisé en JSON dans
  `data/index/embeddings.json` ; `assistant.store=memory` (sans Docker) pour les tests et `experiment`.

## Corpus (`data/raw/`, jamais versionné)

| Source | Détails |
|---|---|
| `books/java-beginners-guide.pdf` | 729 p., texte OK, signets (27 / 450) |
| `books/head-first-java.pdf` | 722 p., **exclu de l'index** (`excluded-sources`) : polices sans table Unicode, 524 pages (72 %) illisibles ; OCR possible plus tard |
| `books/head-first-design-patterns.pdf` | 672 p., texte OK, signets (20 / 379) |
| `books/effective-java.pdf` | 413 p., texte OK, signets (22 / 136) |
| `books/clean-code.pdf` | 462 p., texte OK, signets (27 / 384) |
| `styleguide/javaguide.html` | Google Java Style Guide, 105 Ko, CC BY 3.0 |
| `devjava/app/pages/learn/` | dev.java, 38 fichiers (34 .md + 4 .txt), 339 Ko, UPL |

Les signets donnent les chapitres, utiles pour citer « livre + chapitre + page ».

## Étapes prévues

0. Socle : outils, inventaire du corpus, squelette Maven, git (**fait**)
1. Ingestion : PDF (PDFBox, chapitres via les signets, numéro de page), HTML (sections du style guide), Markdown dev.java (URL) ; détecter le texte illisible (**fait**, option A : pages illisibles écartées, pas d'OCR)
2. Indexation : découpage, embeddings locaux, sauvegarde de l'index JSON + manifeste (**fait**)
   2b. Base vectorielle PGVector (Docker), chargée depuis l'index JSON, colonne tsvector + GIN (**fait**)
3. Retrieval : recherche top-k, filtrage par score, métadonnées de source (**fait** : 3a recherche et
   jeu d'évaluation ; 3b partie 1 style guide sans fusion, hybride RRF, dédoublonnage + MMR ; 3b partie 2
   pool HikariCP, reranker cross-encoder, réglage E bge-small, seuil de refus, synthèse dans `docs/RESULTS.md`)
4. Génération : prompt en 5 sections, clients Gemini, Groq et mock, profil console `ask` (**fait** ; test réel
   Gemini/Groq à faire par l'utilisateur dans sa propre console, résultats à reporter dans `docs/RESULTS.md`)
5. API REST (`api/`) + service d'orchestration (**fait**, vérifié en réel avec pgvector + mock)
6. Frontend React + Vite dans `frontend/` (**6a fait** : interface, tests, captures)
7. Évaluation de bout en bout des réponses (**fait** : run Groq complet, prompt v3, seuil −2,0, relance ciblée
   de 22 questions ; version v1.0.0)
8. Livraison (**fait**) : Docker Compose complet (db, backend, frontend nginx, ingestion à la demande), CI GitHub
   Actions, contrôles de sécurité du dépôt, README final ; publication GitHub après accord de l'utilisateur

## Ingestion (étape 2)

Lancement : `mvn spring-boot:run -Dspring-boot.run.profiles=ingest` (profil sans serveur web ;
`--assistant.ingestion.force-rebuild=true` pour forcer). Ne reconstruit rien si `manifest.json`
correspond (version du pipeline, modèle, paramètres de découpage, seuil, SHA-256 des sources).
**Incrémenter `IngestionService.PIPELINE_VERSION`** quand le traitement des sources change.

- `ingestion/pdf/` : `LayoutAwareTextStripper` (lignes + police à chasse fixe = code),
  `PageQualityAnalyzer` (seuil `max-unreadable-ratio`, défaut 0,10), `HeaderFooterRemover`
  (lignes répétées en haut/bas de page, numéros seuls, lignes courtes portant le numéro imprimé),
  `PageNumberResolver` (étiquettes PDF, sinon décalage déduit des en-têtes : Clean Code n'a pas
  d'étiquettes), `OutlineResolver` (chapitre = signet de niveau 0, section = signet le plus profond,
  coupure à la ligne du titre si retrouvée, à 10 % de différences près : fautes de frappe des signets,
  ligature « fi » perdue), `HyphenationJoiner`, `PdfBookReader`.
- Titre de signet introuvable sur sa page nettoyée (`PdfBookReader`, pipeline v5) : s'il est dans les 4 premières
  lignes de la page brute (retiré avec l'en-tête répété : « Try This 5-1 », « Tools for your Design Toolbox »),
  la section commence en haut de page ; sinon le reste de la page porte les deux titres « ancienne / nouvelle »
  (7 cas : F.I.R.S.T., Java Breakers, @see...), les pages suivantes le nouveau seul ; un chapitre prend la page.
- Limite connue : les encadrés « Ask the Expert » (Java: A Beginner's Guide) et Q/R de Head First Design Patterns
  sont extraits au fil de la page (136 chunks contiennent un Q:/A:, dont 13 au milieu d'une phrase) : le chunk
  `java-beginners-guide.pdf` p. 216-217 « Varargs » contient la Q/R sur les classes imbriquées statiques.
- `ingestion/markdown/DevJavaMarkdownReader`, `ingestion/html/StyleGuideHtmlReader`
  (ancre historique `s3.3.1-…` préférée à l'id du titre).
- `ingestion/chunking/SectionPreparer` : écarte les sections de `ignored-sections` (chapitre, section
  ou paragraphe-titre qui coupe la fin de section), fusionne une section < `min-section-words` (80)
  avec la suivante du même chapitre (la précédente en fin de chapitre).
- `CorpusLayout` applique `excluded-sources` (nom de fichier ou chemin relatif ; livres et style guide).
- `ingestion/chunking/StructuredChunker` : par section, 120–190 mots par défaut, chevauchement
  configurable (0 par défaut, en phrases entières) ; un bloc de code de plus de `max-code-block-words`
  (250, plafonné à la taille max d'un chunk) est coupé aux lignes vides par `CodeBlockSplitter`, puis aux
  fins de ligne ; le texte embarqué est préfixé « titre › chapitre › section ».
- `ingestion/index/` : `EmbeddingIndexer` (lots de 64), `ManifestStore`, `ChunksJsonlWriter`.
- Sorties : `data/index/{embeddings.json, manifest.json, chunks.jsonl, ingestion-report.txt}`.
- Métadonnées : `source_type`, `source_id`, `title`, `chapter`, `section`, `page_start`/`page_end`
  (imprimées), `pdf_page_start`/`pdf_page_end`, `url`, `has_code` (texte "true"/"false"), `chunk_index`, `word_count`.

Pipeline v5 (2026-12-06) : 4 318 chunks, ≈ 44 s. Résultat antérieur, pipeline v3 : 4 279 chunks, ≈ 65 s, médiane 162 mots,
max 190 (le listing SerialDate de Clean Code n'est plus un chunk géant) ; 43 % des chunks dépassent
encore 256 tokens. Head First Design Patterns : mise en page riche, le code des encadrés étroits sort haché.

## Recherche et évaluation (étape 3a)

- `retrieval/` : `VectorSearchService.search(question, k)` (score = similarité cosinus, seuil
  `assistant.retrieval.min-score` = 0,45 ; index chargé au premier appel), `EmbeddingIndexLoader`
  (refuse un index construit avec un autre modèle), `SourceReference.citation()`, `SearchRunner` (profil `search`).
- `evaluation/` : `eval/questions.json` (versionné : 45 questions avec réponse dont 5 « paraphrased »,
  7 hors sujet ; réponses = source + chapitre/section + pages, jamais d'id de chunk), `AnswerMatcher`,
  `RetrievalEvaluator` (Hit@1/3/5, MRR@10), `ExperimentRunner` (profil `experiment`, réglages dans
  `application-experiment.yml`, index dans `data/index/<nom>/`, résultats dans `data/eval/`).
- Résultat : réglage D (120-190 mots, sans chevauchement, MiniLM) retenu, Hit@1 84 %, MRR 0,885.
  Les questions paraphrasées tombent à Hit@5 60 % : la recherche suit les mots plus que le sens.

## Recherche, étape 3b partie 1

- `RetrievalPipeline` (bean utilisé par `SearchRunner`) : candidats vectoriels → [hybride : plein texte +
  `ReciprocalRankFusion`] → [`SectionDeduplicator`] → [`MaximalMarginalRelevance`] → top k → filtre cosinus.
  Le score renvoyé est toujours le cosinus (recalculé pour les passages du plein texte). Sans hybride ni
  diversité, c'est exactement `VectorSearchService.search`. Modèle commun : `Candidate`, `RankedCandidate`,
  interface `TextSearch` (implémentée par `store/FullTextSearch`, absente en `store=memory` : hybride ignoré
  avec un avertissement).
- Config `assistant.retrieval.hybrid` (`enabled`, `vector-candidates`, `text-candidates`, `rrf-k`) et
  `assistant.retrieval.diversity` (`max-per-section`, `mmr-enabled`, `mmr-lambda`) ; absentes = désactivées.
  `assistant.ingestion.merge-style-guide-sections` (défaut false : une règle = une section).
- **Défaut retenu (D1-div)** : style guide séparé, hybride **désactivé** (fait perdre 3 questions au rang 1),
  max 2/section + MMR λ 0,7. Hit@1 89 %, MRR 0,919, ≈ 110 ms/question.
- Expériences : `assistant.evaluation.store` (pgvector dans le profil experiment : table
  `<table>_exp_<index>` par index, la table principale n'est pas touchée ; memory refuse l'hybride).
  `Experiment` accepte `index` (index partagé, défaut = nom), `merge-style-guide-sections` (défaut true),
  `hybrid`, `diversity`. Latence mesurée par question après une requête d'échauffement.
- Piège de mise en œuvre : `@Lazy` sur un paramètre de type classe `final` (ex. `VectorSearchService`) fait
  échouer Spring (proxy CGLIB impossible) ; `ApplicationStartupTest` construit le pipeline pour le détecter.

## Recherche, étape 3b partie 2

- **Pool** : `PgVectorStoreFactory.dataSource` = `HikariDataSource` mis en cache par cible de connexion
  (hôte, port, base, utilisateur, ef_search ; pas la table), max 4. `unpooledDataSource` pour
  `PgVectorConnectionCheck` (message d'erreur d'origine). Latence D1-div 114 → 80 ms.
- **Reranker** : `Reranker` (interface), `CrossEncoderReranker` (`OnnxScoringModel`, logit brut, texte préfixé
  « titre › chapitre › section »). Modèle non versionné, à télécharger (la DLL se charge malgré Smart App Control) :
  `mkdir data\models\ms-marco-MiniLM-L-6-v2` puis
  `curl -L -o data\models\ms-marco-MiniLM-L-6-v2\model.onnx https://huggingface.co/cross-encoder/ms-marco-MiniLM-L-6-v2/resolve/main/onnx/model.onnx`
  et `curl -L -o data\models\ms-marco-MiniLM-L-6-v2\tokenizer.json https://huggingface.co/cross-encoder/ms-marco-MiniLM-L-6-v2/resolve/main/tokenizer.json`.
  `CrossEncoderSmokeTest` est ignoré si les fichiers manquent.
- Config : `assistant.retrieval.rerank` (`enabled`, `reorder`, `candidates`), `assistant.retrieval.refusal`
  (`score: none|cosine|reranker`, `threshold`), `assistant.reranker` (`model-path`, `tokenizer-path`, `max-length`).
  Variables : `RETRIEVAL_RERANK`, `RETRIEVAL_RERANK_REORDER`, `RETRIEVAL_RERANK_CANDIDATES`,
  `RETRIEVAL_REFUSAL_SCORE`, `RETRIEVAL_REFUSAL_THRESHOLD`. Refus `reranker` sans reranker actif = erreur au démarrage.
- `reorder: true` = 20 candidats reclassés avant dédoublonnage/MMR ; `false` = ordre gardé, seuls les k passages
  finaux sont notés (score pour le refus). `SearchResult.rerankScore` (NaN sans reranker). `RefusalPolicy` :
  liste vide si le meilleur score est sous le seuil (`RetrievalPipeline.search(q, k)` ; la variante à 3 arguments
  n'applique pas de refus).
- Évaluation : `QuestionOutcome.topRerankScore`, meilleur score sur les 5 premiers passages ; `ThresholdAnalysis`
  (seuil 0 piège, seuil d'erreurs minimales) ; tableau « Seuil de refus » dans `comparison.md`. Réglages
  `D1-div-rr`, `D1-div-rs`, `E-div`, `E-div-rr`, `E-div-rs` (index `E` = bge-small 120-190).
- **Défaut retenu (D1-div-rs)** : D1-div + score du reranker sans reclassement + refus si logit < −1,0 (−2,0 depuis l'étape 7).
  Hit@1 89 %, MRR 0,919, 7/7 pièges refusés, 0 vraie question perdue dont la réponse était trouvée, ≈ 0,5 s.
  Reclassement : −4 questions au rang 1 ; bge-small : pas mieux que MiniLM ; cosinus : Hibernate à 0,024 de la
  plus faible réponse trouvée. Sans modèle : `RETRIEVAL_RERANK=false`, `RETRIEVAL_REFUSAL_SCORE=cosine`,
  `RETRIEVAL_REFUSAL_THRESHOLD=0.464`. Le profil `test` désactive reranker et refus.
- `LoadedIndexInfo.sameMicrosecond` : PostgreSQL arrondit à la microseconde (tronquer ne suffit pas).

Piège d'environnement : dans l'outil Bash, les heredocs (y compris `python - <<EOF`) réduisent `\\`
à `\` : écrire le code Java contenant des regex avec l'outil Write/Edit.

## Génération (étape 4)

- Chaîne (`service/AnswerService`) : `PassageSearch` (= `RetrievalPipeline::search`, refus compris) → liste vide =
  « Information non trouvée » **sans appel au LLM** → `PromptBuilder` (passages [1]..[5] + métadonnées) →
  `AnswerCache` → `LlmClient` → `AnswerParser` (JSON invalide : 1 nouvelle tentative puis `GenerationException`)
  → `CitationValidator` ([n] hors 1..n retirés et comptés ; `args[0]`, `get()[1]` et le code ne sont pas touchés).
  `status=REFUSED` du modèle : renvoyé, jamais mis en cache.
- `generation/` : `StructuredAnswer` (status, explanation, bestPractice, codeExample, pitfalls, caveats, citations),
  `AnswerSchema` (tous les champs obligatoires), `ChatModelLlmClient` (Gemini et Groq : 429 → `LlmQuotaException`
  sans nouvelle tentative, 503 → 1 nouvelle tentative, log durée + tokens + raisonnement ; `ChatModel` construit avec
  `maxRetries(0)`), `MockLlmClient`, `LlmConfig`. `AnswerCache` : disque, clé SHA-256 (question normalisée, ids des
  passages, modèle, `PROMPT_VERSION`) ; **incrémenter `AnswerCache.PROMPT_VERSION` quand le prompt ou le schéma change**.
  Cache seulement pour un client à quota (pas le mock).
- Prompt v2 (`PromptBuilder`) : `bestPractice` = recommandation des passages (Item d'Effective Java, règle de Clean
  Code ou du style guide, principe), reformulée, citée, avec le pourquoi ; vide seulement si aucun passage n'en porte.
  `codeExample` applique la bonne pratique ; `pitfalls` reprend les raisons des sources ; citer d'abord les passages
  les plus pertinents (`citations` dans cet ordre, sources affichées dans cet ordre). `Recommendations` repère les
  passages-recommandations (« Item N: », « G35: », titre à l'impératif, style guide, « Design Principle ») : en-tête
  « Recommendation: yes » dans le prompt, et `AssistantAnswer.bestPracticeMissing` (alerte en console) si le modèle
  les ignore. Le mock suit les mêmes règles.
- `LLM_PROVIDER` (défaut `groq`) : `config/LlmProvider` + `LlmProviderConverter` (`@ConfigurationPropertiesBinding`) : casse
  indifférente, valeur inconnue = échec au démarrage avec « Valeurs possibles : mock, gemini, groq ».
- Clé absente : `generation/LlmKeyStartupCheck` (serveur web seulement, `@ConditionalOnWebApplication`, aucun appel
  réseau) lève `MissingApiKeyException` ; `MissingApiKeyFailureAnalyzer` (`META-INF/spring.factories`) affiche
  « GROQ_API_KEY manquante : ajoutez-la dans le fichier .env à la racine, puis docker compose up -d ». Même exception à
  la création du client (profils `ask`, `evaluate-answers`) ; les profils sans LLM (ingest, search...) démarrent sans clé.
- Gemini : `gemini-3.8-flash` (gratuit au niveau Standard le 2026-12-06, tarifs revus au 01/01/2027, quota gratuit
  ≈ 20 req/jour), `thinking-level: low` (Gemini 3.x refuse `minimal`).
- Groq : `langchain4j-open-ai`, `baseUrl https://api.groq.com/openai/v1`, `openai/gpt-oss-120b`, `strictJsonSchema(true)`
  + `Capability.RESPONSE_FORMAT_JSON_SCHEMA`, `maxCompletionTokens`, `reasoningEffort` (low). Variables `GROQ_API_KEY`,
  `GROQ_MODEL`, `GROQ_REASONING_EFFORT`, `GROQ_MAX_OUTPUT_TOKENS`, `GROQ_TIMEOUT` (idem `GEMINI_*`).
- Tests : `ChatModelLlmClientTest` (faux `ChatModel`), `GroqLlmClientTest` (faux serveur compatible OpenAI sur
  localhost, `HttpServer` du JDK : corps de requête, 429, 503), `AnswerServiceTest` (clients scriptés).
- Piège : pas de `@Lazy` sur un paramètre `RetrievalPipeline` (classe `final`) : le bean `AnswerService` est paresseux.

## PGVector (étape 2b)

- `docker-compose.yml` : service `db` (`pgvector/pgvector:pg17`, volume nommé `pgvector-data`), `.env` (non versionné,
  copié de `.env.example`) lu par compose **et** par Spring (`spring.config.import: optional:file:.env[.properties]`).
- `store/` : `PgVectorSchema` (table `java_chunks` créée par nous : une colonne par métadonnée, `chunk_id`,
  index HNSW cosinus, `text_tsv` généré `to_tsvector('english')` + GIN ; table `java_chunks_info`),
  `PgVectorStoreFactory` (`PgVectorEmbeddingStore` en `COLUMN_PER_KEY`, `createTable(false)`),
  `PgVectorIndexLoader` (recharge si `reload`, table vide ou manifeste différent ; drop, insertion, index),
  `InMemoryEntries`, `PgVectorRow` (UUID v3 dérivé de `sourceId#n`, id lisible dans `chunk_id`),
  `FullTextSearch`, `StoreCheckRunner` (profil `store-check`).
- `VectorSearchService` renvoie `chunk_id` comme id s'il existe : mêmes ids dans les deux stockages.
- Schéma v2 (`PgVectorSchema.SCHEMA_VERSION`, en commentaire de table) : `text_tsv` = chapitre + section
  (poids A) + texte (poids D) ; une table d'une autre version est rechargée par `PgVectorIndexLoader`.
  **Changer la structure des tables = changer `SCHEMA_VERSION`.** `FullTextSearch` relie les mots par OU
  et renvoie texte + embedding (`embedding::text` parsé).
- `has_code` reste du texte : `Metadata` LangChain4j refuse les booléens. Dates de `_info` à la microseconde
  (le manifeste est à la nanoseconde : comparer avec `truncatedTo(MICROS)`).
- `hnsw.ef_search=100` : à 4 279 lignes PostgreSQL préfère un parcours exact (plus rapide) ; à 40 il prend
  l'index. Contrôle 2026-12-06 : 5/5 questions, même top-5 en mémoire et dans PGVector, dans les deux cas.
- Tests : profil `test` (`src/test/resources/application-test.yml` : store memory, LLM mock), à activer avec
  `@ActiveProfiles("test")` sur tout `@SpringBootTest` ; `mvn clean verify` passe sans Docker.
  `PgVectorStoreIT` (Testcontainers 2, failsafe) est ignoré si Docker est arrêté.
- Démarrage en pgvector : `PgVectorStartupCheck` ouvre une connexion (délai 5 s) ; en cas d'échec,
  `PgVectorUnavailableException` + `PgVectorUnavailableFailureAnalyzer` (déclaré dans `META-INF/spring.factories`)
  affichent « APPLICATION FAILED TO START » avec l'action (`docker compose up -d`, `.env`, ou `ASSISTANT_STORE=memory`).

## Évaluation des réponses (étape 7)

- `eval/questions.json` : 71 questions (45 avec réponse, **26 pièges** : `off-topic`, `off-framework`, `off-java`,
  `off-ambiguous`). Champ facultatif `acceptedStatuses` (`EvalQuestion`) : défaut ANSWERED/PARTIAL avec réponse,
  REFUSED sans ; `off-java` = REFUSED ou PARTIAL.
- `evaluation/answers/` : `JavaSnippetCompiler` (`javax.tools`, `--release 21`, en mémoire ; tel quel → membres
  → instructions dans une méthode **statique**, imports courants, `public` retiré des types de premier niveau et
  locaux ; si rien ne compile, essai rapporté = sans erreur de syntaxe, puis le moins d'erreurs ; échecs SYNTAX /
  MISSING_IMPORT (seuls des types du JDK manquent, `JdkTypes`) / MISSING_SYMBOL (fragment ou bibliothèque externe) /
  OTHER ; plantage de javac sans diagnostic = échec : javac 25 lève `StackOverflowError` sur un Builder statique dans
  une classe locale d'une méthode d'instance), `AnswerEvaluator` → `AnswerCheck` (statut, refus SEARCH/MODEL, 5 blocs, citations, source attendue
  fournie/citée via `AnswerMatcher`, compilation), `AnswerEvaluation` (`estimate` sans LLM, `execute` avec pause
  après chaque vrai appel d'un client à quota ; `LlmQuotaException` = arrêt, rapport partiel ; `GenerationException`
  = question en échec), `AnswerMetrics`, `AnswerReportWriter`, `EvaluationGridWriter`, `AnswerEvaluationRunner`.
- Profil `evaluate-answers` : **sans option = estimation seule (aucun appel au LLM)** ; `--execute` lance ;
  `--questions=jbg-01,off-08`. Config `assistant.evaluation.answers` (`pause` = `EVAL_ANSWERS_PAUSE`, 30 s ; grille
  10 réponses, graine 7, `docs/eval-grid.md`). Cache activé dans ce profil, sauf `EVAL_ANSWERS_CACHE=false`
  (relance ciblée).
- Sorties hors dépôt : `data/eval/answers-<date>-<modèle>/{report.md, results.json, answers.md, eval-grid.md}`.
  `answers.md` (texte complet) ne va jamais dans git ; la grille versionnée ne contient que des métadonnées et
  n'est écrite que par un vrai fournisseur (pas le mock) sur un run complet, sans `--questions` (`AnswerEvaluationRunner.replacesVersionedGrid` ; la relance ciblée du 2026-12-07 l'avait écrasée : restaurée).
- Refus : l'application écarte d'abord les passages de cosinus < `min-score` (0,45), puis refuse si le meilleur
  reranker des restants < −2,0 (défaut depuis le 2026-12-07, avant −1,0). `QuestionOutcome.keptRerankScore` (et `ThresholdAnalysis`) reproduit ce calcul dans
  `experiment` (moins l'infini = tout filtré) ; avant, `experiment` notait aussi les passages filtrés (4 pièges au lieu
  de 2). Sur 26 pièges : 19 filtrés par le cosinus, 5 par le reranker, off-14 et off-26 atteignent le LLM ; sg-03
  refusé à tort (−1,35). Seuil −2,0 appliqué (choix de l'utilisateur) : sg-03 récupérée, 2/45 refusées, toujours 2/26 pièges acceptés.
- Run Groq 2026-12-07 (prompt v2) : 42/45 au statut attendu, citations et source attendue 42/42, code 22/38
  (23/38 avec l'évaluateur corrigé : 11 fragments, 2 bibliothèques externes, 2 imports oubliés), 4 ANSWERED à bloc
  vide (jbg-01, hfdp-04, cc-06, sg-02), off-14 PARTIAL et off-26 ANSWERED. Détail dans `docs/RESULTS.md`.
- Prompt v3 (`PROMPT_VERSION` 3) : règle de refus explicite (sujet non couvert, autre technologie, contexte non
  fourni → REFUSED, blocs vides), 4 blocs obligatoires avec ANSWERED, code complet et autonome (imports, doublures
  des classes des passages, JDK seul, `main`). `generation/CompletenessCheck` (dans `AnswerService`, cache compris) :
  ANSWERED avec un bloc vide → PARTIAL + remarque « Réponse incomplète : ... ». Le mock refuse « this code » et une
  technologie à majuscule absente des passages (`MockLlmClient.refusalReason`).
- **Relance ciblée faite** (2026-12-07, seule relance autorisée) : 22 questions (21 + sg-03), `EVAL_ANSWERS_CACHE=false`,
  53 160 tokens d'entrée, aucun 429 (`data/eval/answers-20261207-200257-openai_gpt-oss-120b/`). État final (v2 pour
  les 23 non relancées + relance) : code 40/42 (avant 23/38), 0 ANSWERED à bloc vide (avant 4), off-14 REFUSED,
  off-26 PARTIAL (raté), sg-03 ANSWERED (style guide cité), citations et source attendue 42/42, faux refus 2/45,
  pièges 25/26. Échecs : cc-02 et dj-01 (symbole manquant), cc-03 (boucle de répétition jusqu'au plafond de
  2 048 tokens → Groq `json_validate_failed`, non relancée). Détail dans `docs/RESULTS.md`.

## Livraison (étape 8)

- `docker-compose.yml` : `db` (pgvector, `pg_isready`, port 5432 publié pour Maven), `backend` (Dockerfile racine :
  build Maven puis `eclipse-temurin:21-jre`, glibc requise par ONNX Runtime et les tokenizers DJL, utilisateur `app`
  uid 10001 avec HOME inscriptible pour `~/.djl.ai`, `curl` pour le healthcheck `/api/v1/health`, start_period 90 s),
  `frontend` (`frontend/Dockerfile` : build Vite avec `VITE_API_URL` vide, puis nginx 1.27 ; `frontend/nginx.conf` :
  `/api/` relayé à `backend:8080`, fallback SPA, `/assets/` immuable un an, `index.html` no-cache, CSP sans inline,
  nosniff, DENY), `ingestion` (profil compose `ingest`, même image, `SPRING_PROFILES_ACTIVE=ingest`).
- `data/` monté en lecture seule (`./data:/app/data:ro`), jamais copié (`.dockerignore` racine et `frontend/`) ;
  seule écriture : `./data/index` pour l'ingestion. Cache des réponses : volume `answer-cache` (`GENERATION_CACHE_DIR`).
  `SERVER_FORWARD_HEADERS_STRATEGY=native` : la limite /ask par IP lit `X-Forwarded-For` posé par nginx.
- Clés seulement dans `.env` (`env_file` facultatif) ; `.env.example` liste toutes les variables, `LLM_PROVIDER=groq`,
  `GROQ_API_KEY=` vide. Priorité Compose : variable de la console > `.env` (`set "LLM_PROVIDER="` pour vider) ; vérifié
  avec `LLM_PROVIDER=mock` en console → backend healthy. Backend `restart: on-failure:3` : sans clé, il s'arrête après
  3 tentatives (avec `unless-stopped` il bouclait : 36 redémarrages) et `docker compose logs backend` donne le message.
- Front : `resolveBaseUrl` (`src/api/client.ts`) : VITE_API_URL absente = `http://localhost:8080`, vide = même origine.
  Le script de thème anti-flash est dans `public/theme-init.js` (la CSP interdit les scripts inline).
- Vérifié le 2026-12-07 : 3 services healthy, question mock ANSWERED et piège REFUSED via http://localhost, aucune
  violation CSP dans Chrome, ingestion conteneurisée (index reconnu à jour). Le volume `pgvector-data` est repris
  (l'ancien conteneur `javadoc-pgvector` est remplacé par le service `db`).
- Testcontainers 2.0.5 (BOM Spring Boot) avec Docker Desktop 29.8 (API 1.56, minimum 1.40) : détecté par la stratégie
  npipe (`npipe:////./pipe/docker_engine`, mémorisée dans `~/.testcontainers.properties`), `PgVectorStoreIT` 8/8 ;
  Docker Desktop arrêté (`docker desktop stop`) : 8 tests ignorés, build vert. Un « Docker non détecté » vient d'un
  moteur arrêté ou pas encore démarré ; une version de Testcontainers antérieure à 2.0.2 / 1.21.4 échoue aussi avec
  Docker 29 (API 1.32 refusée). Si Docker tourne mais n'est pas vu : supprimer `~/.testcontainers.properties` ou y
  mettre `docker.host=npipe:////./pipe/docker_engine`. On ne peut pas simuler l'absence avec `DOCKER_HOST` : la
  stratégie npipe retombe sur le tube par défaut.
- CI : `.github/workflows/ci.yml` (temurin 21 + `mvn -B clean verify` ; Node 24 + `npm ci`, `npm run test`,
  `npm run build`), sans secret ; `ApiEndToEndTest` et `CrossEncoderSmokeTest` s'ignorent sans `data/`.
- Contrôles de publication (2026-12-07) : aucune clé dans l'historique (seulement `votre_cle`), seuls des
  `.env.example` versionnés, aucun fichier de `data/`, PDF, ONNX, `node_modules/` ni `dist/` dans un commit ; aucune
  séquence de 8 mots d'un livre dans les fichiers versionnés hors titres d'Items et de chapitres ; « Claude » n'apparaît
  dans les messages de commit que comme nom du fichier `CLAUDE.md`.

## Évaluation RAGAS (complément de l'étape 7, 2026-12-09)

- Export Java : `evaluate-answers --export-ragas=<run1>,<run2>` (`RagasExporter`, `AnswersMarkdownReader`, dernier run
  prioritaire), sans LLM : relit `answers.md` + `results.json`, **recalcule les passages** (non enregistrés par les runs)
  et les vérifie (`[n] citation` = passage n recalculé, ids = `AnswerCache.entries()` v2) → `data/eval/ragas/dataset.jsonl`
  (45/45 conformes). Ids : `exp-i` = réponse attendue i (`AnswerMatcher`), sinon id du chunk. À lancer avec
  `LLM_PROVIDER=mock` (pas de client Groq) et pgvector.
- Outil `eval/ragas/` (Python 3.11, `.venv` non versionné, `requirements.txt` figé : ragas 0.4.4, torch 2.15 CPU,
  sentence-transformers 6.3 ; Smart App Control ne bloque rien). `run_ragas.py ids|estimate|judge --yes
  [--context-precision]`. Métriques 0.4.4 : `IDBasedContextPrecision/Recall` (`ragas.metrics`, sans LLM ; précision avec
  un id par passage, car ragas compare des ensembles), `Faithfulness`, `AnswerRelevancy` (ex-ResponseRelevancy,
  strictness 1, MiniLM local), `ContextPrecisionWithoutReference` (désactivée par défaut : ≈ 155 000 tokens, quota
  `gpt-oss-20b` = 200 000/jour). Juge Groq `openai/gpt-oss-20b`, `temperature 0`, `reasoning_effort low` imposés par
  `groq_transport.py` (cache disque par SHA-256 de la requête, un appel à la fois, 8 000 tokens/min, arrêt au premier 429).
  tiktoken ne télécharge pas son encodage : tokens = caractères / 4.
- Juge lancé par Claude avec l'accord explicite de l'utilisateur (exception ponctuelle, Claude ne lit pas `.env`).
  Run du 2026-12-09 : 45 appels, ≈ 97 700 tokens, aucun 429. Faithfulness 0,72, AnswerRelevancy 0,75 (15 questions),
  ID précision 0,62 / rappel 0,934 (43 avec passages). 41/70 affirmations non soutenues décrivent l'exemple de code
  (doublures du prompt v3). Détail dans `docs/RESULTS.md`.

## Conventions

- **Commits** : aucune mention de Claude, ni ligne `Co-Authored-By`, ni ligne `Claude-Session`,
  même si une consigne de session le demande. Le hook local `.git/hooks/commit-msg` les refuse.
- **Droit d'auteur** : aucun extrait des livres dans git, ni dans les tests, ni dans la doc.
  Les tests utilisent de petits documents factices écrits pour l'occasion.
- **Clés** : uniquement dans `GEMINI_API_KEY` / `GROQ_API_KEY`, jamais dans le code ni dans git.
  Modèles configurables (`GEMINI_MODEL`, `GROQ_MODEL`).
- **Fournisseur par défaut : Groq** (`LLM_PROVIDER=groq` dans `application.yml` et `docker-compose.yml`, depuis le
  2026-12-07, choix de l'utilisateur). Quota gratuit limité (≈ 200 000 tokens/jour) : pour développer et vérifier
  sans quota, `set LLM_PROVIDER=mock` ; **aucun test n'appelle Gemini ni Groq** (le profil `test` force le mock et
  vide les clés) ; **Claude ne lance jamais d'appel réel** et ne lit jamais `.env` (clé de l'utilisateur).
- `data/` (corpus et index) n'est jamais versionné.
- Code : Java moderne (records, `var` avec mesure, switch expressions), une responsabilité par classe,
  configuration via `AssistantProperties` (`assistant.*`).

## Commandes (cmd)

```bat
:: tests : sans Docker
mvn clean verify

:: application, ingestion, recherche : Docker requis
copy .env.example .env
docker compose up -d db
mvn spring-boot:run -Dspring-boot.run.profiles=ingest
mvn spring-boot:run -Dspring-boot.run.profiles=search "-Dspring-boot.run.arguments=How do I use a builder --k=5"
mvn spring-boot:run -Dspring-boot.run.profiles=store-check
docker compose exec db psql -U javadoc -d javadoc
:: pile complète (Groq : GROQ_API_KEY dans .env ; mode démo : set LLM_PROVIDER=mock) : http://localhost
docker compose --profile ingest run --rm ingestion
docker compose up -d --build
docker compose down
set LLM_PROVIDER=mock
mvn spring-boot:run
curl http://localhost:8080/actuator/health
:: question en console (Groq par défaut, clé dans .env ; set LLM_PROVIDER=mock pour le mode démo)
mvn spring-boot:run -Dspring-boot.run.profiles=ask "-Dspring-boot.run.arguments=How do I use a builder?"
:: expériences étape 3b (tables PGVector par index)
mvn spring-boot:run -Dspring-boot.run.profiles=experiment "-Dspring-boot.run.arguments=--experiments=D,D1,D2,D3,D1-div"
mvn spring-boot:run -Dspring-boot.run.profiles=experiment "-Dspring-boot.run.arguments=--experiments=D1-div,D1-div-rr,D1-div-rs,E-div,E-div-rr,E-div-rs"

:: évaluation des réponses (étape 7) : estimation seule, puis lancement (Groq : demander l'accord avant)
mvn spring-boot:run -Dspring-boot.run.profiles=evaluate-answers
mvn spring-boot:run -Dspring-boot.run.profiles=evaluate-answers "-Dspring-boot.run.arguments=--execute"

:: RAGAS (eval\ragas\README.md) : export sans LLM, puis métriques ; judge appelle Groq (accord requis)
set LLM_PROVIDER=mock
mvn spring-boot:run -Dspring-boot.run.profiles=evaluate-answers "-Dspring-boot.run.arguments=--export-ragas=answers-20261207-020548-openai_gpt-oss-120b,answers-20261207-200257-openai_gpt-oss-120b"
eval\ragas\.venv\Scripts\python eval\ragas\run_ragas.py estimate

:: sans Docker : index JSON en mémoire (sans recherche hybride)
set ASSISTANT_STORE=memory
set EVALUATION_STORE=memory
mvn spring-boot:run -Dspring-boot.run.profiles=experiment "-Dspring-boot.run.arguments=--experiments=A,B,C,D"
```

## API REST (étape 5)

- `/api/v1` : `GET /health`, `GET /sources`, `POST /ask` (`question` 3-500 car., `k` 1-10), `GET /search?q=&k=`. Contrôleurs sans logique (`api/`), DTO en records (`api/dto`), services dans `service/` (`CorpusCatalog` lit `chunks.jsonl`, `PassageSearchService`, `SystemStatusService`, `ExcerptPolicy`). `AnswerService.ask(question, k)`.
- Erreurs ProblemDetail (`ApiExceptionHandler`) : 400, 429 (quota LLM ou limite IP, types distincts), 502, 503, 504 ; messages fixes, jamais `getMessage()`.
- Droits d'auteur : livre = extrait <= 250 car., dev.java et style guide = URL seule.
- Limite `/ask` par IP : `assistant.api.rate-limit` (défaut 10/min, `API_RATE_LIMIT`) ; CORS `API_CORS_ORIGIN` (défaut http://localhost:5173) ; beans web `@ConditionalOnWebApplication` (profils console intacts).
- Mesuré le 2026-12-06 (fenêtre glissante d'une minute vide, mock) : 10 requêtes passent, **la 11e reçoit le 429**. Toute requête `/ask` compte, y compris les questions REFUSED (200, sans appel au LLM) et les requêtes invalides (400) : l'intercepteur passe avant la validation et la génération. Le « 429 dès la 8e » de l'étape 5 venait de 3 appels `/ask` faits dans la même minute. `/search`, `/health` et `/sources` ne sont pas limités. Backend non modifié.
- springdoc 3.2.1 : Swagger UI `/swagger-ui.html`, `/v3/api-docs` (200 vérifié avec curl).
- Tests de tranche `@WebMvcTest` : importer `ApiTestConfig` ; désactiver la limite si plus de 10 requêtes.

## Interface (étape 6a)

- `frontend/` : React 19.3, Vite 8.4 (rolldown), TypeScript 7.0 (natif), Vitest 5 + jsdom + Testing Library,
  highlight.js (cœur + Java), lucide-react, polices @fontsource (IBM Plex Sans, JetBrains Mono). Versions figées.
  **Smart App Control** : rien n'a été bloqué (binaires natifs de rolldown et de tsgo chargés).
- Design system : `design-system/MASTER.md` (jetons clair/sombre, typographie, règles UX). Couleurs uniquement
  dans `src/styles/tokens.css` ; `contrast.test.ts` vérifie les paires WCAG AA des deux thèmes (y compris la
  coloration syntaxique sur `--code-bg`) : tout changement de jeton doit le garder vert.
- `src/api/` est la seule couche HTTP : `request()` (délai 90 s pour `/ask`, 15 s sinon, `AbortController`),
  ProblemDetail → `ApiError.kind` (d'après le suffixe de l'URN, sinon le statut), `describeError` (message +
  action en français). `src/state/useConversation` : une question à la fois, la précédente est annulée.
- Choix validés : en-tête = fournisseur réel de `/health` (en mock : « mock », pas le modèle configuré) + badge
  « Mode démo » ; libellés en français, contenu des réponses non traduit ; `?q=` posée automatiquement
  **seulement si `/health` dit mock**, sinon champ pré-rempli (quota Groq) ; `?theme=light|dark` non mémorisé.
- Étapes du chargement : minuterie navigateur (« Rédaction » après 800 ms), l'API ne diffuse pas l'avancement.
- Tests : `npm test` (113 : client, erreurs, lib, contrastes, App avec `api/endpoints` simulé) ; `npm run lint`
  (tsc) ; `npm run build`. Captures : `npm run screenshots` (`scripts/cdp.mjs` pilote Chrome sans interface par
  le protocole DevTools, sans dépendance ; backend mock + `npm run dev` lancés). Chaque capture avec réponse
  consomme une requête `/ask` : 6 réponses + les 10/min de la limite → attendre une minute entre deux lancements.
- Retouche visuelle (2026-12-07, MASTER.md à jour) : marque « JD » en touche `<kbd>`, accueil sans panneau des
  sources et centré verticalement (≥ 768 px), fournisseur absent du résumé de santé en mock, bouton d'envoi désactivé
  neutre, polices en sous-ensemble latin. Captures de revue de tous les états (accueil, réponse, PARTIAL simulé dans le
  navigateur, REFUSED, erreur simulée, 375 px) : `node scripts/review-screenshots.mjs <dossier>` → `docs/screenshots/<dossier>/`
  (8 requêtes `/ask`) ; `before/` et `after/` versionnés.
- Pièges : `SearchInspector` charge `/search` dans un effet qui ne dépend pas de son propre état de chargement
  (sinon le nettoyage annule la requête) ; les éléments `visually-hidden` doivent être dans un conteneur
  positionné (sinon débordement vertical de la page) ; vitest a `css: false` (un import `?raw` de CSS est vide :
  lire le fichier avec `node:fs`).
