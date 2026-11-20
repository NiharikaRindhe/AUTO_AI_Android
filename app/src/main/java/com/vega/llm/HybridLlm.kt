package com.vega.llm

import com.vega.brain.Replies
import kotlinx.coroutines.CancellationException
import com.vega.knowledge.ManualAnswer
import com.vega.knowledge.ManualKnowledge
import com.vega.knowledge.ManualSearch

/**
 * Local patterns first: car commands stay instant and work offline. What they can't handle goes to the
 * online model, and so does small talk, so Vega answers naturally instead of with a canned line.
 * If the online model fails, the local answer stands (canned small talk), or Vega says it's offline.
 */
class HybridLlm(
    private val local: LlmEngine,
    private val remote: LlmEngine?,
    private val manual: ManualKnowledge? = null,
    private val canUseNetwork: () -> Boolean = { true },
) : LlmEngine {
    @Volatile var lastManualAnswer: ManualAnswer? = null
        private set

    override suspend fun generate(ctxLine: String, userText: String): String {
        lastManualAnswer = null
        val mine = local.generate(ctxLine, userText)
        val lines = CommandParser.parse(mine)
        val onlyTalk = lines.all { it is VegaLine.Say || it == VegaLine.Escalate }
        if (!onlyTalk) { manual?.clearContext(); return mine }
        val carQuestion = ManualSearch.isCarQuestion(userText)
        // Online, everything (car questions too) goes to the server: it searches the manuals itself, remembers the
        // conversation and can ask a follow-up ("When did you last change the oil?"). The phone's own manual
        // answers only offline. Its search is loose too: "you Bi E are open" got a page about CD folders.
        val online = remote != null && canUseNetwork()
        // Offline, only real car questions: "I do not remember" got a manual page about CD-player humidity.
        if (manual != null && !online && carQuestion) {
            val answer = manual.answer(userText)
            // The manual's "no confident match" only answers car questions. Anything else Vega didn't understand
            // ("hai please open whatsapp", a song title) goes on to the chat model instead of a manual apology.
            if (answer != null && (carQuestion || answer.text != manual.missingAnswer().text)) return fromManual(answer)
            // A chat model without web evidence must not invent car specifications or repairs.
            if (carQuestion) return fromManual(manual.missingAnswer())
        }
        if (remote == null || !canUseNetwork()) {
            if (manual != null && carQuestion) return fromManual(manual.missingAnswer())
            // A question for the online assistant with no internet: say so, not "I can't do that".
            val notUnderstood = lines.all { it == VegaLine.Escalate }
            return if (remote != null && notUnderstood) VegaLine.Say(Replies.NO_INTERNET).toDsl() else mine
        }
        return try {
            remote.generate(ctxLine, userText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (lines.isNotEmpty() && lines.all { it is VegaLine.Say }) mine
            // The server is down: the phone's own manual, as offline.
            else if (manual != null && carQuestion) fromManual(manual.answer(userText) ?: manual.missingAnswer())
            else VegaLine.Say(Replies.ONLINE_UNAVAILABLE).toDsl()
        }
    }

    private fun fromManual(answer: ManualAnswer): String {
        lastManualAnswer = answer
        return answer.toDsl()
    }
}
