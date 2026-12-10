"""Score manual-card matching on the held-out tests.

usage: cards_eval.py <cards_dir> [model ...]     (model = folder name under D:/VegaTest/manual/models, or "lexical")
"""
import json, math, re, sys, time
from pathlib import Path
import os
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gloss import gloss  # noqa: E402

ROOT = Path("D:/VegaTest/manual")
LEX_W = float(os.environ.get("LEX_W", "0.1"))
ABSENT = []


def parse_cards(folder: Path):
    cards, cur = [], None
    for f in sorted(folder.glob("[0-9]*.txt")):
        for raw in f.read_text(encoding="utf-8").splitlines():
            line = raw.strip()
            if not line or line.startswith("# "):
                continue
            if line.startswith("## "):
                cid, page = [x.strip() for x in line[3:].split("|")]
                cur = {"id": cid, "page": int(page), "q": [], "a": "", "ah": "", "file": f.name}
                cards.append(cur)
            elif line.startswith("Q:"):
                cur["q"].append(line[2:].strip())
            elif line.startswith("AH:"):
                cur["ah"] = line[3:].strip()
            elif line.startswith("A:"):
                cur["a"] = line[2:].strip()
            else:
                raise ValueError(f"{f.name}: bad line {raw!r}")
    ids = [c["id"] for c in cards]
    dup = {i for i in ids if ids.count(i) > 1}
    assert not dup, f"duplicate ids {dup}"
    for c in cards:
        assert c["q"] and c["a"] and c["ah"], f"incomplete card {c['id']}"
        for k in ("a", "ah"):
            assert len(c[k]) <= 260, f"{c['id']} {k} too long ({len(c[k])})"
    return cards


def parse_tests(path: Path):
    out = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        if raw.strip() and not raw.startswith("#"):
            cid, q = [x.strip() for x in raw.split("|", 1)]
            out.append((cid, q))
    return out


# ---------- embedding models ----------

class Embedder:
    def __init__(self, name: str):
        import onnxruntime as ort
        from tokenizers import Tokenizer
        d = ROOT / "models" / name
        self.name = name
        self.tok = Tokenizer.from_file(str(d / "tokenizer.json"))
        self.tok.enable_truncation(64)
        so = ort.SessionOptions(); so.intra_op_num_threads = 4
        self.sess = ort.InferenceSession(str(d / "onnx/model_quantized.onnx"), so, providers=["CPUExecutionProvider"])
        self.inputs = {i.name for i in self.sess.get_inputs()}
        self.cls = "bge" in name
        self.prefix = "query: " if "e5" in name else ""

    def __call__(self, texts):
        vecs = []
        for t in texts:
            enc = self.tok.encode(self.prefix + t)
            ids = np.array([enc.ids], dtype=np.int64)
            mask = np.array([enc.attention_mask], dtype=np.int64)
            feed = {"input_ids": ids, "attention_mask": mask}
            if "token_type_ids" in self.inputs:
                feed["token_type_ids"] = np.zeros_like(ids)
            h = self.sess.run(None, feed)[0][0]
            v = h[0] if self.cls else (h * mask[0][:, None]).sum(0) / mask.sum()
            vecs.append(v / np.linalg.norm(v))
        return np.array(vecs, dtype=np.float32)


# ---------- lexical (BM25 over each card's questions + answer) ----------

STOP = set("a an the is are was were i my me you your it its to of in on at for and or do does did how what why when where "
           "which can could should would will with this that there be have has am please car gaadi kya hai ka ki ke ko mein "
           "kaise kahan kab karein karun kare se par".split())


def words(t):
    return [w for w in re.findall(r"[a-z0-9]+", t.lower()) if w not in STOP]


class Lexical:
    name = "lexical"

    def __init__(self, cards, glossed=False):
        g = gloss if glossed else (lambda s: s)
        self.docs = [words(g(" ".join(c["q"]) + " " + c["a"])) for c in cards]
        self.df = {}
        for d in self.docs:
            for w in set(d):
                self.df[w] = self.df.get(w, 0) + 1
        self.avg = sum(map(len, self.docs)) / len(self.docs)

    def scores(self, q):
        n = len(self.docs)
        out = []
        for d in self.docs:
            s = 0.0
            for w in set(words(q)):
                tf = d.count(w)
                if tf:
                    idf = math.log(1 + (n - self.df[w] + 0.5) / (self.df[w] + 0.5))
                    s += idf * tf * 2.2 / (tf + 1.2 * (0.25 + 0.75 * len(d) / self.avg))
            out.append(s)
        return np.array(out)


def evaluate(name, card_scores, tests, cards, log):
    """card_scores(q) -> score per card. Reports accuracy and the best threshold."""
    ids = [c["id"] for c in cards]
    rows = []
    for gold, q in tests:
        if any(rx.search(q.lower()) for _, rx in ABSENT):
            rows.append((gold, q, "ABSENT", -9.0, 0.0))
            continue
        s = card_scores(q)
        order = np.argsort(-s)
        rows.append((gold, q, ids[order[0]], float(s[order[0]]), float(s[order[0]] - s[order[1]])))
    pos = [r for r in rows if r[0] != "NONE"]
    neg = [r for r in rows if r[0] == "NONE"]
    top1 = sum(r[0] == r[2] for r in pos) / len(pos)
    log(f"\n== {name}: top-1 {top1:.1%} on {len(pos)} car questions, {len(neg)} non-manual")
    best = None
    for t in sorted({round(r[3], 3) for r in rows}):
        right = sum(r[0] == r[2] and r[3] >= t for r in pos)
        wrong = sum(r[0] != r[2] and r[3] >= t for r in pos)
        fa = sum(r[3] >= t for r in neg)
        # A wrong answer (another card, or a card for a non-manual question) costs 3 right ones.
        utility = right - 3 * (wrong + fa)
        if best is None or utility > best[0]:
            best = (utility, t, right, wrong, fa)
    u, t, right, wrong, fa = best
    if os.environ.get("FIXED_T"):  # the threshold chosen on the other test set: the honest number
        t = float(os.environ["FIXED_T"])
        right = sum(r[0] == r[2] and r[3] >= t for r in pos)
        wrong = sum(r[0] != r[2] and r[3] >= t for r in pos)
        fa = sum(r[3] >= t for r in neg)
        log("   (fixed threshold)")
    log(f"   best threshold {t:.3f}: right {right}/{len(pos)} ({right/len(pos):.1%}), wrong card {wrong}, "
        f"non-manual answered {fa}/{len(neg)}, unanswered {len(pos)-right-wrong}")
    for r in rows:
        if r[0] != "NONE" and r[0] != r[2]:
            log(f"   MISS  {r[1]!r}: want {r[0]}, got {r[2]} {r[3]:.3f}")
    for r in sorted(neg, key=lambda r: -r[3])[:8]:
        log(f"   NONE  {r[1]!r}: {r[2]} {r[3]:.3f}")
    return rows, t


def main():
    folder = Path(sys.argv[1])
    cards = parse_cards(folder)
    tests = parse_tests(folder / os.environ.get("TESTS", "tests.txt"))
    global ABSENT
    ABSENT = [(n.strip(), re.compile(p.strip())) for n, p in
              (l.split("|", 1) for l in (folder / "absent.txt").read_text(encoding="utf-8").splitlines()
               if l.strip() and not l.startswith("#"))]
    known = {c["id"] for c in cards}
    bad = [g for g, _ in tests if g != "NONE" and g not in known]
    assert not bad, f"tests name unknown cards: {bad}"
    print(f"{len(cards)} cards, {sum(len(c['q']) for c in cards)} questions, {len(tests)} tests")
    out = open(ROOT / "eval.txt", "a", encoding="utf-8")

    def log(s):
        print(s); out.write(s + "\n")

    for name in sys.argv[2:]:
        if name == "lexical":
            lex = Lexical(cards)
            evaluate("lexical", lex.scores, tests, cards, log)
            continue
        emb = Embedder(name)
        t0 = time.time()
        flat = [(i, q) for i, c in enumerate(cards) for q in c["q"]]
        qv = emb([q for _, q in flat])
        owner = np.array([i for i, _ in flat])
        ms = (time.time() - t0) * 1000 / len(flat)
        # The same questions glossed into English (Hinglish ones change; English ones stay the same).
        gv = emb([gloss(q) for _, q in flat])
        lex = Lexical(cards, glossed=True)

        def raw(q):
            sims = qv @ emb([q])[0]
            best = np.full(len(cards), -1.0)
            np.maximum.at(best, owner, sims)
            return best

        def glossed(q):
            v = emb([q, gloss(q)])
            sims = np.maximum(np.maximum(qv @ v[0], gv @ v[1]), gv @ v[0])
            best = np.full(len(cards), -1.0)
            np.maximum.at(best, owner, sims)
            return best

        def hybrid(q):
            s = glossed(q)
            l = lex.scores(gloss(q))
            return s + LEX_W * l / max(l.max(), 1e-9) * (l.max() > 0)

        evaluate(f"{name} ({ms:.0f} ms/question on PC)", raw, tests, cards, log)
        evaluate(f"{name} + gloss", glossed, tests, cards, log)
        evaluate(f"{name} + gloss + lexical {LEX_W}", hybrid, tests, cards, log)


if __name__ == "__main__":
    main()
