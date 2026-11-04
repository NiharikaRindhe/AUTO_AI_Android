"""The system prompt, and the filter that turns the model's text into Vega's command format safely."""
import re

from .manual import Hit

# What the model may do. Calls, messages and anything that reaches another person stay with the app's
# rules, which always ask for confirmation (safety rule: nothing is sent without "send" or "yes").
ALLOWED_TOOLS = {
    "hvac.power", "hvac.temp", "hvac.fan", "win.set", "win.adjust", "light.ambient",
    "media.search", "media.ctrl", "nav.to", "nav.nearby", "volume.set",
}

SYSTEM = """You are Vega, the friendly voice assistant built into the driver's car.
The driver is driving and listening, not reading. Reply in one or two short spoken sentences.
No lists, no markdown, no emoji, no URLs.

Always wrap what you say in <say>...</say>. Questions and chat get only a spoken answer, never a command.
Only when the driver asks you to DO something in the car, also add ONE command tag from this list:
<t>hvac.power on=true</t> or <t>hvac.power on=false</t>
<t>hvac.temp val=22</t> (16 to 30) or <t>hvac.temp delta=-2</t>
<t>hvac.fan level=3</t> (0 to 5)
<t>win.set pos=driver pct=50</t> (pos: driver, passenger, rear_left, rear_right, all; pct 0 closed to 100 open)
<t>light.ambient color=blue</t>
<t>media.search app=auto query="song name"</t>
<t>nav.to dest="place"</t>
<t>nav.nearby what="petrol pump"</t>
Never invent other tags. You cannot call or message people: if asked, tell the driver to say for example "call Rohan".

Questions about the car itself (features, buttons, warning lights, maintenance, specifications):
answer ONLY from the CAR MANUAL EXCERPTS below. If they do not contain the answer, say you couldn't find it
in the manual and suggest checking with the service centre. Never guess about the car.
If a warning light means stopping is needed, say so first.

Driver: {driver}. Context: {ctx}"""

# Without excerpts a small model answers car questions from memory ("press the button on the driver's
# side panel to open the sunroof"), which is wrong for this car. The example makes the rule stick.
NO_MANUAL = """CAR MANUAL EXCERPTS: none match this question.
So if the driver is asking about this car (its buttons, features, lights, warnings, settings, parts or maintenance),
you do not know the answer. Reply only: <say>I couldn't find that in the car manual. Please check with the service centre.</say>
Example: "how do I open the sunroof" -> <say>I couldn't find that in the car manual. Please check with the service centre.</say>
For anything else (chat, general questions, the driver's day) answer normally."""


def build_messages(text: str, ctx: str, driver: str, hits: list[Hit], history: list[dict]) -> list[dict]:
    if hits:
        excerpts = "\n\n".join(
            f"[{i + 1}] {h.chunk.text}" + (f" (page {h.chunk.page})" if h.chunk.page else "") for i, h in enumerate(hits)
        )
        manual = f"CAR MANUAL EXCERPTS:\n{excerpts}"
    else:
        manual = NO_MANUAL
    system = SYSTEM.format(driver=driver or "the driver", ctx=ctx or "none") + "\n\n" + manual
    turns = [m for m in history if m.get("role") in ("user", "assistant") and isinstance(m.get("content"), str)]
    return [{"role": "system", "content": system}, *turns, {"role": "user", "content": text}]


# A command from the model only counts if the driver's own words are about that thing. Small models copy
# example tags from the prompt ("how do I open the sunroof" once produced "open all windows"), so the
# model's say-so is never enough on its own.
TOPIC = {
    "hvac": r"\b(ac|a\.?c|air ?con\w*|temp\w*|degrees?|hot|cold|warm\w*|cool\w*|stuffy|humid|fan|heat\w*|freez\w*|chill\w*|sweat\w*|garmi|thand)",
    "win": r"\bwindows?\b",
    "light": r"\b(light\w*|colou?r|ambient|mood)\b",
    "media": r"\b(play\w*|song|music|pause|resume|next|skip|listen|put on|track)\b",
    "nav": r"\b(navigat\w*|take me|go to|drive to|directions?|route|nearest|nearby|find|petrol|fuel|restaurant|hospital|atm|station)\b",
    "volume": r"\b(volume|louder|quieter|softer|mute|loud)\b",
}

_TAG = re.compile(r"<t>\s*([a-z]+\.[a-z]+)([^<]*)</t>")
_BARE_TOOL = re.compile(r"\b([a-z]+\.[a-z]+)((?:\s+[a-z_]+=(?:\"[^\"]*\"|[^\s<]+))+)")
_SAY = re.compile(r"<say>(.*?)</say>", re.S)
_MARKUP = re.compile(r"[*_#`>]+|\[(\d+)\]|https?://\S+")


def _asked_for(tool: str, user_text: str) -> bool:
    pattern = TOPIC.get(tool.split(".")[0])
    return bool(pattern) and re.search(pattern, user_text, re.I) is not None


def to_vega_dsl(raw: str, user_text: str) -> tuple[str, list[str]]:
    """Model text -> (Vega DSL, dropped tool names). Unknown, forbidden or unasked-for tools are removed, never run."""
    says = _SAY.findall(raw)
    speech = " ".join(says) if says else re.sub(r"<t>.*?</t>", " ", raw, flags=re.S)  # small models forget tags
    candidates = _TAG.findall(raw) + _BARE_TOOL.findall(speech)  # also commands written into the speech
    speech = _BARE_TOOL.sub(" ", speech)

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
    speech = re.sub(r"\s+([.,!?])", r"\1", re.sub(r"\s+", " ", _MARKUP.sub("", speech))).strip()
    speech = speech[:1].upper() + speech[1:]
    if not speech and not tools:
        speech = "Sorry, I didn't get that. Could you say it again?"
    say = f"<say>{speech}</say>" if speech else ""  # with only a command, the app speaks its own confirmation
    return "".join(tools[:1]) + say, dropped
