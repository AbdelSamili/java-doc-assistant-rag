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

- Embeddings : `AllMiniLmL6V2QuantizedEmbeddingModel` (ONNX local, 384 dim). La DLL ONNX Runtime
  se charge malgré Smart App Control (vérifié par `OnnxEmbeddingSmokeTest`). Ne **jamais**
  désactiver Smart App Control : en cas de blocage, essayer une version plus ancienne
  d'onnxruntime, sinon proposer les embeddings Gemini avec cache disque et attendre la validation.
- Stockage : `InMemoryEmbeddingStore<TextSegment>` sérialisé en JSON dans `data/index/embeddings.json`.

## Corpus (`data/raw/`, jamais versionné)

| Source | Détails |
|---|---|
| `books/java-beginners-guide.pdf` | 729 p., texte OK, signets (27 / 450) |
| `books/head-first-java.pdf` | 722 p., signets (27 / 449), **polices sans table Unicode : ~33 % de caractères illisibles, 524 pages écartées (OCR possible plus tard)** |
| `books/head-first-design-patterns.pdf` | 672 p., texte OK, signets (20 / 379) |
| `books/effective-java.pdf` | 413 p., texte OK, signets (22 / 136) |
| `books/clean-code.pdf` | 462 p., texte OK, signets (27 / 384) |
| `styleguide/javaguide.html` | Google Java Style Guide, 105 Ko, CC BY 3.0 |
| `devjava/app/pages/learn/` | dev.java, 38 fichiers (34 .md + 4 .txt), 339 Ko, UPL |

Les signets donnent les chapitres, utiles pour citer « livre + chapitre + page ».

## Étapes prévues

0. Socle : outils, inventaire du corpus, squelette Maven, git (**fait**)
1. Ingestion : PDF (PDFBox, chapitres via les signets, numéro de page), HTML (sections du style guide), Markdown dev.java (URL) ; détecter le texte illisible (**fait**, option A : pages illisibles écartées, pas d'OCR)
2. Indexation : découpage, embeddings locaux, sauvegarde de l'index JSON + manifeste (**fait** ; le chargement côté retrieval reste à faire à l'étape 3)
3. Retrieval : recherche top-k, filtrage par score, métadonnées de source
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
- `ingestion/chunking/StructuredChunker` : par section, 300–500 mots, ~15 % de chevauchement en
  phrases entières, bloc de code jamais coupé ; le texte embarqué est préfixé « titre › chapitre › section ».
- `ingestion/index/` : `EmbeddingIndexer` (lots de 64), `ManifestStore`, `ChunksJsonlWriter`.
- Sorties : `data/index/{embeddings.json, manifest.json, chunks.jsonl, ingestion-report.txt}`.
- Métadonnées : `source_type`, `source_id`, `title`, `chapter`, `section`, `page_start`/`page_end`
  (imprimées), `pdf_page_start`/`pdf_page_end`, `url`, `has_code` (texte "true"/"false"), `chunk_index`, `word_count`.

Résultat du 2026-12-06 (≈ 60 s, 2 619 chunks) : Head First Java 198 pages gardées / 524 écartées
(police du texte courant sans table Unicode, ~91 % de ses glyphes illisibles), les 4 autres livres
0 page écartée ; Clean Code et le style guide ont beaucoup de petites sections, donc des chunks courts.
Head First Design Patterns : mise en page riche, le code des encadrés étroits sort haché.

Piège d'environnement : dans l'outil Bash, les heredocs (y compris `python - <<EOF`) réduisent `\\`
à `\` : écrire le code Java contenant des regex avec l'outil Write/Edit.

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
mvn clean verify
mvn spring-boot:run -Dspring-boot.run.profiles=ingest
set LLM_PROVIDER=mock
mvn spring-boot:run
curl http://localhost:8080/actuator/health
```
