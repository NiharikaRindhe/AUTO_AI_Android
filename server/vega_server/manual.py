"""Car manual RAG: split a manual into sections, embed them once, and find the sections that answer a question.

Index layout, one folder per car model:
    <index_dir>/<car>/chunks.json   section text, heading and page
    <index_dir>/<car>/vectors.npy   one normalised embedding per chunk
    <index_dir>/<car>/meta.json     embed model and size, to catch a model switch
"""
import json
import re
from dataclasses import asdict, dataclass
from pathlib import Path

import numpy as np

from .llm import LlmClient

CHUNK_CHARS = 900  # ~200 tokens: one topic per chunk, and 4 chunks stay well inside a small model's context
BATCH = 32


@dataclass
class Chunk:
    section: str
    page: int | None
    text: str


@dataclass
class Hit:
    chunk: Chunk
    score: float


# ---------- reading ----------

def read_manual(path: Path) -> list[tuple[int | None, str]]:
    """(page, text) pairs. PDFs keep page numbers so answers can cite them."""
    if path.suffix.lower() == ".pdf":
        from pypdf import PdfReader

        return [(i + 1, page.extract_text() or "") for i, page in enumerate(PdfReader(str(path)).pages)]
    return [(None, path.read_text(encoding="utf-8", errors="replace"))]


_HEADING = re.compile(r"^(#{1,4}\s+.+|\d+(\.\d+)*\s+[A-Z].{2,70}|[A-Z][A-Z0-9 &/,()-]{3,70})$")


def _is_heading(line: str) -> bool:
    return len(line) <= 80 and bool(_HEADING.match(line)) and not line.endswith(".")


def split_into_chunks(pages: list[tuple[int | None, str]]) -> list[Chunk]:
    chunks: list[Chunk] = []
    section = "General"
    buf: list[str] = []
    buf_page: int | None = None

    def flush():
        text = " ".join(buf).strip()
        if len(text) > 40:
            chunks.append(Chunk(section, buf_page, f"{section}: {text}"))
        buf.clear()

    for page, raw in pages:
        for line in (l.strip() for l in raw.splitlines()):
            if not line:
                continue
            if _is_heading(line):
                flush()
                section = line.lstrip("#").strip()
                buf_page = page
                continue
            if not buf:
                buf_page = page
            buf.append(line)
            if sum(len(x) for x in buf) >= CHUNK_CHARS:
                flush()
    flush()
    return chunks


# ---------- index ----------

def build_index(llm: LlmClient, manual: Path, out_dir: Path) -> int:
    chunks = split_into_chunks(read_manual(manual))
    if not chunks:
        raise ValueError(f"no text found in {manual}")
    vectors: list[list[float]] = []
    for i in range(0, len(chunks), BATCH):
        vectors += llm.embed([c.text for c in chunks[i:i + BATCH]])
    matrix = _normalise(np.asarray(vectors, dtype=np.float32))
    out_dir.mkdir(parents=True, exist_ok=True)
    np.save(out_dir / "vectors.npy", matrix)
    (out_dir / "chunks.json").write_text(json.dumps([asdict(c) for c in chunks], ensure_ascii=False, indent=1), encoding="utf-8")
    meta = {"embed_model": llm.s.embed_model, "dims": int(matrix.shape[1]), "chunks": len(chunks), "source": manual.name}
    (out_dir / "meta.json").write_text(json.dumps(meta, indent=1), encoding="utf-8")
    return len(chunks)


class ManualIndex:
    def __init__(self, folder: Path):
        self.meta = json.loads((folder / "meta.json").read_text(encoding="utf-8"))
        self.chunks = [Chunk(**c) for c in json.loads((folder / "chunks.json").read_text(encoding="utf-8"))]
        self.vectors = np.load(folder / "vectors.npy")

    def search(self, query_vector: list[float], top_k: int, min_score: float, margin: float = 0.1) -> list[Hit]:
        q = _normalise(np.asarray([query_vector], dtype=np.float32))[0]
        scores = self.vectors @ q  # cosine: both sides are normalised
        best = np.argsort(-scores)[:top_k]
        if len(best) == 0 or scores[best[0]] < min_score:
            return []
        # Only sections nearly as good as the best one: a small model is easily misled by half-related text.
        floor = max(min_score, float(scores[best[0]]) - margin)
        return [Hit(self.chunks[i], float(scores[i])) for i in best if scores[i] >= floor]


def _normalise(m: np.ndarray) -> np.ndarray:
    return m / np.maximum(np.linalg.norm(m, axis=1, keepdims=True), 1e-12)
