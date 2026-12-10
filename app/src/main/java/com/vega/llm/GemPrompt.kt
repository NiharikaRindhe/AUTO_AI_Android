package com.vega.llm

import org.json.JSONArray
import org.json.JSONObject

/**
 * Gem's instructions for the cloud model (assets/llm/gem_prompt.txt, the same file the server reads:
 * server/vega_server/gem_prompt.txt). Mirrors server/vega_server/prompt.py build_messages, without the
 * server's manual search: the app's own answer cards handle car-manual questions before the cloud is asked.
 */
class GemPrompt(text: String) {
    private val sections = parse(text)
    private val system = section("SYSTEM")
    private val noManual = section("NO_MANUAL")
    private val notAboutCar = section("NOT_ABOUT_CAR")

    private fun section(name: String) = requireNotNull(sections[name]) { "gem_prompt.txt has no $name section" }

    /** The chat messages for one question: instructions, recent turns, then the driver's words. */
    fun messages(text: String, ctx: String, history: List<Pair<String, String>>, web: WebFacts.Result?,
                 carFacts: List<String> = emptyList()): JSONArray {
        // Like the server's manual excerpts, but from the app's own answer cards for this car.
        val manual = when {
            carFacts.isNotEmpty() -> "CAR MANUAL EXCERPTS:\n" + carFacts.withIndex().joinToString("\n\n") { (i, f) -> "[${i + 1}] $f" }
            CAR_WORDS.containsMatchIn(text) -> noManual
            else -> notAboutCar
        }
        var sys = system.replace("{driver}", "the driver").replace("{ctx}", ctx.ifBlank { "none" }) + "\n\n" + manual
        if (web != null) {
            val label = if (web.kind == "news") "latest headlines" else "encyclopedia summary"
            sys += "\n\nWEB RESULTS ($label, fetched just now from ${web.source}):\n${web.text}"
        }
        val out = JSONArray().put(JSONObject().put("role", "system").put("content", sys))
        for ((role, content) in history) if (role == "user" || role == "assistant") out.put(JSONObject().put("role", role).put("content", content))
        return out.put(JSONObject().put("role", "user").put("content", text))
    }

    companion object {
        val CAR_WORDS = Regex(
            """\b(car|vehicle|gaadi|gadi|engine|wheel\w*|noise|sound|awaaz|cooling|brake\w*|tyre\w*|tire\w*|warning|light\w*|indicator|lamp|button|switch|""" +
                """seat\w*|sunroof|boot|bonnet|hood|wiper\w*|horn|battery|oil|coolant|service|servicing|maintenance|gear\w*|clutch|""" +
                """steering|airbag\w*|abs|fuel|petrol|diesel|mileage|tank|tanki|key|lock\w*|alarm|mirror\w*|headlight\w*|dashboard|""" +
                """manual|spec\w*|feature\w*|pressure|filter|bulb|fuse\w*|jack|spare|ac|a\.c|heater|defog\w*|odometer|speedometer|gauge)\b""",
            RegexOption.IGNORE_CASE,
        )

        /** "=== NAME" starts a section; "#" lines before the first section are notes. Same as prompt.py. */
        fun parse(text: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            var name: String? = null
            val lines = ArrayList<String>()
            fun flush() { name?.let { out[it] = lines.joinToString("\n").trim('\n') } }
            for (line in text.lines()) {
                if (line.startsWith("=== ")) {
                    flush(); name = line.substring(4).trim(); lines.clear()
                } else if (name != null) lines += line
            }
            flush()
            return out
        }
    }
}
