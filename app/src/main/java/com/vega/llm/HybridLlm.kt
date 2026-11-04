package com.vega.llm

import com.vega.brain.Replies
import kotlinx.coroutines.CancellationException

/**
 * Local patterns first: car commands stay instant and work offline. What they can't handle goes to the
 * online model, and so does small talk, so Vega answers naturally instead of with a canned line.
 * If the online model fails, the local answer stands (canned small talk), or Vega says it's offline.
 */
class HybridLlm(private val local: LlmEngine, private val remote: LlmEngine?) : LlmEngine {

    override suspend fun generate(ctxLine: String, userText: String): String {
        val mine = local.generate(ctxLine, userText)
        val lines = CommandParser.parse(mine)
        val onlyTalk = lines.all { it is VegaLine.Say || it == VegaLine.Escalate }
        if (remote == null || !onlyTalk) return mine
        return try {
            remote.generate(ctxLine, userText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (lines.isNotEmpty() && lines.all { it is VegaLine.Say }) mine else VegaLine.Say(Replies.ONLINE_UNAVAILABLE).toDsl()
        }
    }
}
