package com.vega.llm

import com.vega.brain.ChoiceKind
import com.vega.brain.DialogContext
import com.vega.brain.MessageDraft
import com.vega.brain.NameMatcher

/**
 * Fixed phrases that never reach the LLM (design rule 1). They answer in well under 100 ms.
 * Context-dependent phrases ("send it", "number two") only match when a draft or a choice is open.
 */
object SimpleRules {

    fun match(text: String, ctx: DialogContext): List<VegaLine>? {
        val cleaned = TextNorm.clean(text)
        val key = TextNorm.key(text)
        if (key.isEmpty()) return null
        // Same request without "hey / can you / please / for me": "can you pause the music please" → "pause the music".
        val stripped = TextNorm.strip(text)
        val looseKey = TextNorm.key(stripped)

        when (ctx.choosing) {
            ChoiceKind.CONTACT -> {
                val options = ctx.pendingContact?.options.orEmpty()
                val index = pickIndex(key) ?: pickIndex(looseKey)
                    ?: options.indexOfFirst { NameMatcher.closeness(looseKey, it.name) >= 0.85 }.takeIf { it >= 0 }?.plus(1)
                    ?: nameInReply(looseKey, options.map { it.name })
                if (index != null) return listOf(tool("contact.select", "index" to "$index"))
            }
            ChoiceKind.MEDIA -> (pickIndex(key) ?: pickIndex(looseKey))?.let { return listOf(tool("media.select", "index" to "$it")) }
            ChoiceKind.NAV -> (pickIndex(key) ?: pickIndex(looseKey))?.let { return listOf(tool("nav.select", "index" to "$it")) }
            null -> Unit
        }

        ctx.draft?.let { draft ->
            // Gem AI asked "WhatsApp, SMS, Telegram or Instagram?"
            val askedApp = draft.channel.isEmpty()
            if (askedApp) {
                channelAnswer(looseKey)?.let { return listOf(tool("msg.channel", "app" to it)) }
                if (key in CANCEL || looseKey in CANCEL) return listOf(tool("msg.cancel"))
            }
            // Anything else while the app is unknown and nothing is dictated yet is an unrelated command.
            if (!(askedApp && draft.body.isBlank())) {
                (draftRule(cleaned, key, draft, exact = true) ?: draftRule(stripped, looseKey, draft, exact = false))?.let { return it }
                // Gem AI asked "What should the message say?" — the whole answer is the body.
                if (draft.body.isBlank()) return listOf(tool("msg.edit", "op" to "replace", "text" to cleaned))
            }
        }

        return FIXED[key] ?: FIXED[looseKey]
    }

    private fun draftRule(cleaned: String, key: String, draft: MessageDraft, exact: Boolean): List<VegaLine>? {
        if (key in SEND) return listOf(tool("msg.send"))
        if (key in CANCEL) return listOf(tool("msg.cancel"))
        if (key in READ_BACK) return listOf(tool("msg.read", "target" to "draft"))
        if (key in EDIT_ONLY) return listOf(VegaLine.Ask("What should I add or change?"))
        // An empty draft takes the whole answer as its body, so only the exact wording may read it as an edit.
        if (!exact && draft.body.isBlank()) return null
        APPEND.matchEntire(cleaned)?.let { return listOf(tool("msg.edit", "op" to "append", "text" to it.groupValues[1])) }
        REPLACE.matchEntire(cleaned)?.let { return listOf(tool("msg.edit", "op" to "replace", "text" to it.groupValues[1])) }
        return null
    }

    private fun channelAnswer(key: String): String? = CHANNEL.matchEntire(key)?.groupValues?.get(1)?.let {
        when {
            it.startsWith("whats") -> "whatsapp"
            it == "telegram" -> "telegram"
            it.startsWith("insta") -> "instagram"
            else -> "sms"
        }
    }

    private fun pickIndex(key: String): Int? = PICK.matchEntire(key)?.groupValues?.get(1)?.let { ORDINALS[it] }

    /**
     * "message Baba on whatsapp" after "Baba Bsnl, Baba❤️ or Dad?": the offered name said inside a longer reply.
     * The longest name found wins ("Baba Bsnl" over "Baba"); a tie is still unclear, so no pick.
     */
    private fun nameInReply(reply: String, names: List<String>): Int? {
        val words = " ${NameMatcher.simplify(reply)} "
        // "Baba❤️" can be said as "Baba" or "Baba heart".
        val hits = names.map { name ->
            listOf(name, name.replace(HEART, " heart "), name.replace(HEART, " hart "))
                .map { NameMatcher.simplify(it) }
                .filter { it.isNotEmpty() && " $it " in words }
                .maxOfOrNull { it.length } ?: 0
        }.withIndex().filter { it.value > 0 }
        val longest = hits.maxOfOrNull { it.value }
        if (longest != null) return hits.singleOrNull { it.value == longest }?.index?.plus(1)
        // Just the surname ("Mehta" after "Rohan Sharma or Rohan Mehta?"): a word only one option has.
        val said = words.trim().split(' ').filter { it.length > 2 }.toSet()
        return names.map { NameMatcher.simplify(it).split(' ').toSet() }.withIndex()
            .filter { (_, parts) -> parts.any { it in said } }
            .singleOrNull()?.index?.plus(1)
    }

    private val HEART = Regex("""(?:❤|♥|💖|💗|💓|💕|💞|💘|💝|🧡|💛|💚|💙|💜|🖤|🤍)️?""")

    private fun tool(name: String, vararg args: Pair<String, String>) = VegaLine.Tool(name, mapOf(*args))

    private val CHANNEL = Regex(
        """(?:(?:send it |send |do it |use )?(?:on |via |by |through |using |in |over |as )?(?:a |an )?)?""" +
            """(whatsapp|whats app|sms|text message|text|normal message|telegram|instagram|insta)(?: message| please| one| app)?""",
    )
    private val PICK = Regex("""(?:number |option |the )?(one|two|three|four|five|first|second|third|fourth|fifth|[1-5]|pehla|pehli|pehle|dusra|doosra|dusri|doosri|teesra|teesri|chautha|chauthi|ek|do|teen|char|paanch)(?: one| option| wala| wali| waala| waali| number)?""")
    private val ORDINALS = mapOf(
        "pehla" to 1, "pehli" to 1, "pehle" to 1, "ek" to 1,
        "dusra" to 2, "doosra" to 2, "dusri" to 2, "doosri" to 2, "do" to 2,
        "teesra" to 3, "teesri" to 3, "teen" to 3, "chautha" to 4, "chauthi" to 4, "char" to 4, "paanch" to 5,
        "one" to 1, "first" to 1, "1" to 1,
        "two" to 2, "second" to 2, "2" to 2,
        "three" to 3, "third" to 3, "3" to 3,
        "four" to 4, "fourth" to 4, "4" to 4,
        "five" to 5, "fifth" to 5, "5" to 5,
    )

    private val SEND = setOf(
        "send", "send it", "send it now", "send the message", "send message", "yes", "yes send", "yes send it",
        "yes please", "ok send it", "okay send it", "go ahead", "haan", "haan bhejo", "bhejo",
        "bhej do", "haan bhej do", "bhej dijiye", "haan bhej dijiye", "theek hai bhejo", "ha bhejo", "haa bhej do", "yes bhej do",
    )
    private val CANCEL = setOf(
        "cancel", "cancel it", "cancel the message", "dont send", "dont send it", "no", "no dont send it",
        "delete it", "discard", "discard it", "forget it",
        "nahi", "nahin", "mat bhejo", "nahi bhejna", "cancel karo", "cancel kar do", "rehne do", "rahne do", "chhodo",
    )
    private val READ_BACK = setOf("read it", "read it back", "read it again", "what does it say")
    private val EDIT_ONLY = setOf("edit", "edit it", "change it", "change the message", "edit the message")
    private val APPEND = Regex("""(?:and\s+)?(?:also\s+)?(?:add|append|include|also say)\s+(?:that\s+)?(.+)""", RegexOption.IGNORE_CASE)
    private val REPLACE = Regex("""(?:change|replace)\s+(?:it|the message|that)\s+(?:to|with)\s+(.+)""", RegexOption.IGNORE_CASE)

    private val FIXED: Map<String, List<VegaLine>> = buildMap {
        fun add(line: VegaLine, vararg phrases: String) = phrases.forEach { put(it, listOf(line)) }

        add(tool("media.ctrl", "action" to "pause"), "pause", "pause it", "pause music", "pause the music", "pause the song", "pause the video", "stop music", "stop the music")
        add(tool("media.ctrl", "action" to "play"), "play", "resume", "play music", "continue", "continue playing", "resume music",
            "resume the music", "resume the song", "resume playing", "continue the music", "play the music again", "gaana chalu karo", "gaana fir se chalao")
        add(tool("media.ctrl", "action" to "next"), "next", "next song", "next video", "next track", "skip", "skip this", "skip song", "play next",
            "skip this song", "skip the song", "skip this one", "change the song", "gaana badlo", "gaana badal do", "dusra gaana chalao")
        add(tool("media.ctrl", "action" to "prev"), "previous", "previous song", "previous video", "previous track", "last song", "play previous")

        add(tool("volume.set", "dir" to "up"), "volume up", "louder", "increase volume", "increase the volume", "turn it up", "turn up the volume")
        add(tool("volume.set", "dir" to "down"), "volume down", "quieter", "softer", "decrease volume", "decrease the volume", "turn it down", "lower the volume", "turn down the volume")
        add(tool("volume.set", "level" to "0"), "mute", "mute volume", "mute the volume")
        add(tool("volume.set", "level" to "40"), "unmute")
        add(tool("volume.set", "level" to "100"), "max volume", "full volume", "maximum volume")

        add(tool("nav.ui", "page" to "home"), "home screen", "go to home screen", "go to the home screen", "show home screen")
        add(tool("nav.stop"), "stop navigation", "end navigation", "cancel navigation", "exit navigation", "stop the navigation")

        add(tool("call.answer"), "answer", "answer it", "answer the call", "answer call", "pick up", "pick up the call", "accept the call", "accept call")
        add(tool("call.reject"), "reject", "reject it", "reject the call", "reject call", "decline", "decline the call")
        add(tool("call.end"), "hang up", "end call", "end the call", "cut the call", "cut the phone", "disconnect",
            // "phone rakh do" tried to call someone named "rakh do" (8 Dec).
            "phone rakh do", "phone rakho", "call rakh do", "phone kaat do", "call kaat do", "phone kato", "call kato",
            "phone band karo", "call band karo", "call khatam karo", "phone khatam karo", "phone rakh dijiye", "call kaat dijiye")

        add(tool("msg.read"), "read my messages", "read messages", "read my last message", "read the message")
        add(tool("privacy.set", "mode" to "on"), "privacy on", "privacy mode on", "turn on privacy", "turn on privacy mode", "enable privacy")
        add(tool("privacy.set", "mode" to "off"), "privacy off", "privacy mode off", "turn off privacy", "turn off privacy mode", "disable privacy")
        add(tool("privacy.set", "mode" to "ask"), "privacy ask", "ask before reading messages")

        add(tool("hvac.power", "on" to "true"), "ac on", "turn on the ac", "turn on ac", "switch on the ac", "switch on ac", "start the ac")
        add(tool("hvac.power", "on" to "false"), "ac off", "turn off the ac", "turn off ac", "switch off the ac", "switch off ac", "stop the ac")

        add(tool("car.status", "what" to "fuel"), "how much fuel", "how much fuel do i have", "how much fuel is left", "fuel level",
            "whats the fuel level", "what is the fuel level", "how much petrol", "how much petrol is left", "how much petrol do i have", "petrol kitna hai")
        add(tool("car.status", "what" to "range"), "range", "whats my range", "what is my range", "how far can i go", "how many kilometres can i go", "how many km can i go")
        add(tool("car.status", "what" to "doors"), "are the doors closed", "is any door open", "are all doors closed", "door status")
        add(tool("car.status", "what" to "climate"), "whats the temperature", "what is the ac temperature", "ac status", "is the ac on")

        // Hinglish
        add(tool("media.ctrl", "action" to "pause"), "gaana band karo", "gaana band kar do", "music band karo", "music band kar do", "gaana roko", "music roko", "gaana rok do", "gana band karo")
        add(tool("media.ctrl", "action" to "play"), "gaana chalao", "gaane chalao", "gaana bajao", "gaane bajao", "music chalao", "music bajao", "music chalu karo", "gana chalao", "gana bajao", "koi gaana chalao", "koi gaana bajao")
        add(tool("media.ctrl", "action" to "next"), "agla gaana", "agla song", "agla gaana chalao", "next gaana", "agla wala", "agla gana")
        add(tool("media.ctrl", "action" to "prev"), "pichla gaana", "pichla song", "pichla gaana chalao", "pichla wala", "pichla gana")
        add(tool("volume.set", "dir" to "up"), "awaaz badhao", "awaz badhao", "awaaz tez karo", "awaz tez karo", "volume badhao", "awaaz thodi badhao", "awaaz badha do", "volume badha do")
        add(tool("volume.set", "dir" to "down"), "awaaz kam karo", "awaz kam karo", "awaaz dheemi karo", "volume kam karo", "awaaz ghatao", "awaaz kam kar do", "volume kam kar do")
        add(tool("volume.set", "level" to "0"), "awaaz band karo", "awaz band karo", "mute karo", "mute kar do")
        add(tool("car.status", "what" to "fuel"), "kitna petrol hai", "petrol kitna bacha hai", "kitna petrol bacha hai", "fuel kitna hai", "kitna fuel hai", "petrol kitna hai bhai", "tanki mein kitna petrol hai")
        add(tool("car.status", "what" to "range"), "kitni range hai", "kitna aur chal sakte hain", "kitni door ja sakte hain", "aur kitna chalegi", "kitne km chal sakte hain")
        add(tool("car.status", "what" to "doors"), "darwaze band hain kya", "koi darwaza khula hai kya", "saare darwaze band hain", "darwaza khula hai kya")
        add(tool("car.status", "what" to "climate"), "ac chalu hai kya", "ac ka temperature kya hai", "ac kitne par hai",
            "ac ka status kya hai", "ac ka status", "ac status kya hai", "ac ka haal kya hai")
        add(VegaLine.Say("Koi baat nahi!"), "shukriya", "dhanyavaad", "dhanyawad", "thank you ji", "shukriya vega", "dhanyavaad vega", "shukriya gem", "dhanyavaad gem")
        add(VegaLine.Say("Theek hai."), "ruko", "rehne do", "kuch nahi", "chhodo", "chodo")

        add(tool("help"), "help", "what can you do", "what can i say")
        add(VegaLine.Say("You're welcome!"), "thank you", "thanks", "thank you vega", "thanks vega", "thank you gem", "thanks gem")
        add(VegaLine.Say("Okay."), "stop", "cancel", "never mind", "nevermind", "forget it", "nothing")
    }
}
