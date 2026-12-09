"""Transport httpx pour le juge Groq : cache disque, un appel à la fois, débit limité, reprise après un 429.

Il se place sous le client OpenAI (``http_client=httpx.AsyncClient(transport=...)``) : RAGAS ne voit qu'un
client OpenAI ordinaire, et chaque requête ``/chat/completions`` passe par ici.

- Cache : la réponse est rangée sous le SHA-256 du corps de la requête (modèle, messages, paramètres). Une
  relance rejoue les jugements déjà obtenus sans appel réseau.
- Débit : fenêtre glissante de 60 s ; avant un appel, tokens estimés = entrée (tiktoken, ou caractères / 4) + plafond de sortie ;
  après l'appel, l'estimation est remplacée par l'usage réel renvoyé par Groq.
- 429 : attente de ``retry-after`` (ou de la remise à zéro annoncée) puis nouvelle tentative ; si l'attente dépasse
  ``max_wait`` (quota journalier), ``QuotaExhausted`` arrête le run : la relance repart du cache.
"""
from __future__ import annotations

import asyncio
import hashlib
import json
import re
import time
from collections import deque
from pathlib import Path

import httpx

_encoding = None


def _tokenizer():
    """o200k_base de tiktoken s'il peut être chargé (téléchargé au premier usage), sinon None."""
    global _encoding
    if _encoding is None:
        try:
            import tiktoken
            _encoding = tiktoken.get_encoding("o200k_base")
        except Exception:
            _encoding = False
    return _encoding or None


class QuotaExhausted(RuntimeError):
    """Quota Groq épuisé pour longtemps (quota journalier) : relancer plus tard, le cache garde l'acquis."""


def count_tokens(text: str) -> int:
    """Tokens de ``text`` : tiktoken si disponible, sinon 1 token pour 4 caractères (comme l'estimation Java)."""
    encoding = _tokenizer()
    if encoding:
        return len(encoding.encode(text, disallowed_special=()))
    return round(len(text) / 4)


def request_input_tokens(body: dict) -> int:
    """Tokens d'entrée estimés d'une requête de chat (messages + schéma éventuel, + 4 par message)."""
    total = 0
    for message in body.get("messages", []):
        content = message.get("content")
        if isinstance(content, list):
            content = " ".join(part.get("text", "") for part in content if isinstance(part, dict))
        total += count_tokens(content or "") + 4
    for key in ("response_format", "tools"):
        if key in body:
            total += count_tokens(json.dumps(body[key]))
    return total


def _seconds(value: str | None) -> float | None:
    """Durée Groq : « 7.66s », « 2m59.56s », « 120ms » ou un nombre de secondes."""
    if not value:
        return None
    try:
        return float(value)
    except ValueError:
        pass
    total = 0.0
    for amount, unit in re.findall(r"([\d.]+)(ms|h|m|s)", value):
        total += float(amount) * {"ms": 0.001, "s": 1, "m": 60, "h": 3600}[unit]
    return total or None


class TokenWindow:
    """Tokens consommés sur les 60 dernières secondes."""

    def __init__(self, tokens_per_minute: int) -> None:
        self.limit = tokens_per_minute
        self.events: deque[list[float]] = deque()

    def _used(self, now: float) -> float:
        while self.events and now - self.events[0][0] >= 60:
            self.events.popleft()
        return sum(tokens for _, tokens in self.events)

    async def acquire(self, tokens: int) -> list[float]:
        tokens = min(tokens, self.limit)
        while True:
            now = time.monotonic()
            used = self._used(now)
            if used + tokens <= self.limit:
                event = [now, float(tokens)]
                self.events.append(event)
                return event
            wait = 60 - (now - self.events[0][0]) + 0.5
            await asyncio.sleep(max(wait, 0.5))

    @staticmethod
    def settle(event: list[float], actual: int) -> None:
        event[1] = float(actual)


class GroqJudgeTransport(httpx.AsyncBaseTransport):
    def __init__(self, cache_dir: Path, *, tokens_per_minute: int = 8000, default_max_output: int = 2048,
                 forced_params: dict | None = None, max_wait: float = 600, log=print) -> None:
        self.inner = httpx.AsyncHTTPTransport()
        self.cache_dir = cache_dir
        self.cache_dir.mkdir(parents=True, exist_ok=True)
        self.window = TokenWindow(tokens_per_minute)
        self.default_max_output = default_max_output
        self.forced_params = forced_params or {}
        self.max_wait = max_wait
        self.log = log
        self.lock = asyncio.Lock()
        self.calls = 0
        self.cache_hits = 0
        self.tokens = {"prompt": 0, "completion": 0}

    async def handle_async_request(self, request: httpx.Request) -> httpx.Response:
        if not request.url.path.endswith("/chat/completions"):
            return await self.inner.handle_async_request(request)
        body = json.loads(request.content or b"{}")
        body.update(self.forced_params)
        payload = json.dumps(body, sort_keys=True, ensure_ascii=False)
        key = hashlib.sha256(payload.encode("utf-8")).hexdigest()
        cached = self.cache_dir / f"{key}.json"
        if cached.is_file():
            self.cache_hits += 1
            return self._response(request, cached.read_bytes())
        async with self.lock:  # un seul appel à la fois
            if cached.is_file():
                self.cache_hits += 1
                return self._response(request, cached.read_bytes())
            content = await self._call(request, body, payload)
            tmp = cached.with_suffix(".tmp")
            tmp.write_bytes(content)
            tmp.replace(cached)
            return self._response(request, content)

    async def _call(self, request: httpx.Request, body: dict, payload: str) -> bytes:
        max_output = body.get("max_completion_tokens") or body.get("max_tokens") or self.default_max_output
        estimate = request_input_tokens(body) + int(max_output)
        server_errors = 0
        while True:
            event = await self.window.acquire(estimate)
            headers = {k: v for k, v in request.headers.items() if k.lower() != "content-length"}
            outgoing = httpx.Request(request.method, request.url, headers=headers, content=payload.encode("utf-8"))
            response = await self.inner.handle_async_request(outgoing)
            content = await response.aread()
            self.calls += 1
            if response.status_code == 200:
                usage = json.loads(content).get("usage") or {}
                self.tokens["prompt"] += usage.get("prompt_tokens", 0)
                self.tokens["completion"] += usage.get("completion_tokens", 0)
                TokenWindow.settle(event, usage.get("total_tokens", estimate))
                return content
            TokenWindow.settle(event, 0)
            if response.status_code == 429:
                wait = (_seconds(response.headers.get("retry-after"))
                        or _seconds(response.headers.get("x-ratelimit-reset-tokens")) or 30)
                daily = b"per day" in content or b"TPD" in content or b"RPD" in content
                if daily or wait > self.max_wait or self.max_wait <= 0:
                    raise QuotaExhausted(f"Groq 429 (attente annoncée {wait:.0f} s"
                                         f"{', quota journalier' if daily else ''}) : relancer plus tard, "
                                         "les jugements obtenus sont en cache.")
                self.log(f"  429 : attente {wait:.0f} s puis reprise")
                await asyncio.sleep(wait + 1)
                continue
            if response.status_code >= 500 and server_errors < 2:
                server_errors += 1
                self.log(f"  Groq {response.status_code} : nouvelle tentative dans 15 s")
                await asyncio.sleep(15)
                continue
            # Erreur définitive (400...) : renvoyée telle quelle, jamais mise en cache.
            raise httpx.HTTPStatusError(
                f"Groq {response.status_code} : {content[:300].decode('utf-8', 'replace')}",
                request=request, response=httpx.Response(response.status_code, content=content, request=request))

    @staticmethod
    def _response(request: httpx.Request, content: bytes) -> httpx.Response:
        return httpx.Response(200, content=content, headers={"content-type": "application/json"}, request=request)
