"""Gem AI server: conversation and car-manual answers for the in-car app.

The app's own rules still handle car commands instantly and offline; it sends here only what they don't
understand. The LLM key stays on this server, never in the APK.

    POST /v1/chat     {"text": "...", "ctx": "[ctx ...]", "driver": "...", "car": "sample", "history": [...]}
                      -> {"dsl": "<say>...</say>", "sources": [...], "ms": {...}}
    GET  /health
"""
import logging
import re
import threading
import time
from functools import lru_cache

from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

from .config import settings
from .llm import LlmClient, LlmError
from .manual import ManualIndex
from . import web
from .prompt import CAR_WORDS, build_messages, to_vega_dsl

log = logging.getLogger("vega")
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")

app = FastAPI(title="Gem AI server", version="0.1.0")
llm = LlmClient(settings)
CAR_NAME = re.compile(r"^[a-z0-9_-]{1,40}$")


class Turn(BaseModel):
    role: str
    content: str = Field(max_length=2000)


class ChatRequest(BaseModel):
    text: str = Field(min_length=1, max_length=500)
    ctx: str = Field(default="", max_length=300)
    driver: str = Field(default="", max_length=60)
    car: str | None = None
    history: list[Turn] = Field(default_factory=list)


def require_device(authorization: str = Header(default="")) -> str:
    token = authorization.removeprefix("Bearer ").strip()
    if not settings.device_tokens or token not in settings.device_tokens:
        raise HTTPException(status_code=401, detail="unknown device")
    return token


@lru_cache(maxsize=16)
def manual_for(car: str) -> ManualIndex | None:
    folder = settings.index_dir / car
    if not (folder / "meta.json").exists():
        return None
    index = ManualIndex(folder)
    if index.meta.get("embed_model") != settings.embed_model:
        log.warning("manual %s was indexed with %s but the server embeds with %s: rebuild it", car,
                    index.meta.get("embed_model"), settings.embed_model)
    return index


def search_text(req: ChatRequest) -> str:
    """A short follow-up ("and with a full load?") says nothing about the topic, so search with the last question too."""
    last_user = next((t.content for t in reversed(req.history) if t.role == "user"), "")
    if last_user and len(req.text.split()) <= 8:
        return f"{last_user} {req.text}"
    return req.text


def _keep_warm():
    # Ollama unloads idle models after ~5 minutes; reloading made the first answer take 5 s. One tiny
    # request every 4 minutes keeps both models in memory. (The gateway keeps its models loaded anyway.)
    # A cold load of the chat model takes ~25 s, so this uses a long timeout; with the normal 8 s one the
    # load was abandoned every time and the model never stayed warm.
    warm = LlmClient(settings, timeout_s=120)
    while True:
        pause = 240
        try:
            warm.embed(["warm"])
            warm.chat([{"role": "user", "content": "hi"}], max_tokens=1)
        except LlmError as e:
            log.warning("keep-warm failed: %s", e)
            pause = 30
        time.sleep(pause)


@app.on_event("startup")
def start_keep_warm():
    if settings.keep_warm:
        threading.Thread(target=_keep_warm, name="keep-warm", daemon=True).start()


DRIVER_NAME = re.compile(r"\bdrv=\S+")


def private_ctx(ctx: str) -> str:
    """The cloud model never sees who is driving: older apps still send the first name in the context."""
    return DRIVER_NAME.sub("drv=Driver", ctx)


@app.get("/health")
def health():
    cars = sorted(p.name for p in settings.index_dir.glob("*") if (p / "meta.json").exists()) if settings.index_dir.exists() else []
    return {"ok": True, "chat_model": settings.chat_model, "embed_model": settings.embed_model, "manuals": cars}


@app.post("/v1/chat")
def chat(req: ChatRequest, device: str = Depends(require_device)):
    car = (req.car or settings.default_car).lower()
    if not CAR_NAME.match(car):
        raise HTTPException(status_code=400, detail="bad car name")
    t0 = time.perf_counter()
    hits = []
    index = manual_for(car)
    try:
        if index is not None:
            qvec = llm.embed([settings.embed_query_prefix + search_text(req)])[0]
            hits = index.search(qvec, settings.top_k, settings.min_score)
        # Live facts: never for car questions (the manual answers those) or chat.
        # A short follow-up ("it comes when I take a turn") belongs to the question before it.
        kind = web.wanted(req.text, about_car=bool(hits) or CAR_WORDS.search(search_text(req)) is not None)
        found = web.lookup(req.text, kind) if kind else None
        t1 = time.perf_counter()
        history = [t.model_dump() for t in req.history[-settings.max_history:]]
        raw = llm.chat(build_messages(req.text, private_ctx(req.ctx), "", hits, history, found))
    except LlmError as e:
        log.error("llm failed: %s", e)
        raise HTTPException(status_code=503, detail="assistant unavailable") from e
    t2 = time.perf_counter()
    dsl, dropped = to_vega_dsl(raw, req.text)
    if dropped:
        log.warning("dropped tools from model output: %s", dropped)
    # Timings and sizes only: what the driver said is not logged.
    log.info("chat car=%s hits=%d web=%s search=%dms llm=%dms", car, len(hits), found.kind if found else "-",
             (t1 - t0) * 1000, (t2 - t1) * 1000)
    return {
        "dsl": dsl,
        "sources": [{"section": h.chunk.section, "page": h.chunk.page, "score": round(h.score, 3)} for h in hits]
        + ([{"web": found.source}] if found else []),
        "ms": {"search": round((t1 - t0) * 1000), "llm": round((t2 - t1) * 1000)},
    }
