# Évaluation RAGAS (outil séparé, Python)

Complément de l'étape 7 : note les réponses **déjà générées** par Groq (`openai/gpt-oss-120b`) avec
[RAGAS](https://docs.ragas.io) 0.4.4. L'application Java ne change pas ; aucun test ni la CI n'appelle Groq.

## Données

- Entrée : `data/eval/ragas/dataset.jsonl`, écrit par le profil Java `evaluate-answers` avec `--export-ragas`
  (aucun appel au LLM). Une ligne par vraie question : `user_input`, `response` (texte des blocs de la réponse),
  `retrieved_contexts` (passages fournis au LLM, recalculés par la recherche puis vérifiés contre les sources citées
  du run et le cache), `chunk_ids`, `retrieved_context_ids` / `reference_context_ids` (`exp-i` = réponse attendue i
  de `eval/questions.json`), `status`, `run`.
- Sorties (non versionnées, droits d'auteur) : `data/eval/ragas/{ids-scores.json, judge-scores.jsonl, summary.json}`,
  cache des jugements `data/eval/ragas/cache/`. Le dépôt ne garde que les scores agrégés (`docs/RESULTS.md`).

## Métriques (noms de ragas 0.4.4)

| Métrique | Module | LLM | Questions |
|---|---|---|---|
| `IDBasedContextPrecision` | `ragas.metrics` (pas d'équivalent dans `collections`) | non | 45 |
| `IDBasedContextRecall` | `ragas.metrics` | non | 45 |
| `Faithfulness` | `ragas.metrics.collections` | juge | 15 |
| `AnswerRelevancy` (ex-`ResponseRelevancy`) | `ragas.metrics.collections`, embeddings all-MiniLM-L6-v2 locaux | juge | 15 |
| `ContextPrecisionWithoutReference` (ex-`LLMContextPrecisionWithoutReference`) | `ragas.metrics.collections` | juge, 1 appel par passage | option `--context-precision`, désactivée |

Précision ID : un id par passage (id du chunk), pertinent s'il recoupe une réponse attendue (`AnswerMatcher`).
Rappel ID : part des réponses attendues recoupées par au moins un passage.

## Juge

Groq `openai/gpt-oss-20b` (différent du générateur), API compatible OpenAI, `temperature=0`,
`reasoning_effort=low`. Clé lue dans `GROQ_API_KEY` ou le `.env` racine, jamais affichée ni écrite.
Le transport `groq_transport.py` sert le cache disque, fait un appel à la fois, limite le débit à 8 000 tokens/min
(`RAGAS_TOKENS_PER_MINUTE`) et s'arrête au premier 429 (`RAGAS_MAX_WAIT_ON_429` = 0) : une relance reprend depuis
le cache. Échantillon stratifié de 15 questions (graine 7) : 2 par source parmi jbg, hfdp, ej, cc, sg, dj, plus
3 reformulations.

## Commandes (cmd)

```bat
cd eval\ragas
py -3.11 -m venv .venv
.venv\Scripts\python -m pip install -r requirements.txt

:: export depuis le Java (racine du dépôt, Docker requis, aucun appel au LLM)
cd ..\..
docker compose up -d db
set LLM_PROVIDER=mock
mvn spring-boot:run -Dspring-boot.run.profiles=evaluate-answers "-Dspring-boot.run.arguments=--export-ragas=answers-20261207-020548-openai_gpt-oss-120b,answers-20261207-200257-openai_gpt-oss-120b"
cd eval\ragas

.venv\Scripts\python run_ragas.py ids
.venv\Scripts\python run_ragas.py estimate
:: appels Groq (environ 112 000 tokens) : seulement après avoir lu l'estimation
.venv\Scripts\python run_ragas.py judge --yes
```

Smart App Control : torch 2.15 (CPU) et sentence-transformers se chargent ; rien n'a été désactivé. tiktoken ne
pouvant pas télécharger son encodage, les tokens sont estimés à 1 pour 4 caractères.
