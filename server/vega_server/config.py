"""Settings from environment variables, so the same code runs against local Ollama and the LiteLLM gateway."""
import os
from dataclasses import dataclass, field
from pathlib import Path


def _load_dotenv(path: Path) -> None:
    """server/.env (git-ignored) holds the key and tokens; real environment variables win over it."""
    if not path.exists():
        return
    for line in path.read_text(encoding="utf-8").splitlines():
        name, sep, value = line.partition("=")
        if sep and name.strip() and not name.lstrip().startswith("#"):
            os.environ.setdefault(name.strip(), value.strip().strip('"'))


_load_dotenv(Path(__file__).resolve().parent.parent / ".env")


def _env(name: str, default: str = "") -> str:
    return os.environ.get(name, default).strip()


@dataclass(frozen=True)
class Settings:
    # Any OpenAI-compatible endpoint. Local dev: Ollama. Production: the LiteLLM gateway (models "fast", "embed").
    llm_base_url: str = field(default_factory=lambda: _env("VEGA_LLM_BASE_URL", "http://localhost:11434/v1").rstrip("/"))
    llm_api_key: str = field(default_factory=lambda: _env("VEGA_LLM_API_KEY"))
    chat_model: str = field(default_factory=lambda: _env("VEGA_CHAT_MODEL", "qwen3.5:4b"))
    embed_model: str = field(default_factory=lambda: _env("VEGA_EMBED_MODEL", "mxbai-embed-large"))
    # mxbai-embed-large wants this prefix on queries (not on manual text); embeddinggemma uses "task: search result | query: ".
    embed_query_prefix: str = field(
        default_factory=lambda: os.environ.get("VEGA_EMBED_QUERY_PREFIX", "Represent this sentence for searching relevant passages: ")
    )
    index_dir: Path = field(default_factory=lambda: Path(_env("VEGA_INDEX_DIR", "index")))
    # Comma-separated tokens, one per car. Requests without a listed token are refused.
    device_tokens: frozenset[str] = field(
        default_factory=lambda: frozenset(t.strip() for t in _env("VEGA_DEVICE_TOKENS").split(",") if t.strip())
    )
    default_car: str = field(default_factory=lambda: _env("VEGA_DEFAULT_CAR", "sample"))
    timeout_s: float = field(default_factory=lambda: float(_env("VEGA_TIMEOUT_S", "8")))
    top_k: int = field(default_factory=lambda: int(_env("VEGA_TOP_K", "4")))
    # Below this cosine similarity a manual section is not shown to the model.
    min_score: float = field(default_factory=lambda: float(_env("VEGA_MIN_SCORE", "0.65")))
    reasoning_effort: str = field(default_factory=lambda: os.environ.get("VEGA_REASONING_EFFORT", "none").strip())
    max_history: int = field(default_factory=lambda: int(_env("VEGA_MAX_HISTORY", "6")))
    # Only a model on this PC (Ollama) unloads when idle; pinging a paid cloud API every 4 minutes just costs money.
    keep_warm: bool = field(default_factory=lambda: _env(
        "VEGA_KEEP_WARM", "1" if ("localhost" in _env("VEGA_LLM_BASE_URL", "localhost") or "127.0.0.1" in _env("VEGA_LLM_BASE_URL")) else "0") == "1")


settings = Settings()
