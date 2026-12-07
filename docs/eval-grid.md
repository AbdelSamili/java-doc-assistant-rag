# Grille d'évaluation manuelle des réponses (étape 7)

Modèle : `openai/gpt-oss-120b` · 10 réponses tirées au hasard (graine 7) parmi les réponses ANSWERED ou PARTIAL aux vraies questions.

Texte complet des réponses : `data/eval/answers-20261207-200257-openai_gpt-oss-120b/answers.md` (non versionné : il peut reformuler les livres), une section par id.

Notes de 1 à 5 :

- **Fidélité aux sources** : 5 = chaque affirmation vient d'un passage cité ; 1 = inventé ou contredit les sources.
- **Bonne pratique correcte** : 5 = la recommandation des sources (Item, règle, principe), bien appliquée et justifiée ; 1 = absente ou fausse.
- **Code utile** : 5 = idiomatique, compile, applique la bonne pratique ; 1 = faux ou hors sujet.
- **Erreurs à éviter pertinentes** : 5 = les vraies erreurs et limites, avec les raisons des sources ; 1 = génériques ou fausses.

## Synthèse

| Id | Fidélité aux sources | Bonne pratique correcte | Code utile | Erreurs à éviter pertinentes | Commentaire |
|---|---|---|---|---|---|
| jbg-05 |   |   |   |   |   |
| hfdp-06 |   |   |   |   |   |
| ej-04 |   |   |   |   |   |
| cc-05 |   |   |   |   |   |
| sg-02 |   |   |   |   |   |
| sg-04 |   |   |   |   |   |
| dj-01 |   |   |   |   |   |
| dj-04 |   |   |   |   |   |
| dj-05 |   |   |   |   |   |
| para-04 |   |   |   |   |   |
| **Moyenne** |   |   |   |   |   |

## jbg-05 — How do bounded wildcards work in generics?

- Catégorie : basics
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Java: A Beginner's Guide › Chapter 13: Generics › Bounded Wildcards, p. 454-455
  - [2] Java: A Beginner's Guide › Chapter 13: Generics › Bounded Wildcards, p. 455-456
  - [3] Effective Java › 5 Generics › Item 31: Use bounded wildcards to increase API flexibility, p. 140
  - [4] Effective Java › 5 Generics › Item 31: Use bounded wildcards to increase API flexibility, p. 139
  - [5] Effective Java › 5 Generics › Item 26: Don’t use raw types, p. 120-121

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## hfdp-06 — What is the difference between the Adapter pattern and the Facade pattern?

- Catégorie : design-patterns
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Head First Design Patterns › 7: the Adapter and Facade Patterns: Being Adaptive › Tools for your Design Toolbox, p. 272-273
  - [2] Head First Design Patterns › 7: the Adapter and Facade Patterns: Being Adaptive › Adapter Pattern defined, p. 245
  - [3] Head First Design Patterns › 7: the Adapter and Facade Patterns: Being Adaptive › The Adapter Pattern explained, p. 243
  - [4] Head First Design Patterns › 7: the Adapter and Facade Patterns: Being Adaptive › Lights, Camera, Facade!, p. 262-263
  - [5] Head First Design Patterns › 7: the Adapter and Facade Patterns: Being Adaptive › Adapter Pattern defined, p. 245

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## ej-04 — Should a method return null or an empty collection?

- Catégorie : effective-java
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [5] Clean Code › Chapter 7: Error Handling › Don't Return Null, p. 111
  - [1] Effective Java › 8 Methods › Item 54: Return empty collections or arrays, not nulls, p. 247
  - [2] Effective Java › 8 Methods › Item 54: Return empty collections or arrays, not nulls, p. 247-248

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## cc-05 — Should I use exceptions or return error codes?

- Catégorie : clean-code
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Clean Code › Chapter 7: Error Handling › Use Exceptions Rather Than Return Codes, p. 104
  - [3] Effective Java › 10 Exceptions › Item 69: Use exceptions only for exceptional conditions, p. 295
  - [5] Google Java Style Guide › 6 Programming Practices › 6.2 Caught exceptions: not ignored (https://google.github.io/styleguide/javaguide.html#s6.2-caught-exceptions)
  - [4] Clean Code › Chapter 7: Error Handling › Define Exception Classes in Terms of a Caller's Needs, p. 107-108

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## sg-02 — How many spaces are used for block indentation?

- Catégorie : style-guide
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Google Java Style Guide › 4 Formatting › 4.2 Block indentation: +2 spaces (https://google.github.io/styleguide/javaguide.html#s4.2-block-indentation)
  - [5] Google Java Style Guide › 4 Formatting › 4.8.4.1 Indentation (https://google.github.io/styleguide/javaguide.html#s4.8.4.1-switch-indentation)
  - [4] Google Java Style Guide › 2 Source file basics › 2.3.1 Whitespace characters (https://google.github.io/styleguide/javaguide.html#s2.3.1-whitespace-characters)

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## sg-04 — How should constant names be written?

- Catégorie : style-guide
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Google Java Style Guide › 5 Naming › 5.2.4 Constant names (https://google.github.io/styleguide/javaguide.html#s5.2.4-constant-names)

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## dj-01 — How do I create virtual threads and when are they useful?

- Catégorie : modern-java
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code échec MISSING_SYMBOL
- Sources citées :
  - [2] Virtual Threads › New features › Thread Locals ; Conclusion (https://dev.java/learn/new-features/virtual-threads/#thread-locals)
  - [3] Virtual Threads › New features › Creating Virtual Threads (https://dev.java/learn/new-features/virtual-threads/#creating)
  - [1] Virtual Threads › New features › Creating Virtual Threads (https://dev.java/learn/new-features/virtual-threads/#creating)
  - [4] Virtual Threads › New features › Why Virtual Threads? (https://dev.java/learn/new-features/virtual-threads/#why)
  - [5] Virtual Threads › New features › Thread API Changes (https://dev.java/learn/new-features/virtual-threads/#api-changes)

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## dj-04 — What are method handles and how do they compare to reflection?

- Catégorie : modern-java
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Introduction to Method Handles › Invoke › What are method handles (https://dev.java/learn/introduction_to_method_handles/#intro)
  - [2] Introduction to Method Handles › Invoke › Conclusion (https://dev.java/learn/introduction_to_method_handles/#conclusion)
  - [3] Introduction to Method Handles › Invoke › Conversion between Reflection API and method handles (https://dev.java/learn/introduction_to_method_handles/#unreflect)
  - [4] Introduction to Method Handles › Invoke › Method Handles vs Reflection API (https://dev.java/learn/introduction_to_method_handles/#vsreflection)
  - [5] Introduction to Method Handles › Invoke › Conversion between Reflection API and method handles (https://dev.java/learn/introduction_to_method_handles/#unreflect)

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## dj-05 — What are the rules for naming variables?

- Catégorie : modern-java
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Creating Variables and Naming Them › Basics › Naming Variables (https://dev.java/learn/language-basics/variables/#naming)
  - [3] Creating Variables and Naming Them › Basics › Naming Variables (https://dev.java/learn/language-basics/variables/#naming)
  - [5] Effective Java › 9 General Programming › Item 68: Adhere to generally accepted naming conventions, p. 290

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## para-04 — I keep getting NullPointerException when a list is missing, how should my method behave?

- Catégorie : paraphrased
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Clean Code › Chapter 7: Error Handling › Don't Return Null, p. 110-111
  - [3] Effective Java › 8 Methods › Item 54: Return empty collections or arrays, not nulls, p. 247
  - [4] Effective Java › 8 Methods › Item 54: Return empty collections or arrays, not nulls, p. 247-248

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

