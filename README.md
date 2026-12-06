# JavaDocAssistant

Assistant RAG (Retrieval-Augmented Generation) qui répond aux questions sur Java à partir
d'un corpus de livres et de documentation. Chaque réponse suit une structure fixe :

1. explication du concept ;
2. design pattern ou principe adapté, si pertinent ;
3. exemple de code Java propre (nommage, responsabilité unique, Java moderne) ;
4. erreurs à éviter et cas où il ne faut pas l'utiliser ;
5. sources citées (livre + chapitre + page, ou URL).

> État actuel : **ingestion et indexation faites** (étape 2). La recherche et la génération
> restent à coder.

## Stack

- Java 21 (compilé avec `--release 21`), Spring Boot 4, Maven
- LangChain4j pour le RAG
- Embeddings locaux : all-MiniLM-L6-v2 (ONNX quantifié, 384 dimensions)
- Index vectoriel : `InMemoryEmbeddingStore` sauvegardé en JSON dans `data/index/`
- Génération : Google Gemini (ou un mode `mock` hors ligne)
- Interface : React + Vite (dossier `frontend/`, à venir)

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
| `LLM_PROVIDER` | `mock` (développement, aucun appel réseau) ou `gemini` | `mock` |
| `GEMINI_API_KEY` | Clé API Gemini, **jamais dans le code ni dans git** | vide |
| `GEMINI_MODEL` | Modèle Gemini utilisé | `gemini-2.5-flash` |
| `INDEX_PATH` | Fichier de l'index vectoriel | `data/index/embeddings.json` |
| `CORPUS_PATH` | Dossier du corpus | `data/raw` |
| `CHUNK_MIN_WORDS` / `CHUNK_MAX_WORDS` | Taille visée des chunks (mots) | `300` / `500` |
| `CHUNK_OVERLAP_RATIO` | Chevauchement entre chunks consécutifs d'une section | `0.15` |
| `MAX_UNREADABLE_RATIO` | Part de caractères illisibles au-delà de laquelle une page PDF est écartée | `0.10` |
| `MIN_SECTION_WORDS` | Une section plus courte est fusionnée avec la suivante du même chapitre | `80` |

Les listes `assistant.ingestion.excluded-sources` (sources ignorées) et
`assistant.ingestion.ignored-sections` (titres sans intérêt pour répondre) se règlent dans
`application.yml`.

Le quota gratuit de Gemini est très limité : utilisez `LLM_PROVIDER=mock` pendant le développement.

## Commandes (Windows, cmd)

```bat
:: compiler et lancer les tests (aucun test n'appelle Gemini)
mvn clean verify

:: démarrer en mode mock
set LLM_PROVIDER=mock
mvn spring-boot:run

:: vérifier que l'application répond
curl http://localhost:8080/actuator/health

:: démarrer avec Gemini (clé dans la session uniquement)
set LLM_PROVIDER=gemini
set GEMINI_API_KEY=votre_cle
mvn spring-boot:run
```

## Ingestion et indexation

L'ingestion lit le corpus, le nettoie, le découpe et construit l'index vectoriel local.
Elle se lance seule, avec le profil Spring `ingest` (pas de serveur web) :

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

## Structure

```
src/main/java/com/javadocassistant/
  ingestion/   lecture PDF / HTML / Markdown, nettoyage, découpage, index et manifeste
    pdf/ markdown/ html/   un lecteur par type de source
    chunking/              découpage structuré (taille, chevauchement, code entier)
    index/                 embeddings par lots, manifeste, chunks.jsonl
    report/                résumé par source
  retrieval/   embeddings, index vectoriel, recherche
  generation/  prompt en 5 sections, client LLM (gemini | mock)
  service/     orchestration question → réponse
  api/         API REST
  config/      propriétés et beans
frontend/      interface React + Vite (à venir)
data/          corpus et index (non versionné)
```
