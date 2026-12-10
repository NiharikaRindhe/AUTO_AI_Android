"""Thin client for an OpenAI-compatible API: chat completions and embeddings."""
import httpx

from .config import Settings


class LlmError(RuntimeError):
    pass


class LlmClient:
    def __init__(self, s: Settings, timeout_s: float | None = None):
        self.s = s
        headers = {"Authorization": f"Bearer {s.llm_api_key}"} if s.llm_api_key else {}
        self.http = httpx.Client(base_url=s.llm_base_url, headers=headers, timeout=timeout_s or s.timeout_s)

    def chat(self, messages: list[dict], max_tokens: int = 160) -> str:
        body = {
            "model": self.s.chat_model,
            "messages": messages,
            "max_tokens": max_tokens,
            "temperature": 0.3,
            "stream": False,
        }
        # Qwen 3.5 and Nemotron 3.5 think before answering by default: 3-16 s instead of ~0.6 s. Voice can't wait
        # for that. Models without thinking may refuse the field: VEGA_REASONING_EFFORT= (empty) leaves it out.
        if self.s.reasoning_effort:
            body["reasoning_effort"] = self.s.reasoning_effort
        data = self._post("/chat/completions", body)
        try:
            return (data["choices"][0]["message"].get("content") or "").strip()
        except (KeyError, IndexError) as e:
            raise LlmError(f"unexpected chat response: {data}") from e

    def embed(self, texts: list[str]) -> list[list[float]]:
        data = self._post("/embeddings", {"model": self.s.embed_model, "input": texts})
        try:
            return [row["embedding"] for row in sorted(data["data"], key=lambda r: r["index"])]
        except (KeyError, TypeError) as e:
            raise LlmError(f"unexpected embedding response: {data}") from e

    def _post(self, path: str, body: dict) -> dict:
        try:
            r = self.http.post(path, json=body)
        except httpx.HTTPError as e:
            raise LlmError(f"{path}: {type(e).__name__}: {e}") from e
        if r.status_code != 200:
            raise LlmError(f"{path}: HTTP {r.status_code}: {r.text[:300]}")
        return r.json()
