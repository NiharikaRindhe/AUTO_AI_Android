"""Build the offline manual answers for the app from manual-cards/<car>/*.txt.

    python -I manual-cards/tools/build_cards.py <car> [--model DIR]

Writes (paths from the repo root):
    app/src/main/assets/manuals/manual-cards.json   cards, answers, "not in this car" list, search settings
    app/src/main/assets/manuals/manual-cards.vec    one float32 vector per card question (little endian)
    app/src/main/assets/manuals/embed/model.onnx    the sentence model (bge-small-en-v1.5, int8, MIT licence)
    app/src/main/assets/manuals/embed/vocab.txt     its word pieces
    app/src/test/resources/manual/*                 what the app's tests compare against (tokens, glosses, vectors)

How a question is matched (ManualCards.kt does exactly the same):
    1. A feature this car doesn't have ("sunroof") -> "the manual doesn't mention it".
    2. Live information (prices, news, weather) is never answered from a card.
    3. Each card scores its best question similarity to the driver's words and to their English gloss,
       plus a small keyword (BM25) bonus. The best card answers if it scores at least the threshold.
The threshold is chosen on tests.txt and checked on tests2.txt, which never changed the cards.
Needs onnxruntime, tokenizers and numpy (D:/VegaTest/manual/venv).
"""
import argparse
import hashlib
import json
import math
import re
import shutil
import struct
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gloss import WORD, gloss  # noqa: E402

REPO = Path(__file__).resolve().parents[2]
ASSETS = REPO / "app/src/main/assets/manuals"
FIXTURES = REPO / "app/src/test/resources/manual"
MAX_TOKENS = 64
LEX_W = 0.1
MAX_ANSWER = 260
# A question without car words ("aaj mera mood kharab hai") must score this much higher before a card answers it.
CAR_MARGIN = 0.08
# Words too common to tell cards apart (for the keyword bonus only).
STOP = sorted(set(
    "a an the is are was were i my me you your it its to of in on at for and or do does did how what why when where "
    "which can could should would will with this that there be have has am please car not".split()))


# ---------- cards ----------

def parse_cards(folder: Path):
    cards, cur = [], None
    for f in sorted(folder.glob("[0-9]*.txt")):
        for n, raw in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
            line = raw.strip()
            if not line or line.startswith("# "):
                continue
            if line.startswith("## "):
                cid, page = [x.strip() for x in line[3:].split("|")]
                cur = {"id": cid, "page": int(page), "q": [], "a": "", "ah": ""}
                cards.append(cur)
            elif line.startswith("Q:"):
                cur["q"].append(line[2:].strip())
            elif line.startswith("AH:"):
                cur["ah"] = line[3:].strip()
            elif line.startswith("A:"):
                cur["a"] = line[2:].strip()
            else:
                sys.exit(f"{f.name}:{n}: not a card line: {raw!r}")
    ids = [c["id"] for c in cards]
    if len(set(ids)) != len(ids):
        sys.exit(f"duplicate card ids: {sorted({i for i in ids if ids.count(i) > 1})}")
    for c in cards:
        if not (c["q"] and c["a"] and c["ah"]):
            sys.exit(f"card {c['id']} needs Q:, A: and AH: lines")
        for k in ("a", "ah"):
            if len(c[k]) > MAX_ANSWER:
                sys.exit(f"card {c['id']} {k.upper()}: is {len(c[k])} characters; the limit is {MAX_ANSWER}")
            if "<" in c[k] or ">" in c[k]:
                sys.exit(f"card {c['id']}: no < or > in answers")
    return cards


def parse_pairs(path: Path):
    out = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        if raw.strip() and not raw.startswith("#"):
            a, b = [x.strip() for x in raw.split("|", 1)]
            out.append((a, b))
    return out


def plain(text: str) -> str:
    return " ".join(WORD.findall(text.lower()))


# ---------- model ----------

class Embedder:
    def __init__(self, folder: Path):
        import onnxruntime as ort
        from tokenizers import Tokenizer
        self.folder = folder
        self.tok = Tokenizer.from_file(str(folder / "tokenizer.json"))
        self.tok.enable_truncation(MAX_TOKENS)
        self.model = folder / "onnx/model_quantized.onnx"
        so = ort.SessionOptions()
        so.intra_op_num_threads = 4
        self.sess = ort.InferenceSession(str(self.model), so, providers=["CPUExecutionProvider"])

    def ids(self, text: str) -> list[int]:
        return self.tok.encode(text).ids

    def __call__(self, text: str) -> np.ndarray:
        ids = np.array([self.ids(text)], dtype=np.int64)
        mask = np.ones_like(ids)
        h = self.sess.run(None, {"input_ids": ids, "attention_mask": mask, "token_type_ids": np.zeros_like(ids)})[0][0]
        v = h[0]  # bge uses the [CLS] vector
        return (v / np.linalg.norm(v)).astype(np.float32)

    def vocab(self) -> list[str]:
        v = json.loads((self.folder / "tokenizer.json").read_text(encoding="utf-8"))["model"]["vocab"]
        words = [""] * len(v)
        for w, i in v.items():
            words[i] = w
        assert all(words), "vocab ids are not contiguous"
        return words


# ---------- matcher (mirrors ManualCards.kt) ----------

class Matcher:
    def __init__(self, cards, absent, emb: Embedder, skip=(), car_words=r"(?!)"):
        self.cards, self.emb = cards, emb
        self.car = re.compile(car_words)
        self.absent = [(name, re.compile(rx)) for name, rx in absent]
        self.skip = [re.compile(rx) for rx in skip]
        self.rows, self.owner = [], []
        for i, c in enumerate(cards):
            for q in c["q"]:
                for text in dict.fromkeys([q, gloss(q)] if gloss(q) != plain(q) else [q]):
                    self.rows.append(emb(text))
                    self.owner.append(i)
        self.rows = np.array(self.rows)
        self.owner = np.array(self.owner)
        stop = set(STOP)
        self.docs = [[w for w in gloss(" ".join(c["q"]) + " " + c["a"]).split() if w not in stop] for c in cards]
        self.df = {}
        for d in self.docs:
            for w in set(d):
                self.df[w] = self.df.get(w, 0) + 1
        self.avg = sum(map(len, self.docs)) / len(self.docs)

    def query_vectors(self, q):
        v0 = self.emb(q)
        g = gloss(q)
        return v0, (self.emb(g) if g != plain(q) else v0)

    def lexical(self, q):
        n, stop = len(self.docs), set(STOP)
        words = [w for w in dict.fromkeys(gloss(q).split()) if w not in stop]
        out = np.zeros(n)
        for j, d in enumerate(self.docs):
            s = 0.0
            for w in words:
                tf = d.count(w)
                if tf:
                    df = self.df[w]
                    s += math.log(1 + (n - df + 0.5) / (df + 0.5)) * tf * 2.2 / (tf + 1.2 * (0.25 + 0.75 * len(d) / self.avg))
            out[j] = s
        return out

    def scores(self, q, vecs=None):
        v0, v1 = vecs if vecs is not None else self.query_vectors(q)
        sims = np.maximum(self.rows @ v0, self.rows @ v1)
        best = np.full(len(self.cards), -1.0)
        np.maximum.at(best, self.owner, sims)
        lex = self.lexical(q)
        top = lex.max()
        return best + (LEX_W * lex / top if top > 0 else 0)

    def match(self, q, vecs=None):
        """(card id or None, score, absent feature or None)."""
        low = q.lower()
        for name, rx in self.absent:
            if rx.search(low):
                return None, 0.0, name
        if any(rx.search(low) for rx in self.skip):  # prices, news, weather: never from a card
            return None, 0.0, None
        s = self.scores(q, vecs)
        i = int(np.argmax(s))
        # Everyday talk without a car word needs a clearer match: its score counts CAR_MARGIN lower.
        penalty = 0.0 if self.car.search(low) or self.car.search(gloss(q)) else CAR_MARGIN
        return self.cards[i]["id"], float(s[i]) - penalty, None


def choose_threshold(rows):
    """rows: (gold, got, score). Most right answers, where a wrong answer costs five right ones: an unsure
    question goes on to the online assistant (or the manual text offline), which is better than a wrong card."""
    best = None
    for t in sorted({round(r[2], 4) for r in rows}):
        right = sum(g == c and s >= t for g, c, s in rows if g != "NONE")
        wrong = sum(g != c and s >= t for g, c, s in rows if c is not None)
        if best is None or right - 5 * wrong > best[0]:
            best = (right - 5 * wrong, t)
    return best[1]


def report(name, rows, t):
    pos = [r for r in rows if r[0] != "NONE"]
    neg = [r for r in rows if r[0] == "NONE"]
    right = sum(g == c and s >= t for g, c, s in pos)
    wrong = sum(g != c and s >= t and c is not None for g, c, s in pos)
    fa = sum(s >= t and c is not None for g, c, s in neg)
    print(f"  {name}: right {right}/{len(pos)} ({right / max(len(pos), 1):.1%}), wrong card {wrong}, "
          f"not-in-manual answered {fa}/{len(neg)}, no answer {len(pos) - right - wrong}")
    return {"right": right, "questions": len(pos), "wrong": wrong, "none_answered": fa, "none": len(neg)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("car")
    ap.add_argument("--model", default="D:/VegaTest/manual/models/bge-small-en-v1.5")
    args = ap.parse_args()
    folder = REPO / "manual-cards" / args.car
    cards = parse_cards(folder)
    absent = parse_pairs(folder / "absent.txt")
    skip = [l.strip() for l in (folder / "skip.txt").read_text(encoding="utf-8").splitlines() if l.strip() and not l.startswith("#")]
    tests = {f.stem: parse_pairs(f) for f in sorted(folder.glob("tests*.txt"))}
    known = {c["id"] for c in cards}
    for name, pairs in tests.items():
        bad = [g for g, _ in pairs if g != "NONE" and g not in known]
        if bad:
            sys.exit(f"{name}.txt names unknown cards: {bad}")
    emb = Embedder(Path(args.model))
    car_words = next(l.strip() for l in (folder / "car_words.txt").read_text(encoding="utf-8").splitlines()
                     if l.strip() and not l.startswith("#"))
    m = Matcher(cards, absent, emb, skip, car_words)
    print(f"{len(cards)} cards, {sum(len(c['q']) for c in cards)} questions, {len(m.rows)} vectors")

    # Everything PhrasebookTest says to Gem, so it runs the real card matching too ("?" = not scored here).
    phrases = []
    for f in sorted((REPO / "app/src/test/resources").glob("phrasebook*.txt")):
        phrases += [("?", l.split("|", 1)[1].strip()) for l in f.read_text(encoding="utf-8").splitlines()
                    if "|" in l and not l.lstrip().startswith("#")]
    results, fixtures, qvecs = {}, [], []
    for name, pairs in [*tests.items(), ("phrasebook", list(dict.fromkeys(phrases)))]:
        for gold, q in pairs:
            vecs = None
            low = q.lower()
            if not any(rx.search(low) for _, rx in m.absent):
                vecs = m.query_vectors(q)
            cid, score, feat = m.match(q, vecs)
            results.setdefault(name, []).append((gold, cid, score))
            fixtures.append({"set": name, "q": q, "gold": gold, "gloss": gloss(q), "ids": emb.ids(q),
                             "gloss_ids": emb.ids(gloss(q)), "card": cid, "score": round(score, 5), "absent": feat,
                             "vec": len(qvecs) if vecs is not None else -1})
            if vecs is not None:
                qvecs += [vecs[0], vecs[1]]
    t = choose_threshold(results["tests"])
    print(f"threshold {t:.4f} (chosen on tests.txt)")
    summary = {name: report(name, rows, t) for name, rows in results.items() if name != "phrasebook"}

    # ----- app assets -----
    (ASSETS / "embed").mkdir(parents=True, exist_ok=True)
    shutil.copyfile(emb.model, ASSETS / "embed/model.onnx")
    (ASSETS / "embed/vocab.txt").write_text("\n".join(emb.vocab()) + "\n", encoding="utf-8")
    shutil.copyfile(REPO / "manual-cards/gloss.json", ASSETS / "gloss.json")
    model_sha = hashlib.sha256((ASSETS / "embed/model.onnx").read_bytes()).hexdigest()
    (ASSETS / "manual-cards.vec").write_bytes(m.rows.astype("<f4").tobytes())
    doc = {
        "version": 1, "car": args.car, "title": "Nano owner manual",
        "note": "Built by manual-cards/tools/build_cards.py from manual-cards/" + args.car + "; do not edit by hand.",
        "model": {"file": "embed/model.onnx", "sha256": model_sha, "dims": int(m.rows.shape[1]), "max_tokens": MAX_TOKENS,
                  "pooling": "cls"},
        "threshold": round(t, 4), "lexical_weight": LEX_W, "stop": STOP,
        "absent": [{"name": n, "regex": rx} for n, rx in absent],
        "skip": skip,
        "car_words": car_words, "car_margin": CAR_MARGIN,
        "rows": [int(i) for i in m.owner],
        "cards": [{"id": c["id"], "page": c["page"], "q": c["q"], "a": c["a"], "ah": c["ah"]} for c in cards],
        "accuracy": summary,
    }
    (ASSETS / "manual-cards.json").write_text(json.dumps(doc, ensure_ascii=False, indent=0), encoding="utf-8")

    # ----- test fixtures -----
    FIXTURES.mkdir(parents=True, exist_ok=True)
    (FIXTURES / "queries.json").write_text(json.dumps({"threshold": t, "queries": fixtures}, ensure_ascii=False), encoding="utf-8")
    (FIXTURES / "queries.vec").write_bytes(np.array(qvecs, dtype="<f4").tobytes())
    print(f"wrote {ASSETS.relative_to(REPO)} ({(ASSETS / 'manual-cards.vec').stat().st_size // 1024} KB vectors) and test fixtures")


if __name__ == "__main__":
    main()
