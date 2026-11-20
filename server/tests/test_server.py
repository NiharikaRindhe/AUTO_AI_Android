"""Offline tests (no model needed):  python -m pytest server/tests   or   python server/tests/test_server.py"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from vega_server.manual import read_manual, split_into_chunks  # noqa: E402
from vega_server.prompt import to_vega_dsl  # noqa: E402

SAMPLE = Path(__file__).resolve().parent / "fixtures" / "manual.md"


def test_copied_example_tags_are_dropped():
    # Real 0.8b output for "how do I open the sunroof": it copied the prompt's examples.
    dsl, dropped = to_vega_dsl("<t>win.set pos=all pct=100</t><t>light.ambient color=blue</t><say>hvac.fan level=3</say>",
                               "how do I open the sunroof")
    assert "<t>" not in dsl and set(dropped) == {"win.set", "light.ambient", "hvac.fan"}


def test_calls_and_messages_never_come_from_the_model():
    for raw in ("<t>call.place to=rohan</t><say>Calling.</say>", "<t>msg.send</t><say>Sent.</say>", "<t>msg.draft to=rohan</t>"):
        dsl, _ = to_vega_dsl(raw, "call rohan and message him")
        assert "<t>" not in dsl


def test_requested_command_is_kept_and_not_spoken():
    assert to_vega_dsl("<say>hvac.temp delta=-2</say>", "it's stuffy in here")[0] == "<t>hvac.temp delta=-2</t>"
    dsl, _ = to_vega_dsl("<say>Opening it.</say><t>win.set pos=driver pct=50</t>", "open my window halfway")
    assert dsl == "<t>win.set pos=driver pct=50</t><say>Opening it.</say>"


def test_only_one_command_per_reply():
    dsl, _ = to_vega_dsl("<t>hvac.power on=true</t><t>hvac.temp val=20</t><say>Done.</say>", "it's hot, turn on the ac")
    assert dsl.count("<t>") == 1


def test_markdown_and_citations_are_not_read_aloud():
    assert to_vega_dsl("Press the red **triangle** button [1].", "hazard lights")[0] == "<say>Press the red triangle button.</say>"


def test_garbled_say_tag_keeps_the_answer():
    # Real qwen3.5:4b output.
    dsl, _ = to_vega_dsl('<pune is known as the Oxford of the East.</say>', "tell me a fun fact about Pune")
    assert dsl == "<say>Pune is known as the Oxford of the East.</say>"


def test_empty_output_gets_a_fallback():
    assert "say it again" in to_vega_dsl("", "hmm")[0]


def test_follow_up_searches_with_the_previous_question():
    from vega_server.app import ChatRequest, Turn, search_text

    first = ChatRequest(text="what tyre pressure should I keep")
    assert search_text(first) == "what tyre pressure should I keep"
    follow = ChatRequest(text="and with a full load", history=[Turn(role="user", content="what tyre pressure should I keep"),
                                                               Turn(role="assistant", content="33 psi front.")])
    assert search_text(follow) == "what tyre pressure should I keep and with a full load"


def test_sample_manual_splits_by_section():
    chunks = split_into_chunks(read_manual(SAMPLE))
    sections = {c.section for c in chunks}
    assert {"Hazard Warning Lights", "Tyre Pressure", "Child Safety Lock"} <= sections
    assert all(c.text.startswith(c.section) for c in chunks)


def test_manual_refusal_only_for_car_questions():
    # The 0.8b model copied "I couldn't find that in the car manual" for "suprabhat" and the weather.
    from vega_server.prompt import NO_MANUAL, NOT_ABOUT_CAR, build_messages
    def system(text):
        return build_messages(text, "", "Niharika", [], [])[0]["content"]
    assert NO_MANUAL in system("how do I open the sunroof")
    assert NO_MANUAL in system("what does the ABS light mean")
    for chat in ("suprabhat", "aaj ka tapmaan bataiye", "tell me aaj ka weather", "aap kaise ho"):
        assert NOT_ABOUT_CAR in system(chat) and NO_MANUAL not in system(chat)


def test_web_lookup_only_for_facts_and_news():
    from vega_server.web import keywords, wanted
    assert wanted("who is the prime minister of India", about_car=False) == "wiki"
    assert wanted("what is the full form of NASA", about_car=False) == "wiki"
    assert wanted("Taj Mahal ke bare mein batao", about_car=False) == "wiki"
    assert wanted("aaj ki khabar sunao", about_car=False) == "news"
    assert wanted("what's the latest news", about_car=False) == "news"
    # Chat and car questions never leave the server.
    for chat in ("how are you", "aap kaise ho", "tell me a joke", "suprabhat", "what can you do"):
        assert wanted(chat, about_car=False) is None, chat
    assert wanted("what does the ABS light mean", about_car=True) is None
    assert keywords("can you tell me who is the prime minister of India") == "prime minister India"
    assert keywords("what's the latest news today") == ""


def test_no_ac_command_for_an_overheating_engine():
    # Real 4b output for "the temperature needle is in the red": it switched the AC on.
    dsl, dropped = to_vega_dsl("<t>hvac.power on=true</t><say>Stop now.</say>", "the temperature needle is in the red")
    assert "<t>" not in dsl and dropped == ["hvac.power"]
    assert to_vega_dsl("<t>hvac.temp delta=-2</t>", "the AC is not cooling")[0] == "<t>hvac.temp delta=-2</t>"


def test_web_results_reach_the_prompt():
    from vega_server.prompt import build_messages
    from vega_server.web import WebResult
    r = WebResult("news", "- Rain in Pune\n- India win", "Google News")
    system = build_messages("aaj ki khabar", "", "", [], [], r)[0]["content"]
    assert "WEB RESULTS (latest headlines" in system and "Rain in Pune" in system


if __name__ == "__main__":
    tests = [f for name, f in sorted(globals().items()) if name.startswith("test_")]
    for t in tests:
        t()
    print(f"{len(tests)} passed")
