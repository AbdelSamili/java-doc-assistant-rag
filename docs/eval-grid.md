# Grille d'évaluation manuelle des réponses (étape 7)

Modèle : `openai/gpt-oss-120b` · 10 réponses tirées au hasard (graine 7) parmi les réponses ANSWERED ou PARTIAL aux vraies questions.

Texte complet des réponses : `data/eval/answers-20261207-020548-openai_gpt-oss-120b/answers.md` (non versionné : il peut reformuler les livres), une section par id.

Notes de 1 à 5 :

- **Fidélité aux sources** : 5 = chaque affirmation vient d'un passage cité ; 1 = inventé ou contredit les sources.
- **Bonne pratique correcte** : 5 = la recommandation des sources (Item, règle, principe), bien appliquée et justifiée ; 1 = absente ou fausse.
- **Code utile** : 5 = idiomatique, compile, applique la bonne pratique ; 1 = faux ou hors sujet.
- **Erreurs à éviter pertinentes** : 5 = les vraies erreurs et limites, avec les raisons des sources ; 1 = génériques ou fausses.

## Synthèse

| Id | Fidélité aux sources | Bonne pratique correcte | Code utile | Erreurs à éviter pertinentes | Commentaire |
|---|---|---|---|---|---|
| jbg-05 |   |   |   |   |   |
| jbg-07 |   |   |   |   |   |
| hfdp-02 |   |   |   |   |   |
| hfdp-05 |   |   |   |   |   |
| ej-01 |   |   |   |   |   |
| ej-02 |   |   |   |   |   |
| cc-02 |   |   |   |   |   |
| cc-03 |   |   |   |   |   |
| dj-01 |   |   |   |   |   |
| dj-04 |   |   |   |   |   |
| **Moyenne** |   |   |   |   |   |

## jbg-05 — How do bounded wildcards work in generics?

- Catégorie : basics
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code échec MISSING_SYMBOL
- Sources citées :
  - [1] Java: A Beginner's Guide › Chapter 13: Generics › Bounded Wildcards, p. 454-455
  - [2] Java: A Beginner's Guide › Chapter 13: Generics › Bounded Wildcards, p. 455-456
  - [3] Effective Java › 5 Generics › Item 31: Use bounded wildcards to increase API flexibility, p. 140
  - [4] Effective Java › 5 Generics › Item 31: Use bounded wildcards to increase API flexibility, p. 139

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## jbg-07 — How do threads communicate using wait() and notify()?

- Catégorie : basics
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Java: A Beginner's Guide › Chapter 11: Multithreaded Programming › Thread Communication Using notify( ), wait( ), and notifyAll( ), p. 396
  - [2] Java: A Beginner's Guide › Chapter 11: Multithreaded Programming › Thread Communication Using notify( ), wait( ), and notifyAll( ), p. 397
  - [3] Java: A Beginner's Guide › Chapter 11: Multithreaded Programming › An Example That Uses wait( ) and notify( ), p. 400
  - [4] Effective Java › 11 Concurrency › Item 81: Prefer concurrency utilities to wait and notify, p. 329
  - [5] Java: A Beginner's Guide › Chapter 11: Multithreaded Programming › An Example That Uses wait( ) and notify( ), p. 400

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## hfdp-02 — How does the Observer pattern keep objects loosely coupled?

- Catégorie : design-patterns
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Head First Design Patterns › 2: the Observer Pattern: Keeping your Objects in the Know › The Power of Loose Coupling, p. 54
  - [4] Head First Design Patterns › 2: the Observer Pattern: Keeping your Objects in the Know › The Power of Loose Coupling, p. 54-55

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## hfdp-05 — How do I make a Singleton thread-safe?

- Catégorie : design-patterns
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code échec SYNTAX
- Sources citées :
  - [3] Head First Design Patterns › 5 the Singleton Pattern: One-of-a-Kind Objects › Tools for your Design Toolbox, p. 186-187
  - [1] Head First Design Patterns › 5 the Singleton Pattern: One-of-a-Kind Objects › Can we improve multithreading?, p. 182
  - [4] Head First Design Patterns › 5 the Singleton Pattern: One-of-a-Kind Objects › Dealing with multithreading, p. 180-181

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## ej-01 — Why use a builder when a constructor has many parameters?

- Catégorie : effective-java
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (statements)
- Sources citées :
  - [1] Effective Java › 2 Creating and Destroying Objects › Item 2: Consider a builder when faced with many constructor parameters, p. 16
  - [3] Effective Java › 2 Creating and Destroying Objects › Item 2: Consider a builder when faced with many constructor parameters, p. 16

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## ej-02 — What contract must I respect when overriding equals?

- Catégorie : effective-java
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code compile (as_is)
- Sources citées :
  - [1] Effective Java › 3 Methods Common to All Objects › Item 10: Obey the general contract when overriding equals, p. 49
  - [4] Effective Java › 3 Methods Common to All Objects › Item 11: Always override hashCode when you override equals, p. 50

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## cc-02 — How small should a function be and what does "do one thing" mean?

- Catégorie : clean-code
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code échec MISSING_SYMBOL
- Sources citées :
  - [1] Clean Code › Chapter 3: Functions › Small!, p. 34
  - [3] Clean Code › Chapter 3: Functions › Do One Thing, p. 36

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## cc-03 — How many arguments should a function take, and why avoid flag arguments?

- Catégorie : clean-code
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code échec OTHER
- Sources citées :
  - [2] Clean Code › Chapter 17: Smells and Heuristics › F1: Too Many Arguments ; F2: Output Arguments, p. 288
  - [5] Clean Code › Chapter 3: Functions › Flag Arguments, p. 41
  - [1] Clean Code › Chapter 3: Functions › Function Arguments, p. 40-41
  - [4] Clean Code › Chapter 3: Functions › Argument Objects, p. 43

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
  - [3] Virtual Threads › New features › Creating Virtual Threads (https://dev.java/learn/new-features/virtual-threads/#creating)
  - [2] Virtual Threads › New features › Thread Locals ; Conclusion (https://dev.java/learn/new-features/virtual-threads/#thread-locals)
  - [5] Virtual Threads › New features › Thread API Changes (https://dev.java/learn/new-features/virtual-threads/#api-changes)
  - [4] Virtual Threads › New features › Why Virtual Threads? (https://dev.java/learn/new-features/virtual-threads/#why)

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

## dj-04 — What are method handles and how do they compare to reflection?

- Catégorie : modern-java
- Statut : ANSWERED
- Vérifications automatiques : citations valides, source attendue citée, code échec MISSING_SYMBOL
- Sources citées :
  - [1] Introduction to Method Handles › Invoke › What are method handles (https://dev.java/learn/introduction_to_method_handles/#intro)
  - [2] Introduction to Method Handles › Invoke › Conclusion (https://dev.java/learn/introduction_to_method_handles/#conclusion)
  - [4] Introduction to Method Handles › Invoke › Method Handles vs Reflection API (https://dev.java/learn/introduction_to_method_handles/#vsreflection)
  - [5] Introduction to Method Handles › Invoke › Conversion between Reflection API and method handles (https://dev.java/learn/introduction_to_method_handles/#unreflect)

| Critère | Note (1-5) | Commentaire |
|---|---|---|
| Fidélité aux sources |  |  |
| Bonne pratique correcte |  |  |
| Code utile |  |  |
| Erreurs à éviter pertinentes |  |  |

