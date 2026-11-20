package com.vega.brain

import com.vega.llm.CommandParser
import com.vega.llm.LlmEngine
import com.vega.llm.SimpleRules
import com.vega.llm.VegaLine
import java.time.LocalTime

/** Simple rules first, then the LLM (design rule 1). Pure Kotlin so it runs in unit tests. */
class Brain(private val llm: LlmEngine) {

    enum class Source { RULES, LLM }

    data class Decision(val lines: List<VegaLine>, val source: Source, val raw: String, val ms: Long)

    suspend fun decide(text: String, ctx: DialogContext, now: LocalTime = LocalTime.now()): Decision {
        val start = System.nanoTime()
        WindowConversation.match(text, ctx)?.let { lines ->
            return Decision(lines, Source.RULES, lines.joinToString("") { it.toDsl() }, elapsedMs(start))
        }
        SimpleRules.match(text, ctx)?.let { lines ->
            return Decision(lines, Source.RULES, lines.joinToString("") { it.toDsl() }, elapsedMs(start))
        }
        val raw = llm.generate(ctx.toCtxLine(now), text)
        val lines = CommandParser.parse(raw)
            // Safety: sending and picking a contact only ever come from an explicit rule match.
            .filterNot { it is VegaLine.Tool && it.name in RULES_ONLY }
            // Each command speaks its own result, so the model's "Setting navigation to X" would say it twice.
            // Advice stays: "to cool it down, lower the temperature" is worth hearing with "AC on at 22".
            .let { l -> if (l.any { it is VegaLine.Tool }) l.filterNot { it is VegaLine.Say && NARRATION.containsMatchIn(it.text) } else l }
            .ifEmpty { listOf(VegaLine.Escalate) }
        return Decision(lines, Source.LLM, raw, elapsedMs(start))
    }

    private fun elapsedMs(start: Long) = (System.nanoTime() - start) / 1_000_000

    companion object {
        private val NARRATION = Regex(
            """^\s*(?:ok(?:ay)?,?\s+|sure,?\s+)?(?:let me|i'?ll|i will|i am|i'm|setting|starting|opening|playing|navigating|turning|""" +
                """switching|searching|calling|taking you|here'?s|done|kar rahi|chala rahi|khol rahi)\b""",
            RegexOption.IGNORE_CASE,
        )
        val RULES_ONLY = setOf("msg.send", "contact.select", "win.correct", "win.clarify", "win.cancel")
    }
}
