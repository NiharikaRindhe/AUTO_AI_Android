package com.vega.llm

/**
 * Car and phone controls in any wording or word order, English or Hinglish: "could you make the fan a bit faster",
 * "sound kam karo", "AC ko chalu karo", "phone uthao", "how much fuel do we have".
 *
 * It finds what the driver is talking about (AC, temperature, fan, volume, screen, music, a call, fuel…) and what
 * to do with it (on, off, up, down, a number). It answers only when it knows every word, so song titles, places
 * and names still go to their own rules. 4 Dec 2026: 95 of 399 everyday wordings were not understood offline, and
 * some did the wrong thing ("start AC" opened an app called AC, "phone uthao" called "uthao").
 */
object CarIntents {
    private enum class D { AC, TEMP, FAN, VOLUME, BRIGHT, MUSIC, CALL, NAV, FUEL, RANGE, DOORS }

    private val DOMAIN = buildMap {
        fun put(d: D, vararg w: String) = w.forEach { put(it, d) }
        put(D.AC, "ac", "aircon")
        put(D.TEMP, "temperature", "temp", "tapmaan", "degree", "degrees", "celsius")
        put(D.FAN, "fan", "blower", "air", "airflow")
        put(D.VOLUME, "volume", "sound", "awaaz", "awaz", "aawaz", "aawaaz")
        put(D.BRIGHT, "brightness", "screen")
        put(D.MUSIC, "music", "song", "songs", "gaana", "gana", "gaane", "track")
        put(D.CALL, "call", "phone")
        put(D.NAV, "navigation", "navigating")
        put(D.FUEL, "fuel", "petrol", "diesel", "tank")
        put(D.RANGE, "range", "kilometres", "kilometers", "km", "kms")
        put(D.DOORS, "door", "doors", "darwaza", "darwaze", "darwaaza", "darwaaze")
    }

    private val ON = setOf("on", "start", "chalu", "chalao", "chala", "chalaiye", "laga", "lagao", "lagaiye", "need", "chahiye")
    private val OFF = setOf("off", "band", "bandh", "stop", "shut", "kill", "roko", "rok", "cancel")
    private val UP = setOf("up", "increase", "raise", "higher", "high", "more", "badhao", "badha", "badhaiye", "tez", "faster", "fast",
        "louder", "brighter", "bright", "zyada", "jyada", "boost")
    private val DOWN = setOf("down", "decrease", "reduce", "lower", "less", "kam", "ghatao", "ghata", "slower", "slow", "dheema",
        "dheere", "dheemi", "dheeme", "quieter", "quiet", "softer", "darker", "dark", "dim", "low")
    private val MUTE = setOf("mute", "silent", "silence")
    private val MAX = setOf("max", "maximum", "full")
    private val NEXT = setOf("next", "skip", "agla", "agle", "change", "badlo", "badal")
    private val PREV = setOf("previous", "prev", "last", "pichla", "pichle", "back")
    private val PLAY = setOf("play", "resume", "continue", "again", "chalu", "chalao", "start", "bajao")
    private val PAUSE = setOf("pause", "stop", "roko", "rok", "band", "off")
    private val ANSWER = setOf("answer", "pick", "uthao", "utha", "uthaiye", "receive", "accept")
    private val END = setOf("end", "hang", "kaat", "kat", "cut", "disconnect", "khatam")
    private val REJECT = setOf("reject", "decline")
    private val ASK = setOf("check", "how", "much", "many", "kitna", "kitni", "kitne", "status", "level", "left", "bacha", "bachi", "full",
        "closed", "open", "locked", "khula", "khule", "far", "is", "are", "kya")
    private val NOT = setOf("not", "dont", "nahi", "nahin", "mat", "no")

    // Words that carry no meaning here: "could you please make the AC a bit …", "AC ko … kar dijiye".
    private val FILLER = setOf(
        "the", "a", "an", "my", "it", "its", "this", "that", "please", "pls", "can", "could", "would", "will", "you", "u", "i",
        "me", "we", "us", "to", "for", "of", "at", "in", "be", "set", "make", "turn", "switch", "put", "keep", "do", "does",
        "just", "bit", "little", "thoda", "thodi", "sa", "si", "zara", "now", "right", "ji", "na", "ko", "ki", "ka", "ke", "karo",
        "kar", "kariye", "kijiye", "dijiye", "karein", "karna", "kardo", "de", "hai", "hain", "ok", "okay", "hey", "gem", "want",
        "some", "mera", "meri", "mere", "side", "also", "too", "very", "so", "lot", "speed", "pe", "par", "pr", "mein", "me",
        "rakho", "rakh", "rakhiye", "lo", "le", "go", "drive", "can", "have", "got", "we", "one", "all", "with", "sakte", "sakti",
        "chal", "and", "bhi", "ab", "abhi", "up", "percent", "per", "cent", "again", "hear", "loud", "what", "whats",
        "phir", "fir", "se", "dobara", "wapas", "koi", "kuch",
        // 8 Dec: "it's boiling in the car", "mujhe thand lag rahi hai", "i am feeling a bit cold"
        "here", "car", "gaadi", "gadi", "lag", "lagi", "laga", "rahi", "raha", "rahe", "ho", "feel", "feeling", "am",
        "bahut", "yaar", "mujhe", "brr", "uff", "oof", "ugh", "really", "today", "aaj", "andar", "gayi", "gaya", "wala",
        "wali", "wale", "kitni", "aur", "more", "inside", "cabin",
    )
    // How the driver feels: warmer for cold, cooler for hot. "thanda/thandi karo" is "make it cool", but
    // "thandi lag rahi" is "I feel cold"; "garam karo" is "make it warm", "garmi" is heat.
    private val FEEL_COLD = setOf("cold", "chilly", "freezing", "thand", "shivering")
    private val FEEL_HOT = setOf("hot", "sweating", "boiling", "garmi", "thanda", "thandi", "humid", "stuffy")
    // "set temp twenty", "AC bais par karo"
    private val NUMBER_WORDS = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "sixteen" to 16, "seventeen" to 17,
        "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30, "sola" to 16, "satra" to 17, "athara" to 18,
        "atharah" to 18, "unees" to 19, "bees" to 20, "ikkis" to 21, "bais" to 22, "baees" to 22, "teis" to 23,
        "tees" to 30, "chaubis" to 24, "chaubees" to 24, "pachis" to 25, "pachees" to 25, "chhabbis" to 26,
        "chabbis" to 26, "sattais" to 27, "atthais" to 28,
    )
    private val TENS_UNITS = Regex("""\b(twenty|thirty)[\s-]+(one|two|three|four|five|six|seven|eight|nine)\b""")
    private val UNITS = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9)
    private val WORD = Regex("""[a-z0-9]+""")
    private val NUMBER = Regex("""\d{1,3}""")
    private val PHRASES = listOf(
        Regex("""\bair[\s-]*con(?:ditioner|ditioning)?\b|\ba\.?\s?c\.?(?=\s|$)""") to "ac",
        Regex("""\b(?:don'?t|do not)\b""") to "dont",
        Regex("""\bper\s*cent\b|%""") to " percent",
        Regex("""['’]""") to "",
    )

    fun match(text: String): String? {
        var s = text.lowercase()
        for ((r, to) in PHRASES) s = r.replace(s, to)
        s = TENS_UNITS.replace(s) { m -> ((if (m.groupValues[1] == "twenty") 20 else 30) + UNITS.getValue(m.groupValues[2])).toString() }
        val words = WORD.findAll(s).map { it.value }.map { w -> NUMBER_WORDS[w]?.toString() ?: w }.toList()
        if (words.isEmpty() || words.size > 12) return null
        val vocab = DOMAIN.keys + ON + OFF + UP + DOWN + MUTE + MAX + NEXT + PREV + PLAY + PAUSE + ANSWER + END + REJECT + ASK + NOT + FILLER +
            FEEL_COLD + FEEL_HOT + "garam" + "unmute" + "cooler" + "warmer"
        if (words.any { it !in vocab && !NUMBER.matches(it) }) return null

        val has = { set: Set<String> -> words.any { it in set } }
        val domains = words.mapNotNull { DOMAIN[it] }.toSet()
        val number = words.firstOrNull { NUMBER.matches(it) }?.toInt()
        val negated = has(NOT)
        val question = words.first() in setOf("is", "are", "how", "what", "whats", "kya", "kitna", "kitni") || words.last() == "kya" || text.trim().endsWith("?")

        // "gaadi garam ho rahi hai" may be the engine overheating: never the AC (the manual's safety answer).
        // "gaadi andar se garam hai" is the cabin.
        if ("garam" in words && words.any { it in setOf("gaadi", "gadi", "car") } && words.none { it in setOf("andar", "inside", "cabin") } &&
            words.none { it in setOf("karo", "kar", "kardo", "kijiye", "kariye", "dijiye") }) return null
        // "too cold", "it's boiling in the car", "AC thoda kam karo, thand lag rahi": how it feels decides.
        // "garam karo" asks for warmth; "garam ho gayi" says it is hot.
        val makeWarm = "garam" in words && words.any { it in setOf("karo", "kar", "kardo", "kijiye", "kariye", "dijiye") }
        val feelsCold = has(FEEL_COLD) || makeWarm || (("thanda" in words || "thandi" in words) && ("lag" in words || "lagi" in words))
        val feelsHot = !feelsCold && (has(FEEL_HOT) || "garam" in words)
        if ((feelsCold || feelsHot) && !negated && (domains - setOf(D.AC, D.TEMP, D.FAN)).isEmpty() && words.firstOrNull { NUMBER.matches(it) } == null) {
            // "thoda aur garam karo", "a bit more": one step from where it is.
            if ("aur" in words || "more" in words) return t("hvac.temp", "delta" to if (feelsCold) 2 else -2)
            return t("hvac.temp", "val" to if (feelsCold) 26 else 22)
        }

        if (D.NAV in domains) return if (domains.size == 1 && (has(OFF) || has(END))) t("nav.stop") else null
        // A call: "phone uthao", "call kaat do", "hang up"
        if (D.CALL in domains || (domains.isEmpty() && words.size <= 3 && (has(END) || has(ANSWER) || has(REJECT)))) {
            if (domains.size > 1) return null
            return when {
                has(REJECT) -> t("call.reject")
                has(END) || (D.CALL in domains && has(OFF)) -> t("call.end")
                has(ANSWER) -> t("call.answer")
                else -> null
            }
        }

        // Car status: "how much fuel do we have", "is the tank full", "kitni range hai", "are all the doors locked"
        if (D.FUEL in domains && (question || has(ASK))) return t("car.status", "what" to "fuel")
        if (D.RANGE in domains) return t("car.status", "what" to "range")
        if (D.DOORS in domains) return if (question || has(ASK)) t("car.status", "what" to "doors") else null
        if (D.FUEL in domains) return null

        // "make it louder", "it's too loud", "turn it up a bit": the word itself says what.
        val implied = when {
            "louder" in words || "quieter" in words || "softer" in words || "loud" in words || has(MUTE) || "unmute" in words -> D.VOLUME
            "brighter" in words || "darker" in words || "dim" in words -> D.BRIGHT
            else -> null
        }
        // "AC temperature 23" is the temperature; "the music is too loud" is the volume.
        val controls = (domains + listOfNotNull(implied)).let { if (D.TEMP in it) it - D.AC else it }.let { if (D.VOLUME in it) it - D.MUSIC else it }
        // "a bit cooler please", "make it warmer", "make it 26": the cabin temperature (8 Dec QA).
        if (controls.isEmpty() && !question) {
            if ("cooler" in words && "warmer" !in words) return t("hvac.temp", "delta" to -2)
            if ("warmer" in words && "cooler" !in words) return t("hvac.temp", "delta" to 2)
            if (number != null && number in 16..30 && words.first() in setOf("make", "set", "keep")) return t("hvac.temp", "val" to number)
        }
        val domain = controls.singleOrNull() ?: when {
            // "turn it up / down a bit" is the volume, as people say it to a car stereo.
            controls.isEmpty() && words.first() == "turn" && (has(UP) || has(DOWN)) -> D.VOLUME
            // "next one", "skip this": the music
            controls.isEmpty() && (has(NEXT) || has(PREV)) && !has(ON) && !has(OFF) -> D.MUSIC
            else -> return null
        }
        if (question) return null // "what is the AC temperature", "is the AC on": status rules answer those
        val up = has(UP) && !has(DOWN)
        val down = has(DOWN) && !(has(UP) && words.indexOfFirst { it in UP } > words.indexOfFirst { it in DOWN })

        return when (domain) {
            D.TEMP, D.AC -> when {
                number != null && number in 16..32 -> t("hvac.temp", "val" to number)
                domain == D.TEMP && (up || "warmer" in words) -> t("hvac.temp", "delta" to 2)
                domain == D.TEMP && down -> t("hvac.temp", "delta" to -2)
                domain == D.AC && (has(OFF) || (negated && has(ON))) -> t("hvac.power", "on" to false)
                domain == D.AC && has(ON) -> t("hvac.power", "on" to true)
                else -> null
            }
            D.FAN -> when {
                number != null && number in 0..5 -> t("hvac.fan", "level" to number)
                has(MAX) -> t("hvac.fan", "level" to 5)
                up -> t("hvac.fan", "dir" to "up")
                down -> t("hvac.fan", "dir" to "down")
                else -> null
            }
            D.VOLUME -> when {
                number != null && number in 0..100 -> t("volume.set", "level" to number)
                "unmute" in words -> t("volume.set", "level" to 40)
                has(MUTE) -> t("volume.set", "level" to 0)
                has(MAX) -> t("volume.set", "level" to 100)
                "loud" in words && "too" in words -> t("volume.set", "dir" to "down")
                down -> t("volume.set", "dir" to "down")
                up || "loud" in words -> t("volume.set", "dir" to "up")
                else -> null
            }
            D.BRIGHT -> when {
                number != null && number in 0..100 -> t("set.brightness", "level" to number)
                down -> t("set.brightness", "dir" to "down")
                up -> t("set.brightness", "dir" to "up")
                else -> null
            }
            D.MUSIC -> when {
                // "gaana dheere karo", "music thoda tez karo": the volume
                (up || down) && !has(NEXT) && !has(PREV) && !has(PAUSE) -> t("volume.set", "dir" to if (down) "down" else "up")
                has(PREV) -> t("media.ctrl", "action" to "prev")
                has(NEXT) -> t("media.ctrl", "action" to "next")
                has(PAUSE) -> t("media.ctrl", "action" to "pause")
                has(PLAY) -> t("media.ctrl", "action" to "play")
                else -> null
            }
            else -> null
        }
    }

    private fun t(name: String, vararg args: Pair<String, Any?>): String =
        VegaLine.Tool(name, args.mapNotNull { (k, v) -> v?.toString()?.let { k to it } }.toMap()).toDsl()
}
