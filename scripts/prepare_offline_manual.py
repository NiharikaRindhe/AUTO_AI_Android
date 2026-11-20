"""Prepare a text-based PDF for on-device manual lookup. No model or network is used."""
import argparse
import hashlib
import json
import re
from pathlib import Path

from pypdf import PdfReader


def prepare(pdf: Path, car: str, title: str) -> dict:
    if not re.fullmatch(r"[a-z0-9_-]{1,40}", car):
        raise ValueError("Car ID must contain 1-40 lowercase letters, digits, underscores or hyphens")
    if pdf.stat().st_size > 20 * 1024 * 1024:
        raise ValueError("PDF must be 20 MB or smaller")
    reader = PdfReader(pdf)
    if reader.is_encrypted:
        raise ValueError("Use an unencrypted PDF")
    if len(reader.pages) > 600:
        raise ValueError("PDF must contain at most 600 pages")
    passages = []
    total = 0
    for index, page in enumerate(reader.pages, 1):
        raw = (page.extract_text() or "").replace("\ufffd", " ")
        raw = re.sub(r"(?<=[A-Za-z])-\s*\n\s*(?=[a-z])", "", raw)
        words = raw.split()
        if len(words) < 8:
            continue
        lines = [line.strip() for line in raw.splitlines() if line.strip() and not line.strip().isdigit()]
        section = " ".join(lines[:2])[:140] if lines else "Manual passage"
        start = 0
        while start < len(words):
            block = words[start:start + 140]
            if len(block) < 8:
                break
            text = " ".join(block)
            total += len(text)
            if total > 2_000_000 or len(passages) >= 10_000:
                raise ValueError("Manual exceeds the on-device text limit")
            passages.append({"page": index, "section": section, "text": text})
            if start + 140 >= len(words):
                break
            start += 110
    if not passages:
        raise ValueError("No searchable text. Run OCR on scanned pages first")
    return {"version": 1, "car": car, "title": title[:160], "file": pdf.name,
            "pdf_pages": len(reader.pages), "sha256": hashlib.sha256(pdf.read_bytes()).hexdigest(),
            "passages": passages}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pdf", type=Path)
    parser.add_argument("--car", required=True)
    parser.add_argument("--title", required=True)
    parser.add_argument("--output", type=Path, default=Path("app/src/main/assets/manuals/offline-manual.json"))
    args = parser.parse_args()
    document = prepare(args.pdf, args.car, args.title)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    staged = args.output.with_suffix(".tmp")
    staged.write_text(json.dumps(document, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    staged.replace(args.output)
    print(f"Prepared {document['pdf_pages']} PDF pages and {len(document['passages'])} passages: {args.output}")
