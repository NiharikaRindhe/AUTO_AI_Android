package com.vega

import com.vega.brain.Brain
import com.vega.brain.DialogContext
import com.vega.brain.Replies
import com.vega.knowledge.ManualKnowledge
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Many ways of saying each offline command (src/test/resources/phrasebook.txt), with no internet and no server.
 * 4 Dec 2026: "sometimes it understands, sometimes it doesn't". Every line must give the expected command.
 */
class PhrasebookTest {
    private class NoServer : LlmEngine {
        override suspend fun generate(ctxLine: String, userText: String): String = throw java.io.IOException("offline")
    }

    private fun file(vararg names: String) = names.map(::File).first { it.exists() }

    // The real answer cards, with the model's vectors for every phrasebook line (made by build_cards.py), so
    // the cards are checked never to take over a command or small talk.
    private val manual: ManualKnowledge = ManualFixture.manual()

    private val unhelpful = listOf(Replies.NO_INTERNET, Replies.ONLINE_UNAVAILABLE, Replies.DIDNT_CATCH, Replies.CANT_YET)

    /** null when right, else what Gem did instead. */
    private fun check(expected: String, said: String): String? {
        val llm = HybridLlm(PatternLlm(), NoServer(), manual) { false }
        val lines = runBlocking { Brain(llm).decide(said, DialogContext()) }.lines
        val got = lines.joinToString(" ") { it.toDsl() }
        val parts = expected.trim().split(Regex("""\s+(?=\w+=)"""))
        val name = parts.first()
        when (name) {
            "say" -> return if (lines.isNotEmpty() && lines.all { it is VegaLine.Say } &&
                lines.none { l -> unhelpful.any { (l as VegaLine.Say).text.startsWith(it.take(30)) } } && llm.lastManualAnswer == null) null else got
            "manual" -> return if (llm.lastManualAnswer?.page != null || (llm.lastManualAnswer != null && !llm.lastManualAnswer!!.text.startsWith("I couldn't find that"))) null else got
            // Honestly says it needs the internet (chat, facts, news, live prices while offline).
            "offline" -> return if (lines.isNotEmpty() && lines.all { it is VegaLine.Say } && llm.lastManualAnswer == null &&
                lines.any { (it as VegaLine.Say).text.contains("internet", ignoreCase = true) }) null else got
            // Nothing is carried out: "don't open the window", "do not call anyone", gibberish.
            "none" -> return if (lines.none { it is VegaLine.Tool }) null else got
        }
        val tool = lines.filterIsInstance<VegaLine.Tool>().firstOrNull { it.name == name } ?: return got
        for (p in parts.drop(1)) {
            val (k, v) = p.split("=", limit = 2)
            if (!tool.arg(k).equals(v, ignoreCase = true)) return got
        }
        return null
    }

    private fun run(name: String): List<String> {
        val rows = file("src/test/resources/$name", "app/src/test/resources/$name").readLines()
            .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.substringBefore("|").trim() to it.substringAfter("|").trim() }
        val misses = rows.mapNotNull { (expected, said) -> check(expected, said)?.let { "$said  →  expected $expected, got $it" } }
        val report = "$name: ${rows.size - misses.size}/${rows.size} understood offline\n" + misses.joinToString("\n")
        println(report)
        runCatching { File("build/${name.removeSuffix(".txt")}-report.txt").writeText(report) }
        return misses
    }

    @Test
    fun everyWayOfSayingItWorksOffline() {
        val misses = run("phrasebook.txt")
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
    }

    @Test
    fun messyEverydayWordingsWorkOffline() {
        val misses = run("phrasebook-variants.txt")
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
    }

    /** The full feature matrix of the 8 Dec QA pass: every feature, several wordings, tricky cases. */
    @Test
    fun everyFeatureWorksOffline() {
        val misses = run("phrasebook-matrix.txt")
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
    }

    /** Written after the fixes and never used to change the rules: reported, and must stay at least 90%. */
    @Test
    fun freshMessyWordingsMostlyWorkOffline() {
        val misses = run("phrasebook-variants2.txt")
        val total = file("src/test/resources/phrasebook-variants2.txt", "app/src/test/resources/phrasebook-variants2.txt").readLines()
            .count { it.isNotBlank() && !it.trimStart().startsWith("#") }
        assertTrue(misses.joinToString("\n"), misses.size <= total / 10)
    }

    @Test
    fun freshWordingsWorkOffline() {
        val misses = run("phrasebook-fresh.txt")
        assertTrue(misses.joinToString("\n"), misses.isEmpty())
    }
}
