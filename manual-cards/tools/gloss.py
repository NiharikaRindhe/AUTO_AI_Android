"""Hinglish -> English glosses, so an English sentence model understands Roman Hindi car questions.

The word table lives in manual-cards/gloss.json and ships in the app, whose Gloss.kt applies the same rules.
Change both together: ManualCardsTest checks the app gives the same text as this file for every test question.
"""
import json
import re
from pathlib import Path

_TABLE = json.loads((Path(__file__).resolve().parent.parent / "gloss.json").read_text(encoding="utf-8"))
GLOSS: dict = _TABLE["gloss"]
DROP = set(_TABLE["drop"])
WORD = re.compile(r"[a-z0-9]+")
# "take a break" is rest; anywhere else a car driver's "break" is the brake.
REST = re.compile(r"\b(take|need|have|taking) a break\b")


def gloss(text: str) -> str:
    """The question with Hindi words replaced by English ones; English text comes back unchanged."""
    rest = REST.search(text.lower()) is not None
    out = []
    for w in WORD.findall(text.lower()):
        if w in DROP:
            continue
        if not rest and w in ("break", "breaks"):
            w = "brake"
        out.append(GLOSS.get(w, w))
    return " ".join(out)
