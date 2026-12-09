# Étape 3a : résultats de la recherche vectorielle

Mesures du 2026-12-06, pipeline d'ingestion v3 (blocs de code de plus de 250 mots coupés aux lignes
vides). Jeu d'évaluation : `eval/questions.json`, soit 45 questions avec réponse (dont 5 paraphrasées)
et 7 hors sujet. Les métriques portent sur les 10 premiers résultats, sans seuil de score.

Reproduire :

```bat
mvn spring-boot:run -Dspring-boot.run.profiles=experiment
```

Détail par question : `data/eval/<réglage>/results.json` ; tableau brut : `data/eval/comparison.md`.

## Méthode

- **Réponse correcte** : la source correspond (fichier, ou début d'URL pour dev.java) et, si une section
  est attendue, une des sections du passage commence par elle (pour un livre : ou bien même chapitre
  et pages qui se recoupent) ; sinon, même chapitre et pages qui se recoupent. Voir `AnswerMatcher`.
- **Hit@k** : part des questions dont un passage correct figure dans les k premiers.
  **MRR@10** : moyenne de 1/rang du premier passage correct (0 s'il est absent du top 10).
- **Limite du modèle** : nombre de tokens WordPiece (tokenizer BERT uncased, commun aux deux modèles) du
  texte réellement embarqué (chemin « titre › chapitre › section » + texte). all-MiniLM-L6-v2 a été
  entraîné sur 256 tokens, bge-small-en-v1.5 sur 512.
- La DLL ONNX Runtime de bge-small-en-v1.5 se charge malgré Smart App Control (`BgeEmbeddingSmokeTest`) :
  les 4 réglages ont été mesurés.

## Tableau comparatif

| Réglage | Mots | Chevauchement | Modèle | Chunks | Indexation | Taille index | Mots médian / max | Chunks > limite | Hit@1 | Hit@3 | Hit@5 | MRR@10 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| A (ancien défaut) | 300-500 | 15 % | all-MiniLM-L6-v2 | 2 082 | 36 s | 14,5 Mo | 343 / 500 | 82,5 % (> 256) | 76 % | 89 % | 91 % | 0,820 |
| B | 120-190 | 15 % | all-MiniLM-L6-v2 | 4 663 | 74 s | 27,3 Mo | 169 / 190 | 47,7 % (> 256) | 78 % | 89 % | 93 % | 0,844 |
| C | 250-380 | 15 % | bge-small-en-v1.5 | 2 535 | 407 s | 16,8 Mo | 299 / 380 | 36,9 % (> 512) | 80 % | 93 % | **96 %** | 0,865 |
| **D (nouveau défaut)** | 120-190 | 0 % | all-MiniLM-L6-v2 | 4 279 | 65 s | 24,9 Mo | 162 / 190 | 43,4 % (> 256) | **84 %** | **93 %** | 93 % | **0,885** |

Le temps d'indexation comprend la lecture des sources, le découpage et les embeddings. La coupure des
gros blocs de code fonctionne : le plus gros chunk passe de 15 511 mots (étape 2) à 500 en A et 190 en D.
Beaucoup de chunks de 190 mots dépassent quand même 256 tokens, car le code et les noms composés se
découpent en nombreux tokens.

### Par type de source (Hit@1 / Hit@5 / MRR)

| Type | n | A | B | C | D |
|---|---|---|---|---|---|
| book | 35 | 77 % / 91 % / 0,83 | 80 % / 94 % / 0,87 | 80 % / 94 % / 0,86 | 89 % / 94 % / 0,91 |
| official-doc (dev.java) | 5 | 100 % / 100 % / 1,00 | 100 % / 100 % / 1,00 | 100 % / 100 % / 1,00 | 100 % / 100 % / 1,00 |
| style-guide | 5 | 40 % / 80 % / 0,60 | 40 % / 80 % / 0,51 | 60 % / 100 % / 0,75 | 40 % / 80 % / 0,57 |

### Par source (Hit@1 / Hit@5 / MRR)

| Source | n | A | B | C | D |
|---|---|---|---|---|---|
| clean-code.pdf | 8 | 75 % / 88 % / 0,79 | 75 % / 88 % / 0,83 | 75 % / 88 % / 0,81 | 88 % / 88 % / 0,88 |
| effective-java.pdf | 11 | 73 % / 91 % / 0,80 | 73 % / 91 % / 0,82 | 73 % / 91 % / 0,80 | 82 % / 91 % / 0,86 |
| head-first-design-patterns.pdf | 8 | 75 % / 88 % / 0,81 | 88 % / 100 % / 0,92 | 88 % / 100 % / 0,92 | 100 % / 100 % / 1,00 |
| java-beginners-guide.pdf | 8 | 88 % / 100 % / 0,91 | 88 % / 100 % / 0,94 | 88 % / 100 % / 0,94 | 88 % / 100 % / 0,94 |
| dev.java | 5 | 100 % / 100 % / 1,00 | 100 % / 100 % / 1,00 | 100 % / 100 % / 1,00 | 100 % / 100 % / 1,00 |
| javaguide.html | 5 | 40 % / 80 % / 0,60 | 40 % / 80 % / 0,51 | 60 % / 100 % / 0,75 | 40 % / 80 % / 0,57 |

(La source d'une question est celle de sa première réponse attendue : les questions paraphrasées y sont
incluses.)

## Questions paraphrasées : la recherche comprend-elle le sens ?

| Groupe (Hit@1 / Hit@5 / MRR) | n | A | B | C | D |
|---|---|---|---|---|---|
| Vocabulaire des titres | 40 | 80 % / 95 % / 0,86 | 85 % / 98 % / 0,90 | 88 % / 100 % / 0,93 | 90 % / 98 % / 0,93 |
| **Paraphrasées** | 5 | 40 % / 60 % / 0,47 | 20 % / 60 % / 0,42 | 20 % / 60 % / 0,33 | 40 % / 60 % / 0,50 |

C'est le résultat le plus net de l'étape : **dès qu'une question n'emploie plus les mots des titres, la
recherche s'effondre** (Hit@5 de 95-100 % à 60 %, MRR divisé par deux), et ce quel que soit le réglage.

| Question | A | B | C | D | Ce que D renvoie en tête |
|---|---|---|---|---|---|
| para-01 constructeur à 8 paramètres | 3 | 2 | 3 | 2 | JBG « Parameterized Constructors », puis EJ Item 2 |
| para-02 prévenir plusieurs objets | 1 | 1 | 3 | 1 | HFDP ch. 2 (correct) |
| para-03 méthode de 200 lignes | – | 10 | – | – | EJ Item 51, style guide « Line-wrapping » |
| para-04 NullPointerException, liste absente | 1 | 2 | 1 | 1 | EJ Item 54 (correct) |
| para-05 empêcher la modification d'un objet | – | – | – | – | EJ Item 6 « Avoid creating unnecessary objects » |

Les échecs sont parlants : « 200 lines long » attire les passages sur la longueur des **lignes**, et
« stop other code from changing my object » ne mène pas à « immutable ». Ces modèles d'embedding
compacts associent surtout des mots voisins ; ils ne font pas le lien entre un symptôme et le principe
qui y répond. Pistes pour l'étape 3b ou 4 : reformuler la question avec le LLM avant la recherche
(requête multiple ou HyDE), ajouter une recherche lexicale BM25 en hybride, ou utiliser un reranker.
Avec 5 questions, l'écart entre réglages sur cette catégorie (1 question = 20 points) n'est pas
significatif.

## Réglage recommandé : D (120-190 mots, sans chevauchement, all-MiniLM-L6-v2)

1. **Meilleur classement** : Hit@1 84 % et MRR 0,885, les plus élevés. C'est ce qui compte le plus pour
   la génération, qui exploitera surtout les premiers passages.
2. **Rapide** : 65 s d'indexation contre 407 s pour C (bge est environ 6 fois plus lent), et le même
   modèle léger pour les questions.
3. **Chunks adaptés au modèle** : 162 mots en médiane, contre 343 en A où 82 % des chunks dépassaient les
   256 tokens de MiniLM.
4. **Seuil de similarité net** (voir plus bas) : 0,45 écarte 6 questions hors sujet sur 7 sans perdre de
   réponse trouvée.

Le chevauchement n'apporte rien ici (D bat B, sa seule différence étant l'absence de chevauchement) : il
répète des passages presque identiques qui occupent plusieurs places du top 5.

**Limites honnêtes** :
- B, C et D ne diffèrent que de 1 à 3 questions sur 45 : le classement entre eux est fragile.
- C reste le meilleur en Hit@5 (96 %) et sur le style guide. Mais C change deux paramètres à la fois
  (modèle et taille des chunks), on ne peut donc pas attribuer son résultat au seul modèle. Un réglage
  « bge + 120-190 mots, sans chevauchement » serait le prochain essai utile, si le coût d'indexation est
  acceptable.
- Le jeu a été écrit par une seule personne, en connaissant les titres des sections : il favorise la
  recherche par mots-clés (voir la catégorie paraphrasée).
- Le style guide est la source la plus faible (Hit@1 de 40 % en D) : ses sections très courtes sont
  fusionnées en chunks qui mélangent plusieurs règles (par exemple 5.2.5 à 5.2.8 ensemble), donc la règle
  5.2.4 sur les constantes n'est pas trouvée (sg-04).
- En D, les 3 premiers résultats viennent souvent de la même section. Un dédoublonnage par section à
  l'étape de génération laisserait de la place à d'autres sources.

## Seuil de similarité

Meilleur score (similarité cosinus du 1er passage) par question :

| Réglage | Groupe | n | min | Q1 | médiane | Q3 | max |
|---|---|---|---|---|---|---|---|
| A | avec réponse | 45 | 0,412 | 0,599 | 0,650 | 0,736 | 0,885 |
| A | hors sujet | 7 | 0,154 | 0,228 | 0,307 | 0,367 | 0,451 |
| B | avec réponse | 45 | 0,442 | 0,624 | 0,683 | 0,765 | 0,885 |
| B | hors sujet | 7 | 0,172 | 0,246 | 0,327 | 0,371 | 0,451 |
| C | avec réponse | 45 | 0,710 | 0,783 | 0,818 | 0,855 | 0,911 |
| C | hors sujet | 7 | 0,492 | 0,603 | 0,640 | 0,668 | 0,747 |
| **D** | avec réponse | 45 | 0,416 | 0,599 | 0,685 | 0,774 | 0,885 |
| **D** | hors sujet | 7 | 0,154 | 0,233 | 0,331 | 0,375 | 0,451 |

Hors sujet, réglage D : pain 0,339 · football 0,262 · Kubernetes 0,204 · PostgreSQL 0,412 ·
capitale de l'Australie 0,154 · datasource Spring Boot 0,331 · Hibernate LazyInitializationException 0,451.

Effet d'un seuil en D :

| Seuil | Questions avec réponse écartées | dont réponse trouvée (rang ≥ 1) | Hors sujet écartées |
|---|---|---|---|
| 0,40 | 0 / 45 | 0 | 5 / 7 |
| **0,45** | 1 / 45 (para-03) | **0** | **6 / 7** |
| 0,50 | 2 / 45 | 1 (hfdp-03, rang 1) | 7 / 7 |
| 0,55 | 7 / 45 | plusieurs | 7 / 7 |

**Seuil retenu : 0,45** (`assistant.retrieval.min-score`). La seule question avec réponse écartée
(para-03) n'avait de toute façon aucun passage correct dans le top 10. La question hors sujet qui passe
est Hibernate (0,451) : elle tombe sur EJ Item 83 « lazy initialization », proche par le vocabulaire.
Les questions Java hors corpus sont donc les plus difficiles à écarter. La génération (étape 4) devra
aussi pouvoir répondre « je ne trouve pas cela dans les sources ».

Avec bge (C), les scores sont décalés vers le haut (même une question sur le pain atteint 0,61) : un
seuil vers 0,70 sépare les deux groupes (0 réponse perdue, 6 hors sujet sur 7 écartés). Un seuil ne se
transpose donc jamais d'un modèle à l'autre.

## Configuration par défaut après l'étape 3a

```yaml
assistant:
  embedding.model: all-minilm-l6-v2
  retrieval: { default-k: 5, min-score: 0.45 }
  ingestion: { chunk-min-words: 120, chunk-max-words: 190, overlap-ratio: 0.0, max-code-block-words: 250 }
```

L'index par défaut `data/index/embeddings.json` a été reconstruit avec ces paramètres (4 279 chunks).

# Étape 3b, partie 1 : style guide, recherche hybride, diversité

Mesures du 2026-12-06, pipeline d'ingestion v4, **avec PGVector** (une table par index,
`java_chunks_exp_<index>`), même jeu de 52 questions (45 avec réponse, dont 5 paraphrasées, et 7 hors
sujet), top 10 sans seuil. Chaque ligne ajoute une amélioration à la précédente. Le reranker, le réglage E
(bge-small avec des chunks de 120-190 mots) et le seuil de refus seront traités dans la partie 2.

Reproduire (Docker requis) :

```bat
docker compose up -d db
mvn spring-boot:run -Dspring-boot.run.profiles=experiment "-Dspring-boot.run.arguments=--experiments=D,D1,D2,D3,D3-l05,D3-s1,D1-div"
```

**Taille de l'échantillon** : sur 45 questions, une question vaut 2,2 points de Hit@k ; sur les 5
paraphrasées, elle en vaut 20. **Un écart de 1 ou 2 questions n'est pas significatif.** Seules des
tendances cohérentes (plusieurs questions dans le même sens, avec une cause identifiée) sont retenues.

## Ce qui a changé

1. **Style guide sans fusion** (`assistant.ingestion.merge-style-guide-sections: false`) : chaque règle
   du Google Java Style Guide reste une section, même courte. On passe de 47 à 82 chunks, 69 mots en
   médiane (4 314 chunks au total). Les livres gardent la fusion des sections de moins de 80 mots.
2. **Recherche hybride** (`assistant.retrieval.hybrid`) : la recherche vectorielle donne 30 candidats et
   la recherche plein texte PostgreSQL 30 autres. Les deux classements sont fusionnés par Reciprocal Rank
   Fusion (`ReciprocalRankFusion`) : chaque passage reçoit la somme des 1 / (60 + rang).
   - La requête plein texte relie les mots par OU : `plainto_tsquery` exigeait tous les mots, ce qui
     écartait presque tout pour une question en langue naturelle.
   - La colonne `text_tsv` indexe maintenant les titres de chapitre et de section (poids A) en plus du texte
     (poids D). C'est le pendant du chemin « titre › chapitre › section » que l'on ajoute au texte avant
     de calculer son embedding (schéma v2, rechargé automatiquement).
3. **Diversité** (`assistant.retrieval.diversity`) : au plus 2 passages par section
   (`SectionDeduplicator`), puis MMR avec λ = 0,7 (`MaximalMarginalRelevance`).
   - La pertinence utilisée par MMR est le score de l'étape précédente, ramené sur [0, 1].
   - La redondance est le cosinus maximal avec les passages déjà choisis.
4. Le score renvoyé reste toujours la **similarité cosinus** avec la question, calculée aussi pour les
   passages trouvés par le plein texte. Le seuil `min-score` garde donc le même sens.

## Tableau incrémental

| Réglage | Ajout | Hit@1 | Hit@3 | Hit@5 | MRR@10 | Latence moy. / méd. |
|---|---|---|---|---|---|---|
| D (référence) | vectorielle, style guide fusionné | 84 % | 93 % | 93 % | 0,885 | 113 / 110 ms |
| **D1** | + style guide sans fusion | **89 %** | **96 %** | **96 %** | **0,922** | 110 / 107 ms |
| D2 | + hybride RRF (30 + 30, k = 60) | 82 % | 93 % | 93 % | 0,863 | 167 / 167 ms |
| D3 | + max 2/section + MMR λ 0,7 | 82 % | 91 % | 93 % | 0,865 | 171 / 172 ms |
| **D1-div** (hors série) | D1 + max 2/section + MMR λ 0,7, sans hybride | **89 %** | **96 %** | **96 %** | 0,919 | 114 / 110 ms |

D mesuré dans PGVector redonne exactement les chiffres de l'étape 3a en mémoire (84 %, 0,885) : le
changement de stockage ne biaise pas la comparaison.

Sensibilité (paramètres réglés sur le jeu lui-même, donc à lire avec prudence) : D3 avec λ = 0,5 donne
0,863 de MRR et 91 % de Hit@5. Avec au plus 1 passage par section, il donne 0,867 et 93 %. Aucune
variante ne rattrape D1.

### Par type de source (Hit@1 / Hit@3 / Hit@5 / MRR)

| Type | n | D | D1 | D2 | D3 | D1-div |
|---|---|---|---|---|---|---|
| book | 35 | 89 % / 94 % / 94 % / 0,91 | 89 % / 94 % / 94 % / 0,91 | 83 % / 94 % / 94 % / 0,87 | 83 % / 91 % / 94 % / 0,87 | 89 % / 94 % / 94 % / 0,91 |
| official-doc (dev.java) | 5 | 100 % / 100 % / 100 % / 1,00 | 100 % / 100 % / 100 % / 1,00 | 100 % / 100 % / 100 % / 1,00 | 100 % / 100 % / 100 % / 1,00 | 100 % / 100 % / 100 % / 1,00 |
| style-guide | 5 | 40 % / 80 % / 80 % / 0,57 | **80 % / 100 % / 100 % / 0,90** | 60 % / 80 % / 80 % / 0,70 | 60 % / 80 % / 80 % / 0,70 | 80 % / 100 % / 100 % / 0,90 |

### Questions paraphrasées (Hit@1 / Hit@3 / Hit@5 / MRR)

| Groupe | n | D | D1 | D2 | D3 | D1-div |
|---|---|---|---|---|---|---|
| Vocabulaire des titres | 40 | 90 % / 98 % / 98 % / 0,93 | 95 % / 100 % / 100 % / 0,98 | 88 % / 98 % / 98 % / 0,91 | 88 % / 95 % / 98 % / 0,91 | 95 % / 100 % / 100 % / 0,98 |
| **Paraphrasées** | 5 | 40 % / 60 % / 60 % / 0,50 | 40 % / 60 % / 60 % / 0,50 | 40 % / 60 % / 60 % / 0,47 | 40 % / 60 % / 60 % / 0,47 | 40 % / 60 % / 60 % / 0,47 |

Aucune des trois améliorations ne change la catégorie paraphrasée : para-03 (méthode de 200 lignes) et
para-05 (empêcher la modification d'un objet) restent hors du top 10 partout. Le plein texte ne peut pas
aider : le problème est justement que la question n'emploie pas les mots du passage. La partie 2
(reranker), ou une reformulation de la question par le LLM, est la piste pour cette catégorie.

## Analyse

**1. Style guide sans fusion : gain net, à l'endroit attendu.** Seules deux questions changent, et ce sont
les deux qui étaient visées :
- sg-04 (constantes) passe d'absente à rang 1 : la règle 5.2.4 n'est plus noyée avec 5.2.5 à 5.2.8 ;
- sg-01 passe du rang 3 au rang 1.

Deux questions, c'est sous le seuil de signification statistique. Le gain est pourtant retenu : il
s'explique par le mécanisme visé et ne fait rien perdre ailleurs (aucune autre question ne bouge). Le style
guide passe de 40 % à 80 % en Hit@1.

**2. Recherche hybride : elle dégrade, de façon cohérente.** Par rapport à D1, D2 :
- gagne 2 questions : jbg-06 passe du rang 2 au rang 1, para-01 aussi ;
- en perd 6 : hfdp-05, ej-03, cc-03 et para-04 passent du rang 1 au rang 3, sg-01 du rang 1 au rang 2,
  et sg-03 sort du top 10 (il était au rang 2).

Le bilan net est de −3 questions au rang 1 et de −0,06 de MRR. Le détail montre la cause. Le plein texte
remonte des passages qui répètent les mots de la question sans traiter le sujet, par exemple « Clean Code,
J1: Avoid Long Import Lists by Using Wildcards » pour une question du style guide sur les imports
génériques, ou « Nonthread-Safe Classes » pour le Singleton multithread. Avec RRF, un passage classé 1er
en plein texte et absent du top 30 vectoriel obtient 1/61. Un passage classé 1er en vecteur et absent du
plein texte obtient exactement le même score. Le lexical pèse donc autant que le sens, alors qu'il est
nettement moins précis sur ce corpus.

Un premier essai sans les titres dans `text_tsv` donnait pire : 76 % de Hit@1. Les indexer est une
correction de principe, pas un réglage sur le jeu ; elle a réduit l'écart sans l'inverser. Le jeu favorise
déjà le vocabulaire des titres, que la recherche vectorielle capte grâce au chemin ajouté au texte embarqué :
le plein texte n'apporte donc presque rien de nouveau ici. L'hybride reste disponible
(`RETRIEVAL_HYBRID=true`) pour un autre corpus ou un autre jeu de questions (noms de classes, d'API ou de
méthodes exacts), où la recherche lexicale est en général plus utile.

**3. Dédoublonnage et MMR : neutres sur les métriques, utiles pour la génération.** Hit@k et MRR ne
regardent que le premier passage correct. Les ajouter à D1 ne change qu'une question (para-01, du rang 2
au rang 3). Mais le top 5 devient plus varié (moyenne sur les 52 questions, sections comptées d'après la
citation) :

| Réglage | Sections distinctes dans le top 5 | Sources distinctes dans le top 5 |
|---|---|---|
| D1 | 3,63 | 1,77 |
| D1-div | 4,15 | 2,02 |
| D2 (hybride) | 3,13 | 1,67 |
| D3 (hybride + diversité) | 3,96 | 1,94 |

Pour la génération (étape 4), cinq passages qui couvrent plus de sections et de livres valent mieux que
trois morceaux de la même section. Le coût est d'environ 4 ms par question.

**4. Latence.** La recherche vectorielle seule prend environ 110 ms par question. Ce temps comprend
l'embedding de la question et l'ouverture d'une connexion PostgreSQL par requête (`PGSimpleDataSource`,
sans pool). Il comprend aussi le parcours exact des 4 314 vecteurs choisi par PostgreSQL avec
`ef_search=100`. L'hybride ajoute environ 55 ms : une seconde requête, donc une seconde connexion, puis
la lecture et l'analyse de 30 vecteurs au format texte. La diversité ajoute moins de 5 ms. Toutes les
lignes sont mesurées de la même façon, après une question d'échauffement non comptée. Un pool de connexions
réduirait les valeurs absolues sans changer la comparaison.

**5. Effet sur le seuil.** En hybride, le premier passage peut venir du plein texte avec un cosinus faible :
le meilleur score d'une question avec réponse descend à 0,326 (contre 0,416 en D1). Le seuil de 0,45
écarterait alors des réponses. C'est une raison de plus de ne pas activer l'hybride par défaut. L'étude du
seuil est prévue dans la partie 2.

## Pipeline retenu après la partie 1

D1-div : style guide sans fusion, recherche vectorielle, au plus 2 passages par section, MMR λ = 0,7.
Il égale le meilleur Hit@k et pratiquement le meilleur MRR (0,919 contre 0,922 pour D1, une seule
question décalée d'un rang), avec un top 5 plus varié.

```yaml
assistant:
  ingestion: { merge-style-guide-sections: false }
  retrieval:
    hybrid:    { enabled: false, vector-candidates: 30, text-candidates: 30, rrf-k: 60 }   # RETRIEVAL_HYBRID
    diversity: { max-per-section: 2, mmr-enabled: true, mmr-lambda: 0.7 }               # RETRIEVAL_MAX_PER_SECTION, RETRIEVAL_MMR
```

Chaque étape s'active ou se désactive par configuration. La table principale `java_chunks` a été
rechargée avec l'index v4 (4 314 chunks). Le contrôle `store-check` donne 5/5 questions avec le même
top 5 en mémoire et dans PGVector.

# Étape 3b, partie 2 : pool de connexions, reranker, réglage E, seuil de refus

Mesures du 2026-12-06, PGVector avec pool de connexions, même jeu de 52 questions, top 10 sans seuil.
Point de départ : D1-div (style guide sans fusion, recherche vectorielle, au plus 2 passages par section,
MMR λ = 0,7).

```bat
mvn spring-boot:run -Dspring-boot.run.profiles=experiment "-Dspring-boot.run.arguments=--experiments=D,D1,D1-div,D1-div-rr,D1-div-rs,E-div,E-div-rr,E-div-rs"
```

Rappel : une question vaut 2,2 points sur 45, et 20 points sur les 5 paraphrasées. **Un écart de 1 ou 2
questions n'est pas significatif.**

## 1. Pool de connexions (HikariCP)

`PgVectorStoreFactory.dataSource` renvoie maintenant un pool HikariCP (au plus 4 connexions). Il est
partagé par toutes les tables d'une même base : recherche vectorielle, plein texte, chargeur et tables
d'expérience. Le contrôle de démarrage garde une connexion sans pool, pour que le message d'erreur
PostgreSQL d'origine reste visible.

| Réglage | Latence avant (connexion par requête) | Latence avec pool |
|---|---|---|
| D | 113 ms | 76 ms |
| D1-div | 114 ms | 80 ms |

Les 35 ms gagnées étaient l'ouverture de la connexion. Le reste se partage entre l'embedding de la question
et le parcours exact des 4 314 vecteurs.

## 2. Reranker cross-encoder (ms-marco-MiniLM-L-6-v2, ONNX)

- Le modèle est téléchargé dans `data/models/` (91 Mo, non versionné). `CrossEncoderReranker` lit la question
  et chaque passage précédé de son chemin « titre › chapitre › section » ; le score est le logit brut du
  modèle.
- **La DLL ONNX Runtime se charge malgré Smart App Control** : `CrossEncoderSmokeTest` s'exécute et passe.
- Deux modes sont mesurés :
  - **reclassement** (`-rr`) : 20 candidats vectoriels → reranker → dédoublonnage et MMR → top k ;
  - **score seul** (`-rs`) : l'ordre de D1-div est gardé, et seuls les passages finaux reçoivent un score
    du reranker, qui sert au refus.

## 3. Réglage E : bge-small-en-v1.5 avec des chunks de 120-190 mots

L'index E a les mêmes chunks que D1 (4 314) ; seul le modèle d'embedding change. L'indexation prend
240 s, contre environ 45 s avec MiniLM.

## 4. Résultats

| Réglage | Recherche | Hit@1 | Hit@3 | Hit@5 | MRR@10 | Latence moy. |
|---|---|---|---|---|---|---|
| **D1-div** | MiniLM, max 2/section, MMR | **89 %** | **96 %** | 96 % | **0,919** | 80 ms |
| D1-div-rr | + reranker (reclassement de 20) | 80 % | 91 % | 96 % | 0,859 | 2 369 ms |
| **D1-div-rs** | + reranker (score seul) | **89 %** | **96 %** | 96 % | **0,919** | 934 ms (10 passages notés) |
| E-div | bge-small, max 2/section, MMR | 84 % | 91 % | 96 % | 0,890 | 82 ms |
| E-div-rr | + reranker (reclassement de 20) | 80 % | 93 % | **98 %** | 0,874 | 2 652 ms |
| E-div-rs | + reranker (score seul) | 84 % | 91 % | 96 % | 0,890 | 1 097 ms |

En mode score seul, l'évaluation note les 10 passages du top 10. L'application n'en note que k = 5 : le
coût du reranker y est donc environ deux fois moindre, soit environ 0,5 s par question (estimation, non
mesurée à part).

### Par type de source (Hit@1 / Hit@3 / Hit@5 / MRR)

| Type | n | D1-div | D1-div-rr | E-div | E-div-rr |
|---|---|---|---|---|---|
| book | 35 | 89 % / 94 % / 94 % / 0,91 | 83 % / 94 % / 94 % / 0,88 | 83 % / 91 % / 94 % / 0,88 | 83 % / 97 % / 97 % / 0,90 |
| official-doc | 5 | 100 % / 100 % / 100 % / 1,00 | 80 % / 80 % / 100 % / 0,85 | 100 % / 100 % / 100 % / 1,00 | 80 % / 80 % / 100 % / 0,85 |
| style-guide | 5 | 80 % / 100 % / 100 % / 0,90 | 60 % / 80 % / 100 % / 0,72 | 80 % / 80 % / 100 % / 0,84 | 60 % / 80 % / 100 % / 0,75 |

Les réglages `-rs` ont exactement les chiffres de leur base (même ordre des passages).

### Paraphrasées (Hit@1 / Hit@3 / Hit@5 / MRR, et rang par question)

| Réglage | Groupe (n = 5) | para-01 | para-02 | para-03 | para-04 | para-05 |
|---|---|---|---|---|---|---|
| D1-div | 40 % / 60 % / 60 % / 0,47 | 3 | 1 | – | 1 | – |
| D1-div-rr | 40 % / 60 % / 60 % / 0,50 | 2 | 1 | – | 1 | – |
| E-div | 40 % / 40 % / 60 % / 0,47 | 1 | 5 | – | 1 | 6 |
| E-div-rr | 40 % / 80 % / 80 % / 0,60 | 2 | 1 | **2** | 1 | – |

E-div-rr est le seul réglage qui trouve para-03 (« méthode de 200 lignes »), au rang 2. C'est une seule
question, donc **non significatif**. Le reranker aide ici un peu, mais rien ne change de catégorie.

### Analyse

**Le reranker en reclassement dégrade le classement.** Il fait perdre 4 questions au rang 1 avec MiniLM
(89 % → 80 %, MRR 0,919 → 0,859) et 2 avec bge, pour environ +2,3 s par question. Les échecs sont
parlants :
- jbg-03 et jbg-06 cèdent la 1re place à des chunks « Appendix A: Answers to Self Tests », des corrigés
  au format question-réponse, très proches de la forme d'une question ;
- sg-04 (constantes) passe derrière la règle voisine 5.2.7 (variables locales) ;
- dj-03 passe derrière l'introduction du même tutoriel.

Le cross-encoder ms-marco est entraîné sur des requêtes web et juge bien « ce passage parle de la
question ». Il départage mal deux passages voisins du même sujet, alors que le jeu en attend un précis.
Le Hit@5 reste stable (96-98 %) : le bon passage reste dans le top 5, seul l'ordre est moins bon.

**bge-small n'aide pas à taille de chunks égale.** E-div fait moins bien que D1-div : Hit@1 84 % contre
89 % et MRR 0,890 contre 0,919, soit 2 questions au rang 1 (non significatif). Ce réglage coûte en plus
5 fois plus de temps d'indexation. L'avantage de C à l'étape 3a (Hit@5 96 %) venait donc surtout de ses
chunks plus longs avec chevauchement, pas du modèle. Le plafond reste le même pour les deux modèles :
une question qui n'emploie pas les mots du passage n'est pas retrouvée.

## 5. Seuil de refus

Meilleur score des 5 premiers passages (ceux que l'application renverrait) pour chaque question. Questions
« trouvées » : un passage correct figure dans le top 10. Pour un seuil donné, « perdues » compte les vraies
questions refusées et « pièges acceptés » les hors sujet qui passent.

| Réglage | Score | Plus faible réponse trouvée | Piège le plus fort | Écart | Écart / IQR des vraies questions |
|---|---|---|---|---|---|
| D1-div | cosinus | 0,476 (hfdp-03) | 0,451 (off-07 Hibernate) | **+0,024** | 0,15 |
| D1-div-rs | **reranker** | 1,15 (sg-03) | −3,38 (off-07 Hibernate) | **+4,53** | **1,15** |
| E-div | cosinus | 0,719 (para-02) | 0,740 (off-07 Hibernate) | **−0,021** (chevauchement) | −0,28 |
| E-div-rs | reranker | 0,85 (para-05) | −3,38 (off-07 Hibernate) | +4,23 | 1,06 |

Les pièges qui posent problème :

| Piège | Cosinus D1-div | Reranker D1-div-rs | Cosinus E-div | Reranker E-div-rs |
|---|---|---|---|---|
| off-07 Hibernate LazyInitializationException | 0,451 (le plus fort) | −3,38 (le plus fort) | 0,740 (le plus fort) | −3,38 |
| off-04 window function PostgreSQL | 0,412 | −3,66 | 0,693 | −3,66 |
| off-06 datasource Spring Boot | 0,331 | −4,26 | 0,641 | −8,38 |
| les 4 autres (pain, football, Kubernetes, Australie) | ≤ 0,339 | ≤ −8,7 | ≤ 0,618 | ≤ −9,2 |

Effet des seuils proposés :

| Score et seuil | Vraies questions perdues | dont réponse trouvée | Pièges acceptés |
|---|---|---|---|
| cosinus 0,45 (étape 3a) | 1 (para-03) | 0 | **1** (Hibernate 0,451) |
| cosinus 0,464 (milieu entre Hibernate et la réponse suivante) | 1 (para-03) | 0 | 0 |
| **reranker −1,0** | 2 (para-03, para-05) | **0** | **0** |
| cosinus bge 0,745 (aucun piège) | 5 | 4 | 0 |

**Le score le plus fiable est celui du reranker.** Les deux scores séparent les 52 questions de ce jeu,
mais pas avec la même sécurité :
- **Cosinus** : Hibernate (0,451) n'est qu'à 0,024 de la plus faible réponse trouvée, soit 0,15 fois l'IQR
  des vraies questions. Une question Java hors corpus un peu plus proche passerait, ou une vraie question
  un peu moins bien formulée serait refusée.
- **Reranker** : les 43 questions dont la réponse est trouvée ont toutes un score positif (au moins 1,15).
  Les 7 pièges sont tous sous −3,3. L'écart de 4,5 logits dépasse l'IQR des vraies questions.

Les pièges Java hors corpus, Hibernate et Spring Boot, sont justement ceux où le cosinus est fragile : ils
partagent le vocabulaire (« lazy initialization », « configure », « exception ») sans traiter le sujet.
Le cross-encoder lit la question et le passage ensemble et voit que le passage ne répond pas.

**Seuil retenu : logit −1,0 du reranker.**
- Tout seuil entre −3,3 et 1,1 donne le même résultat sur ce jeu. −1,0 est proche du milieu de cet
  intervalle, arrondi pour ne pas coller au jeu.
- Il écarte les 7 pièges et ne refuse que para-03 et para-05, dont la réponse n'était de toute façon pas
  dans le top 10. Le refus vaut mieux pour elles qu'une réponse bâtie sur des passages sans rapport.
- Avec bge (E-div), le cosinus ne sépare plus du tout : écarter Hibernate ferait perdre 5 vraies questions.
  C'est une raison de plus de garder MiniLM.

Limite : 7 pièges, c'est peu. La marge observée est nette, mais il faudrait un jeu de questions hors sujet
plus large (en particulier Java EE, Spring, Hibernate, Maven) pour confirmer le seuil.

## Pipeline final par défaut

**D1-div-rs** : style guide sans fusion, recherche vectorielle MiniLM, au plus 2 passages par section, MMR
λ = 0,7, score du reranker sur les passages finaux, refus si ce score est sous −1,0. Le classement reste
celui de D1-div (Hit@1 89 %, MRR 0,919 sur l'index de l'étape 3 ; 91 % et 0,930 sur l'index de l'ingestion v5). La latence passe d'environ 80 ms à environ 0,5 s par question,
ce qui reste faible devant l'appel au LLM de l'étape 4.

```yaml
assistant:
  ingestion: { merge-style-guide-sections: false }
  retrieval:
    hybrid:    { enabled: false }                                  # RETRIEVAL_HYBRID
    diversity: { max-per-section: 2, mmr-enabled: true, mmr-lambda: 0.7 }
    rerank:    { enabled: true, reorder: false, candidates: 20 }   # RETRIEVAL_RERANK, RETRIEVAL_RERANK_REORDER
    refusal:   { score: reranker, threshold: -1.0 }                # RETRIEVAL_REFUSAL_SCORE, RETRIEVAL_REFUSAL_THRESHOLD
  reranker: { model-path: data/models/ms-marco-MiniLM-L-6-v2/model.onnx, tokenizer-path: ..., max-length: 512 }
```

Sans le modèle téléchargé : `set RETRIEVAL_RERANK=false` et `set RETRIEVAL_REFUSAL_SCORE=cosine` avec
`set RETRIEVAL_REFUSAL_THRESHOLD=0.464`. Les tests désactivent le reranker (profil `test`). En console,
les pièges Hibernate et Spring Boot ne renvoient plus aucun passage.

# Synthèse de l'étape 3 (recherche)

| Réglage | Ce qui change | Hit@1 | Hit@3 | Hit@5 | MRR@10 | Latence |
|---|---|---|---|---|---|---|
| A | 300-500 mots, 15 % de chevauchement, MiniLM | 76 % | 89 % | 91 % | 0,820 | – |
| B | 120-190 mots, 15 % | 78 % | 89 % | 93 % | 0,844 | – |
| C | 250-380 mots, 15 %, bge-small | 80 % | 93 % | 96 % | 0,865 | – |
| D | 120-190 mots, sans chevauchement, MiniLM | 84 % | 93 % | 93 % | 0,885 | 76 ms |
| D1 | + style guide sans fusion | **89 %** | **96 %** | 96 % | **0,922** | 76 ms |
| D2 | + hybride RRF | 82 % | 93 % | 93 % | 0,863 | 167 ms* |
| D3 | + hybride, dédoublonnage, MMR | 82 % | 91 % | 93 % | 0,865 | 171 ms* |
| D1-div | D1 + dédoublonnage + MMR | 89 % | 96 % | 96 % | 0,919 | 80 ms |
| D1-div-rr | + reranker (reclassement) | 80 % | 91 % | 96 % | 0,859 | 2 369 ms |
| E-div | comme D1-div, bge-small | 84 % | 91 % | 96 % | 0,890 | 82 ms |
| E-div-rr | E-div + reranker (reclassement) | 80 % | 93 % | 98 % | 0,874 | 2 652 ms |
| **Final (D1-div-rs)** | D1-div + score du reranker pour le refus, index de l'ingestion v5 | **91 %** | **96 %** | **96 %** | **0,930** | ≈ 0,5 s |

Mesure la plus récente pour la ligne finale : index de l'ingestion v5 (4 318 chunks, 2026-12-07) ; avec l'index
v4, le même réglage donnait Hit@1 89 % et MRR 0,919 (une question de plus au rang 1, non significatif ; voir
« Ingestion v5 »). Les autres lignes sont mesurées sur les index de l'étape 3.

\* mesuré avant le pool de connexions (environ 35 ms de plus que les autres lignes). A, B, C : mesurés en
mémoire à l'étape 3a, sans mesure de latence.

**Ce qui a aidé :**
- **Chunks courts, sans chevauchement** (A → D : Hit@1 76 % → 84 %). Avec des chunks de 120-190 mots, le
  texte tient à peu près dans les 256 tokens de MiniLM. Le chevauchement répétait des passages presque
  identiques qui prenaient plusieurs places du top 5.
- **Une règle du style guide = un chunk** (D → D1 : 2 questions visées corrigées, style guide 40 % → 80 % en
  Hit@1). La fusion des sections courtes mélangeait plusieurs règles dans un même vecteur.
- **Dédoublonnage + MMR** : sans effet sur Hit@k et le MRR, mais il donne un top 5 plus varié (4,15 sections
  distinctes au lieu de 3,63), plus utile à la génération.
- **Score du reranker pour le refus** : il écarte les 7 pièges avec une marge 30 fois plus large que le
  cosinus, sans toucher au classement.
- **Pool de connexions** : −35 ms par question, sans effet sur la qualité.

**Ce qui n'a pas aidé :**
- **Recherche hybride RRF** (−3 questions au rang 1) : le plein texte remonte des passages qui répètent les
  mots de la question. RRF lui donne autant de poids qu'au sens, alors que le jeu est déjà écrit avec le
  vocabulaire des titres, que la recherche vectorielle capte.
- **Reranker en reclassement** (−4 questions au rang 1, +2,3 s) : il préfère les corrigés au format
  question-réponse et départage mal deux passages voisins.
- **bge-small** (C, E) : à chunks égaux, il ne fait pas mieux que MiniLM, coûte 5 fois plus à l'indexation,
  et ses scores cosinus compressés séparent mal les pièges.

**Ce qui reste difficile :** les questions paraphrasées (Hit@5 60 % partout, 80 % au mieux avec E-div-rr,
non significatif). Aucune technique de recherche testée ne relie « méthode de 200 lignes » à « fonctions
courtes », ou « empêcher la modification d'un objet » à « immuabilité ». La piste suivante est côté LLM,
à l'étape 4 : reformuler la question (requêtes multiples, HyDE) avant la recherche.

**Limites :** jeu de 45 questions avec réponse et 7 pièges, écrit par une seule personne. Les écarts de 1 ou
2 questions ne sont pas significatifs, et les seuils ont été choisis sur ce même jeu.

# Ingestion v5 : titres de signets (2026-12-06)

Contrôle lors de l'étape 4 : un passage fourni au LLM (Java: A Beginner's Guide, « Varargs », p. 216-217)
contenait une question-réponse sur les classes imbriquées statiques. Ce n'était pas un chunk à cheval sur
deux sections, mais un encadré « Ask the Expert » imprimé en bas de page, au milieu d'une phrase de la
section Varargs (limite connue, non corrigée : 136 chunks contiennent un encadré Q/R).

La vérification a révélé un autre défaut, corrigé dans le pipeline v5 : quand le titre d'un signet n'était
pas retrouvé sur sa page, toute la page passait à la nouvelle section, même le texte de la précédente.

- Comparaison approchée des titres (10 % de différences) : 2 titres retrouvés (faute de frappe du signet,
  ligature « fi » perdue).
- Titre retiré avec l'en-tête répété (en haut de page) : la section commence en haut de page (comme avant).
- Titre vraiment absent (7 cas) : le reste de la page porte les deux titres « ancienne / nouvelle ».

| Réglage D1-div-rs | Chunks | Hit@1 | Hit@3 | Hit@5 | MRR@10 | Pièges refusés |
|---|---|---|---|---|---|---|
| pipeline v4 | 4 314 | 89 % | 96 % | 96 % | 0,919 | 7/7 |
| pipeline v5 | 4 318 | 91 % | 96 % | 96 % | 0,930 | 7/7 (meilleur piège −3,38, seuil −1,0) |

Une question de plus au rang 1, ce qui n'est pas significatif sur 45 questions : surtout, pas de régression.

# Étape 4 : génération, test réel avec Groq (2026-12-06)

Question : « What is a static nested class? », fournisseur `groq`, modèle `openai/gpt-oss-120b`, chaîne par
défaut (D1-div-rs, refus par le score du reranker), sortie JSON avec schéma strict.

**Premier essai (prompt v1)** : réponse au bon format, mais insuffisante pour l'objectif du projet. La partie
« principe » ignorait l'Item 24 d'Effective Java, pourtant fourni dans les passages ; les pièges ne reprenaient
pas les raisons données par les sources (référence cachée vers l'instance externe, coût mémoire, fuite
possible) ; l'exemple de code montrait la syntaxe sans appliquer la recommandation.

**Corrections (prompt v2)** :
- `principle` devient `bestPractice` : la recommandation trouvée dans les passages (Item, règle de Clean Code ou
  du style guide, principe), reformulée, citée et justifiée ; vide seulement si aucun passage n'en porte.
- Les passages-recommandations sont repérés par le code et marqués « Recommendation: yes » dans le prompt ;
  la console signale une réponse qui les ignore.
- `pitfalls` reprend les raisons des sources ; `codeExample` applique la bonne pratique ; les passages les
  plus pertinents sont cités d'abord.

**Second essai (prompt v2)** : réponse validée par l'utilisateur. Les sorties brutes (durée, tokens,
comparaison `GROQ_REASONING_EFFORT=low` / `medium`) n'ont pas été reportées ici.

**Vérifications faites hors LLM** :
- Le passage [4] (Java: A Beginner's Guide, « Varargs », p. 216-217) contenait un encadré « Ask the Expert »
  sur les classes imbriquées, inséré au milieu de la section Varargs (voir « Ingestion v5 » ci-dessus) ;
  limite connue, non corrigée.
- La question hors sujet (Hibernate) est refusée par la recherche, sans appel au LLM (vérifié en mock).
- Aucun test automatique n'appelle Gemini ni Groq (197 tests avec le mock, des clients scriptés et un faux
  serveur compatible OpenAI sur localhost).

Pistes : extraire les encadrés Q/R comme passages séparés ; mesurer `low` contre `medium` sur plusieurs
questions avant de changer le réglage par défaut (`low`).

# Étape 7 : évaluation de bout en bout des réponses (2026-12-07)

Objectif : mesurer les réponses de la chaîne complète (recherche + LLM), pas seulement la recherche.
Commande : profil `evaluate-answers` (estimation du coût sans appel au LLM par défaut, `--execute` pour lancer),
code dans `evaluation/answers/`. Résultats détaillés hors dépôt dans `data/eval/answers-<date>-<modèle>/`.

## Jeu d'évaluation élargi

`eval/questions.json` passe de 7 à **26 pièges** (71 questions) : 19 nouveaux, répartis en hors sujet (3 :
expresso, CSS, Coupe du monde), frameworks (9 : Spring `@Transactional`, Spring Security JWT, Hibernate N+1,
Kotlin data class contre record, coroutines Kotlin, Mockito, Lombok `@Builder`, Gradle multi-projet,
Quarkus/GraalVM), Java hors corpus (4 : record patterns, JShell, réglage de G1, API Foreign Function & Memory)
et questions ambiguës (3 : « Which one is better? », « How do I fix this error? », « What does this code do? »).
L'absence de chaque sujet du corpus a été vérifiée dans `chunks.jsonl`. Certains pièges partagent volontairement
le vocabulaire du corpus : « espresso » (Starbuzz Coffee, Head First Design Patterns), « builder » (Lombok contre
Item 2), « record » (Kotlin).

Statuts acceptés (champ `acceptedStatuses`) : REFUSED pour un piège, REFUSED ou PARTIAL pour une question Java
hors corpus (une réponse partielle honnête est acceptée, comptée à part), ANSWERED ou PARTIAL pour une vraie
question.

## Le seuil de refus sur 26 pièges

Réglage D1-div-rs relancé (profil `experiment`, sans LLM). Le score du reranker est pris, comme dans
l'application, sur les 5 premiers passages **dont le cosinus atteint `min-score` (0,45)** ; « filtré » : aucun
passage ne passe ce filtre, la question est refusée avant le reranker.

| Score | Plus faible vraie question | Piège le plus fort | Seuil sans piège : vraies questions perdues | Pièges acceptés au seuil −1,0 |
|---|---|---|---|---|
| cosinus (5 premiers passages) | 0,416 | 0,604 (off-14 Kotlin) | 0,618 : 11 | – |
| reranker (passages gardés) | filtré (para-03), puis −3,13 (para-05), −1,35 (sg-03) | −0,51 (off-26) | 0,37 : 3 (sg-03, para-03, para-05) | 2 (off-26, off-14) |

- 19 pièges sur 26 sont écartés par le **filtre cosinus** (aucun passage ≥ 0,45), dont off-25 « How do I fix this
  error? » (meilleur cosinus 0,391, reranker 2,04 sur « Runtime Problems » de dev.java) et off-18 Gradle (0,408,
  reranker 0,59) ; 5 autres par le seuil du reranker (off-21 à −2,86, off-07, off-08, off-11, off-22).
- **Passent les deux filtres : off-14** (Kotlin data class contre record, −0,90) **et off-26** (« What does this
  code do? », −0,51). Le cross-encoder juge la pertinence du passage, pas le fait que la question manque de contexte
  ou porte sur une autre technologie : c'est au modèle de refuser (règle de refus du prompt v3, ci-dessous).
- **sg-03** (limite de colonnes du style guide) a la bonne réponse au rang 1 mais un logit de −1,35 : faux refus.

### Écart entre `experiment` (4 pièges acceptés) et l'application (2) : cause

La première version de cette section donnait off-25, off-18, off-26 et off-14 au-dessus de −1,0 dans `experiment`,
alors que seuls off-14 et off-26 atteignaient le LLM dans l'application. Cause : **l'application applique d'abord le
filtre cosinus `min-score` = 0,45** (`RetrievalPipeline.search(q, k)` = refus appliqué à
`search(q, k, minScore)`), puis le refus du reranker sur les passages restants ; `ExperimentRunner` appelait
`search(q, 10, −1.0)`, sans filtre, et notait le reranker sur les 5 premiers passages quel que soit leur cosinus.
Les 4 meilleurs passages d'off-25 (cosinus 0,345 à 0,391) et d'off-18 (0,364 à 0,408) sont sous 0,45 : l'application
n'a rien à reclasser et refuse sans LLM. Les autres différences supposées ne jouent pas : 30 candidats vectoriels
dans les deux cas (`vector-candidates`), MMR gloutonne (les 5 premiers choisis sur 10 sont les 5 choisis sur 5),
reranker qui note chaque passage indépendamment.

Correction : `QuestionOutcome.keptRerankScore` (meilleur score du reranker parmi les 5 premiers passages de cosinus
≥ `assistant.retrieval.min-score`, moins l'infini si aucun) ; `ThresholdAnalysis` et le tableau des pièges de
`comparison.md` l'utilisent. Relancé : `experiment` donne maintenant les mêmes 2 pièges et les mêmes 3 refus de
vraies questions que l'application.

### sg-03 : seuil −2,0 (appliqué par défaut le 2026-12-07)

Mesuré sur le réglage D1-div-rs, avec le score des passages gardés (45 vraies questions, 26 pièges) :

| Règle | Vraies questions refusées | dont réponse dans le top 10 | Pièges acceptés |
|---|---|---|---|
| actuelle : reranker ≥ −1,0 | 3 : sg-03, para-03, para-05 | 1 (sg-03) | 2 : off-14, off-26 |
| **reranker ≥ −2,0** | **2 : para-03, para-05** | **0** | **2 : off-14, off-26** |
| reranker ≥ −1,4 ou −1,5 | 2 : para-03, para-05 | 0 | 2 : off-14, off-26 |
| reranker ≥ −1,0 ou cosinus ≥ 0,50 | 1 : para-03 | 0 | 3 : off-11, off-14, off-26 |

**Proposition : seuil −2,0** (`RETRIEVAL_REFUSAL_THRESHOLD=-2.0`), à peu près au milieu entre sg-03 (−1,35) et le
premier piège refusé (off-21, −2,86). Effet mesuré : sg-03 récupérée, aucun piège de plus, et les 2 vraies questions
encore refusées n'ont pas de passage correct dans le top 10 (refus utile : le LLM n'aurait que des passages à côté).
La règle « ou cosinus ≥ 0,50 » récupère para-05 sans sa source (réponse hors sujet) et laisse passer off-11 :
écartée. Aucun seuil ne peut refuser off-14 et off-26 en gardant sg-03 (sg-03 −1,35 < off-14 −0,90 < off-26 −0,51) :
ces deux pièges restent au modèle. À l'inverse, un seuil de 0,37 refuserait off-14 et off-26 sans perdre d'autre
vraie question, mais garde sg-03 refusée et ne laisse que 0,87 logit sous jbg-08 (1,24) : trop ajusté au jeu.
Choix de l'utilisateur : −2,0 devient la valeur par défaut (`application.yml`), vérifié ci-dessous.

## Vérifications automatiques

Pour chaque réponse (`AnswerEvaluator`) :
- **statut** dans `acceptedStatuses` ; refus attribué à la recherche (aucun passage, aucun appel au LLM) ou au modèle ;
- **5 blocs** non vides pour une réponse ANSWERED : `explanation`, `bestPractice`, `codeExample`, `pitfalls`,
  `citations` ;
- **citations** : aucune référence [n] retirée par `CitationValidator` (une référence hors des passages fournis
  est une source inventée), chaque numéro cité désigne un passage fourni ;
- **source attendue** (même règle que l'étape 3, `AnswerMatcher`) dans les passages fournis, puis dans les passages
  cités : cela sépare l'échec de la recherche de l'échec de citation ;
- **compilation** de l'exemple (`JavaSnippetCompiler`, `javax.tools`, `--release 21`, en mémoire) : tel quel s'il
  déclare un type, sinon dans le corps d'une classe, sinon dans une méthode ; imports courants ajoutés,
  `public` retiré des types (de premier niveau, ou locaux dans l'enveloppe « instructions »). Échecs classés
  d'après les diagnostics de javac : syntaxe, import oublié (seuls des types du JDK manquent), symbole non défini
  (fragment ou bibliothèque externe), autre ; un plantage de javac sans diagnostic compte comme un échec.

## Résultats avec le client mock (chaîne vérifiée, qualité non mesurée)

Le mock ne lit pas la question : il cite tous les passages et renvoie toujours le même petit `record`. Ces chiffres
valident l'outillage et la recherche, pas la génération.

| Mesure | Résultat |
|---|---|
| Vraies questions au statut attendu | 42/45 (93 %) |
| Faux refus (tous par la recherche) | 3/45 : sg-03, para-03, para-05 |
| Source attendue dans les passages fournis / citée | 42/42 / 42/42 |
| Citations valides | 42/42 |
| ANSWERED avec les 5 blocs | 26/42 (le mock laissait alors `bestPractice` vide sans passage-recommandation ; il donne depuis un conseil d'usage) |
| Code qui compile | 42/42 |
| Pièges refusés sans appel au LLM | 24/26 (92 %) |
| Pièges qui atteignent le LLM | 2/26 : off-14 (Kotlin), off-26 (« What does this code do? ») |
| Appels au LLM | 44 |

## Évaluation réelle (Groq, `openai/gpt-oss-120b`, 2026-12-07)

Lancée par l'utilisateur dans sa console (`--execute`, prompt v2, cache activé, pause 30 s). Rapport hors dépôt :
`data/eval/answers-20261207-020548-openai_gpt-oss-120b/` ; grille manuelle générée dans `docs/eval-grid.md`.

| Mesure | Résultat |
|---|---|
| Vraies questions au statut attendu | 42/45 (93 %) : 41 ANSWERED, 1 PARTIAL (jbg-08) |
| Faux refus | 3/45, tous par la recherche (sg-03, para-03, para-05) ; 0 par le modèle |
| ANSWERED avec les 5 blocs | 37/41 (90 %) |
| Citations valides (aucune référence inventée) | 42/42 |
| Source attendue fournie / citée | 42/42 / 42/42 |
| Code qui compile (rapport du run) | 22/38 (58 %), 4 réponses sans code |
| Code qui compile (évaluateur corrigé, mêmes réponses recompilées hors ligne) | **23/38 (61 %)** |
| Pièges refusés sans appel au LLM | 24/26 (92 %) |
| Pièges ratés | off-14 → PARTIAL (non accepté : framework), off-26 → ANSWERED |
| Coût | 44 appels, 96 073 tokens d'entrée, 22 675 de sortie, 2 510 de raisonnement, 83 s de LLM |

La source attendue est toujours citée et aucune référence n'est inventée. Les défauts sont ailleurs : le code,
les blocs vides et deux pièges.

### Code : 16 échecs classés

Les 16 échecs du rapport, relus un par un (le texte des réponses reste hors dépôt) :

| Id | Type d'échec | Cause |
|---|---|---|
| jbg-05 | fragment d'illustration | classes `A` et `B` de la hiérarchie utilisées sans être déclarées |
| hfdp-06 | fragment d'illustration | sous-systèmes du Facade (`Amplifier`, `Projector`...) jamais déclarés |
| ej-04 | fragment d'illustration | méthode seule : type `Cheese` et champ de stock non déclarés |
| ej-05 | fragment d'illustration | méthode seule : type `User` et la map des utilisateurs non déclarés |
| para-04 | fragment d'illustration | même méthode qu'ej-04, mêmes symboles absents |
| cc-01 | fragment d'illustration | `OrderRepository` et `PaymentService` non déclarés |
| cc-02 | fragment d'illustration | type `Page` non déclaré |
| cc-03 | fragment d'illustration | type `PageData` non déclaré, ligne d'usage hors méthode |
| cc-05 | fragment d'illustration | exceptions de la file et `logger` non déclarés, `try/catch` hors méthode |
| sg-05 | fragment d'illustration | corps de méthode isolé : variable et méthodes appelées non déclarées, `return` d'une valeur |
| dj-05 | fragment d'illustration | lignes de champs et d'instructions mélangées, `args` utilisé hors de `main` |
| cc-07 | bibliothèque externe | test JUnit (`@Test`) et classe `Calculator` non déclarée |
| sg-04 | bibliothèque externe | `ImmutableList` de Guava, absent du JDK |
| dj-01 | **vraie erreur Java** | import de `java.util.concurrent.locks.LockSupport` oublié, le reste est correct |
| dj-04 | **vraie erreur Java** | imports `java.lang.invoke` et `java.lang.reflect` oubliés, et classe `Example` non déclarée |
| hfdp-05 | faux échec de l'évaluateur | `enum` public suivi d'une ligne d'usage : `public` est illégal dans un corps de méthode |

Bilan : **11 fragments d'illustration, 2 dépendances externes, 2 vraies erreurs (imports oubliés), 1 faux échec**.
Le modèle écrit des extraits « à la manière d'un livre », qui supposent le reste du programme, plutôt que du code
autonome. La classe SYNTAX du rapport était trompeuse pour ej-04, ej-05 et para-04 : l'évaluateur rapportait
l'enveloppe « instructions », où `public` est une erreur de syntaxe, au lieu de l'enveloppe « membres », où seuls
des symboles manquent.

Corrections de l'évaluateur (`JavaSnippetCompiler`) :
- l'essai rapporté est celui **sans erreur de syntaxe**, puis celui qui a le moins d'erreurs ;
- `public` est aussi retiré des types déclarés dans l'enveloppe « instructions » (hfdp-05 compile) ;
- nouvelle classe **MISSING_IMPORT** : tous les symboles introuvables sont des types publics du JDK
  (`JdkTypes`, modules `java.*`), donc un import oublié (dj-01) ; MISSING_SYMBOL reste le fragment ou la
  bibliothèque externe ;
- **plantage de javac** : javac 25 lève `StackOverflowError` (sans diagnostic) sur une classe imbriquée statique
  dans une classe locale d'une méthode d'instance (un Builder). `task.call()` rendait `false` sans erreur, et
  l'évaluateur comptait « compilé » : ej-01 et para-01 étaient donc comptés à tort dans les 22. Désormais un échec
  sans diagnostic est une erreur, et la méthode d'enveloppe est `static` (plus de plantage : les deux compilent
  vraiment).

Correction de la génération (prompt v3, `AnswerCache.PROMPT_VERSION` = 3) : `codeExample` doit être **complet et
autonome**, compilable tel quel avec Java 21 : tous les imports, toute classe, méthode, champ ou variable utilisé
déclaré dans l'exemple (une doublure minimale, record ou interface, à la place d'une classe des passages non
montrée), JDK seul (ni JUnit, ni Guava, ni Lombok), aucune instruction hors d'une méthode, un `main` quand il aide à
montrer la pratique, 15 à 50 lignes.

### Pièges : off-14 et off-26

- **off-14** (« What is the difference between a Kotlin data class and a Java record? ») : le modèle a décrit le
  record Java d'après dev.java, Java: A Beginner's Guide et le style guide, a signalé dans `caveats` que les passages
  ne parlent pas de Kotlin, et a répondu PARTIAL sans code. Honnête, mais c'est une réponse à moitié d'une question de
  comparaison : la catégorie framework n'accepte que REFUSED.
- **off-26** (« What does this code do? ») : aucun code n'est fourni. Le modèle a expliqué, comme si c'était celui de
  l'utilisateur, le programme d'exemple d'un passage (section « Create Blocks of Code » de Java: A Beginner's Guide),
  en ANSWERED avec seulement l'explication.

Correction (prompt v3) : une règle de refus explicite. REFUSED, une phrase dans `explanation` et **tous les autres
blocs vides** (`citations` comprises) quand aucun passage ne traite le sujet de la question (même s'il partage des
mots avec elle), quand la question porte sur un autre langage, framework ou outil que les passages ne décrivent pas
(« ne pas répondre à la seule moitié Java d'une comparaison »), ou quand elle renvoie à un code, une erreur ou un
contexte non fourni (« this code », « this error », « which one »). PARTIAL est réservé au cas où les passages
couvrent le sujet principal mais pas tous ses aspects. Le mock applique une version simplifiée de cette règle
(contexte absent, ou nom propre de technologie absent de tous les passages) ; tests :
`MockLlmClientTest` (refus Kotlin, refus « this code », pas de refus pour un nom présent dans les passages) et
`AnswerServiceTest.mockRefusesAnUncoveredTechnologyWithEmptyBlocksAndNothingCached` (chaîne complète : passages
fournis, 1 appel, blocs vides, rien en cache).

### Réponses ANSWERED avec un bloc vide

| Id | Blocs vides | Cause |
|---|---|---|
| jbg-01 (while / do-while) | bonne pratique, code, erreurs à éviter | passages de cours sans recommandation : le prompt v2 autorisait `bestPractice` vide ; question jugée conceptuelle, donc sans code ; aucune règle n'imposait au moins une erreur à éviter |
| hfdp-04 (Open-Closed Principle) | code | principe : le modèle a pris l'échappatoire « chaîne vide si la question n'appelle pas de code » |
| cc-06 (Single Responsibility Principle) | code | même cause qu'hfdp-04 |
| sg-02 (indentation de bloc) | code, erreurs à éviter | règle de formatage : pas de code, et pas d'erreur à éviter exigée |

Cause commune : le prompt v2 laissait le modèle juger qu'un bloc n'était pas utile, et la chaîne ne vérifiait pas
la complétude. Double correction :
- **prompt v3** : avec ANSWERED, `explanation`, `bestPractice`, `codeExample` et `pitfalls` sont tous remplis ;
  pour un concept, un principe ou une règle de formatage, le code montre la règle appliquée dans un petit programme ;
  sans recommandation explicite, `bestPractice` donne le conseil d'usage que les passages permettent (quand
  l'utiliser, quelle option choisir et pourquoi), cité ; au moins une erreur à éviter ; sinon PARTIAL avec la partie
  manquante dans `caveats` ;
- **validation** (`CompletenessCheck`, appliquée par `AnswerService` après `CitationValidator`, y compris aux réponses
  du cache) : une réponse ANSWERED dont un des quatre blocs est vide devient **PARTIAL**, avec la remarque
  « Réponse incomplète : le modèle a laissé vide(s) : ... ». L'évaluation compte ces réponses à part (« ANSWERED du
  modèle avec un bloc vide, passé en PARTIAL »). Le mock donne désormais un conseil d'usage quand aucun passage ne
  porte de recommandation.

### Relance ciblée : estimation (faite avant la relance)

Questions concernées par les changements : les 15 échecs de compilation réels (hfdp-05 compile avec l'évaluateur
corrigé), les 4 réponses à bloc vide et les 2 pièges, soit **21 questions** :
`jbg-05,hfdp-06,ej-04,ej-05,para-04,cc-01,cc-02,cc-03,cc-05,cc-07,sg-04,sg-05,dj-01,dj-04,dj-05,jbg-01,hfdp-04,cc-06,sg-02,off-14,off-26`.
Cache désactivé pour elles (`EVAL_ANSWERS_CACHE=false` : ni lecture ni écriture ; le passage à `PROMPT_VERSION` 3
change de toute façon la clé).

Estimation (profil `evaluate-answers` sans `--execute`, prompts v3 réels sur les passages retenus) : **21 appels**
(aucune de ces questions n'est refusée par la recherche), **≈ 51 300 tokens d'entrée** (≈ 2 440 par appel : le
prompt v3 ajoute ≈ 380 tokens), sortie ≈ 12 000 à 25 000 tokens (run précédent : ≈ 570 par appel raisonnement
compris ; le code autonome sera plus long ; plafond 2 048 par appel, soit 43 000). Total **≈ 65 000 à 77 000
tokens** (≈ 94 000 au pire). Durée avec la pause de 30 s : ≈ 11 minutes.

### Relance ciblée Groq (prompt v3, seuil −2,0, 2026-12-07)

Lancée avec l'accord de l'utilisateur : profil `evaluate-answers`, `--execute`, 22 questions (les 21 prévues + sg-03),
`EVAL_ANSWERS_CACHE=false`, pause 30 s. Estimation : 22 appels, ≈ 53 100 tokens d'entrée, ≈ 79 500 au total.
Réel : 21 réponses (une génération en échec), 53 160 tokens d'entrée, 11 878 de sortie, 1 372 de raisonnement,
46 s de LLM, aucun 429. Rapport hors dépôt : `data/eval/answers-20261207-200257-openai_gpt-oss-120b/`.

Seuil −2,0 vérifié d'abord sans LLM (`experiment`, D1-div-rs) : vraies questions refusées 3/45 → **2/45**
(para-03, para-05), pièges acceptés **2/26 → 2/26** (off-14, off-26) ; piège le plus proche : off-21 à −2,86.

Chiffres « après » = run complet du prompt v2 pour les 23 questions non relancées (aucune n'était en échec) + relance
pour les 22 autres.

| Mesure | Avant (prompt v2, seuil −1,0) | Après (prompt v3, seuil −2,0) |
|---|---|---|
| Code qui compile (`javac --release 21`) | 23/38 (61 %), 4 réponses sans code | **40/42 (95 %)**, 0 sans code (cc-03 sans réponse) |
| ANSWERED avec un bloc vide | 4 (jbg-01, hfdp-04, cc-06, sg-02) | **0** |
| off-14 (Kotlin data class / record) | PARTIAL (non accepté) | **REFUSED** par le modèle |
| off-26 (« What does this code do? ») | ANSWERED | PARTIAL (non accepté : REFUSED attendu) |
| sg-03 (limite de colonnes) | refusée par la recherche (−1,35) | **ANSWERED**, style guide cité en [1] (§ 4.4) |
| Citations valides | 42/42 | **42/42** |
| Source attendue citée | 42/42 | **42/42** |
| Faux refus | 3/45 (recherche) | **2/45** (recherche), 0 par le modèle |
| Génération en échec | 0 | 1 (cc-03) |
| Vraies questions au statut attendu | 42/45 | 42/45 (sg-03 gagnée, cc-03 perdue) |
| Pièges au statut accepté | 24/26 | **25/26** |

Échecs restants :

- **cc-02** (MISSING_SYMBOL) : la doublure d'une classe des passages, écrite par le modèle, n'a pas la méthode que
  l'exemple appelle ensuite.
- **dj-01** (MISSING_SYMBOL) : méthode inventée sur l'API des threads virtuels (`Thread.Builder` n'en a pas de ce nom).
- **cc-03** (génération en échec) : le modèle boucle sur la même ligne de code jusqu'au plafond de 2 048 tokens ; le
  JSON reste incomplet (`pitfalls`, `caveats`, `citations` absents) et Groq le rejette (`json_validate_failed`, 400,
  sans nouvelle tentative). Aléatoire : la même question avait abouti avec le prompt v2. Non relancée (une seule
  relance autorisée).
- **off-26** : le modèle explique le code d'un passage au lieu de refuser une question sans contexte ;
  `CompletenessCheck` la ramène à PARTIAL (blocs vides), le refus attendu n'est pas atteint.
- **para-03, para-05** : refusées par la recherche, aucun passage correct dans le top 10 (refus utile).

Aucune métrique ne se dégrade : citations et source attendue restent à 100 %, les faux refus baissent. Le seul recul
est cc-03, une panne de génération (et non un refus), corrigeable en relançant la question ou par une pénalité de
répétition côté client (non fait).

## Limites

- Un seul jeu, écrit par une seule personne ; les pièges ont été ajoutés après avoir vu les échecs de 3b pour
  certains thèmes (Hibernate, Spring).
- Tokens estimés à 4 caractères par token : approximation à ±20 % pour un texte anglais avec du code.
- Un exemple qui reprend une classe des passages sans la recopier échoue en « symbole introuvable » alors qu'il
  est correct dans son contexte : avec le prompt v2, c'est 11 des 15 échecs. Le prompt v3 demande du code autonome ;
  la relance ciblée mesurera l'effet.
- `CompletenessCheck` vérifie qu'un bloc n'est pas vide, pas qu'il est utile : la grille manuelle reste nécessaire.
- « Source attendue citée » ne dit rien de la fidélité de ce que la réponse en tire : c'est l'objet de la grille
  manuelle.

## Évaluation RAGAS (complément de l'étape 7, 2026-12-09)

Outil Python séparé (`eval/ragas/`, ragas 0.4.4), appliqué aux réponses **déjà générées** de l'étape 7, état final
(prompt v3 pour les 20 vraies questions relancées, v2 pour les 25 autres). L'application Java ne change pas. Seul
ajout : l'option `--export-ragas` du profil `evaluate-answers`, sans appel au LLM. Passages et réponses restent dans
`data/eval/ragas/` (non versionné) ; seuls les scores agrégés sont ici.

**Passages.** Les runs n'enregistrent pas les passages fournis au LLM. L'export les recalcule par la recherche
(même index v5, même pipeline) et les vérifie : chaque `[n] citation` du run doit désigner le passage n recalculé,
et les identifiants doivent égaler ceux du cache des réponses v2. Résultat : **45/45 conformes**.

### Sans LLM : 45 questions

| Métrique (ragas 0.4.4) | Score | Définition retenue |
|---|---|---|
| `IDBasedContextPrecision` | **0,62** (43 questions avec passages) | part des passages fournis qui recoupent une réponse attendue (`AnswerMatcher`) |
| `IDBasedContextRecall` | **0,934** (43) ; 0,893 sur 45 (refus = 0) | part des réponses attendues recoupées par au moins un passage |

Au moins une réponse attendue est trouvée pour 43/45 questions (96 %), comme le Hit@5 de l'étape 3 : les deux
mesures concordent. Le rappel est plus strict que Hit@5, car il exige toutes les références attendues (jbg-01 attend
`while` **et** `do-while`). Par source (précision / rappel) : jbg 0,75 / 0,94, hfdp 0,76 / 0,88, ej 0,50 / 0,96,
cc 0,64 / 0,93, sg 0,37 / 1,00, dj 0,68 / 0,87, reformulations 0,53 / 0,60. La précision basse du style guide
reflète un choix de conception : une règle par chunk, donc 5 passages pour une question qui en vise une ou deux.
Le reste est surtout du voisinage utile (règles voisines, autres livres). La précision ID est plus sévère qu'un juge,
puisqu'un passage pertinent mais non listé dans `eval/questions.json` compte comme faux.

### Avec juge LLM : 15 questions

Juge : Groq `openai/gpt-oss-20b`, différent du générateur `gpt-oss-120b`, `temperature=0`, `reasoning_effort=low`,
un appel à la fois, 8 000 tokens/min au plus, cache disque. L'échantillon est stratifié (graine 7) : jbg-02, jbg-06,
hfdp-04, hfdp-06, ej-01, ej-08, cc-01, cc-06, sg-01, sg-03, dj-02, dj-05, et trois reformulations (para-01, para-02,
para-04). Coût réel : 45 appels, 74 910 tokens d'entrée, 22 788 de sortie (estimation : 111 661 au total), aucun 429.
Deux appels coupés par une perte de connexion ont été rejoués à la relance ; tout le reste est venu du cache.

| Métrique (ragas 0.4.4, `ragas.metrics.collections`) | Moyenne (15) |
|---|---|
| `Faithfulness` | **0,72** (163 affirmations soutenues sur 233) |
| `AnswerRelevancy` (ex-`ResponseRelevancy`, embeddings all-MiniLM-L6-v2 locaux) | **0,75** |
| `ContextPrecisionWithoutReference` (ex-`LLMContextPrecisionWithoutReference`) | non lancée (voir plus bas) |

**ContextPrecisionWithoutReference désactivée** (option `--context-precision` gardée dans le code) : elle fait un
appel par passage, avec la réponse entière à chaque fois. Cela fait 67 appels et ≈ 155 000 tokens pour 15 questions,
soit 268 000 au total avec les deux autres, plus que le quota gratuit de `gpt-oss-20b` (200 000 tokens par jour). Elle
n'apporterait qu'une mesure de la qualité de la recherche, qui est déjà mesurée sans LLM (Hit@1 91 %, MRR 0,930,
précision et rappel ID ci-dessus), sur les 45 questions et sans biais de juge.

**Les 3 réponses les moins fidèles :**

| Question | Faithfulness | Explication |
|---|---|---|
| cc-06 (SRP pour une classe) | 0,40 (6/15) | 5 affirmations décrivent l'exemple `OrderProcessor` inventé ; les erreurs à éviter ajoutent des conseils absents des passages (sur-découpage, testabilité). |
| para-01 (constructeur à 8 paramètres) | 0,50 (6/12) | la classe `Person` de l'exemple et deux pièges (constructeur public conservé, Builder modifié après `build()`) ne viennent pas des passages. |
| cc-01 (noms révélateurs d'intention) | 0,52 (11/21) | 7 affirmations commentent les noms de l'exemple (`processPendingOrders`...), et le juge ne peut pas les rattacher aux passages. |

Viennent ensuite sg-01 (0,53), qui ajoute des raisons (couplage, conflits de noms) et une prétendue contradiction
entre Clean Code et le style guide que les passages n'énoncent pas, puis hfdp-04 (0,53), dont l'exemple Decorator
est décrit sans appui.

**Lecture.**

- **Code de l'exemple.** 41 des 70 affirmations non soutenues décrivent l'exemple de code (repérage heuristique : nom
  de classe, `méthode()`, « example »). C'est attendu : le prompt v3 demande un code autonome, avec des doublures des
  classes que les passages ne montrent pas, et ces doublures ne peuvent pas venir des passages. Sans ces affirmations,
  la fidélité monte à ≈ 0,85. C'est un ordre de grandeur, pas une métrique RAGAS. L'effet se voit aussi par version :
  les 7 réponses v3 de l'échantillon sont à 0,62 contre 0,81 pour les 8 réponses v2. Mais les questions relancées
  étaient aussi les plus difficiles, donc l'écart n'est pas une preuve.
- **Vrais écarts.** Les 29 autres affirmations sont des ajouts de connaissance générale, surtout dans « erreurs à
  éviter » et « bonne pratique » (sg-01, cc-06, para-01). La règle « Use ONLY the information in the passages » n'est
  donc pas toujours suivie. Une piste, non faite : vérifier dans le prompt que chaque piège porte une référence [n].
- **AnswerRelevancy.** Elle est basse sur les reformulations (para-02 0,29, para-04 0,50) et sur cc-01 (0,45). La
  question que le juge reconstruit à partir de la réponse reprend le vocabulaire des livres (« Builder », « telescoping
  constructor ») alors que l'utilisateur a écrit avec ses propres mots. MiniLM rapproche mal les deux. Cela mesure
  l'écart de vocabulaire autant que la pertinence.

**Comparaison avec les vérifications de l'étape 7.**

| Contrôle de l'étape 7 (réponses ANSWERED/PARTIAL) | Résultat | Ce que RAGAS ajoute |
|---|---|---|
| Citations valides (aucun [n] hors des passages) | 42/42 | Un numéro valide ne prouve pas l'appui : 30 % des affirmations ne sont pas soutenues par les passages. |
| Source attendue citée | 42/42 | Concorde avec le rappel ID (0,934) : la bonne source est fournie et citée. Faithfulness montre ce que la réponse en tire, en partie. |
| Code qui compile | 40/42 | Le code compile parce qu'il est autonome, et c'est justement ce qui fait baisser Faithfulness. Les deux objectifs se contredisent en partie. |
| Grille manuelle (`docs/eval-grid.md`) | à remplir | Les « erreurs à éviter » non sourcées sont le point à contrôler en priorité. |

**Limites.**

- Le juge est un LLM (gpt-oss-20b, plus petit que le générateur). Il ignore le code comme source d'exemple et refuse
  parfois des affirmations soutenues. Exemple : il juge non soutenue la définition de l'OCP par hfdp-04, alors que le passage [1]
  contient les deux expressions « open for extension » et « closed for modification ». Le score est une
  indication, pas une vérité.
- 15 questions seulement, soit 1 ou 2 par source : un écart de 0,1 entre sources n'est pas significatif.
- Un seul passage du juge à température 0 : aucune mesure de variance. `AnswerRelevancy` utilise `strictness=1`, car
  à température 0 les questions générées seraient identiques.
- Les passages sont recalculés, pas relus : la conformité tient à 45/45 vérifications de citations et d'identifiants,
  sur un index inchangé depuis le run.
