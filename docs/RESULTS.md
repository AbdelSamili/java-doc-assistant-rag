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
