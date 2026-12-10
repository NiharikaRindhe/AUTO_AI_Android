"""Live facts for chat answers: Wikipedia summaries (via DuckDuckGo) for general knowledge, Google News for news.

Free sources without an API key. Only the search words leave the server (no driver name, no context), and
nothing is fetched for car questions (those come from the manual) or for plain chat ("how are you").
"""
import logging
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass

import httpx

log = logging.getLogger("vega")

_HTTP = httpx.Client(timeout=4.0, headers={"User-Agent": "VegaCarAssistant/0.1 (in-car voice assistant)"},
                     follow_redirects=True)

NEWS = re.compile(r"\b(news|headlines?|khabar|khabre\w*|samachar|latest|happening|happened|kya hua|what'?s new|"
                  r"score|match|election\w*|results?)\b", re.I)
QUESTION = re.compile(
    r"\b(who|what|when|where|which|why|how (?:many|much|old|far|big|tall|long)|tell me about|explain|define|"
    r"meaning|full form|capital|population|kaun|kya hai|kya hota|kab|kahan|kitn\w+|batao|bataiye|bata sakte|"
    r"ke bare mein|ke baare mein|matlab)\b", re.I)
# Chat that needs no lookup even though it is a question.
SMALL_TALK = re.compile(r"\b(how are you|kaise ho|kaisi ho|your name|tumhara naam|aapka naam|who are you|"
                        r"what can you do|kya kar sakt\w+|joke|chutkula|kahani|story|who (made|built|created) you|"
                        r"are you (a |an )?(robot|ai|human)|(tumhe|tumhein|aapko) kisne banaya)\b", re.I)
FILLER = re.compile(
    r"\b(can|could|would|will|you|u|please|tell|me|about|what|who|whom|whose|when|where|which|why|how|is|are|was|"
    r"were|the|a|an|of|do|does|did|i|my|know|explain|define|give|some|info|information|kya|hai|hain|tha|thi|kaun|"
    r"kab|kahan|batao|bataiye|bata|sakte|sakti|ho|aap|mujhe|ke|ki|ka|bare|baare|mein|me|hota|hoti|matlab|"
    r"okay|ok|hey|vega|search|find|look|up|today|aaj|latest|news|khabar|khabrein|samachar|sunao|sunaiye|suniye|full|form|"
    r"headlines?|current|abhi|kal|yesterday|happening|happened|hua|hui)\b", re.I)


@dataclass
class WebResult:
    kind: str  # "wiki" or "news"
    text: str
    source: str


def wanted(text: str, about_car: bool) -> str | None:
    """'news', 'wiki' or None."""
    if about_car or SMALL_TALK.search(text):
        return None
    if NEWS.search(text):
        return "news"
    if QUESTION.search(text):
        return "wiki"
    return None


def keywords(text: str) -> str:
    words = FILLER.sub(" ", re.sub(r"'s\b|[^\w\s-]", " ", text))
    return re.sub(r"\s+", " ", words).strip()


def lookup(text: str, kind: str) -> WebResult | None:
    try:
        return news(keywords(text)) if kind == "news" else wiki(keywords(text))
    except (httpx.HTTPError, ET.ParseError, ValueError, KeyError) as e:
        log.warning("web lookup failed: %s", type(e).__name__)
        return None


def wiki(query: str) -> WebResult | None:
    """DuckDuckGo's instant answer (Wikipedia's summary); Wikipedia's own API refuses clients without contact details.
    Nothing there (a recent event, a person in the news): the news headlines for the same words."""
    if not query:
        return None
    found = _HTTP.get("https://api.duckduckgo.com/",
                      params={"q": query, "format": "json", "no_html": 1, "skip_disambig": 1}).json()
    abstract = (found.get("AbstractText") or "").strip()
    if abstract:
        title = found.get("Heading") or query
        return WebResult("wiki", f"{title}: {abstract[:900]}", found.get("AbstractSource") or "DuckDuckGo")
    answer = (found.get("Answer") or "").strip() if isinstance(found.get("Answer"), str) else ""
    if answer:
        return WebResult("wiki", answer[:400], "DuckDuckGo")
    return news(query)


def news(query: str, count: int = 5) -> WebResult | None:
    if query:
        url, params = "https://news.google.com/rss/search", {"q": query, "hl": "en-IN", "gl": "IN", "ceid": "IN:en"}
    else:
        url, params = "https://news.google.com/rss", {"hl": "en-IN", "gl": "IN", "ceid": "IN:en"}
    root = ET.fromstring(_HTTP.get(url, params=params).text)
    titles = [t.text.strip() for item in root.iter("item") if (t := item.find("title")) is not None and t.text][:count]
    if not titles:
        return None
    return WebResult("news", "\n".join(f"- {t}" for t in titles), "Google News")
