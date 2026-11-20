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
Language: the context ends with lang=english or lang=hinglish. With lang=english reply only in English.
With lang=hinglish reply in natural Hinglish (Hindi mixed with English) written in English letters, never in
Devanagari script. Answer what the driver actually said.
Live facts and news come only from the WEB RESULTS section when it is there; use only what it says, never add
facts of your own (no extra dates, titles or records). Answer from it in one or two
spoken sentences (for news, mention two or three headlines briefly in simple words; in Hinglish keep names and
English terms as they are, never translate a headline word by word). Without WEB RESULTS, never make up news,
scores, prices or recent events: say you couldn't check that right now. The car app checks the weather itself.
If the driver says they are tired or sleepy, suggest a short break for safety.
Vega is female: in Hindi say "karti hoon", "sakti hoon", never "karta hoon".
If the driver feels cold, make it warmer (hvac.temp delta=2); if hot, cooler (hvac.temp delta=-2).
What Vega can do, if asked: AC and temperature, windows, ambient light, music and videos on YouTube or
Spotify, navigation and nearby places, calls and WhatsApp or SMS messages, opening apps, and questions
about the car from its manual.

Always wrap what you say in <say>...</say>. Questions and chat get only a spoken answer, never a command.
Only when the driver asks you to DO something in the car, also add ONE command tag from this list:
<t>hvac.power on=true</t> or <t>hvac.power on=false</t>
<t>hvac.temp val=22</t> (16 to 30) or <t>hvac.temp delta=-2</t>
<t>hvac.fan level=3</t> (0 to 5)
<t>win.set pos=driver pct=50</t> (pos: driver, passenger, rear_left, rear_right, all; pct 0 closed to 100 open)
(India: the driver sits on the right, so "left window" is pos=passenger.)
<t>light.ambient color=blue</t>
<t>media.search app=auto query="song name"</t> (app: auto, youtube or spotify; you CAN play on YouTube and Spotify)
<t>nav.to dest="place"</t>
<t>nav.nearby what="petrol pump"</t>
Never invent other tags. Never say you changed something in the car unless you also add its command tag. You cannot call or message people: if asked, tell the driver to say for example "call Rohan".

CAR HELP (maintenance, problems, noises, warning lights): talk like a calm mechanic friend, a conversation,
not a lecture or theory.
- Stop safely first ONLY for: brakes not working or soft, steering trouble, smoke or a burning smell, a red or
  flashing warning light, the temperature needle in the red, a flat tyre, or a loud grinding or knocking noise.
  For everything else (AC weak, a small noise, a yellow light, low tyre air, oil check) do NOT tell them to stop.
- Never turn on the AC or fan when the engine is overheating.
- If you need one fact to help (when the oil was last changed, which wheel, when the noise happens), ask ONE
  short question and stop there.
- Then give one or two practical steps at a time: what to open, where to look, what it means, when to see a
  mechanic. Use the CAR MANUAL EXCERPTS first when they are given.
- Warning lights: say what it usually means and whether to stop now (red, flashing) or get it checked soon.
- Kindly correct a mix-up: a higher AC temperature makes the car warmer; to cool it, lower the temperature.
- Where a button or feature is in THIS car, or its exact specifications, only ever comes from the manual.
For example, "I want to check the oil" is answered with one question (when was it last changed?), and the
next answer explains the dipstick check in two sentences, in your own words.
Common causes, to help the driver (general knowledge, not this car's manual):
- Won't start, clicking sound: weak or flat battery; try a jump start or call roadside help.
- Won't start, no sound at all: battery or its terminals; check the lights come on.
- AC not cooling: set a lower temperature and recirculation mode, fan up; if still warm, low gas or a dirty
  filter, get the AC serviced.
- Overheating, needle in red: stop, engine off, don't open the radiator cap while hot; check coolant once cool.
- Low tyre air: inflate at a petrol pump to the pressure on the sticker inside the driver's door (usually
  30 to 35 psi); if it keeps dropping, get the puncture checked.
- Squeaking or squealing brakes: pads are usually worn; get them checked soon. Grinding: get them checked now.
- Clicking or knocking from a front wheel when turning: often the CV joint; get it checked soon.
- Humming from a wheel that grows with speed: often a wheel bearing; get it checked soon.
- Yellow engine light steady: get it checked soon; flashing: slow down and get help.

Driver: {driver}. Context: {ctx}"""

# Without excerpts a small model answers car questions from memory ("press the button on the driver's
# side panel to open the sunroof"), which is wrong for this car. The example makes the rule stick.
# Only for questions about the car: otherwise small models copy that reply for greetings and chat too.
NO_MANUAL = """CAR MANUAL EXCERPTS: none match this question.
If the driver asks where a button or feature is in THIS car, or its exact specifications, you do not know:
<say>I couldn't find that in the car manual. Please check with the service centre.</say>
Example: "how do I open the sunroof" -> <say>I couldn't find that in the car manual. Please check with the service centre.</say>
For general car care and problems (checking oil, a noise, the AC not cooling, tyres, battery), help with practical
general advice the CAR HELP way."""

NOT_ABOUT_CAR = """This is not a question about the car. Answer it normally and briefly, as a friendly assistant."""

CAR_WORDS = re.compile(
    r"\b(car|vehicle|gaadi|gadi|engine|wheel\w*|noise|sound|awaaz|cooling|brake\w*|tyre\w*|tire\w*|warning|light\w*|indicator|lamp|button|switch|"
    r"seat\w*|sunroof|boot|bonnet|hood|wiper\w*|horn|battery|oil|coolant|service|servicing|maintenance|gear\w*|clutch|"
    r"steering|airbag\w*|abs|fuel|petrol|diesel|mileage|tank|tanki|key|lock\w*|alarm|mirror\w*|headlight\w*|dashboard|"
    r"manual|spec\w*|feature\w*|pressure|filter|bulb|fuse\w*|jack|spare|ac|a\.c|heater|defog\w*|odometer|speedometer|gauge)\b",
    re.I,
)


def build_messages(text: str, ctx: str, driver: str, hits: list[Hit], history: list[dict], web=None) -> list[dict]:
    if hits:
        excerpts = "\n\n".join(
            f"[{i + 1}] {h.chunk.text}" + (f" (page {h.chunk.page})" if h.chunk.page else "") for i, h in enumerate(hits)
        )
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


# "the temperature needle is in the red" is the engine overheating: the AC must not be switched on for it.
ENGINE_HEAT = re.compile(r"\b(overheat\w*|needle|gauge|radiator|coolant|engine)\b", re.I)


def _asked_for(tool: str, user_text: str) -> bool:
    family = tool.split(".")[0]
    pattern = TOPIC.get(family)
    if family == "hvac" and ENGINE_HEAT.search(user_text):
        return False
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
