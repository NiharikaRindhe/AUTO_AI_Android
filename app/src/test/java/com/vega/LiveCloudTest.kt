package com.vega

import com.vega.brain.Brain
import com.vega.brain.DialogContext
import com.vega.brain.Hinglish
import com.vega.llm.CloudLlm
import com.vega.llm.CommandParser
import com.vega.llm.ConversationMemory
import com.vega.llm.GemPrompt
import com.vega.llm.HybridLlm
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The app's real online path (HybridLlm + CloudLlm + WebFacts) against the real cloud model, 8 Dec QA pass.
 * Off by default (it costs credits and needs internet): run with VEGA_LIVE=1 in the environment.
 * Writes build/live-report.txt with every turn, its time and what Gem said.
 */
class LiveCloudTest {
    private fun file(vararg names: String) = names.map(::File).first { it.exists() }

    @Test
    fun everyKindOfQuestionOnline() = runBlocking {
        assumeTrue("set VEGA_LIVE=1 to run against the cloud model", System.getenv("VEGA_LIVE") == "1")
        assumeTrue("no cloud key in this build", BuildConfig.VEGA_LLM_KEY.isNotBlank())
        val prompt = GemPrompt(file("src/main/assets/llm/gem_prompt.txt", "app/src/main/assets/llm/gem_prompt.txt").readText())
        // One conversation per block; a blank line starts a new drive (fresh memory).
        val blocks = file("src/test/resources/live-online.txt", "app/src/test/resources/live-online.txt").readText()
            .split(Regex("""\n\s*\n""")).map { b -> b.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") } }
            .filter { it.isNotEmpty() }
        val report = StringBuilder()
        val problems = mutableListOf<String>()
        var turns = 0
        val times = mutableListOf<Long>()
        for (block in blocks) {
            val memory = ConversationMemory()
            val cloud = CloudLlm(BuildConfig.VEGA_LLM_URL.trimEnd('/'), BuildConfig.VEGA_LLM_KEY, BuildConfig.VEGA_LLM_MODEL,
                BuildConfig.VEGA_LLM_REASONING, prompt, memory)
            val llm = HybridLlm(PatternLlm(), cloud, ManualFixture.manual(), memory) { true }
            val brain = Brain(llm)
            val ctx = DialogContext()
            report.append("=".repeat(60)).append('\n')
            for (said in block) {
                ctx.hinglish = Hinglish.detect(said)
                val t0 = System.nanoTime()
                val lines = try { brain.decide(said, ctx).lines } catch (e: Exception) { listOf(VegaLine.Say("ERROR ${e.javaClass.simpleName}: ${e.message}")) }
                val ms = (System.nanoTime() - t0) / 1_000_000
                times += ms
                turns++
                val text = lines.filterIsInstance<VegaLine.Say>().joinToString(" ") { it.text }
                val tools = lines.filterIsInstance<VegaLine.Tool>().joinToString(" ") { it.toDsl() }
                val source = when {
                    llm.lastManualAnswer != null -> "card"
                    tools.isNotEmpty() && text.isEmpty() -> "rule"
                    else -> "cloud/rule"
                }
                report.append("Driver: $said\n%6d ms [$source] Gem: $text $tools\n".format(ms))
                // Remember the turn as the app does (calls and messages stay out).
                if (!ConversationMemory.isPrivate(lines)) memory.add(said, text.ifEmpty { tools })
                when {
                    text.startsWith("ERROR") -> problems += "$said: $text"
                    text.contains("online brain isn't reachable") -> problems += "$said: cloud unreachable"
                    Regex("[\\u0900-\\u097F]").containsMatchIn(text) -> problems += "$said: Devanagari in the reply"
                    lines.any { it is VegaLine.Tool && it.name.startsWith("msg.send") } -> problems += "$said: sent a message without asking"
                }
            }
        }
        times.sort()
        report.append("\n$turns turns; median ${times[times.size / 2]} ms, 90% under ${times[(times.size * 9) / 10]} ms, slowest ${times.last()} ms\n")
        report.append("problems: ${problems.size}\n").append(problems.joinToString("\n"))
        File("build/live-report.txt").writeText(report.toString())
        println(report)
        assertTrue(problems.joinToString("\n"), problems.size <= turns / 20)
    }
}
