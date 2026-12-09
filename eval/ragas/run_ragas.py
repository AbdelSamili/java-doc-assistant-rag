"""Évaluation RAGAS des réponses de l'étape 7 (export du profil Java evaluate-answers --export-ragas).

Sous-commandes (voir README.md) :
  ids       IDBasedContextPrecision et IDBasedContextRecall sur toutes les vraies questions, sans LLM
  estimate  échantillon stratifié et tokens prévus pour le juge, sans aucun appel
  judge     Faithfulness et AnswerRelevancy avec le juge Groq ; exige --yes
            --context-precision ajoute ContextPrecisionWithoutReference (désactivée par défaut : environ 155 000
            tokens de plus pour 15 questions, la recherche est déjà mesurée sans LLM)

Tout ce qui contient du texte (passages, réponses, raisons du juge) reste dans data/eval/ragas/ (non versionné).
"""
from __future__ import annotations

import argparse
import asyncio
import json
import math
import re
import statistics
import sys
import time
import warnings
from collections import defaultdict

import config
import dataset

warnings.filterwarnings("ignore", category=DeprecationWarning)

# Sortie d'un appel du juge supposée pour l'estimation : JSON + raisonnement (reasoning_effort low).
REASONING_TOKENS = 250
STRUCTURED_OVERHEAD = 250  # consignes JSON et schéma ajoutés par instructor au message


def mean(values):
    values = [v for v in values if v is not None and not math.isnan(v)]
    return round(statistics.fmean(values), 3) if values else None


def write_json(name: str, content) -> None:
    config.DATA.mkdir(parents=True, exist_ok=True)
    (config.DATA / name).write_text(json.dumps(content, ensure_ascii=False, indent=2), encoding="utf-8")


# ---------------------------------------------------------------------------------------------------------- ids

async def run_ids(rows: list[dict]) -> None:
    from ragas.dataset_schema import SingleTurnSample
    from ragas.metrics import IDBasedContextPrecision, IDBasedContextRecall  # pas d'équivalent dans collections

    precision, recall = IDBasedContextPrecision(), IDBasedContextRecall()
    results = []
    for row in rows:
        chunks, labels = row["chunk_ids"], row["retrieved_context_ids"]
        result = {"id": row["id"], "stratum": dataset.stratum(row), "status": row["status"],
                  "passages": len(chunks), "precision": None, "recall": 0.0}
        if chunks:
            # Précision : un id par passage (les passages qui recoupent la même réponse attendue ne fusionnent pas).
            relevant = [c for c, label in zip(chunks, labels) if label.startswith("exp-")]
            result["precision"] = await precision.single_turn_ascore(SingleTurnSample(
                retrieved_context_ids=chunks, reference_context_ids=relevant or ["none"]))
            # Rappel : part des réponses attendues (exp-i) recoupées par au moins un passage.
            result["recall"] = await recall.single_turn_ascore(SingleTurnSample(
                retrieved_context_ids=labels, reference_context_ids=row["reference_context_ids"]))
        results.append(result)

    with_passages = [r for r in results if r["passages"]]
    summary = {
        "questions": len(results),
        "with_passages": len(with_passages),
        "id_context_precision": mean(r["precision"] for r in with_passages),
        "id_context_recall": mean(r["recall"] for r in with_passages),
        "id_context_recall_all": mean(r["recall"] for r in results),
        "any_expected_found": sum(1 for r in results if r["recall"] > 0),
        "by_stratum": {},
    }
    groups = defaultdict(list)
    for r in results:
        groups[r["stratum"]].append(r)
    for name, group in groups.items():
        summary["by_stratum"][name] = {
            "n": len(group),
            "precision": mean(r["precision"] for r in group if r["passages"]),
            "recall": mean(r["recall"] for r in group),
        }
    write_json("ids-scores.json", {"summary": summary, "questions": results})
    print(json.dumps(summary, ensure_ascii=False, indent=2))


# ----------------------------------------------------------------------------------------------------- estimate

def sentences(text: str) -> list[str]:
    """Phrases du texte hors code, pour estimer les affirmations que le juge va extraire."""
    prose = re.sub(r"```.*?```", " ", text, flags=re.S)
    return [s for s in re.split(r"(?<=[.!?])\s+", prose) if len(s.split()) > 3]


def estimate_calls(row: dict, with_context_precision: bool) -> list[tuple[str, int, int]]:
    from groq_transport import count_tokens
    from ragas.metrics.collections.answer_relevancy.util import AnswerRelevanceInput, AnswerRelevancePrompt
    from ragas.metrics.collections.context_precision.util import ContextPrecisionInput, ContextPrecisionPrompt
    from ragas.metrics.collections.faithfulness.util import (NLIStatementInput, NLIStatementPrompt,
                                                             StatementGeneratorInput, StatementGeneratorPrompt)

    question, response, contexts = row["user_input"], row["response"], row["retrieved_contexts"]
    statements = sentences(response)
    statements_tokens = sum(count_tokens(s) for s in statements) + 10 * len(statements)
    calls = []

    prompt = StatementGeneratorPrompt().to_string(StatementGeneratorInput(question=question, answer=response))
    calls.append(("faithfulness", count_tokens(prompt) + STRUCTURED_OVERHEAD, statements_tokens + REASONING_TOKENS))
    prompt = NLIStatementPrompt().to_string(NLIStatementInput(context="\n".join(contexts), statements=statements))
    calls.append(("faithfulness", count_tokens(prompt) + STRUCTURED_OVERHEAD,
                  2 * statements_tokens + 30 * len(statements) + REASONING_TOKENS))
    prompt = AnswerRelevancePrompt().to_string(AnswerRelevanceInput(response=response))
    calls.append(("answer_relevancy", count_tokens(prompt) + STRUCTURED_OVERHEAD, 40 + REASONING_TOKENS))
    for context in contexts if with_context_precision else []:
        prompt = ContextPrecisionPrompt().to_string(
            ContextPrecisionInput(question=question, context=context, answer=response))
        calls.append(("context_precision", count_tokens(prompt) + STRUCTURED_OVERHEAD, 80 + REASONING_TOKENS))
    return calls


def run_estimate(rows: list[dict], with_context_precision: bool) -> list[dict]:
    picked = dataset.sample(rows, config.SAMPLE_QUOTAS, config.SAMPLE_SEED)
    per_metric = defaultdict(lambda: [0, 0, 0])
    print(f"Échantillon ({len(picked)}) : " + ", ".join(r["id"] for r in picked))
    for row in picked:
        for metric, tokens_in, tokens_out in estimate_calls(row, with_context_precision):
            per_metric[metric][0] += 1
            per_metric[metric][1] += tokens_in
            per_metric[metric][2] += tokens_out
    total_calls = sum(v[0] for v in per_metric.values())
    total_in = sum(v[1] for v in per_metric.values())
    total_out = sum(v[2] for v in per_metric.values())
    print(f"\nJuge : {config.JUDGE_MODEL} (Groq), temperature 0, reasoning_effort low, un appel à la fois")
    print(f"{'Métrique':<20}{'appels':>8}{'entrée':>10}{'sortie':>10}")
    for metric, (calls, tokens_in, tokens_out) in per_metric.items():
        print(f"{metric:<20}{calls:>8}{tokens_in:>10,}{tokens_out:>10,}")
    print(f"{'Total':<20}{total_calls:>8}{total_in:>10,}{total_out:>10,}  = {total_in + total_out:,} tokens")
    minutes = (total_in + total_out) / config.TOKENS_PER_MINUTE
    print(f"Durée au rythme de {config.TOKENS_PER_MINUTE:,} tokens/min : ≈ {math.ceil(minutes)} min "
          f"(réserve pour les nouvelles tentatives d'instructor : +10 à 20 %). Jugements en cache : "
          f"{len(list(config.CACHE.glob('*.json'))) if config.CACHE.is_dir() else 0} fichier(s).")
    option = " --context-precision" if with_context_precision else ""
    print(f"Aucun appel effectué. Pour lancer le juge : python run_ragas.py judge --yes{option}")
    return picked


# -------------------------------------------------------------------------------------------------------- judge

def judge_llm(transport):
    import httpx
    from openai import AsyncOpenAI
    from ragas.llms import llm_factory

    client = AsyncOpenAI(api_key=config.groq_api_key(), base_url=config.GROQ_BASE_URL, max_retries=0,
                         http_client=httpx.AsyncClient(transport=transport, timeout=180))
    return llm_factory(config.JUDGE_MODEL, provider="openai", client=client, temperature=0,
                       max_tokens=config.MAX_OUTPUT_TOKENS)


def local_embeddings():
    """all-MiniLM-L6-v2 en local ; None si torch ou sentence-transformers ne se chargent pas (Smart App Control)."""
    try:
        from ragas.embeddings import HuggingFaceEmbeddings
        return HuggingFaceEmbeddings(model=config.EMBEDDING_MODEL, device="cpu")
    except Exception as error:  # OSError (DLL bloquée), ImportError...
        print(f"Embeddings locaux indisponibles ({type(error).__name__}: {error}) : AnswerRelevancy sautée.")
        return None


async def run_judge(rows: list[dict], with_context_precision: bool) -> None:
    from groq_transport import GroqJudgeTransport, QuotaExhausted
    from ragas.metrics.collections import AnswerRelevancy, ContextPrecisionWithoutReference, Faithfulness

    picked = dataset.sample(rows, config.SAMPLE_QUOTAS, config.SAMPLE_SEED)
    transport = GroqJudgeTransport(config.CACHE, tokens_per_minute=config.TOKENS_PER_MINUTE,
                                   default_max_output=config.MAX_OUTPUT_TOKENS, forced_params=config.FORCED_PARAMS,
                                   max_wait=config.MAX_WAIT_ON_429)
    llm = judge_llm(transport)
    embeddings = local_embeddings()
    faithfulness = Faithfulness(llm=llm)
    # strictness 1 : à température 0, les questions générées seraient identiques (et servies par le cache).
    relevancy = AnswerRelevancy(llm=llm, embeddings=embeddings, strictness=1) if embeddings else None
    precision = ContextPrecisionWithoutReference(llm=llm) if with_context_precision else None
    metrics_per_question = 1 + (relevancy is not None) + (precision is not None)

    results, interruption, started = [], None, time.monotonic()
    for index, row in enumerate(picked, 1):
        print(f"[{index}/{len(picked)}] {row['id']}", flush=True)
        result = {"id": row["id"], "stratum": dataset.stratum(row), "run": row["run"], "status": row["status"],
                  "expected_cited": row["expected_cited"], "errors": {}}
        q, a, ctx = row["user_input"], row["response"], row["retrieved_contexts"]
        try:
            try:
                statements = await faithfulness._create_statements(q, a)
                verdicts = await faithfulness._create_verdicts(statements, "\n".join(ctx))
                result["faithfulness"] = faithfulness._compute_score(verdicts)
                result["statements"] = len(verdicts.statements)
                result["unsupported"] = [{"statement": v.statement, "reason": v.reason}
                                         for v in verdicts.statements if not v.verdict]
            except QuotaExhausted:
                raise
            except Exception as error:
                result["errors"]["faithfulness"] = f"{type(error).__name__}: {str(error)[:300]}"
            if relevancy:
                try:
                    result["answer_relevancy"] = (await relevancy.ascore(user_input=q, response=a)).value
                except QuotaExhausted:
                    raise
                except Exception as error:
                    result["errors"]["answer_relevancy"] = f"{type(error).__name__}: {str(error)[:300]}"
            if precision:
                try:
                    result["context_precision"] = (await precision.ascore(user_input=q, response=a,
                                                                          retrieved_contexts=ctx)).value
                except QuotaExhausted:
                    raise
                except Exception as error:
                    result["errors"]["context_precision"] = f"{type(error).__name__}: {str(error)[:300]}"
        except QuotaExhausted as error:
            done = sum(1 for key in ("faithfulness", "answer_relevancy", "context_precision") if key in result)
            remaining = (len(picked) - index + 1) * metrics_per_question - done
            interruption = (f"arrêt à {row['id']} ({index}/{len(picked)}) : {error} Jugements restants : "
                            f"{remaining} ({len(picked) - index + 1} question(s) x {metrics_per_question} "
                            f"métrique(s), moins {done} déjà obtenu(s) pour {row['id']}).")
            print(interruption)
            break
        results.append(result)
        print(f"   faithfulness={result.get('faithfulness')} relevancy={result.get('answer_relevancy')} "
              f"context_precision={result.get('context_precision')} errors={list(result['errors'])}", flush=True)

    with (config.DATA / "judge-scores.jsonl").open("w", encoding="utf-8") as out:
        for result in results:
            out.write(json.dumps(result, ensure_ascii=False) + "\n")
    least = sorted((r for r in results if r.get("faithfulness") is not None), key=lambda r: r["faithfulness"])[:3]
    summary = {
        "judge_model": config.JUDGE_MODEL,
        "sample": [r["id"] for r in picked],
        "judged": len(results),
        "interruption": interruption,
        "faithfulness": mean(r.get("faithfulness") for r in results),
        "answer_relevancy": mean(r.get("answer_relevancy") for r in results) if relevancy else "skipped",
        "context_precision_without_reference": (mean(r.get("context_precision") for r in results)
                                                if precision else "disabled"),
        "errors": {r["id"]: r["errors"] for r in results if r["errors"]},
        "least_faithful": [{"id": r["id"], "faithfulness": round(r["faithfulness"], 3),
                            "unsupported": len(r.get("unsupported", [])), "statements": r.get("statements")}
                           for r in least],
        "groq": {"calls": transport.calls, "cache_hits": transport.cache_hits, **transport.tokens},
        "minutes": round((time.monotonic() - started) / 60, 1),
    }
    write_json("summary.json", summary)
    print(json.dumps(summary, ensure_ascii=False, indent=2))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=["ids", "estimate", "judge"])
    parser.add_argument("--yes", action="store_true", help="confirme les appels au juge Groq (judge)")
    parser.add_argument("--context-precision", action="store_true",
                        help="ajoute ContextPrecisionWithoutReference (1 appel par passage, désactivée par défaut)")
    args = parser.parse_args()
    rows = dataset.load(config.DATASET)
    if args.command == "ids":
        asyncio.run(run_ids(rows))
    elif args.command == "estimate":
        run_estimate(rows, args.context_precision)
    else:
        if not args.yes:
            run_estimate(rows, args.context_precision)
            sys.exit("\njudge appelle Groq : relancer avec --yes après avoir accepté l'estimation ci-dessus.")
        asyncio.run(run_judge(rows, args.context_precision))


if __name__ == "__main__":
    main()
