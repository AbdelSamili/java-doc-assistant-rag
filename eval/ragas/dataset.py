"""Lecture de l'export Java et échantillon stratifié pour le juge LLM."""
from __future__ import annotations

import json
import random
from pathlib import Path

ANSWERED = {"ANSWERED", "PARTIAL"}


def load(path: Path) -> list[dict]:
    if not path.is_file():
        raise SystemExit(f"Export introuvable : {path}\nLancer d'abord le profil Java evaluate-answers "
                         "avec --export-ragas (voir eval/ragas/README.md).")
    with path.open(encoding="utf-8") as lines:
        return [json.loads(line) for line in lines if line.strip()]


def stratum(row: dict) -> str:
    return row["id"].split("-")[0]


def judgeable(row: dict) -> bool:
    """Réponse avec contenu, passages recalculés vérifiés."""
    return row["status"] in ANSWERED and row["passages_verified"] and bool(row["retrieved_contexts"])


def sample(rows: list[dict], quotas: dict[str, int], seed: int) -> list[dict]:
    """Tirage reproductible de quotas[strate] réponses par strate (préfixe de l'id : jbg, hfdp, ej...)."""
    rng = random.Random(seed)
    picked = []
    for name, size in quotas.items():
        candidates = sorted((r for r in rows if stratum(r) == name and judgeable(r)), key=lambda r: r["id"])
        if len(candidates) < size:
            raise SystemExit(f"Strate {name} : {len(candidates)} réponses jugeables pour {size} demandées")
        picked.extend(sorted(rng.sample(candidates, size), key=lambda r: r["id"]))
    return picked
