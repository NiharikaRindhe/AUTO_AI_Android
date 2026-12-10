package com.vega.llm

/**
 * Hinglish commands, offline: "AC 22 par kar do", "khidki khol do", "Hadapsar station le chalo".
 * Speech recognition (en-IN) writes Hinglish in Roman letters, so the rules match Roman spellings,
 * with the common variants (dhundo / dhoondo, awaaz / awaz). Checked before the English rules.
 */
object HinglishRules {

    fun match(text: String): String? {
        for ((regex, build) in RULES) {
            val m = regex.matchEntire(text) ?: continue
            build(m.groupValues)?.let { return it }
        }
        return null
    }

    private fun t(name: String, vararg args: Pair<String, Any?>): String =
        VegaLine.Tool(name, args.mapNotNull { (k, v) -> v?.toString()?.takeIf { it.isNotBlank() }?.let { k to it } }.toMap()).toDsl()

    private fun say(text: String) = VegaLine.Say(text).toDsl()

    // "bas Hinjewadi metro station tak" → "Hinjewadi metro station". The recognizer writes "bas" (just) as
    // "bus" and capitalises "Tak" (1 Dec phone test); "bus stand tak" keeps its "bus".
    private val DEST_HEAD = Regex("""^(?:bas|bus(?!\s+(?:stand|station|stop|depot|adda|terminal|terminus))|sirf|seedha|sidha|seedhe|sidhe)\s+""", RegexOption.IGNORE_CASE)
    private val DEST_END = Regex("""\s+(?:tak|ko|par|pe)$""", RegexOption.IGNORE_CASE)

    private fun dest(raw: String): String? = raw.trim().replace(DEST_HEAD, "").replace(DEST_END, "").trim().takeIf { it.isNotBlank() }

    private const val DO = """(?:karo|kar\s+do|kar\s+dijiye|kijiye|kariye|kariyega|karein|karen|kar\s+dena|kardo|karna|kar\s+de|do)"""
    private const val AC = """(?:the\s+)?(?:ac|a\.c\.?|air\s*con(?:ditioner)?)"""
    private const val TEMP = """(?:$AC|temperature|temp|tapmaan)(?:\s+(?:ka|ki)\s+(?:temperature|temp|tapmaan))?"""
    private const val WINDOW = """(khidki|khidkiyan|khidkiyaan|khidkiya|window|windows|sheesha|sheeshe|shisha|glass)"""
    private const val WHERE = """(?:(?:gaadi|gadi|car)\s+(?:ki|ke)\s+)?(?:(peeche\s+left|peeche\s+right|piche\s+left|piche\s+right|left\s+peeche|right\s+peeche|driver|passenger|peeche|piche|aage|saari|sari|sab|sabhi|saare|left|right|baayein|bayen|daayein|dayen|baju|bagal|bagal\s+wali|meri|mera)\s+(?:side\s+)?(?:ki|ke|ka|wali|wale|waali)?\s*)?"""
    private const val OPEN = """(?:khol\s+do|khol\s+dijiye|kholiye|kholo|khol|neeche\s+$DO|niche\s+$DO|utaro|open\s+$DO)"""
    private const val CLOSE = """(?:band\s+$DO|band|upar\s+$DO|chadhao|close\s+$DO)"""
    private const val FIND = """(?:dhundo|dhoondo|dhoondho|dhundho|dhoondh\s+do|dhund\s+do|batao|bataiye|dikhao|dikha\s+do)"""
    private const val GO = """(?:le\s+chalo|tak\s+le\s+chalo|le\s+chaliye|chalo|chaliye|jaana\s+hai|jana\s+hai|chalna\s+hai|ka\s+rasta\s+(?:batao|dikhao)|navigate\s+$DO|ke\s+liye\s+navigation\s+(?:shuru\s+)?$DO)"""
    private val COLOURS = mapOf(
        "laal" to "red", "lal" to "red", "neela" to "blue", "neeli" to "blue", "hara" to "green", "hari" to "green",
        "safed" to "white", "peela" to "yellow", "peeli" to "yellow",
    )
    private const val COLOUR = """red|blue|green|white|yellow|orange|purple|pink|violet|laal|lal|neela|neeli|hara|hari|safed|peela|peeli|gulabi|baingani|jamuni"""
    private const val PLACE = """(petrol\s+pump|petrol\s+station|cng\s+pump|charging\s+station|atm|hospital|medical(?:\s+store)?|chemist|pharmacy|restaurant|hotel|dhaba|toilet|washroom|police\s+station|mechanic|garage|puncture\s+(?:shop|wala)|tyre\s+shop|chai\s+(?:ki\s+)?(?:dukaan|tapri|stall)|parking)"""

    private fun colour(word: String): String {
        val w = word.lowercase()
        val english = COLOURS[w] ?: mapOf("gulabi" to "pink", "baingani" to "purple", "jamuni" to "purple")[w] ?: w
        return t("light.ambient", "color" to english)
    }

    private const val MSG_APP ="""(whatsapp|whats\s+app|telegram|instagram|insta|sms)"""

    private fun window(where: String, noun: String, amount: String, opening: Boolean): String {
        val plural = noun.lowercase().let { it.endsWith("yan") || it.endsWith("yaan") || it.endsWith("ya") || it == "windows" || it == "sheeshe" }
        val pos = when (where.lowercase().replace(Regex("""\s+"""), " ")) {
            "driver", "meri", "mera" -> "driver"
            // "baju wali khidki": the one beside the driver.
            "passenger", "baju", "bagal", "bagal wali" -> "passenger"
            "peeche left", "piche left", "left peeche" -> "rear_left"
            "peeche right", "piche right", "right peeche" -> "rear_right"
            "peeche", "piche" -> "rear"
            "aage" -> "front"
            // Indian cars: the driver sits on the right, so the left window is the passenger's.
            "left", "baayein", "bayen" -> "passenger"
            "right", "daayein", "dayen" -> "driver"
            "saari", "sari", "sab", "sabhi", "saare" -> "all"
            else -> if (plural) "all" else "driver"
        }
        return when (amount.trim().lowercase()) {
            "thoda", "thodi", "thoda sa", "thodi si" -> t("win.adjust", "pos" to pos, "delta" to if (opening) 20 else -20)
            "aadha", "aadhi", "adha", "adhi", "half" -> t("win.set", "pos" to pos, "pct" to 50)
            else -> t("win.set", "pos" to pos, "pct" to if (opening) 100 else 0)
        }
    }

    private fun msgApp(word: String): String? = word.lowercase().let {
        when {
            it.startsWith("whats") -> "whatsapp"
            it == "telegram" -> "telegram"
            it.startsWith("insta") -> "instagram"
            it == "sms" -> "sms"
            else -> null
        }
    }

    private fun rule(pattern: String, build: (List<String>) -> String?) = Regex(pattern, RegexOption.IGNORE_CASE) to build

    private val RULES: List<Pair<Regex, (List<String>) -> String?>> = listOf(
        // Small talk
        rule("""(?:vega\s+)?(?:suprabhat|shubh\s+prabhat|good\s+morning\s+ji)(?:\s+vega)?""") { say("Suprabhat! Bataiye, aaj kahan chalein?") },
        rule("""(?:vega\s+)?(?:namaste|namaskar|pranam)(?:\s+(?:ji|vega))?""") { say("Namaste! Bataiye, main kya madad karoon?") },
        rule("""(?:vega\s+)?(?:shubh\s+ratri)(?:\s+vega)?""") { say("Shubh ratri! Aaram se ghar pahunchiye.") },
        // Tired at the wheel: a break, never a claim that Gem AI changed something.
        rule(""".*\b(?:thak\s+(?:gayi|gaya|gaye|chuki|chuka)|thakaan|thakan|neend\s+(?:aa\s+rahi|aa\s+raha|aa\s+gayi)|neend\s+aa\s+rahi)\b.*""") {
            say("Thoda break le lijiye, safety pehle. Boliye 'paas mein chai dhoondo', main jagah dhoondh doongi.")
        },
        // Weather from Open-Meteo. "AC ka tapmaan 22 kar do" is the AC, not the weather.
        rule("""(?!.*\b(?:ac|a\.c|air\s*con\w*|car|gaadi)\b).*\b(?:mausam|mosam|tapmaan|weather|vedar|wedar|vether|wether|baarish\s+hogi|forecast)\b.*""") { g -> WeatherAsk.tool(g[0]) },
        rule("""(?:aap|tum)?\s*kaise\s+(?:ho|hain|hai)|kya\s+haal\s+(?:hai|chal)(?:\s+hai)?|sab\s+(?:theek|thik)(?:\s+hai)?""") { say("Main badhiya hoon! Bataiye, kahan chalein?") },
        rule("""(?:aap|tum)\s+kaun\s+(?:ho|hain)|(?:aapka|tumhara)\s+naam\s+kya\s+hai""") { say("Main Gem hoon, aapki driving assistant.") },
        rule("""(?:aap|tum)\s+kya\s+(?:kya\s+)?kar\s+(?:sakti|sakte|sakta)\s+(?:ho|hain|hai)""") { t("help") },

        // Climate
        rule("""$AC\s+(?:on|chalu|start)\s+$DO|$AC\s+(?:chalao|chala\s+do|chalu)""") { t("hvac.power", "on" to true) },
        rule("""$AC\s+(?:off|band)\s*$DO?""") { t("hvac.power", "on" to false) },
        rule("""$TEMP\s+(\d{2})\s+(?:degree\s+)?(?:par|pe|pr)\s+(?:$DO|set\s+$DO|rakho|rakh\s+do|chalao)""") { g -> t("hvac.temp", "val" to g[1]) },
        rule("""$TEMP\s+(?:thoda\s+|thodi\s+)?(?:kam|ghatao|ghata\s+do|neeche|niche)\s*$DO?""") { t("hvac.temp", "delta" to -2) },
        rule("""$TEMP\s+(?:thoda\s+|thodi\s+)?(?:badhao|badha\s+do|zyada|jyada|upar|tez)\s*$DO?""") { t("hvac.temp", "delta" to 2) },
        rule("""(?:car\s+(?:ko\s+)?)?(?:thoda\s+)?(?:thanda|thandak|cool)\s+$DO""") { t("hvac.temp", "delta" to -2) },
        rule("""(?:car\s+(?:ko\s+)?)?(?:thoda\s+)?(?:garam|warm)\s+$DO""") { t("hvac.temp", "delta" to 2) },
        rule("""(?:mujhe\s+)?(?:bahut\s+|thodi\s+)?(?:garmi|garam)\s+(?:lag\s+rahi|ho\s+rahi|lag\s+raha|ho\s+raha)\s+(?:hai|h)(?:\s+.*)?""") { t("hvac.temp", "val" to 22) },
        rule("""(?:mujhe\s+)?(?:bahut\s+|thodi\s+)?(?:thand|thandi|sardi)\s+(?:lag\s+rahi|ho\s+rahi|lag\s+raha|ho\s+raha)\s+(?:hai|h)(?:\s+.*)?""") { t("hvac.temp", "val" to 26) },
        // "temperature 24 karo", "AC 22 degree rakho"
        rule("""$TEMP\s+(\d{2})\s+(?:degree\s+)?(?:$DO|rakho|rakh\s+do|set\s+$DO)""") { g -> t("hvac.temp", "val" to g[1]) },
        rule("""fan\s+(?:ki\s+speed\s+|speed\s+)?(?:ko\s+)?(\d)\s+(?:par|pe)\s+(?:$DO|rakho)""") { g -> t("hvac.fan", "level" to g[1]) },
        rule("""fan\s+(?:ki\s+speed\s+|speed\s+)?(?:ko\s+)?(?:thoda\s+)?(?:tez|fast|badhao|badha\s+do|zyada|jyada)\s*$DO?""") { t("hvac.fan", "dir" to "up") },
        rule("""fan\s+(?:ki\s+speed\s+|speed\s+)?(?:ko\s+)?(?:thoda\s+)?(?:dheema|dheere|dheeme|slow|kam|ghatao)\s*$DO?""") { t("hvac.fan", "dir" to "down") },
        // "light blue kar do", "ambient light laal karo"
        rule("""(?:ambient\s+|mood\s+|andar\s+ki\s+)?(?:light|lights|batti)\s+(?:ko\s+)?(red|blue|green|white|yellow|orange|purple|pink|laal|lal|neela|neeli|hara|hari|safed|peela|peeli)\s+(?:$DO|kar\s+do)""") { g ->
            t("light.ambient", "color" to (COLOURS[g[1].lowercase()] ?: g[1].lowercase()))
        },

        // 8 Dec messy wordings: "ambient green kro", "purple light lagao", "light change kro"
        rule("""(?:ambient|mood)\s+(?:light\s+|lights\s+)?(?:ko\s+)?($COLOUR)\s+(?:$DO|lagao|laga\s+do)""") { g -> colour(g[1]) },
        rule("""($COLOUR)\s+(?:colou?r\s+(?:ki\s+|wali\s+)?)?(?:light|lights|batti)\s+(?:$DO|lagao|laga\s+do|chalao|on\s+$DO)""") { g -> colour(g[1]) },
        rule("""(?:ambient\s+|mood\s+)?(?:light|lights)\s+(?:ka\s+colou?r\s+)?(?:change|badlo|badal\s+do|badal\s+dijiye)\s*$DO?""") { t("light.ambient") },
        // "gaadi thandi kro" (make the car cooler), "gaadi garam karo"
        rule("""(?:gaadi|gadi|car)\s+(?:ko\s+)?(?:thoda\s+|thodi\s+)?(?:thanda|thandi)\s+$DO""") { t("hvac.temp", "val" to 22) },
        rule("""(?:gaadi|gadi|car)\s+(?:ko\s+)?(?:thoda\s+|thodi\s+)?(?:garam)\s+$DO""") { t("hvac.temp", "val" to 26) },
        // "window half kro": half open
        rule("""$WHERE$WINDOW\s+(?:ko\s+)?(half|aadha|aadhi|adha|adhi)\s+$DO""") { g -> window(g[1], g[2], "half", opening = true) },
        // "petrol pump kahan hai", "koi atm paas mein": the nearest one
        rule("""(?:koi\s+|sabse\s+paas\s+(?:ka|ki|wala|wali)\s+)?$PLACE\s+(?:kahan|kahaan|kidhar)\s+(?:hai|h|milega|milegi)""") { g -> t("nav.nearby", "what" to g[1]) },
        rule("""(?:koi\s+)?$PLACE\s+(?:paas|pass|nazdeek|najdeek|kareeb)\s+(?:mein|me)(?:\s+(?:hai|h|kahan\s+hai))?""") { g -> t("nav.nearby", "what" to g[1]) },
        rule("""(?:paas|pass|nazdeek|najdeek|kareeb)\s+(?:mein|me)\s+(?:koi\s+)?$PLACE(?:\s+(?:hai|h|dikhao|batao|kahan\s+hai))?""") { g -> t("nav.nearby", "what" to g[1]) },

        // Windows: "driver ki khidki thodi khol do", "saari khidkiyan band karo"
        rule("""$WHERE$WINDOW\s+(?:ko\s+)?(thoda|thodi|thoda\s+sa|thodi\s+si|aadha|aadhi|adha|adhi|poori|puri|pura|poora)?\s*$OPEN""") { g -> window(g[1], g[2], g[3], opening = true) },
        rule("""$WHERE$WINDOW\s+(?:ko\s+)?(thoda|thodi|thoda\s+sa|thodi\s+si|aadha|aadhi|adha|adhi|poori|puri|pura|poora)?\s*$CLOSE""") { g -> window(g[1], g[2], g[3], opening = false) },

        // Navigation
        rule("""(?:mujhe\s+)?(?:ghar|home)\s+$GO""") { t("nav.saved", "name" to "home") },
        rule("""(?:mujhe\s+)?(?:office|daftar|dafter)\s+$GO""") { t("nav.saved", "name" to "office") },
        rule("""(?:sabse\s+)?(?:paas|pass|nazdeek|najdeek|kareeb)\s+(?:mein|me|ka|ki|ke|wala|wali|wale)\s+(.+?)\s+$FIND""") { g -> t("nav.nearby", "what" to g[1]) },
        rule("""(?:koi\s+)?(.+?)\s+(?:dhundo|dhoondo|dhoondho|dhundho|dhoondh\s+do|dhund\s+do)""") { g -> t("nav.nearby", "what" to g[1]) },
        // "Wakad hote hue Hinjewadi metro station le chalo": a stop on the way
        rule("""(?:mujhe\s+)?(.+?)\s+(?:se\s+)?(?:hote\s+hue|hote\s+huye|ho\s+ke|hoke|hokar|ho\s+kar)\s+(.+?)\s+$GO""") { g ->
            dest(g[2])?.let { t("nav.to", "dest" to it, "via" to dest(g[1])) }
        },
        rule("""(?:mujhe\s+)?(.+?)\s+$GO""") { g -> dest(g[1])?.let { t("nav.to", "dest" to it) } },

        // Calls and messages
        rule("""(.+?)\s+ko\s+(?:call|phone|fon)\s+(?:$DO|lagao|laga\s+do|milao|mila\s+do)""") { g -> t("call.place", "to" to g[1]) },
        // "Rohan ko message bhejo hello", "Rohan ko whatsapp pe message karo ki main late hoon"
        rule("""(?!mujhe\b)(\w+(?:\s+\w+)?)\s+ko\s+(?:$MSG_APP\s+(?:pe|par|mein)\s+)?(?:message|msg|sms|text)\s+(?:bhejo|bhej\s+do|$DO)(?:\s+(?:(?:ki|ke)\s+)?(.+))?""") { g ->
            t("msg.draft", "to" to g[1], "app" to msgApp(g[2]), "body" to g[3])
        },
        // "Rohan ko whatsapp pe bolo main late hoon"
        rule("""(?!mujhe\b)(\w+(?:\s+\w+)?)\s+ko\s+(?:$MSG_APP\s+(?:pe|par|mein)\s+)?(?:bolo|bol\s+do|batao|bata\s+do|likho|likh\s+do)\s+(?:ki\s+)?(.+)""") { g ->
            t("msg.draft", "to" to g[1], "app" to msgApp(g[2]), "body" to g[3])
        },
    )
}
