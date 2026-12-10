package com.vega.llm

/**
 * The cloud model's text -> Gem AI's command format, safely. A port of server/vega_server/prompt.py to_vega_dsl
 * (ReplyFilterTest carries the server's tests): unknown, forbidden or unasked-for commands are dropped, never run;
 * markup, page numbers and "web results" talk are not read aloud; long answers are cut to whole sentences.
 */
object ReplyFilter {
    // What the model may do. Calls, messages and anything that reaches another person stay with the app's
    // rules, which always ask for confirmation (safety rule: nothing is sent without "send" or "yes").
    val ALLOWED_TOOLS = setOf(
        "hvac.power", "hvac.temp", "hvac.fan", "win.set", "win.adjust", "light.ambient",
        "media.search", "media.ctrl", "nav.to", "nav.nearby", "volume.set",
    )

    // A command only counts if the driver's own words are about that thing: models copy example tags.
    private val TOPIC = mapOf(
        "hvac" to """\b(ac|a\.?c|air ?con\w*|temp\w*|degrees?|hot|cold|warm\w*|cool\w*|stuffy|humid|fan|heat\w*|freez\w*|chill\w*|sweat\w*|garmi|thand\w*|garam|sardi)""",
        "win" to """\b(windows?|khidki\w*|sheesh\w*)\b""",
        "light" to """\b(light\w*|colou?r|ambient|mood)\b""",
        "media" to """\b(play\w*|songs?|music|pause|resume|next|skip|listen|put on|track|gaan\w*|gane|bajao|bajaiye|chalao)\b""",
        "nav" to """\b(navigat\w*|take me|go to|drive to|directions?|route|nearest|nearby|find|petrol|fuel|restaurant|hospital|atm|station|paas|dikhao|le chalo|jana hai|rasta|where (?:can|do|should) (?:i|we)|fill air|kahan|kahaan)\b""",
        "volume" to """\b(volume|louder|quieter|softer|mute|loud|awaaz|awaz)\b""",
    ).mapValues { Regex(it.value, RegexOption.IGNORE_CASE) }

    private val TAG = Regex("""<t>\s*([a-z]+\.[a-z]+)([^<]*)</t>""")
    private val BARE_TOOL = Regex("""\b([a-z]+\.[a-z]+)((?:\s+[a-z_]+=(?:"[^"]*"|[^\s<]+))+)""")
    private val SAY = Regex("""<say>(.*?)</say>""", RegexOption.DOT_MATCHES_ALL)
    private val ANY_TAG_BLOCK = Regex("""<t>.*?</t>""", RegexOption.DOT_MATCHES_ALL)
    private val MARKUP = Regex("""[*_#`>]+|\[(\d+)\]|https?://\S+""")
    private val PAGE_REF = Regex(
        """,?\s*\(?\b(?:(?:according to|as per|as shown on|from|see|check|refer to|on|at)\s+)?(?:the\s+)?""" +
            """(?:(?:car|owner'?s?)\s+)?(?:manual\s*,?\s*(?:on\s+)?)?(?:pdf\s+)?page\s+\d+\)?,?""",
        RegexOption.IGNORE_CASE,
    )
    // "the temperature needle is in the red" is the engine overheating: the AC must not be switched on for it.
    private val ENGINE_HEAT = Regex("""\b(overheat\w*|needle|gauge|radiator|coolant|engine)\b""", RegexOption.IGNORE_CASE)
    // "WEB RESULTS says the president is…": the model read out the prompt's label (7 Dec, Nemotron).
    private val WEB_TALK = Regex("""\b(according to |based on )?(the )?web results?( says| say| show)?,?\s*""", RegexOption.IGNORE_CASE)
    private val SENTENCE = Regex("""(?<=[.!?])\s+""")
    private val TOOL_NAME = Regex("""/?\b(?:hvac|win|light|media|nav|volume|call|msg|app|set|car|weather|privacy)\.[a-z_]+\b/?""")
    private const val MAX_WORDS = 45

    private fun askedFor(tool: String, userText: String): Boolean {
        val family = tool.substringBefore('.')
        if (family == "hvac" && ENGINE_HEAT.containsMatchIn(userText)) return false
        return TOPIC[family]?.containsMatchIn(userText) == true
    }

    /** Whole sentences up to about 45 words: cloud models ignore "keep it short". */
    private fun spokenLength(speech: String): String {
        val out = ArrayList<String>()
        var words = 0
        val seen = HashSet<String>()
        for (s in speech.split(SENTENCE)) {
            // The same sentence twice ("Pull over… Pull over…", 8 Dec) is said once.
            if (!seen.add(s.lowercase().trim())) continue
            val n = s.split(Regex("""\s+""")).count { it.isNotEmpty() }
            if (out.isNotEmpty() && words + n > MAX_WORDS) break
            out += s
            words += n
        }
        return out.joinToString(" ")
    }

    /** (Gem AI DSL, dropped tool names). */
    fun toDsl(raw: String, userText: String): Pair<String, List<String>> {
        val says = SAY.findAll(raw).map { it.groupValues[1] }.toList()
        var speech = if (says.isNotEmpty()) says.joinToString(" ") else ANY_TAG_BLOCK.replace(raw, " ") // models forget tags
        val candidates = TAG.findAll(raw).map { it.groupValues[1] to it.groupValues[2] }.toList() +
            BARE_TOOL.findAll(speech).map { it.groupValues[1] to it.groupValues[2] }.toList()
        speech = BARE_TOOL.replace(speech, " ")
        // A command name with no settings, read out as words ("/nav.nearby", 8 Dec): never spoken.
        speech = TOOL_NAME.replace(speech, " ")

        val dropped = ArrayList<String>()
        val tools = ArrayList<String>()
        for ((name, args) in candidates) {
            val tag = "<t>$name${args.trimEnd()}</t>"
            if (name in ALLOWED_TOOLS && askedFor(name, userText) && tag !in tools) tools += tag else dropped += name
        }

        // Remove real tags only: a garbled opening tag ("<pune is known…</say>") must not delete the answer.
        speech = Regex("""</?\w*>""").replace(speech, " ").replace("<", " ").replace(">", " ")
        speech = PAGE_REF.replace(speech, " ")
        speech = Regex("""\s+([.,!?])""").replace(Regex("""\s+""").replace(MARKUP.replace(speech, ""), " "), "$1").trim()
        speech = Regex(""",([.!?])""").replace(speech, "$1").trimStart(' ', ',', ';', ':')
        speech = spokenLength(WEB_TALK.replace(speech, "").trim())
        speech = speech.replaceFirstChar { it.uppercase() }
        if (speech.isEmpty() && tools.isEmpty()) speech = "Sorry, I didn't get that. Could you say it again?"
        val say = if (speech.isNotEmpty()) "<say>$speech</say>" else "" // with only a command, the app speaks its own confirmation
        return (tools.take(1).joinToString("") + say) to dropped
    }
}
