# Gem AI server

Conversation and car-manual answers (RAG) for the Gem AI app. Car commands stay in the app's rules.

**What it does**
- `POST /v1/chat`: finds the manual sections that match the question, asks the LLM, returns Gem AI's command format.
- The LLM may chat, answer from the manual, and use comfort commands (AC, windows, lights, media, navigation, volume).
- It never calls or messages anyone; those stay with the app's rules, which always ask for confirmation.
- A command is kept only if the driver's words are about it; others are dropped.
- The LLM key stays here, never in the APK. Each car needs its own device token.

**Setup**
- `pip install -r requirements.txt`
- Copy `.env.example` to `.env` (git-ignored) and fill in the key, models and device tokens.
- Index a manual: `python -m vega_server.ingest path/to/manual.pdf --car <name>`
- Run: `uvicorn vega_server.app:app --host 0.0.0.0 --port 8787`
- Tests (no model needed): `python tests/test_server.py`

**Models**
- Local dev: Ollama on this PC (`qwen3.5:0.8b` or `qwen3.5:4b`, embed `mxbai-embed-large`).
- Gateway: `VEGA_LLM_BASE_URL=http://desktop-adr28n2:4000/v1`, chat `fast`, embed `embed` (needs Tailscale).
- Changing the embed model means re-indexing the manual.
