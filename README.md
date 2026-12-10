# JavaDocAssistant

[![CI](https://github.com/AbdelSamili/java-doc-assistant-rag/actions/workflows/ci.yml/badge.svg)](https://github.com/AbdelSamili/java-doc-assistant-rag/actions/workflows/ci.yml)

Assistant RAG en Java qui répond aux questions sur Java à partir de livres et de documentation : chaque réponse
explique le concept, donne la bonne pratique recommandée par les sources, un exemple de code propre, les erreurs à
éviter, et cite ses sources (livre, chapitre, page ou URL).

![Interface : une réponse en cinq parties avec ses sources](docs/screenshots/after/answer-1440-light.png)

*Capture en mode démo (`LLM_PROVIDER=mock`) : réponse simulée, sources réelles.*

## Fonctionnalités

- **Réponse en 5 parties** : explication, bonne pratique (Item d'*Effective Java*, règle de *Clean Code* ou du
  Google Java Style Guide, principe de conception), exemple de code Java 21, erreurs à éviter, sources citées.
  Chaque affirmation porte une référence `[n]` vers un passage ; une référence hors des passages est retirée.
- **Refus hors sujet** : une question que le corpus ne couvre pas (Spring, Kotlin, cuisine...) reçoit
  « Information non trouvée » **sans appel au LLM** ; le modèle a aussi une règle de refus (contexte absent, autre
  technologie). Une réponse incomplète est marquée PARTIAL.
- **Interface web** (React) : réponse en blocs, coloration du code, panneau des sources avec scores, historique,
  inspecteur de recherche, thème clair et sombre, mobile.
- **API REST** documentée (OpenAPI, Swagger UI), erreurs au format ProblemDetail, limite de requêtes par IP.
- **Groq par défaut** (`openai/gpt-oss-120b`, clé gratuite), Gemini en option, et un **mode démo** sans clé (`mock`).

## Architecture

![Architecture RAG de JavaDocAssistant](docs/architecture/rag-architecture.png)


```mermaid
flowchart LR
    subgraph Ingestion["Ingestion (profil ingest, à la demande)"]
        A["PDF (PDFBox, chapitres via signets)<br/>HTML style guide<br/>Markdown dev.java"] --> B["Nettoyage et découpage<br/>120-190 mots par section"]
        B --> C["Embeddings locaux<br/>all-MiniLM-L6-v2 (ONNX)"]
        C --> D[("Index JSON<br/>data/index")]
    end
    D -->|chargé au démarrage| E[("PostgreSQL + pgvector<br/>HNSW cosinus")]

    U["Interface React<br/>(nginx)"] -->|/api/v1/ask| F["API REST<br/>Spring Boot"]
    F --> G["Embedding de la question"]
    G --> E
    E --> H["Top 30 → max 2 par section<br/>→ MMR λ 0,7 → top 5"]
    H --> I{"Reranker cross-encoder<br/>score ≥ −2,0 ?"}
    I -->|non| R["Information non trouvée<br/>(LLM non appelé)"]
    I -->|oui| J["Prompt : passages numérotés<br/>+ règles (5 parties, refus)"]
    J --> K["LLM : Groq, Gemini ou mock<br/>(JSON au schéma strict)"]
    K --> L["Validation : JSON, citations [n],<br/>complétude (ANSWERED → PARTIAL)"]
    L --> F
    R --> F
```

Le reranker (ms-marco-MiniLM-L-6-v2) ne reclasse pas les passages : il sert de **garde de refus**. Le reclassement
faisait perdre des bonnes réponses au rang 1 (voir [docs/RESULTS.md](docs/RESULTS.md)).

## Corpus

Le dossier `data/` n'est **jamais versionné** ni copié dans une image Docker. Les livres sont protégés par le droit
d'auteur : **ils ne sont pas fournis**, et le dépôt n'en contient aucun extrait.

| Source | Fichier attendu | Statut |
|---|---|---|
| *Java: A Beginner's Guide* (Schildt) | `data/raw/books/java-beginners-guide.pdf` | livre, votre exemplaire |
| *Head First Design Patterns* | `data/raw/books/head-first-design-patterns.pdf` | livre, votre exemplaire |
| *Effective Java* (Bloch) | `data/raw/books/effective-java.pdf` | livre, votre exemplaire |
| *Clean Code* (Martin) | `data/raw/books/clean-code.pdf` | livre, votre exemplaire |
| *Head First Java* | `data/raw/books/head-first-java.pdf` | livre, **exclu de l'index** (texte illisible, voir Limites) |
| Google Java Style Guide | `data/raw/styleguide/javaguide.html` | CC BY 3.0, à télécharger |
| Tutoriels dev.java | `data/raw/devjava/app/pages/learn/` | UPL, à télécharger |

Chaque livre est facultatif : l'ingestion indexe ce qui est présent. Sources libres et modèle du reranker (cmd, à
la racine du dépôt) :

```bat
mkdir data\raw\books data\raw\styleguide data\models\ms-marco-MiniLM-L-6-v2
curl -L -o data\raw\styleguide\javaguide.html https://google.github.io/styleguide/javaguide.html
git clone --depth 1 https://github.com/java/devjava-content data\raw\devjava
curl -L -o data\models\ms-marco-MiniLM-L-6-v2\model.onnx https://huggingface.co/cross-encoder/ms-marco-MiniLM-L-6-v2/resolve/main/onnx/model.onnx
curl -L -o data\models\ms-marco-MiniLM-L-6-v2\tokenizer.json https://huggingface.co/cross-encoder/ms-marco-MiniLM-L-6-v2/resolve/main/tokenizer.json
```

Le modèle d'embeddings (all-MiniLM-L6-v2) est inclus dans une dépendance Maven : rien à télécharger.

## Démarrage rapide (Docker)

Prérequis : Docker Desktop, le corpus ci-dessus dans `data/`, et une clé Groq gratuite créée sur
https://console.groq.com (niveau gratuit : environ 200 000 tokens par jour, une réponse en consomme 3 000 à 4 000).

```bat
copy .env.example .env
notepad .env
docker compose --profile ingest run --rm ingestion
docker compose up -d --build
start http://localhost
```

Dans `.env`, remplir la ligne `GROQ_API_KEY=` avec la clé. Elle n'est lue que depuis ce fichier, à la racine du projet,
qui n'est pas versionné (`.gitignore`) et jamais copié dans une image (`.dockerignore`).

L'ingestion (une fois, ≈ 1 min) construit `data/index/` ; le backend le charge dans pgvector au premier démarrage.
Les trois services (`db`, `backend`, `frontend`) passent à *healthy* en une à deux minutes (`docker compose ps`).
Si le port 80 est pris : `FRONTEND_PORT=8081` dans `.env`, puis http://localhost:8081. Arrêt :
`docker compose down` (`down -v` efface aussi la base).

**Clé manquante** : le backend s'arrête au démarrage (après 3 tentatives) et `docker compose logs backend` affiche
`GROQ_API_KEY manquante : ajoutez-la dans le fichier .env à la racine, puis docker compose up -d`.

**Sans clé, mode démo** (option) : `LLM_PROVIDER=mock` dans `.env`, puis `docker compose up -d`. Les sources sont
réelles, la réponse est simulée et aucun service externe n'est appelé. **Gemini** : `LLM_PROVIDER=gemini` et
`GEMINI_API_KEY` dans `.env`.

**Priorité des variables** : avec Docker Compose, une variable définie dans la console cmd (`set LLM_PROVIDER=mock`)
passe avant celle du fichier `.env`. Si une ancienne valeur reste dans la console, la vider pour revenir à `.env` :

```bat
set "LLM_PROVIDER="
docker compose up -d
```

Même règle avec Maven : une variable de la console passe avant `.env`.

## Sans Docker (Maven et npm)

Prérequis : JDK 21 ou plus, Maven 3.9, Node 24.

```bat
:: ingestion (construit data/index)
mvn spring-boot:run -Dspring-boot.run.profiles=ingest
:: backend sur http://localhost:8080, index JSON en mémoire (sans base)
set ASSISTANT_STORE=memory
mvn spring-boot:run
:: interface sur http://localhost:5173
cd frontend && npm ci && npm run dev
```

Avec la base de Docker (`docker compose up -d db`), garder `ASSISTANT_STORE=pgvector` (défaut). Le fournisseur et
la clé viennent du même `.env` (ou de la console : `set LLM_PROVIDER=mock` pour le mode démo).

Profils utiles :

| Profil | Rôle |
|---|---|
| `ingest` | construit l'index (`--assistant.ingestion.force-rebuild=true` pour forcer) |
| `ask` | une question en console : `"-Dspring-boot.run.arguments=How do I use a builder?"` |
| `search` | recherche seule, scores et sources : `"-Dspring-boot.run.arguments=builder pattern --k=5"` |
| `experiment` | compare des réglages de recherche sur `eval/questions.json` (sans LLM) |
| `evaluate-answers` | évaluation des réponses : estimation du coût seule ; `--execute` pour appeler le LLM |
| `store-check` | compare l'index JSON et la table pgvector |

API : `GET /api/v1/health`, `GET /api/v1/sources`, `GET /api/v1/search?q=&k=`, `POST /api/v1/ask`
(`{"question": "...", "k": 5}`) ; Swagger UI sur `/swagger-ui.html`.

## Tests

```bat
mvn clean verify
cd frontend && npm run test && npm run build
```

Aucun test n'a besoin des livres, de l'index ni d'une clé, et aucun n'appelle Groq ni Gemini : le profil `test`
force le mock et vide les clés quelle que soit la valeur par défaut (même avec un `.env` rempli). Les clients sont
testés avec de petits documents factices et un faux serveur compatible OpenAI. `PgVectorStoreIT` lance un vrai pgvector avec Testcontainers si
Docker tourne, et est ignoré sinon. La CI (GitHub Actions) lance les mêmes commandes à chaque push.

## Résultats

Recherche (étape 3), 45 questions avec réponse connue (source + chapitre + pages) :

| Réglage | Hit@1 | Hit@3 | Hit@5 | MRR@10 |
|---|---|---|---|---|
| A : chunks de 300-500 mots, chevauchement 15 % | 76 % | 89 % | 91 % | 0,820 |
| D : 120-190 mots, sans chevauchement | 84 % | 93 % | 93 % | 0,885 |
| **Final** : + une règle du style guide par chunk, max 2/section, MMR, reranker pour le refus | **91 %** | **96 %** | **96 %** | **0,930** |
| dont 5 questions paraphrasées | 40 % | 60 % | 60 % | 0,467 |

Réponses de bout en bout (étape 7, Groq `openai/gpt-oss-120b`, 45 questions et 26 pièges) :

| Mesure | Prompt v2, seuil −1,0 | Final : prompt v3, seuil −2,0 |
|---|---|---|
| Vraies questions au statut attendu | 42/45 | 42/45 (2 refus de la recherche, 1 génération en échec) |
| Citations valides, source attendue citée | 42/42, 42/42 | 42/42, 42/42 |
| Code qui compile (`javac --release 21`) | 23/38 | 40/42 |
| Réponses ANSWERED avec un bloc vide | 4 | 0 |
| Pièges au statut accepté | 24/26 | 25/26 |
| RAGAS (outil `eval/ragas/`) : précision / rappel ID des passages, sans LLM (45) ; Faithfulness / AnswerRelevancy, juge `gpt-oss-20b` (15) | | 0,62 / 0,93 ; **0,72** / 0,75 |

Détail, expériences ratées et analyse des échecs : [docs/RESULTS.md](docs/RESULTS.md) ; grille d'évaluation
manuelle : [docs/eval-grid.md](docs/eval-grid.md).

## Choix techniques

- **Embeddings locaux** (ONNX, 384 dimensions) : gratuits, hors ligne, rapides ; bge-small n'a pas fait mieux.
- **Chunks courts par section**, avec titre › chapitre › section en tête : la citation « livre + chapitre + page »
  vient des signets PDF et des numéros de page imprimés.
- **pgvector** plutôt qu'un index en mémoire pour l'application ; l'index JSON reste la source (tests, expériences).
- **MMR et 2 passages par section** : un top 5 plus varié pour le LLM, sans perte de rang.
- **Reranker comme garde de refus**, pas comme reclasseur (mesuré : le reclassement dégrade le rang 1).
- **Sortie JSON au schéma strict** et validation côté serveur (citations, complétude) : le modèle ne peut pas
  inventer de source sans que ce soit retiré et compté.

## Limites connues

- **Questions paraphrasées** : la recherche suit les mots plus que le sens (Hit@5 60 % sur 5 questions).
- ***Head First Java* exclu** : ses polices n'ont pas de table Unicode, 72 % des pages sont illisibles à
  l'extraction (pas d'OCR).
- **Encadrés** « Ask the Expert » et questions-réponses de Head First Design Patterns extraits au fil de la page :
  certains passages mélangent deux sujets.
- **Seuil de refus** choisi sur le jeu d'évaluation : deux pièges (Kotlin, « What does this code do? ») passent la
  recherche et dépendent de la règle de refus du modèle ; une vraie question (sg-03) est refusée à tort.
- **Quota gratuit de Groq** limité (tokens par minute, environ 200 000 par jour) : un cache disque évite de reposer
  une question déjà traitée ; le mode `mock` reste disponible sans clé.

## Structure du dépôt

```
src/main/java/com/javadocassistant/
  ingestion/    lecture PDF / HTML / Markdown, nettoyage, découpage, index et manifeste
  retrieval/    recherche vectorielle, dédoublonnage, MMR, reranker, refus
  store/        pgvector : schéma, chargement depuis l'index JSON, plein texte
  generation/   prompt, schéma JSON, validation, cache, clients LLM (groq, gemini, mock)
  service/      orchestration question → réponse
  api/          API REST, erreurs, limite par IP
  evaluation/   jeux de questions, métriques de recherche et de réponses, compilation du code
  config/       propriétés (assistant.*) et beans
src/test/       tests unitaires et d'intégration (documents factices)
frontend/       interface React + Vite + TypeScript, Dockerfile et nginx.conf
eval/           questions d'évaluation (45 avec réponse, 26 pièges)
docs/           RESULTS.md (mesures), eval-grid.md, captures d'écran
design-system/  jetons et règles de l'interface
Dockerfile, docker-compose.yml, .github/workflows/ci.yml
data/           corpus, index, modèles (non versionné)
```

## Technologies

| Domaine | Version |
|---|---|
| Java | 21 (`--release 21`) |
| Spring Boot | 4.1 |
| LangChain4j | 1.24 |
| PostgreSQL + pgvector | 17 (`pgvector/pgvector:pg17`) |
| ONNX Runtime | all-MiniLM-L6-v2, ms-marco-MiniLM-L-6-v2 |
| PDFBox, jsoup | lecture des sources |
| Testcontainers | 2.0 |
| React, Vite, TypeScript | 19.3, 8.4, 7.0 |
| Vitest, Testing Library | 5, 16 |
| nginx | 1.27 (image de l'interface) |
| LLM | Groq `openai/gpt-oss-120b` (défaut), Gemini `gemini-3.8-flash`, ou mock |
