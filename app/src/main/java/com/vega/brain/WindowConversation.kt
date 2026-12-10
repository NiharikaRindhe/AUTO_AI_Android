package com.vega.brain

import com.vega.llm.TextNorm
import com.vega.llm.VegaLine

/** Bounded, offline corrections to the recent window command. Never guess a target from negation. */
object WindowConversation {
    const val QUESTION = "Which windows did you mean: the driver window, passenger window, front windows, or rear windows?"

    fun match(text: String, ctx: DialogContext): List<VegaLine>? {
        val key = TextNorm.key(TextNorm.strip(text))
        val recent = ctx.windowTurn?.takeIf { it.isFresh() }

        // A restriction in the original sentence must not execute an unrestricted 'all windows' command.
        RESTRICTED.matchEntire(key)?.let { match ->
            val opening = match.groupValues[1] in setOf("open", "lower", "roll down")
            val pct = if (opening) "100" else "0"
            val target = position(match.groupValues[2])
            return listOf(if (target != null && target != "all") {
                tool("win.set", "pos" to target, "pct" to pct)
            } else {
                tool("win.clarify", "op" to "set", "pct" to pct)
            })
        }

        RESTRICTION.matchEntire(key)?.let { match ->
            if (recent == null) return listOf(VegaLine.Say("Please give the full window request so I know what to change."))
            val target = position(match.groupValues[1])
            return listOf(if (target != null && target != "all") tool("win.correct", "pos" to target) else tool("win.clarify"))
        }

        if (recent == null) return null
        if (recent.awaitingTarget && key in CANCEL) return listOf(tool("win.cancel"))
        position(key)?.let { target -> return listOf(tool("win.correct", "pos" to target)) }
        if (recent.awaitingTarget && (key in setOf("yes", "no", "all but", "not those", "left", "right", "the left one", "the right one") || NEGATIVE_SCOPE.matches(key))) {
            return listOf(tool("win.clarify"))
        }
        return null
    }

    /** Call on the assistant thread after deciding a turn. An unrelated topic ends this context. */
    fun onDecision(ctx: DialogContext, lines: List<VegaLine>) {
        if (lines.none { it is VegaLine.Tool && it.name.startsWith("win.") }) ctx.windowTurn = null
    }

    private fun position(raw: String): String? {
        val positive = raw.trim().let { if (it.startsWith("no only ") || it.startsWith("no just ")) it.removePrefix("no ") else it }
        var key = positive.removePrefix("but ").removePrefix("only ").removePrefix("just ")
            .removePrefix("the ").removeSuffix(" please").removeSuffix(" windows").removeSuffix(" window")
            .removeSuffix(" ones").removeSuffix(" one").trim()
        // Hinglish (8 Dec): "sirf driver ki", "nahi sirf meri", "bas peeche wali", "sirf passenger side ka sheesha"
        repeat(3) {
            key = HINDI_HEAD.replace(key, "").replace(HINDI_TAIL, "").trim()
        }
        return when (key) {
            "driver", "drivers", "driver side", "drivers side", "my", "mine", "my side", "my own", "meri", "mera", "meri side" -> "driver"
            "passenger", "passengers", "passenger side", "front passenger", "baju", "bagal", "baju side" -> "passenger"
            "front", "both front", "aage", "aage side" -> "front"
            "rear", "back", "both rear", "both back", "peeche", "piche", "peeche side" -> "rear"
            "rear left", "back left", "peeche left", "piche left", "left peeche" -> "rear_left"
            "rear right", "back right", "peeche right", "piche right", "right peeche" -> "rear_right"
            "all", "all of them", "all the" -> "all"
            else -> null
        }
    }

    private fun tool(name: String, vararg args: Pair<String, String>) = VegaLine.Tool(name, mapOf(*args))
    private val RESTRICTION = Regex("""(?:(?:no|nope)\s+)?(?:but\s+)?not\s+all(?:\s+(?:of\s+)?(?:them|the windows))?(?:\s+(.+))?""")
    private val NEGATIVE_SCOPE = Regex("""(?:but\s+)?(?:(?:only|just)\s+)?(?:no|not|except)\b.*""")
    private val RESTRICTED = Regex("""(open|close|lower|raise|roll down|roll up)\s+(?:the\s+|my\s+)?(?:all\s+)?windows?\s+(?:but\s+)?not\s+all(?:\s+(?:of\s+)?them)?(?:\s+(.+))?""")
    private val CANCEL = setOf("cancel", "cancel it", "never mind", "nevermind", "forget it", "stop")
    private val HINDI_HEAD = Regex("""^(?:nahi|nahin|na|no|arre)?\s*(?:sirf|bas|keval|only|just)\s+""")
    private val HINDI_TAIL = Regex("""\s+(?:ki|ke|ka|wali|wale|waali|vali|wala|khidki|khidkiyan|khidkiyaan|sheesha|sheeshe|window|windows|kholo|khol\s+do|band\s+karo|karo)$""")
}
