"""The system prompt, and the filter that turns the model's text into Gem AI's command format safely."""
import re
from pathlib import Path

from .manual import Hit

# What the model may do. Calls, messages and anything that reaches another person stay with the app's
# rules, which always ask for confirmation (safety rule: nothing is sent without "send" or "yes").
ALLOWED_TOOLS = {
    "hvac.power", "hvac.temp", "hvac.fan", "win.set", "win.adjust", "light.ambient",
    "media.search", "media.ctrl", "nav.to", "nav.nearby", "volume.set",
}

def _sections(text: str) -> dict[str, str]:
    """gem_prompt.txt: "=== NAME" starts a section; "#" lines at the top are notes."""
    out, name, lines = {}, None, []
    for line in text.splitlines():
        if line.startswith("=== "):
            if name:
                out[name] = "\n".join(lines).strip("\n")
            name, lines = line[4:].strip(), []
        elif name:
            lines.append(line)
    if name:
        out[name] = "\n".join(lines).strip("\n")
    return out


# Shared with the app (assets/llm/gem_prompt.txt), which can call the cloud model directly for testing.
_PROMPT = _sections(Path(__file__).with_name("gem_prompt.txt").read_text(encoding="utf-8"))
SYSTEM = _PROMPT["SYSTEM"]
# Without excerpts a small model answers car questions from memory ("press the button on the driver's
# side panel to open the sunroof"), which is wrong for this car. The example makes the rule stick.
# Only for questions about the car: otherwise small models copy that reply for greetings and chat too.
NO_MANUAL = _PROMPT["NO_MANUAL"]
NOT_ABOUT_CAR = _PROMPT["NOT_ABOUT_CAR"]


CAR_WORDS = re.compile(
    r"\b(car|vehicle|gaadi|gadi|engine|wheel\w*|noise|sound|awaaz|cooling|brake\w*|tyre\w*|tire\w*|warning|light\w*|indicator|lamp|button|switch|"
    r"seat\w*|sunroof|boot|bonnet|hood|wiper\w*|horn|battery|oil|coolant|service|servicing|maintenance|gear\w*|clutch|"
    r"steering|airbag\w*|abs|fuel|petrol|diesel|mileage|tank|tanki|key|lock\w*|alarm|mirror\w*|headlight\w*|dashboard|"
    r"manual|spec\w*|feature\w*|pressure|filter|bulb|fuse\w*|jack|spare|ac|a\.c|heater|defog\w*|odometer|speedometer|gauge)\b",
    re.I,
)


def build_messages(text: str, ctx: str, driver: str, hits: list[Hit], history: list[dict], web=None) -> list[dict]:
    if hits:
        # No page numbers: the model read them out ("From page 57, ...") instead of just answering.
        excerpts = "\n\n".join(f"[{i + 1}] {h.chunk.text}" for i, h in enumerate(hits))
        manual = f"CAR MANUAL EXCERPTS:\n{excerpts}"
    elif CAR_WORDS.search(text):
        manual = NO_MANUAL
    else:
        manual = NOT_ABOUT_CAR
    system = SYSTEM.format(driver=driver or "the driver", ctx=ctx or "none") + "\n\n" + manual
    if web is not None:
        label = "latest headlines" if web.kind == "news" else "encyclopedia summary"
        system += f"\n\nWEB RESULTS ({label}, fetched just now from {web.source}):\n{web.text}"
    turns = [m for m in history if m.get("role") in ("user", "assistant") and isinstance(m.get("content"), str)]
    return [{"role": "system", "content": system}, *turns, {"role": "user", "content": text}]


# A command from the model only counts if the driver's own words are about that thing. Small models copy
# example tags from the prompt ("how do I open the sunroof" once produced "open all windows"), so the
# model's say-so is never enough on its own.
TOPIC = {
    "hvac": r"\b(ac|a\.?c|air ?con\w*|temp\w*|degrees?|hot|cold|warm\w*|cool\w*|stuffy|humid|fan|heat\w*|freez\w*|chill\w*|sweat\w*|garmi|thand\w*|garam|sardi)",
    "win": r"\b(windows?|khidki\w*|sheesh\w*)\b",
    "light": r"\b(light\w*|colou?r|ambient|mood)\b",
    "media": r"\b(play\w*|songs?|music|pause|resume|next|skip|listen|put on|track|gaan\w*|gane|bajao|bajaiye|chalao)\b",
    "nav": r"\b(navigat\w*|take me|go to|drive to|directions?|route|nearest|nearby|find|petrol|fuel|restaurant|hospital|atm|station|paas|dikhao|le chalo|jana hai|rasta|where (?:can|do|should) (?:i|we)|fill air|kahan|kahaan)\b",
    "volume": r"\b(volume|louder|quieter|softer|mute|loud|awaaz|awaz)\b",
}

_TAG = re.compile(r"<t>\s*([a-z]+\.[a-z]+)([^<]*)</t>")
_BARE_TOOL = re.compile(r"\b([a-z]+\.[a-z]+)((?:\s+[a-z_]+=(?:\"[^\"]*\"|[^\s<]+))+)")
_SAY = re.compile(r"<say>(.*?)</say>", re.S)
_MARKUP = re.compile(r"[*_#`>]+|\[(\d+)\]|https?://\S+")
# "(page 57)", "on page 57", "see PDF page 22": the driver needs the answer, not where it is printed.
_PAGE_REF = re.compile(
    r",?\s*\(?\b(?:(?:according to|as per|as shown on|from|see|check|refer to|on|at)\s+)?(?:the\s+)?"
    r"(?:(?:car|owner'?s?)\s+)?(?:manual\s*,?\s*(?:on\s+)?)?(?:pdf\s+)?page\s+\d+\)?,?",
    re.I,
)


# "the temperature needle is in the red" is the engine overheating: the AC must not be switched on for it.
ENGINE_HEAT = re.compile(r"\b(overheat\w*|needle|gauge|radiator|coolant|engine)\b", re.I)


def _asked_for(tool: str, user_text: str) -> bool:
    family = tool.split(".")[0]
    pattern = TOPIC.get(family)
    if family == "hvac" and ENGINE_HEAT.search(user_text):
        return False
    return bool(pattern) and re.search(pattern, user_text, re.I) is not None


# "WEB RESULTS says the president is…": the model read out the prompt's label (7 Dec, Nemotron).
_WEB_TALK = re.compile(r"\b(according to |based on )?(the )?web results?( says| say| show)?,?\s*", re.I)
_SENTENCE = re.compile(r"(?<=[.!?])\s+")
_TOOL_NAME = re.compile(r"/?\b(?:hvac|win|light|media|nav|volume|call|msg|app|set|car|weather|privacy)\.[a-z_]+\b/?")
MAX_WORDS = 45


def _spoken_length(speech: str) -> str:
    """Whole sentences up to about 45 words: cloud models ignore "keep it short" (a 70-word answer took 7 s to say)."""
    out, words, seen = [], 0, set()
    for s in _SENTENCE.split(speech):
        if s.lower().strip() in seen:  # the same sentence twice is said once (8 Dec)
            continue
        seen.add(s.lower().strip())
        n = len(s.split())
        if out and words + n > MAX_WORDS:
            break
        out.append(s)
        words += n
    return " ".join(out)


def to_vega_dsl(raw: str, user_text: str) -> tuple[str, list[str]]:
    """Model text -> (Gem AI DSL, dropped tool names). Unknown, forbidden or unasked-for tools are removed, never run."""
    says = _SAY.findall(raw)
    speech = " ".join(says) if says else re.sub(r"<t>.*?</t>", " ", raw, flags=re.S)  # small models forget tags
    candidates = _TAG.findall(raw) + _BARE_TOOL.findall(speech)  # also commands written into the speech
    speech = _BARE_TOOL.sub(" ", speech)
    speech = _TOOL_NAME.sub(" ", speech)  # "/nav.nearby" read out as words (8 Dec)

    dropped: list[str] = []
    tools: list[str] = []
    for name, args in candidates:
        tag = f"<t>{name}{args.rstrip()}</t>"
        if name in ALLOWED_TOOLS and _asked_for(name, user_text) and tag not in tools:
            tools.append(tag)
        else:
            dropped.append(name)

    # Remove real tags only: the model sometimes garbles the opening one ("<pune is known…</say>"), and
    # treating "<pune … </say>" as one tag would delete the whole answer.
    speech = re.sub(r"</?\w*>", " ", speech).replace("<", " ").replace(">", " ")
    speech = _PAGE_REF.sub(" ", speech)
    speech = re.sub(r"\s+([.,!?])", r"\1", re.sub(r"\s+", " ", _MARKUP.sub("", speech))).strip()
    speech = re.sub(r",([.!?])", r"\1", speech).lstrip(" ,;:")
    speech = _spoken_length(_WEB_TALK.sub("", speech).strip())
    speech = speech[:1].upper() + speech[1:]
    if not speech and not tools:
        speech = "Sorry, I didn't get that. Could you say it again?"
    say = f"<say>{speech}</say>" if speech else ""  # with only a command, the app speaks its own confirmation
    return "".join(tools[:1]) + say, dropped
