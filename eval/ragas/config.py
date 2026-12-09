"""Réglages de l'outil RAGAS : chemins, juge Groq, débit. La clé n'est jamais affichée ni écrite."""
from __future__ import annotations

import os
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / "data" / "eval" / "ragas"          # non versionné (passages et réponses : droits d'auteur)
DATASET = DATA / "dataset.jsonl"                  # écrit par le profil Java evaluate-answers --export-ragas
CACHE = Path(os.environ.get("RAGAS_CACHE_DIR", DATA / "cache"))  # jugements Groq, un fichier par requête

GROQ_BASE_URL = os.environ.get("RAGAS_JUDGE_BASE_URL", "https://api.groq.com/openai/v1")  # autre URL : tests locaux
JUDGE_MODEL = os.environ.get("RAGAS_JUDGE_MODEL", "openai/gpt-oss-20b")  # différent du générateur (gpt-oss-120b)
TOKENS_PER_MINUTE = int(os.environ.get("RAGAS_TOKENS_PER_MINUTE", "8000"))
MAX_OUTPUT_TOKENS = int(os.environ.get("RAGAS_MAX_OUTPUT_TOKENS", "3072"))
# Attente maximale acceptée sur un 429 avant d'arrêter le run (0 : arrêt au premier 429, relance = reprise du cache).
MAX_WAIT_ON_429 = float(os.environ.get("RAGAS_MAX_WAIT_ON_429", "0"))
# Paramètres imposés à chaque requête du juge (ajoutés par le transport, donc aussi dans la clé du cache).
FORCED_PARAMS = {"temperature": 0, "reasoning_effort": "low"}

EMBEDDING_MODEL = "sentence-transformers/all-MiniLM-L6-v2"
SAMPLE_SEED = 7
SAMPLE_QUOTAS = {"jbg": 2, "hfdp": 2, "ej": 2, "cc": 2, "sg": 2, "dj": 2, "para": 3}


def groq_api_key() -> str:
    """GROQ_API_KEY de l'environnement, sinon du fichier .env à la racine du dépôt."""
    key = os.environ.get("GROQ_API_KEY", "").strip()
    env_file = ROOT / ".env"
    if not key and env_file.is_file():
        for line in env_file.read_text(encoding="utf-8").splitlines():
            name, sep, value = line.partition("=")
            if sep and name.strip() == "GROQ_API_KEY":
                key = value.strip().strip('"').strip("'")
    if not key:
        raise SystemExit("GROQ_API_KEY manquante : variable d'environnement ou fichier .env à la racine.")
    return key
