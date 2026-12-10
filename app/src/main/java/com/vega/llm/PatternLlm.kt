package com.vega.llm

/**
 * Stand-in for Qwen until the llama.cpp engine lands. It emits the same command format the
 * fine-tuned model will, so the parser, brain and actions run end to end from day 1, and the
 * same sentences become test cases for the real model later.
 */
class PatternLlm : LlmEngine {

    override suspend fun generate(ctxLine: String, userText: String): String {
        val asSaid = read(ctxLine, userText).let(::anySong)
        if (asSaid != ESCALATE) return asSaid
        // Not understood as written: try again with chat spellings made standard ("ac band kro", "thand lg rhi h",
        // 8 Dec: 60 of 97 messy wordings failed offline). Only on a second try, so a dictated message that was
        // understood keeps the driver's own words.
        val fixed = TextNorm.spelling(userText)
        return if (fixed != userText) anySong(read(ctxLine, fixed)) else asSaid
    }

    // "koi achha gaana bajao" searched YouTube for "koi achha" (8 Dec): a song request with no title plays
    // popular songs instead.
    private fun anySong(dsl: String): String {
        val tool = CommandParser.parse(dsl).singleOrNull() as? VegaLine.Tool ?: return dsl
        if (tool.name != "media.search") return dsl
        // "arijit singh ke gaane" -> "arijit singh songs"
        val tidy = tool.arg("query")?.replace(HINDI_SONGS, " songs")?.trim()
        if (tidy != null && tidy != tool.arg("query")) return VegaLine.Tool("media.search", tool.args + ("query" to tidy)).toDsl()
        val words = Regex("[a-z]+").findAll(tool.arg("query").orEmpty().lowercase()).map { it.value }.toList()
        if (words.isEmpty() || !words.all { it in GENERIC_SONG }) return dsl
        return VegaLine.Tool("media.search", tool.args + ("query" to "popular hindi songs")).toDsl()
    }

    private fun read(ctxLine: String, userText: String): String {
        val driver = DRIVER.find(ctxLine)?.groupValues?.get(1) ?: "there"
        val text = MessageWording.rewrite(TextNorm.clean(userText))
        // Without "hey / can you / please / for me" first, so catch-all rules like "call (.+)" don't swallow
        // the filler; then the exact wording ("hey there" is small talk, not "there").
        val stripped = TextNorm.strip(text)
        return stripped.takeIf { it.isNotBlank() && it != text }?.let { understand(it, driver) }
            ?: understand(text, driver)
            ?: sentences(text, driver)
            ?: anotherTitle(ctxLine, stripped.ifBlank { text })
            ?: VegaLine.Escalate.toDsl()
    }

    // Right after "Here's X on YouTube. Which one?", a short reply nothing else understood is another title
    // ("Lamha Lamha"). Chat like "aap kaise ho" is understood first, so it never gets here.
    // A question is never a title: "what tyre pressure should I keep" after a song search went to YouTube (2 Dec).
    private fun anotherTitle(ctxLine: String, text: String): String? {
        if (" pick=media" !in ctxLine || text.split(' ').size > 6 || QUESTION.containsMatchIn(text)) return null
        return t("media.search", "app" to "auto", "query" to text)
    }

    // "it's so hot in here, can you cool down the car": several sentences in one go. Keep the ones
    // understood; a later request for the same control replaces an earlier one.
    private fun sentences(text: String, driver: String): String? {
        val parts = text.split(SENTENCE).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return null
        val lines = parts
            .mapNotNull { understand(TextNorm.strip(it), driver) ?: understand(it, driver) }
            .flatMap { CommandParser.parse(it) }
        if (lines.isEmpty()) return null
        return lines
            .filterIndexed { i, line -> line !is VegaLine.Tool || lines.drop(i + 1).none { it is VegaLine.Tool && it.name == line.name } }
            .joinToString("") { it.toDsl() }
    }

    private fun understand(spoken: String, driver: String): String? {
        // Hindi order: "whatsapp open kariye aur …" → "open whatsapp aur …".
        val text = HINDI_OPEN.matchEntire(spoken)?.let { "open ${it.groupValues[1]}${it.groupValues[2]}" } ?: spoken
        // "open youtube aur hum saath saath hain gaana chalaiye": the title before the Hindi verb.
        HINDI_MEDIA_IN_APP.matchEntire(text)?.let { m ->
            return t("media.search", "app" to mediaApp(m.groupValues[1]), "query" to m.groupValues[2])
        }
        // "open whatsapp aur Rohan ko message karo hello": the rest is a command for that app.
        IN_APP.matchEntire(text)?.let { m ->
            val rest = translate(TextNorm.strip(m.groupValues[2]), driver) ?: translate(m.groupValues[2], driver)
            val tool = rest?.let { CommandParser.parse(it).singleOrNull() as? VegaLine.Tool }
            val app = when (tool?.name) {
                "msg.draft" -> msgApp(m.groupValues[1])
                "media.search" -> mediaApp(m.groupValues[1])
                else -> null
            }
            if (tool != null && app != null && tool.arg("app").let { it == null || it == "auto" }) {
                return VegaLine.Tool(tool.name, tool.args + ("app" to app)).toDsl()
            }
        }
        // "open youtube and play X" is one search, not "open youtube" + "play X".
        MEDIA_IN_APP.matchEntire(text)?.let { m ->
            return t("media.search", "app" to mediaApp(m.groupValues[1]), "query" to m.groupValues[2])
        }
        // "open whatsapp and message rohan I'll be late" is one WhatsApp message, not "open whatsapp" + an SMS.
        MSG_IN_APP.matchEntire(text)?.let { m ->
            return t("msg.draft", "to" to m.groupValues[2], "body" to m.groupValues[3], "app" to msgApp(m.groupValues[1]))
        }
        // "open my window halfway and switch off the AC" → one command per clause,
        // but only when every clause is understood ("play tom and jerry" stays whole).
        val clauses = text.split(AND)
        if (clauses.size > 1) {
            val each = clauses.map { clause ->
                val c = clause.trim()
                translate(TextNorm.strip(c), driver) ?: translate(c, driver)
            }
            if (each.all { it != null }) return each.joinToString("")
        }
        return translate(text, driver)
    }

    private fun translate(text: String, driver: String): String? {
        HinglishRules.match(text)?.let { return it }
        // Controls in any wording ("sound kam karo", "make the fan faster"), before the catch-all rules below
        // could read them as an app, a song or a name.
        CarIntents.match(text)?.let { return it }
        for (rule in RULES) {
            val m = rule.regex.matchEntire(text) ?: continue
            rule.build(m.groupValues, driver)?.let { return it }
        }
        return null
    }

    private class Rule(pattern: String, val build: (g: List<String>, driver: String) -> String?) {
        val regex = Regex(pattern, RegexOption.IGNORE_CASE)
    }

    private companion object {
        val ESCALATE = VegaLine.Escalate.toDsl()
        val HINDI_SONGS = Regex("""\s+(?:ke|ka|ki)\s+(?:gaane|gane|gaana|gana|songs?)$""", RegexOption.IGNORE_CASE)
        val GENERIC_SONG = setOf("koi", "kuch", "achha", "accha", "acha", "achchha", "sa", "si", "badhiya", "mast", "nice", "good",
            "some", "any", "a", "the", "music", "gaana", "gaane", "gana", "gane", "song", "songs", "ek", "something", "great")
        val CAR_PART = Regex("""\b(?:windows?|khidki\w*|sheesh\w*|doors?|darwaz\w*|bonnet|hood|boot|trunk|dikki|sunroof|roof|ac|fan|lights?|tank|fuel\s+lid|glove\s*box)\b""", RegexOption.IGNORE_CASE)
        val NOT_A_NAME = Regex("""^(?:rakh|rakho|kaat|kato|band|khatam|cut|end|off|disconnect|karo|kar|do|dijiye)\b""", RegexOption.IGNORE_CASE)
        val DRIVER = Regex("""drv=(\S+)""")
        // Questions, in English and Hinglish: never a song title or other free text.
        val QUESTION = Regex(
            """^(?:what|what's|whats|which|how|why|when|where|who|whom|whose|is|are|was|were|do|does|did|can|could|should|shall|will|would|""" +
                """kya|kaise|kaisa|kaisi|kitna|kitni|kitne|kab|kahan|kyun|kyon|kaun|kaunsa|kaunsi)\b|\?$|\b(?:kya|kaise|kitna|kitni)\s+(?:hai|hain|karu|karun|karein)\b""",
            RegexOption.IGNORE_CASE,
        )
        val SENTENCE = Regex("""\s*[,;.!?]\s*|\s+also\s+""", RegexOption.IGNORE_CASE)
        // "aur" / "phir": Hindi "and" / "then" ("open spotify aur play Sahib").
        val AND = Regex("""\s+(?:and|aur|or\s+phir|phir)\s+(?:then\s+|phir\s+)?""", RegexOption.IGNORE_CASE)
        val PERCENT = Regex("""(\d{1,3})\s*(?:%|percent|per cent)?""")

        const val POS = """(driver|passenger|rear left|rear right|back left|back right|front|rear|back|all|left|right)"""
        const val AC = """(?:the\s+)?(?:ac|a\.c\.?|air\s*con(?:ditioner|ditioning)?|climate)"""
        const val GO = """(?:(?:i\s+am\s+|i'?m\s+|we\s+are\s+)?(?:heading|going|driving)|take (?:me|us)|navigate(?:\s+me)?|drive (?:me|us)|drive|go|head|directions|route|get me|let'?s go|start (?:the\s+)?navigation|navigation|how (?:do i|can i|to) (?:get|go)|show me the (?:way|route)|guide me)"""
        // Places people ask for by kind: "I need a petrol pump".
        const val POI = """(petrol pump|petrol station|gas station|fuel station|cng (?:pump|station)|charging station|ev charger|atm|hospital|pharmacy|medical store|chemist|restaurant|hotel|dhaba|toilet|washroom|restroom|parking|mechanic|garage|tyre shop|puncture shop|police station|cafe|coffee shop|tea stall)s?"""
        // The Hindi recognizer spells YouTube as "Yutub" and similar.
        const val MEDIA_APP = """(youtube|you tube|yutub|yutube|you tub|yu tube|spotify|spotifi)"""
        const val PLAY = """(?:play|search(?:\s+for)?|find|put on|listen to|hear|stream|watch)(?:\s+me)?"""
        // "the song …", "a video of …" in front of the title.
        const val SONG = """(?:(?:the\s+|a\s+)?(?:song|songs|video|videos|track|music)\s+(?:called\s+|of\s+|named\s+)?)?"""
        const val HINDI_PLAY = """(?:chalao|chala do|chalaiye|chala dijiye|bajao|baja do|bajaiye|lagao|laga do|laga dijiye|play karo|play kar do|play kariye|play kijiye|play karein|play kar dijiye|sunao|sunaiye)"""
        const val MSG_APP = """(whatsapp|whats app|telegram|instagram|insta|sms|text messages?|messages)"""
        const val MSG_VERB = """(?:send\s+(?:an?\s+)?(?:message|msg|text)\s+to|message|msg|text|send|tell|write to|ping)"""
        const val SAYING = """(?:\s+(?:that|saying|say))?[,:]?"""
        val MSG_IN_APP = Regex("""(?:open|launch|start|go to|on|in|use|using)\s+$MSG_APP\s+(?:(?:and|aur)\s+)?(?:(?:then|phir)\s+)?$MSG_VERB\s+(?!me\b)(\w+)$SAYING(?:\s+(.+))?""", RegexOption.IGNORE_CASE)
        // Only for apps: "khidki khol do" is the window, not an app called khidki.
        const val APP_NAME = """(whatsapp|whats app|telegram|instagram|insta|youtube|you tube|yutub|yutube|spotify|spotifi|maps|google maps|snapchat|uber|ola|rapido|chrome|gmail|camera|settings)"""
        val HINDI_OPEN = Regex("""$APP_NAME\s+(?:open|khol|kholo|kholiye|khol\s+do|khol\s+dijiye)\s*(?:karo|kar\s+do|kariye|kijiye|karein|kar\s+dijiye)?(\s+(?:and|aur|phir)\s+.+)?""", RegexOption.IGNORE_CASE)
        val HINDI_MEDIA_IN_APP = Regex("""(?:open|launch|start|go to|on|in)\s+$MEDIA_APP\s+(?:and|aur|phir)\s+(?:phir\s+)?(.+?)(?:\s+(?:gaana|gana|song|video))?\s+$HINDI_PLAY""", RegexOption.IGNORE_CASE)
        val IN_APP = Regex("""(?:open|launch|start)\s+(whatsapp|whats app|telegram|instagram|insta|youtube|you tube|yutub|spotify)\s+(?:and|aur|phir)\s+(?:then\s+|phir\s+)?(.+)""", RegexOption.IGNORE_CASE)
        val MEDIA_IN_APP = Regex("""(?:open|launch|start|go to|on|in)\s+$MEDIA_APP\s+(?:(?:and|aur)\s+)?(?:(?:then|phir)\s+)?$PLAY\s+$SONG(.+)""", RegexOption.IGNORE_CASE)

        // "Leela hospital today so can you navigate me to that" → "Leela hospital".
        private val DEST_TAIL = Regex("""\s+(?:today|tomorrow|now|right now|please|so|and then|because|as soon as|can you|could you|it is|it's)\b.*$""", RegexOption.IGNORE_CASE)

        fun place(raw: String): String? = raw.replace(DEST_TAIL, "").trim().trimEnd('.', ',', '?').takeIf { it.isNotBlank() }

        // A stop on the way (1 Dec phone test): "Hinjewadi metro station and also I just stop near Wakad",
        // "Hinjewadi metro station via Wakad", "... and make a stop at Wakad".
        private val VIA = Regex(
            // A clear break before "stop" (comma, "and", "I …", "make a …"), so "the bus stop near Wakad" stays one place.
            """(.+?)(?:\s*,\s*|\s+and\s+|\s+(?=(?:also|i|just|make|take|with|stopping|add|adding)\s))(?:also\s+)?(?:i\s+)?(?:just\s+|also\s+)?""" +
                """(?:(?:want|need|have|would like)\s+to\s+|wanna\s+|will\s+|'ll\s+)?(?:make\s+a\s+|take\s+a\s+|with\s+a\s+|add(?:ing)?\s+a\s+)?""" +
                """(?:stop|halt|stopping|stopover)\s+(?:near|at|by|in|on)\s+(?:the\s+)?(.+)|(.+?)\s+(?:via|by way of)\s+(?:the\s+)?(.+)""",
            RegexOption.IGNORE_CASE,
        )

        /** nav.to for a spoken destination, with "via" when the driver asks for a stop on the way. */
        fun navTo(raw: String): String? {
            val m = VIA.matchEntire(raw.trim())
            if (m != null) {
                val g = m.groupValues
                val dest = place(g[1].ifEmpty { g[3] })
                val via = place(g[2].ifEmpty { g[4] })
                if (dest != null && via != null) return t("nav.to", "dest" to dest, "via" to via)
            }
            return place(raw)?.let { t("nav.to", "dest" to it) }
        }

        fun t(name: String, vararg args: Pair<String, Any?>): String =
            VegaLine.Tool(name, args.mapNotNull { (k, v) -> v?.toString()?.takeIf { it.isNotBlank() }?.let { k to it } }.toMap()).toDsl()

        fun say(text: String) = VegaLine.Say(text).toDsl()

        fun window(posRaw: String, noun: String, amountRaw: String, opening: Boolean): String? {
            val pos = when (posRaw.lowercase()) {
                "" -> if (noun.lowercase() == "windows") "all" else "driver"
                "rear left", "back left" -> "rear_left"
                "rear right", "back right" -> "rear_right"
                "back" -> "rear"
                // India: the driver sits on the right, so the left window is the passenger's (8 Dec: "open the
                // left window" opened an app called "left window").
                "left" -> "passenger"
                "right" -> "driver"
                else -> posRaw.lowercase()
            }
            val amount = amountRaw.lowercase().removePrefix("to ").trim()
            val pct = when (amount) {
                "", "fully", "completely", "all the way", "full" -> if (opening) 100 else 0
                "halfway", "half way", "half", "half open" -> 50
                "a bit", "a little", "a little bit", "slightly" ->
                    return t("win.adjust", "pos" to pos, "delta" to if (opening) 20 else -20)
                else -> PERCENT.matchEntire(amount)?.groupValues?.get(1)?.toInt() ?: return null
            }
            return t("win.set", "pos" to pos, "pct" to pct)
        }

        fun mediaApp(name: String) = if (name.lowercase().startsWith("spot")) "spotify" else "youtube"
        // Only an app the driver named. Plain "message / text / tell rohan …" leaves it open, and Gem AI asks.
        fun msgApp(word: String): String? = word.lowercase().let {
            when {
                it.startsWith("whats") -> "whatsapp"
                it == "telegram" -> "telegram"
                it.startsWith("insta") -> "instagram"
                it == "sms" || it == "messages" || it.startsWith("text message") -> "sms"
                else -> null
            }
        }

        // Order matters: specific patterns first, "open <anything>" near the end.
        val RULES = listOf(
            // Small talk
            Rule("""how\s+are\s+you(?:\s+doing)?(?:\s+today)?""") { _, d -> say("I'm great, $d! Where are we heading?") },
            Rule("""(?:hi|hello|hey|namaste)(?:\s+(?:there|gem|vega))?""") { _, d -> say("Hi $d! How can I help?") },
            Rule("""who\s+are\s+you|what(?:'s|\s+is)\s+your\s+name""") { _, _ -> say("I'm Gem, your driving assistant.") },
            Rule("""good\s+(morning|afternoon|evening|night)""") { g, d -> say("Good ${g[1].lowercase()}, $d!") },
            Rule("""tell\s+me\s+(?:a|another|one\s+more)\s+joke""") { _, _ -> say("Why did the car get a puncture? There was a fork in the road!") },
            Rule("""(?:ek\s+|koi\s+)?(?:joke|chutkula|chutkule)\s+(?:sunao|suna\s+do|sunaiye|bolo|batao)""") { _, _ -> say("Gaadi ka tyre puncture kyun hua? Kyunki raste mein kaanta tha!") },
            Rule("""(?:ok(?:ay)?\s+)?(?:thank\s+you|thanks)(?:\s+(?:so\s+much|a\s+lot|very\s+much))?(?:\s+(?:gem|vega))?""") { _, _ -> say("You're welcome!") },

            // Car (simulated until the CAN-box SDK)
            Rule("""(?:open|lower|roll down|put down)\s+(?:the\s+|my\s+)?(?:$POS\s+)?(?:the\s+)?(?:side\s+)?(windows?)(?:\s+(.+))?""") { g, _ -> window(g[1], g[2], g[3], opening = true) },
            Rule("""(?:close|raise|roll up|put up|shut)\s+(?:the\s+|my\s+)?(?:$POS\s+)?(?:the\s+)?(?:side\s+)?(windows?)(?:\s+(.+))?""") { g, _ -> window(g[1], g[2], g[3], opening = false) },
            Rule("""(?:turn|switch|put|start)\s+(on|off)\s+$AC""") { g, _ -> t("hvac.power", "on" to g[1].equals("on", true)) },
            Rule("""(?:turn|switch|put)\s+$AC\s+(on|off)""") { g, _ -> t("hvac.power", "on" to g[1].equals("on", true)) },
            Rule("""$AC\s+(on|off)\s+(?:karo|kar do)""") { g, _ -> t("hvac.power", "on" to g[1].equals("on", true)) },
            Rule("""(?:make\s+it|make\s+the\s+car|cool\s+(?:it|the\s+car))\s+(?:a\s+bit\s+|a\s+little\s+|little\s+)?(?:cooler|colder|down)|cool\s+down(?:\s+the\s+car)?""") { _, _ -> t("hvac.temp", "delta" to -2) },
            Rule("""(?:make\s+it|make\s+the\s+car|warm\s+(?:it|the\s+car))\s+(?:a\s+bit\s+|a\s+little\s+|little\s+)?(?:warmer|hotter|up)|warm\s+up(?:\s+the\s+car)?""") { _, _ -> t("hvac.temp", "delta" to 2) },
            Rule("""(?:set\s+)?(?:the\s+)?(?:ac|temperature|temp)(?:\s+temperature)?\s+(?:to\s+)?(\d{2})(?:\s*(?:degrees?|°)(?:\s*c(?:elsius)?)?)?""") { g, _ -> t("hvac.temp", "val" to g[1]) },
            Rule("""(?:it'?s(?:\s+getting)?|it is(?:\s+getting)?|i'?m(?:\s+feeling)?|i am(?:\s+feeling)?|i feel|feeling|getting)\s+(?:very\s+|too\s+|so\s+|really\s+|a bit\s+|quite\s+|bahut\s+)?(?:hot|warm|stuffy|garam)(?:\s+in here)?(?:\s+(?:here|inside|in the car))?|(?:bahut\s+)?garmi\s+(?:hai|ho rahi hai|lag rahi hai)""") { _, _ -> t("hvac.temp", "val" to 22) },
            Rule("""(?:it'?s(?:\s+getting)?|it is(?:\s+getting)?|i'?m(?:\s+feeling)?|i am(?:\s+feeling)?|i feel|feeling|getting)\s+(?:very\s+|too\s+|so\s+|really\s+|a bit\s+|quite\s+|bahut\s+)?(?:cold|chilly|freezing|thanda)(?:\s+in here)?(?:\s+(?:here|inside|in the car))?|(?:bahut\s+)?thand\s+(?:hai|ho rahi hai|lag rahi hai)""") { _, _ -> t("hvac.temp", "val" to 26) },
            Rule("""(?:increase|raise|turn up)\s+(?:the\s+)?fan(?:\s+speed)?|fan\s+up""") { _, _ -> t("hvac.fan", "dir" to "up") },
            Rule("""(?:decrease|lower|reduce|turn down)\s+(?:the\s+)?fan(?:\s+speed)?|fan\s+down""") { _, _ -> t("hvac.fan", "dir" to "down") },
            Rule("""(?:set\s+)?(?:the\s+)?fan(?:\s+speed)?\s+(?:to\s+)?([0-5])""") { g, _ -> t("hvac.fan", "level" to g[1]) },
            Rule("""(?:set|change|make|turn)?\s*(?:the\s+)?(?:ambient|mood|cabin|interior)\s+(?:light(?:s|ing)?\s+)?(?:colou?r\s+)?(?:to\s+)?([a-z]+)""") { g, _ -> t("light.ambient", "color" to g[1].lowercase()) },
            // "change light colour to blue" (8 Dec): only with a colour, so "turn the lights on" stays the headlights' question.
            Rule("""(?:set|change|make|turn)\s+(?:the\s+)?(?:light|lights)\s+(?:colou?r\s+)?(?:to\s+)?(red|blue|green|white|yellow|orange|purple|pink|violet)""") { g, _ -> t("light.ambient", "color" to g[1].lowercase()) },

            // System
            Rule("""(?:open\s+|show\s+|go to\s+)?(?:the\s+)?(wi-?fi|bluetooth|display|sound|hotspot)(?:\s+settings?)?(?:\s+page)?""") { g, _ -> t("set.page", "page" to g[1].lowercase().replace("-", "")) },
            Rule("""(?:set\s+|change\s+)?(?:the\s+)?volume\s+(?:to\s+)?(\d{1,3})\s*(?:%|percent)?""") { g, _ -> t("volume.set", "level" to g[1]) },
            Rule("""(?:set\s+|change\s+)?(?:the\s+)?brightness\s+(?:to\s+)?(\d{1,3})\s*(?:%|percent)?""") { g, _ -> t("set.brightness", "level" to g[1]) },
            Rule("""(?:increase|raise|turn up)\s+(?:the\s+)?brightness|brightness\s+up""") { _, _ -> t("set.brightness", "dir" to "up") },
            Rule("""(?:decrease|lower|reduce|turn down|dim)\s+(?:the\s+)?(?:brightness|screen)|brightness\s+down""") { _, _ -> t("set.brightness", "dir" to "down") },

            // Media
            Rule("""(?:$PLAY|show(?:\s+me)?)\s+$SONG(.+?)\s+(?:on|in|from|using|via)\s+$MEDIA_APP""") { g, _ -> t("media.search", "app" to mediaApp(g[2]), "query" to g[1]) },
            Rule("""$PLAY\s+(?:on|in)\s+$MEDIA_APP\s+$SONG(.+)""") { g, _ -> t("media.search", "app" to mediaApp(g[1]), "query" to g[2]) },
            Rule("""(?:search|look up|find)\s+$MEDIA_APP\s+for\s+(.+)""") { g, _ -> t("media.search", "app" to mediaApp(g[1]), "query" to g[2]) },
            Rule("""$MEDIA_APP\s+(?:pe|par|par se|mein)\s+(.+?)\s+$HINDI_PLAY""") { g, _ -> t("media.search", "app" to mediaApp(g[1]), "query" to g[2]) },
            Rule("""(.+?)\s+$MEDIA_APP\s+(?:pe|par|mein)\s+$HINDI_PLAY""") { g, _ -> t("media.search", "app" to mediaApp(g[2]), "query" to g[1]) },
            Rule("""(?:play|put on|listen to|hear|stream)(?:\s+me)?\s+(?:some\s+)?$SONG(.+)""") { g, _ -> t("media.search", "app" to "auto", "query" to g[1]) },
            // "ek chutkula sunao" is a request for a joke, not a song.
            Rule("""(.+?)\s+$HINDI_PLAY\s+$MEDIA_APP\s+(?:pe|par|pr|mein)""") { g, _ -> t("media.search", "app" to mediaApp(g[2]), "query" to g[1]) },
            // "Le Hum Aapke Hain Kaun on YouTube": "play" misheard, but "<title> on YouTube" is clear enough.
            Rule("""(?:play|le|plays|pay)\s+(.+?)\s+(?:on|in)\s+$MEDIA_APP""") { g, _ -> t("media.search", "app" to mediaApp(g[2]), "query" to g[1]) },
            // Not "aaj ki khabar sunao": news is for the online assistant, not a song search.
            Rule("""(?!.*\b(?:joke|chutkula|chutkule|kahani|story|shayari|kavita|khabar|khabre\w*|news|samachar|headlines?)\b)(.+?)(?:\s+(?:gaana|gana|song|wala gaana))?\s+$HINDI_PLAY""") { g, _ -> t("media.search", "app" to "auto", "query" to g[1]) },

            // Navigation
            Rule("""$GO\s+(?:back\s+)?(?:to\s+)?(?:my\s+|the\s+)?(home|office|work)""") { g, _ -> t("nav.saved", "name" to g[1].lowercase().let { if (it == "work") "office" else it }) },
            Rule("""$GO\s+(?:to|towards?|till|until|upto|up to)\s+(?:the\s+)?(.+)""") { g, _ -> navTo(g[1]) },
            Rule("""navigate\s+(.+)""") { g, _ -> t("nav.to", "dest" to g[1]) },
            Rule("""(?:find|faind|show(?:\s+me)?|search(?:\s+for)?|where(?:'s|\s+is)|locate)\s+(?:the\s+|a\s+|an\s+|me\s+|mein\s+)?(?:nearest|nearby|near by|nearbi|closest)\s+(.+)""") { g, _ -> t("nav.nearby", "what" to g[1]) },
            Rule("""(?:nearest|closest)\s+(.+)""") { g, _ -> t("nav.nearby", "what" to g[1]) },
            Rule("""(?:i|we)\s+(?:need|want)\s+(?:to\s+find\s+)?(?:a|an|some|the)\s+$POI""") { g, _ -> t("nav.nearby", "what" to g[1]) },
            // "nearby restaurants", "find me a nearby hospital"
            Rule("""(?:find\s+|show\s+|search\s+)?(?:me\s+)?(?:a\s+|an\s+|some\s+|the\s+)?(?:nearby|near by|nearbi)\s+(.+)""") { g, _ -> t("nav.nearby", "what" to g[1]) },
            // "can you check if there is a traffic near Hinjewadi road", "how is the traffic on the way to office"
            Rule(""".*\btraffic\b.*?\b(?:near|on|at|in|around|towards?|to)\s+(?:the\s+)?(.+)""") { g, _ -> t("nav.traffic", "place" to place(g[1])) },
            Rule(""".*\btraffic\b.*""") { _, _ -> t("nav.traffic") },
            Rule("""(?:find\s+|show\s+me\s+|search\s+for\s+)?(?:a\s+|an\s+|some\s+)?(.+?)\s+(?:near me|nearby|around here|close by)""") { g, _ -> t("nav.nearby", "what" to g[1]) },

            // Calls
            Rule("""(?:call|dial|phone)\s+([+\d][\d\s-]{5,})""") { g, _ -> t("call.dial", "number" to g[1].filter { it.isDigit() || it == '+' }) },
            Rule("""(?:make|place|start)\s+an?\s+(?:phone\s+|voice\s+)?call\s+to\s+(.+)""") { g, _ -> t("call.place", "to" to g[1]) },
            Rule("""give\s+(.+?)\s+an?\s+(?:call|ring)""") { g, _ -> t("call.place", "to" to g[1]) },
            Rule("""(.+?)\s+ko\s+(?:call|phone)\s+(?:karo|kar do|kariye|kijiye|karein|kar dijiye|lagao|laga do|lagaiye|karna hai|karni hai|lagana hai)""") { g, _ -> t("call.place", "to" to g[1]) },
            // Never a verb as a name: "phone rakh do" (hang up) once tried to call "rakh do" (8 Dec).
            Rule("""(?:call|phone|ring|dial)\s+(?:up\s+|to\s+)?(.+?)(?:\s+(?:now|please))?""") { g, _ ->
                g[1].takeUnless { NOT_A_NAME.containsMatchIn(it) }?.let { t("call.place", "to" to it) }
            },

            // Messages
            // "message rohan on whatsapp I'll be late": the app goes to the channel, not into the message.
            Rule("""(?:send\s+)?(?:an?\s+)?(?:message|msg|text|sms)\s+(?:to\s+)?(\w+(?:\s+\w+){0,2}?)\s+(?:on|via|in|using|through|over)\s+$MSG_APP$SAYING\s+(.+)""") { g, _ -> t("msg.draft", "to" to g[1], "body" to g[3], "app" to msgApp(g[2])) },
            Rule("""send\s+(\w+(?:\s+\w+){0,2}?)\s+an?\s+(?:message|msg|text)\s+(?:on|via|in|using|through|over)\s+$MSG_APP$SAYING\s+(.+)""") { g, _ -> t("msg.draft", "to" to g[1], "body" to g[3], "app" to msgApp(g[2])) },
            Rule("""(?:send\s+)?(?:an?\s+)?(?:message|msg|text)\s+(?:to\s+)?(\w+(?:\s+\w+){0,2}?)\s+(?:on|via|in|using|through|over)\s+$MSG_APP""") { g, _ -> t("msg.draft", "to" to g[1], "app" to msgApp(g[2])) },
            // (?!to\b): "send a message to Yash" is to Yash, not to "to" with the message "Yash".
            Rule("""(?:send\s+)?(?:an?\s+)?(sms|text|message|msg|whatsapp|telegram|instagram|insta)(?:\s+message)?\s+(?:to\s+)?(?!to\b)(\w+),?(?:\s+(?:that|saying|say))?[,:]?\s+(.+)""") { g, _ -> t("msg.draft", "to" to g[2], "body" to g[3], "app" to msgApp(g[1])) },
            Rule("""send\s+(\w+)\s+an?\s+(sms|text|message|whatsapp|telegram|instagram|insta)(?:\s+message)?(?:\s+(?:that|saying))?\s+(.+)""") { g, _ -> t("msg.draft", "to" to g[1], "body" to g[3], "app" to msgApp(g[2])) },
            Rule("""send\s+(\w+)\s+an?\s+(sms|text|message|whatsapp|telegram|instagram|insta)(?:\s+message)?""") { g, _ -> t("msg.draft", "to" to g[1], "app" to msgApp(g[2])) },
            Rule("""tell\s+(?!me\b)(\w+),?\s+(?:that\s+)?(.+)""") { g, _ -> t("msg.draft", "to" to g[1], "body" to g[2]) },
            Rule("""(?:send\s+)?(?:an?\s+)?(sms|text|message|whatsapp|telegram|instagram|insta)(?:\s+message)?\s+(?:to\s+)?(\w+)""") { g, _ -> t("msg.draft", "to" to g[2], "app" to msgApp(g[1])) },
            Rule("""read\s+(?:out\s+)?(?:my\s+)?(?:last\s+|new\s+|latest\s+)?(?:messages?|texts?|sms)""") { _, _ -> t("msg.read") },
            Rule("""(?:mere\s+|my\s+)?(?:naye\s+|new\s+)?(?:messages?|msg|sms)\s+(?:padho|padh\s+do|padhiye|padh\s+ke\s+sunao|sunao|suna\s+do|read\s+karo)""") { _, _ -> t("msg.read") },

            // Apps
            // "Spotify band karo": close the app (music itself is "gaana band karo").
            Rule("""$APP_NAME\s+(?:band|close)\s+(?:karo|kar do|kijiye|kariye|kar dijiye)""") { g, _ -> t("app.close", "name" to g[1]) },
            // A car part is never an app: "open the left window" once opened an app called "left window" (8 Dec).
            Rule("""(?:open|launch|start)\s+(?:the\s+)?(.+?)(?:\s+app)?""") { g, _ ->
                g[1].takeUnless { CAR_PART.containsMatchIn(it) }?.let { t("app.open", "name" to it) }
            },
            Rule("""(?:close|exit|quit)\s+(?:the\s+)?(.+?)(?:\s+app)?""") { g, _ -> t("app.close", "name" to g[1]) },

            // "Kesariya on Spotify": a title and the app, no verb.
            Rule("""(?!(?:open|launch|start|close)\b)(.+?)\s+(?:on|in)\s+$MEDIA_APP""") { g, _ -> t("media.search", "app" to mediaApp(g[2]), "query" to g[1]) },

            // Online: the app asks Open-Meteo itself.
            Rule("""(?!.*\b(?:ac|a\.c)\b).*\b(?:weather|vedar|wedar|vether|wether|raining|rain today|will it rain|forecast)\b.*""") { g, _ -> WeatherAsk.tool(g[0]) },
        )
    }
}
