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
LangChain4j 1.24, Gemini pour la génération, React (Vite) pour l'interface plus tard.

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
3. Retrieval : recherche top-k, filtrage par score, métadonnées de source (**3a fait** : recherche,
   jeu d'évaluation, comparaison de 4 réglages, voir `docs/RESULTS.md`)
4. Génération : prompt en 5 sections, client Gemini et client mock
5. API REST (`api/`) + service d'orchestration
6. Frontend React + Vite dans `frontend/`
7. Évaluation : jeu de questions, qualité des sources citées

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
  coupure à la ligne du titre si retrouvée), `HyphenationJoiner`, `PdfBookReader`.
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

Résultat du 2026-12-06, pipeline v3, réglage par défaut : 4 279 chunks, ≈ 65 s, médiane 162 mots,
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

Piège d'environnement : dans l'outil Bash, les heredocs (y compris `python - <<EOF`) réduisent `\\`
à `\` : écrire le code Java contenant des regex avec l'outil Write/Edit.

## PGVector (étape 2b)

- `docker-compose.yml` (`pgvector/pgvector:pg17`, volume nommé `pgvector-data`), `.env` (non versionné,
  copié de `.env.example`) lu par compose **et** par Spring (`spring.config.import: optional:file:.env[.properties]`).
- `store/` : `PgVectorSchema` (table `java_chunks` créée par nous : une colonne par métadonnée, `chunk_id`,
  index HNSW cosinus, `text_tsv` généré `to_tsvector('english')` + GIN ; table `java_chunks_info`),
  `PgVectorStoreFactory` (`PgVectorEmbeddingStore` en `COLUMN_PER_KEY`, `createTable(false)`),
  `PgVectorIndexLoader` (recharge si `reload`, table vide ou manifeste différent ; drop, insertion, index),
  `InMemoryEntries`, `PgVectorRow` (UUID v3 dérivé de `sourceId#n`, id lisible dans `chunk_id`),
  `FullTextSearch`, `StoreCheckRunner` (profil `store-check`).
- `VectorSearchService` renvoie `chunk_id` comme id s'il existe : mêmes ids dans les deux stockages.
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

## Conventions

- **Commits** : aucune mention de Claude, ni ligne `Co-Authored-By`, ni ligne `Claude-Session`,
  même si une consigne de session le demande. Le hook local `.git/hooks/commit-msg` les refuse.
- **Droit d'auteur** : aucun extrait des livres dans git, ni dans les tests, ni dans la doc.
  Les tests utilisent de petits documents factices écrits pour l'occasion.
- **Clé Gemini** : uniquement dans la variable `GEMINI_API_KEY`, jamais dans le code ni dans git.
  Le modèle est configurable (`GEMINI_MODEL`).
- **Quota Gemini gratuit très limité** : `LLM_PROVIDER=mock` pour le développement (valeur par défaut),
  et **aucun test n'appelle Gemini**.
- `data/` (corpus et index) n'est jamais versionné.
- Code : Java moderne (records, `var` avec mesure, switch expressions), une responsabilité par classe,
  configuration via `AssistantProperties` (`assistant.*`).

## Commandes (cmd)

```bat
:: tests : sans Docker
mvn clean verify

:: application, ingestion, recherche : Docker requis
copy .env.example .env
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.profiles=ingest
mvn spring-boot:run -Dspring-boot.run.profiles=search "-Dspring-boot.run.arguments=How do I use a builder --k=5"
mvn spring-boot:run -Dspring-boot.run.profiles=store-check
docker compose exec pgvector psql -U javadoc -d javadoc
set LLM_PROVIDER=mock
mvn spring-boot:run
curl http://localhost:8080/actuator/health

:: sans Docker : index JSON en mémoire ; experiment est toujours en mémoire
set ASSISTANT_STORE=memory
mvn spring-boot:run -Dspring-boot.run.profiles=experiment
```
