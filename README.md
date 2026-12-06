# JavaDocAssistant

Assistant RAG (Retrieval-Augmented Generation) qui répond aux questions sur Java à partir
d'un corpus de livres et de documentation. Chaque réponse suit une structure fixe :

1. explication du concept ;
2. design pattern ou principe adapté, si pertinent ;
3. exemple de code Java propre (nommage, responsabilité unique, Java moderne) ;
4. erreurs à éviter et cas où il ne faut pas l'utiliser ;
5. sources citées (livre + chapitre + page, ou URL).

> État actuel : **squelette du projet**. L'application démarre, mais la logique RAG
> (ingestion, recherche, génération) n'est pas encore codée.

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
l'extraction. Ces pages devront passer par un OCR.

## Configuration

Toute la configuration passe par des variables d'environnement (voir `src/main/resources/application.yml`) :

| Variable | Rôle | Défaut |
|---|---|---|
| `LLM_PROVIDER` | `mock` (développement, aucun appel réseau) ou `gemini` | `mock` |
| `GEMINI_API_KEY` | Clé API Gemini, **jamais dans le code ni dans git** | vide |
| `GEMINI_MODEL` | Modèle Gemini utilisé | `gemini-2.5-flash` |
| `INDEX_PATH` | Fichier de l'index vectoriel | `data/index/embeddings.json` |
| `CORPUS_PATH` | Dossier du corpus | `data/raw` |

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

## Structure

```
src/main/java/com/javadocassistant/
  ingestion/   lecture PDF / HTML / Markdown, découpage, métadonnées de source
  retrieval/   embeddings, index vectoriel, recherche
  generation/  prompt en 5 sections, client LLM (gemini | mock)
  service/     orchestration question → réponse
  api/         API REST
  config/      propriétés et beans
frontend/      interface React + Vite (à venir)
data/          corpus et index (non versionné)
```
