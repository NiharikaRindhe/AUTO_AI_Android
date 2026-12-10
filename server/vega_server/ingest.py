"""Index a car manual:  python -m vega_server.ingest path/to/manual.pdf --car <name>"""
import argparse
import time
from pathlib import Path

from .config import settings
from .llm import LlmClient
from .manual import build_index


def main():
    p = argparse.ArgumentParser(description="Index a car manual (PDF, .txt or .md) for Gem AI.")
    p.add_argument("manual", type=Path)
    p.add_argument("--car", required=True, help="short name the app sends, e.g. 'sample' or 'nexon-2024'")
    args = p.parse_args()
    start = time.time()
    # One-off job: allow for the embed model loading and for big manuals.
    n = build_index(LlmClient(settings, timeout_s=300), args.manual, settings.index_dir / args.car.lower())
    print(f"Indexed {n} sections from {args.manual.name} as '{args.car.lower()}' with {settings.embed_model} "
          f"in {time.time() - start:.1f}s -> {settings.index_dir / args.car.lower()}")


if __name__ == "__main__":
    main()
