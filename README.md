# JavaDocAssistant

Assistant RAG (Retrieval-Augmented Generation) qui répond aux questions sur Java à partir
d'un corpus de livres et de documentation. Chaque réponse suit une structure fixe :

1. explication du concept ;
2. design pattern ou principe adapté, si pertinent ;
3. exemple de code Java propre (nommage, responsabilité unique, Java moderne) ;
4. erreurs à éviter et cas où il ne faut pas l'utiliser ;
5. sources citées (livre + chapitre + page, ou URL).

> État actuel : **ingestion, indexation (index JSON ou PGVector), recherche (étapes 2 à 3b) et
> génération (étape 4 : Gemini, Groq ou mock), API REST (étape 5) et interface React (étape 6a) faites**.

## Stack

- Java 21 (compilé avec `--release 21`), Spring Boot 4, Maven
- LangChain4j pour le RAG
- Embeddings locaux : all-MiniLM-L6-v2 (ONNX quantifié, 384 dimensions)
- Index vectoriel : PostgreSQL + pgvector via Docker (`assistant.store=pgvector`, **défaut**), chargé
  depuis l'index `InMemoryEmbeddingStore` sauvegardé en JSON dans `data/index/` ; l'index JSON en
  mémoire (`assistant.store=memory`) reste disponible sans Docker et sert aux tests
- Génération : Google Gemini ou Groq (adresse compatible OpenAI), ou un mode `mock` hors ligne
- Interface : React 19 + Vite 8 + TypeScript (dossier `frontend/`), design system dans `design-system/MASTER.md`

## Corpus : fournissez vos propres fichiers

Le dossier `data/` **n'est pas versionné** et ne le sera jamais. Les livres sont protégés par
le droit d'auteur : ce dépôt n'en contient aucun extrait. **Chacun doit fournir ses propres PDF**,
obtenus légalement, avec ces noms :

```
data/raw/books/java-beginners-guide.pdf
data/raw/books/head-first-java.pdf
data/raw/books/head-first-design-patterns.pdf
data/raw/books/effective-java.pdf
data/raw/books/clean-code.pdf
```

Sources libres à télécharger vous-même :

| Fichier | Source | Licence |
|---|---|---|
| `data/raw/styleguide/javaguide.html` | Google Java Style Guide (https://google.github.io/styleguide/javaguide.html) | CC BY 3.0 |
| `data/raw/devjava/app/pages/learn/` | Tutoriels dev.java (dépôt GitHub `java/devjava-content`) | UPL |

Remarque : un PDF dont les polices n'ont pas de table Unicode donne un texte illisible à
l'extraction. Pour l'instant ces pages sont **écartées et comptées** (pas d'OCR).

### Source exclue : *Head First Java*

`head-first-java.pdf` reste dans `data/raw/books/` mais **n'est pas indexé** : il figure dans
`assistant.ingestion.excluded-sources` (`application.yml`). La police du texte courant de ce PDF
n'a pas de table Unicode (`ToUnicode`) : l'extraction donne des glyphes sans signification, et
**72 % des pages (524 sur 722) sont illisibles**. Les 198 pages restantes (surtout titres et code)
donnaient des chunks hachés et hors contexte, qui risquaient de polluer la recherche.
Une reconnaissance de caractères (OCR, par exemple Tesseract) permettrait de le réintégrer plus
tard : il suffira de le retirer de la liste. Une source exclue n'est ni lue ni prise en compte
dans le manifeste ; le résumé d'ingestion la signale.

## Configuration

Toute la configuration passe par des variables d'environnement (voir `src/main/resources/application.yml`) :

| Variable | Rôle | Défaut |
|---|---|---|
| `LLM_PROVIDER` | `mock` (développement, aucun appel réseau), `gemini` ou `groq` ; casse indifférente | `mock` |
| `GEMINI_API_KEY` | Clé API Gemini, **jamais dans le code ni dans git** | vide |
| `GEMINI_MODEL` | Modèle Gemini utilisé | `gemini-3.8-flash` |
| `GEMINI_THINKING_LEVEL` / `GEMINI_MAX_OUTPUT_TOKENS` / `GEMINI_TIMEOUT` | Raisonnement, plafond de sortie, délai | `low` / `2048` / `60s` |
| `GROQ_API_KEY` | Clé API Groq, **jamais dans le code ni dans git** | vide |
| `GROQ_MODEL` | Modèle Groq utilisé | `openai/gpt-oss-120b` |
| `GROQ_REASONING_EFFORT` / `GROQ_MAX_OUTPUT_TOKENS` / `GROQ_TIMEOUT` | Raisonnement, plafond de sortie, délai | `low` / `2048` / `60s` |
| `GENERATION_CACHE` / `GENERATION_CACHE_DIR` | Cache disque des réponses Gemini et Groq | `true` / `data/cache/answers` |
| `INDEX_PATH` | Fichier de l'index vectoriel | `data/index/embeddings.json` |
| `CORPUS_PATH` | Dossier du corpus | `data/raw` |
| `CHUNK_MIN_WORDS` / `CHUNK_MAX_WORDS` | Taille visée des chunks (mots) | `120` / `190` |
| `CHUNK_OVERLAP_RATIO` | Chevauchement entre chunks consécutifs d'une section | `0.0` |
| `MAX_UNREADABLE_RATIO` | Part de caractères illisibles au-delà de laquelle une page PDF est écartée | `0.10` |
| `MIN_SECTION_WORDS` | Une section plus courte est fusionnée avec la suivante du même chapitre | `80` |
| `ASSISTANT_STORE` | Stockage des vecteurs : `pgvector` (Docker requis) ou `memory` (index JSON, sans Docker) | `pgvector` |
| `POSTGRES_HOST` / `POSTGRES_PORT` / `POSTGRES_DB` / `POSTGRES_USER` | Connexion PGVector | `localhost` / `5432` / `javadoc` / `javadoc` |
| `POSTGRES_PASSWORD` | Mot de passe PGVector, **uniquement dans `.env` ou la session** | vide |

Le fichier `.env` (copié de `.env.example`, jamais versionné) est lu à la fois par `docker compose`
et par l'application (`spring.config.import`).

Les listes `assistant.ingestion.excluded-sources` (sources ignorées) et
`assistant.ingestion.ignored-sections` (titres sans intérêt pour répondre) se règlent dans
`application.yml`.

Les quotas gratuits de Gemini et de Groq sont très limités : utilisez `LLM_PROVIDER=mock` pendant le
développement. Une valeur inconnue de `LLM_PROVIDER` arrête le démarrage avec les valeurs possibles.

## Docker : requis pour lancer l'application, pas pour les tests

| Action | Docker |
|---|---|
| `mvn spring-boot:run` (application, recherche console, contrôle `store-check`) | **requis** : `docker compose up -d` |
| `mvn clean verify` (tests) | non : les tests utilisent le profil `test` (stockage en mémoire) ; le test d'intégration PGVector est ignoré sans Docker |
| ingestion, comparaison de réglages (`experiment`) | ingestion : requis pour copier l'index dans PGVector ; `experiment` : non |

Si la base est injoignable au démarrage, l'application s'arrête aussitôt avec un message court
(« APPLICATION FAILED TO START ») qui indique de lancer `docker compose up -d` (ou de créer `.env`
si le mot de passe manque). Pour travailler sans Docker : `set ASSISTANT_STORE=memory`.

## Commandes (Windows, cmd)

```bat
:: compiler et lancer les tests (sans Docker, aucun test n'appelle Gemini)
mvn clean verify

:: démarrer la base (une fois .env créé, voir « Base vectorielle PGVector »)
docker compose up -d

:: démarrer en mode mock
set LLM_PROVIDER=mock
mvn spring-boot:run

:: ou sans Docker, sur l'index JSON en mémoire
set ASSISTANT_STORE=memory
mvn spring-boot:run

:: vérifier que l'application répond
curl http://localhost:8080/actuator/health

:: démarrer avec Gemini (clé dans la session uniquement)
set LLM_PROVIDER=gemini
set GEMINI_API_KEY=votre_cle
mvn spring-boot:run
```

## Génération des réponses (étape 4)

`question → recherche (refus si le score du reranker est sous le seuil) → prompt avec les passages
numérotés [1] à [5] → LLM (sortie JSON imposée par un schéma) → validation`.

- **Refus avant le LLM** : si la recherche ne renvoie aucun passage, la réponse est « Information non
  trouvée » et le LLM n'est pas appelé. Le modèle peut aussi refuser (`status: REFUSED`), deuxième sécurité.
- **Réponse en JSON** (`generation/AnswerSchema`) : `status` (ANSWERED, PARTIAL, REFUSED), `explanation`,
  `bestPractice` (la recommandation des sources : Item d'Effective Java, règle de Clean Code ou du style
  guide, principe de conception, reformulée, citée et justifiée ; vide seulement si aucun passage n'en
  contient), `codeExample` (applique la bonne pratique, pas seulement la syntaxe), `pitfalls` (avec les
  raisons données par les sources), `caveats` (couverture partielle, contradictions, livre dépassé par une
  version récente de Java), `citations` (la plus pertinente d'abord). Les affirmations importantes sont
  suivies de [n]. Les passages qui portent une recommandation sont signalés au modèle
  (« Recommendation: yes ») ; s'il les ignore, la console l'indique.
- **Règles du prompt** : uniquement les passages ; au plus une ou deux phrases citées mot pour mot d'un
  livre ; réponse dans la langue de la question (anglais par défaut).
- **Validation** : JSON conforme au schéma, sinon une seule nouvelle tentative puis une erreur claire ;
  chaque [n] doit désigner un passage fourni, les autres sont retirés et comptés.
- **Quota** : cache disque (`data/cache/answers/`, clé = question normalisée + passages + modèle) ; aucune
  nouvelle tentative sur 429, une seule sur 503 ; durée et tokens (entrée, sortie, raisonnement) journalisés.
- **Fournisseurs** : `mock` (réponse simulée à partir des titres des passages), `gemini`
  (`langchain4j-google-ai-gemini`, raisonnement `low`), `groq` (`langchain4j-open-ai` sur
  `https://api.groq.com/openai/v1`, structured outputs avec schéma strict, `reasoning_effort` low).
  Température 0,2 pour les deux.

Le modèle Gemini par défaut, `gemini-3.8-flash`, était gratuit au niveau Standard le 2026-12-06. Google
change ses tarifs le 1er janvier 2027, et le quota gratuit est faible (environ 20 requêtes par jour selon
des retours de développeurs).

```bat
:: question en console (Docker requis pour la recherche), en mock par défaut
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.profiles=ask "-Dspring-boot.run.arguments=How do I use a builder?"

:: avec Groq (clé dans la session uniquement)
set LLM_PROVIDER=groq
set GROQ_API_KEY=votre_cle
mvn spring-boot:run -Dspring-boot.run.profiles=ask "-Dspring-boot.run.arguments=When should I use the Builder pattern?"
```

## Ingestion et indexation

L'ingestion lit le corpus, le nettoie, le découpe et construit l'index vectoriel local.
Elle se lance seule, avec le profil Spring `ingest` (pas de serveur web). Avec le stockage par
défaut, elle copie ensuite l'index dans PGVector : lancez d'abord `docker compose up -d`, ou ajoutez
`--assistant.store=memory` pour ne construire que l'index JSON.

```bat
mvn spring-boot:run -Dspring-boot.run.profiles=ingest

:: forcer la reconstruction même si rien n'a changé
mvn spring-boot:run -Dspring-boot.run.profiles=ingest -Dspring-boot.run.arguments=--assistant.ingestion.force-rebuild=true

:: comparer un autre réglage de découpage (l'index est reconstruit car le manifeste change)
set CHUNK_MIN_WORDS=200
set CHUNK_MAX_WORDS=350
mvn spring-boot:run -Dspring-boot.run.profiles=ingest
```

Astuce : `chcp 65001` avant la commande pour afficher correctement les accents dans cmd.

### Étapes

1. **Lecture** des sources, chacune avec un type :
   - livres PDF (`book`, PDFBox) : texte page par page, numéro de page **imprimé**
     (étiquettes de page du PDF, sinon décalage déduit des en-têtes, sinon numéro physique) ;
   - tutoriels dev.java (`official-doc`, Markdown) : en-tête YAML et balises du site retirés,
     URL publique `https://dev.java/<slug>/#<ancre>` (chemin sans préfixes numériques à défaut de slug) ;
   - Google Java Style Guide (`style-guide`, jsoup) : une section par titre, avec son URL et son ancre.
2. **Nettoyage des PDF** : en-têtes et pieds de page répétés, numéros de page seuls, mots coupés
   par une césure recollés. Chaque page reçoit un score de lisibilité (part de caractères de contrôle,
   de remplacement ou de zone privée) ; au-dessus du seuil, elle est écartée et comptée.
3. **Préparation des sections** :
   - les chapitres et sections **sans intérêt pour répondre** sont écartés : index, bibliographie,
     remerciements, « About the Author », table des matières, page de titre, copyright, couverture
     (liste `ignored-sections`, comparée sans casse, sans numérotation ni parenthèse finale). Un
     paragraphe-titre de cette liste (ex. « Bibliography » en fin de chapitre de *Clean Code*, sans
     signet propre) coupe la fin de sa section ;
   - une section de **moins de 80 mots** (`min-section-words`) est fusionnée avec la section suivante
     du même chapitre (ou avec la précédente si c'est la dernière du chapitre) ; les titres sont joints
     par « ; » dans la métadonnée `section`, l'URL reste celle de la première.
4. **Découpage selon la structure** : les signets donnent le chapitre et la section de chaque page ;
   on découpe d'abord par section, puis en chunks de 300 à 500 mots avec ~15 % de chevauchement
   (phrases entières) entre chunks consécutifs d'une même section. Un **bloc de code n'est jamais
   coupé** (police à chasse fixe dans les PDF, ``` en Markdown, `<pre>` en HTML).
5. **Métadonnées** de chaque chunk : `source_type`, `source_id`, `title`, `chapter`, `section`,
   `page_start`/`page_end` (imprimées), `pdf_page_start`/`pdf_page_end`, `url`, `has_code`,
   `chunk_index`, `word_count`.
6. **Embeddings** locaux all-MiniLM-L6-v2 par lots, avec progression. Le texte embarqué est préfixé
   par « titre › chapitre › section » pour donner du contexte au passage.

### Fichiers produits (`data/index/`, jamais versionné)

| Fichier | Contenu |
|---|---|
| `embeddings.json` | index vectoriel (`InMemoryEmbeddingStore` sérialisé) |
| `manifest.json` | modèle, paramètres de découpage, seuil, SHA-256 de chaque source, date, nombre de chunks |
| `chunks.jsonl` | un chunk par ligne (métadonnées + texte), pour inspecter le découpage |
| `ingestion-report.txt` | dernier résumé par source |

Si le manifeste correspond aux sources et aux paramètres actuels, l'ingestion ne refait rien.

Limite connue : all-MiniLM-L6-v2 a été entraîné sur des textes courts (256 tokens) ; un chunk de
500 mots en fait environ 650. LangChain4j découpe et moyenne les textes longs, mais la taille des
chunks reste un réglage à comparer lors de l'évaluation du retrieval.

## Base vectorielle PGVector (étape 2b)

L'application utilise PostgreSQL + pgvector par défaut (`assistant.store=pgvector`). La table est
remplie **à partir des embeddings déjà calculés** par l'ingestion (aucun recalcul). L'index JSON en
mémoire (`assistant.store=memory`) reste disponible : c'est lui qu'utilisent les tests (profil `test`,
`src/test/resources/application-test.yml`) et le profil `experiment`.

### Lancer la base

Prérequis : Docker Desktop lancé.

```bat
:: une seule fois : créer .env puis y choisir un mot de passe
copy .env.example .env
notepad .env

:: démarrer PostgreSQL + pgvector (image officielle pgvector/pgvector:pg17, port 5432)
docker compose up -d
docker compose ps
```

Le service attend d'être `healthy` (`pg_isready`). Les données vivent dans le volume Docker nommé
`pgvector-data`. Arrêt : `docker compose stop` ; tout effacer, données comprises : `docker compose down -v`.

### Charger l'index

```bat
:: construit l'index JSON si besoin, puis le copie dans PGVector
mvn spring-boot:run -Dspring-boot.run.profiles=ingest

:: vider la table et la recharger, même si l'index n'a pas changé
mvn spring-boot:run -Dspring-boot.run.profiles=ingest "-Dspring-boot.run.arguments=--assistant.pgvector.reload=true"
```

La table n'est rechargée que si elle ne contient pas déjà cet index (même modèle, même date de
construction du manifeste, même nombre de chunks, décrits dans `java_chunks_info`). Un rechargement
supprime et recrée la table, insère les 4 279 chunks par lots de 500, puis crée les index (≈ 5 s).

### Rechercher et vérifier

```bat
:: recherche en console sur PGVector
mvn spring-boot:run -Dspring-boot.run.profiles=search "-Dspring-boot.run.arguments=How do I use a builder --k=5"

:: la même recherche sur l'index JSON en mémoire (mêmes résultats)
mvn spring-boot:run -Dspring-boot.run.profiles=search "-Dspring-boot.run.arguments=How do I use a builder --k=5 --assistant.store=memory"

:: cohérence : même top-5 en mémoire et dans PGVector pour 5 questions, puis une recherche plein texte
mvn spring-boot:run -Dspring-boot.run.profiles=store-check
```

Résultat du 2026-12-06 : 5/5 questions avec les mêmes 5 chunks dans le même ordre et les mêmes scores
(à 10⁻⁴ près), y compris en forçant le passage par l'index HNSW (`--assistant.pgvector.ef-search=40`).
La recherche plein texte « immutable builder » renvoie l'Item 2 d'*Effective Java* en premier.

### Voir la table avec psql

```bat
docker compose exec pgvector psql -U javadoc -d javadoc
```

```sql
\d java_chunks                                    -- colonnes et index (HNSW, GIN)
SELECT * FROM java_chunks_info;                    -- index chargé : modèle, nombre de chunks, dates
SELECT source_type, title, count(*) FROM java_chunks GROUP BY 1, 2 ORDER BY 3 DESC;
SELECT chunk_id, title, section, page_start, page_end, url, has_code
  FROM java_chunks WHERE source_type = 'style-guide' LIMIT 5;
-- recherche plein texte (racinisation anglaise : « builders » trouve « builder »)
SELECT chunk_id, section, ts_rank(text_tsv, q) AS rank
  FROM java_chunks, plainto_tsquery('english', 'immutable builder') q
 WHERE text_tsv @@ q ORDER BY rank DESC LIMIT 5;
```

(Remplacez `javadoc` par les valeurs de `POSTGRES_USER` / `POSTGRES_DB` si vous les avez changées.)

### Schéma

| Colonne | Contenu |
|---|---|
| `embedding_id` | UUID dérivé de l'id du chunk (`PgVectorEmbeddingStore` impose des UUID) |
| `embedding` | `vector(384)`, index **HNSW** `vector_cosine_ops` (similarité cosinus) |
| `text` | texte du chunk |
| `chunk_id` | id lisible `source#n`, le même que dans l'index JSON (permet de comparer les deux stockages) |
| `source_type`, `source_id`, `title`, `chapter`, `section` | source du chunk (livre, style guide, dev.java) |
| `page_start`, `page_end` | pages imprimées (texte : numéros romains possibles) ; `pdf_page_start`/`pdf_page_end` |
| `url` | URL de la documentation (null pour un livre) |
| `has_code` | `'true'` / `'false'` (texte, comme dans l'index : les métadonnées LangChain4j n'ont pas de booléen) |
| `chunk_index`, `word_count` | position dans la source, taille |
| `text_tsv` | `tsvector` généré (`to_tsvector('english', text)`), index **GIN** : prépare la recherche hybride |

Le stockage utilise `PgVectorEmbeddingStore` de LangChain4j, une colonne par métadonnée
(`COLUMN_PER_KEY`). La table est créée par l'application plutôt que par LangChain4j, qui ne sait
créer qu'un index IVFFlat et pas de colonne `tsvector`.

Remarque sur HNSW : `hnsw.ef_search` vaut 100 (`assistant.pgvector.ef-search`). Avec 4 279 lignes,
PostgreSQL estime alors qu'un parcours complet (≈ 10 ms, résultat exact) coûte moins cher que l'index
(≈ 25 ms) et le choisit. L'index sert dès que la table grossit ou que `ef_search` baisse.

### Pourquoi PGVector

- **Recherche hybride** : vecteurs et texte intégral dans la même table ; l'étape 3 pourra combiner
  similarité cosinus et `ts_rank` en une seule requête SQL, sans second moteur.
- **Filtres SQL** sur les métadonnées (type de source, livre, présence de code) avec des index classiques.
- **Persistance et démarrage** : plus besoin de charger le JSON de l'index (≈ 26 Mo) en mémoire
  à chaque lancement ; la base peut être partagée par l'API et les outils d'évaluation.
- **Passage à l'échelle** : index HNSW pour un corpus plus gros, là où la recherche en mémoire compare
  la question à tous les vecteurs.
- **Inspection** : `psql` permet de vérifier le contenu, les métadonnées et les plans de requête.
- Le stockage en mémoire reste disponible : tests sans Docker, et référence pour vérifier PGVector.

### Droits d'auteur

La base contient le texte des chunks, donc des extraits des livres. Elle reste **locale** : volume
Docker nommé, aucun dossier du projet monté, aucune image construite (`.dockerignore` exclut `data/`
par précaution), aucune donnée de la base versionnée. Ne publiez pas le volume et ne partagez pas de
dump de la base. Le test d'intégration (Testcontainers) n'utilise que des textes factices.

## API REST (étape 5)

```bat
set LLM_PROVIDER=mock
docker compose up -d
mvn spring-boot:run
```

Swagger UI : http://localhost:8080/swagger-ui.html (JSON : `/v3/api-docs`). Exemples (cmd) :

```bat
curl http://localhost:8080/api/v1/health
curl http://localhost:8080/api/v1/sources
curl "http://localhost:8080/api/v1/search?q=builder%20pattern&k=3"
curl -X POST http://localhost:8080/api/v1/ask -H "Content-Type: application/json" -d "{\"question\":\"How do I use a builder?\",\"k\":3}"
```

- `POST /ask` : `question` de 3 à 500 caractères, `k` de 1 à 10. Statut `ANSWERED`, `PARTIAL` ou `REFUSED`
  (un refus est une réponse 200, sans appel au LLM), les parties de la réponse, les sources citées, les temps et les tokens.
- Erreurs au format ProblemDetail : 400 (validation), 429 (quota du LLM ou limite par IP, `Retry-After`),
  502 (erreur du LLM), 503 (base vectorielle ou index indisponible), 504 (délai dépassé).
- Droits d'auteur : un livre n'est jamais renvoyé en entier (extrait de 250 caractères au plus) ; dev.java et le style guide : URL.
- Variables : `API_RATE_LIMIT` (10 par fenêtre et par IP), `API_RATE_LIMIT_WINDOW` (1m), `API_RATE_LIMIT_ENABLED`,
  `API_CORS_ORIGIN` (http://localhost:5173).

## Interface web (étape 6a)

Assistant en trois zones sur grand écran : l'historique de la session, la conversation, les sources. Chaque
réponse est présentée en cinq blocs : explication, bonne pratique, exemple de code, erreurs à éviter, sources.
Les références [n] sont cliquables et mettent la source en évidence. Le code Java est coloré, avec les numéros
de ligne et un bouton Copier, et la réponse entière se copie en Markdown.
Sous chaque réponse : le temps de recherche, le temps du LLM et les jetons. « Inspecter la recherche » montre
les passages de `/search` avec leurs scores cosinus et reranker. Thèmes clair et sombre. En mode mock, un
badge « Mode démo » est affiché.

```bat
:: 1. backend (Docker lancé), en mode démo : aucune clé, aucun quota
set LLM_PROVIDER=mock
mvn spring-boot:run

:: 2. interface, dans un second terminal
cd frontend
npm install
npm run dev
:: puis ouvrir http://localhost:5173
```

- `VITE_API_URL` : adresse de l'API (défaut `http://localhost:8080`) ; pour la changer, copier
  `frontend/.env.example` en `frontend/.env.local`. Le backend n'accepte (CORS) que `http://localhost:5173`
  (`API_CORS_ORIGIN`).
- `?q=...` dans l'adresse pose la question au chargement **seulement en mode mock** (d'après `/health`) ;
  avec Gemini ou Groq, le champ est seulement pré-rempli, pour ne pas consommer le quota à chaque rechargement.
  `?theme=light|dark` force le thème.
- Erreurs : chaque erreur ProblemDetail a son message et son action. 429 : compte à rebours `Retry-After`.
  503 : `docker compose up -d`. API arrêtée : « API injoignable ».
- Le chargement affiche « Recherche dans les sources », puis « Rédaction de la réponse » au bout de 800 ms.
  L'API ne transmet pas son avancement : ce passage est une minuterie du navigateur, les vraies durées
  s'affichent sous la réponse.

```bat
cd frontend
:: tests (Vitest + Testing Library), vérification des types, build
npm test
npm run lint
npm run build
:: captures d'écran dans docs/screenshots/ (backend en mock + npm run dev lancés, Chrome installé)
npm run screenshots
```

| Grand écran (1440 px), clair | Grand écran, sombre |
|---|---|
| ![Réponse, thème clair](docs/screenshots/answer-1440-light.png) | ![Réponse, thème sombre](docs/screenshots/answer-1440-dark.png) |
| ![Accueil, thème clair](docs/screenshots/empty-1440-light.png) | ![Accueil, thème sombre](docs/screenshots/empty-1440-dark.png) |

| Tablette (768 px) | Mobile (375 px) | Sources sur mobile |
|---|---|---|
| ![Tablette](docs/screenshots/answer-768-light.png) | ![Mobile](docs/screenshots/answer-375-dark.png) | ![Panneau des sources](docs/screenshots/sources-sheet-375-light.png) |

## Tests

```bat
:: tests unitaires (profil test, stockage en mémoire, sans Docker) + test d'intégration PGVector
mvn clean verify
```

`PgVectorStoreIT` démarre un conteneur `pgvector/pgvector:pg17` avec Testcontainers ; il est
**ignoré** (pas en échec) si Docker n'est pas lancé. Aucun test n'appelle Gemini ni Groq : la génération
est testée avec le mock, des clients scriptés, et pour Groq un faux serveur compatible OpenAI sur localhost.

## Structure

```
src/main/java/com/javadocassistant/
  ingestion/   lecture PDF / HTML / Markdown, nettoyage, découpage, index et manifeste
    pdf/ markdown/ html/   un lecteur par type de source
    chunking/              découpage structuré (taille, chevauchement, code entier)
    index/                 embeddings par lots, manifeste, chunks.jsonl
    report/                résumé par source
  retrieval/   recherche vectorielle, chargement de l'index, citations
  store/       PGVector : schéma, chargement depuis l'index JSON, plein texte, contrôle de cohérence
  evaluation/  jeu de questions, métriques de retrieval, comparaison de réglages
  generation/  prompt, schéma JSON, validation des citations, cache, clients LLM (gemini | groq | mock)
  service/     orchestration question → réponse, profil console ask
  api/         API REST
  config/      propriétés et beans
frontend/      interface React + Vite + TypeScript
  src/api/         client HTTP (VITE_API_URL, délais, annulation, ProblemDetail → ApiError, messages)
  src/state/       conversation, santé de l'API, thème, points de rupture
  src/components/  en-tête, historique, réponse en 5 blocs, code, sources, inspecteur, erreurs
  src/lib/         formatage fr, références [n], export Markdown, suggestions
  scripts/         captures d'écran (Chrome sans interface, protocole DevTools)
design-system/ MASTER.md : couleurs, typographie, espacements, règles UX de l'interface
docs/screenshots/    captures 375 / 768 / 1440 px, clair et sombre
data/          corpus et index (non versionné)
docker-compose.yml   PostgreSQL + pgvector (volume local)
```
