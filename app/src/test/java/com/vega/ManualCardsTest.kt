package com.vega

import com.vega.knowledge.ManualCards
import com.vega.knowledge.WordPiece
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The offline manual answers (7 Dec: "if the user asks about the manual in any way it should answer perfectly,
 * short and conversational, offline"). The app must decide exactly like build_cards.py, which measured accuracy
 * on questions the cards were never tuned on (manual-cards/sample/tests2.txt).
 */
class ManualCardsTest {
    private val cards = ManualFixture.cards()
    private val queries = ManualFixture.queries

    @Test
    fun wordPiecesMatchHuggingFace() {
        val vocab = ManualFixture.file("src/main/assets/manuals/embed/vocab.txt").readLines().dropLastWhile { it.isEmpty() }
        val tok = WordPiece(vocab)
        val wrong = queries.flatMap { q ->
            listOfNotNull(
                q.text.takeIf { !tok.encode(q.text).contentEquals(q.ids) },
                q.gloss.takeIf { !tok.encode(q.gloss).contentEquals(q.glossIds) },
            )
        }
        assertTrue("token ids differ for: ${wrong.take(10)}", wrong.isEmpty())
    }

    @Test
    fun hinglishGlossMatchesTheBuildScript() {
        val wrong = queries.filter { ManualFixture.gloss.apply(it.text) != it.gloss }.map { "${it.text} -> ${ManualFixture.gloss.apply(it.text)} (want ${it.gloss})" }
        assertTrue(wrong.take(10).joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun decidesLikeTheBuildScript() {
        assertEquals(ManualFixture.threshold, cards.threshold, 1e-9)
        val wrong = queries.mapNotNull { q ->
            val got = if (q.absent != null) cards.match(q.text, emptyList()) else cards.match(q.text, q.vectors)
            val (id, score) = when (got) {
                is ManualCards.Result.Answer -> got.card.id to got.score
                is ManualCards.Result.Unsure -> got.best.id to got.score
                is ManualCards.Result.NotInManual, ManualCards.Result.NotForCards -> null to 0.0
            }
            if (id != q.card || Math.abs(score - q.score) > 1e-3) "${q.text}: app $id $score, build ${q.card} ${q.score}" else null
        }
        assertTrue(wrong.take(10).joinToString("\n"), wrong.isEmpty())
    }

    private fun accuracy(set: String): Triple<Double, Int, Int> {
        val rows = queries.filter { it.set == set }
        val pos = rows.filter { it.gold != "NONE" }
        fun answered(q: ManualFixture.Query) = q.card != null && q.score >= cards.threshold
        val right = pos.count { answered(it) && it.card == it.gold }
        val wrong = pos.count { answered(it) && it.card != it.gold }
        val noneAnswered = rows.count { it.gold == "NONE" && answered(it) }
        return Triple(right.toDouble() / pos.size, wrong, noneAnswered)
    }

    @Test
    fun answersMostQuestionsItWasNeverTunedOn() {
        val (right, wrong, noneAnswered) = accuracy("tests2")
        assertTrue("right $right", right >= 0.90)
        assertTrue("wrong $wrong", wrong <= 10)
        assertTrue("non-manual answered $noneAnswered", noneAnswered <= 2)
    }

    @Test
    fun theOldQuickAnswerQuestionsAllStillWork() {
        val (right, wrong, noneAnswered) = accuracy("tests_quick")
        assertEquals(1.0, right, 0.0)
        assertEquals(0, wrong)
        assertEquals(0, noneAnswered)
    }

    @Test
    fun featuresTheManualNeverMentionsAreNotAnsweredFromANearbyCard() {
        for (q in listOf("how do I open the sunroof", "turn on cruise control", "where are the airbags", "open the boot", "dikki kaise kholein")) {
            assertTrue(q, cards.match(q, emptyList()) is ManualCards.Result.NotInManual)
        }
        val reply = cards.reply("how do I open the sunroof", false, 0) { error("no model needed") }!!
        assertEquals("I couldn't find a sunroof in this car's manual, so the car may not have it.", reply.text)
    }

    @Test
    fun livePricesAndNewsNeverComeFromACard() = runBlocking {
        // "what is the price of petrol today" got the "which petrol to use" card on the A31 (7 Dec).
        class NoServer : LlmEngine {
            override suspend fun generate(ctxLine: String, userText: String): String = throw java.io.IOException("offline")
        }
        for (q in listOf("what is the price of petrol today", "aaj petrol ka rate kya hai")) {
            assertTrue(q, cards.match(q, emptyList()) is ManualCards.Result.NotForCards)
            val llm = HybridLlm(PatternLlm(), NoServer(), ManualFixture.manual()) { false }
            val said = llm.generate("[ctx lang=english]", q)
            assertNull("$q answered from the manual: $said", llm.lastManualAnswer)
            assertTrue(said, com.vega.brain.Replies.NO_INTERNET in said)
        }
    }

    @Test
    fun everyAnswerIsShortAndSpokenInBothLanguages() {
        for (c in cards.cards) {
            for (a in listOf(c.answer, c.answerHinglish)) {
                assertTrue("${c.id}: $a", a.length in 20..260)
                assertTrue("${c.id} mentions pages: $a", !Regex("(?i)\\bpage\\b|\\bmanual says").containsMatchIn(a))
            }
            assertTrue("${c.id} Hinglish answer is in English", c.answer != c.answerHinglish)
        }
    }

    @Test
    fun cardsForAnotherCarAreRefused() {
        val f = ManualFixture
        assertNull(ManualCards.parse(f.file("src/main/assets/manuals/manual-cards.json").readText(),
            f.file("src/main/assets/manuals/manual-cards.vec").readBytes(), f.gloss, "some-other-car"))
    }

    @Test
    fun theDriverHearsTheAnswerInTheirLanguageOnlineOrOffline() = runBlocking {
        class NoServer : LlmEngine {
            override suspend fun generate(ctxLine: String, userText: String): String = throw java.io.IOException("offline")
        }
        val q = "tyre puncture ho gaya"
        for (online in listOf(false, true)) {
            val manual = ManualFixture.manual()
            val llm = HybridLlm(PatternLlm(), NoServer(), manual) { online }
            val hi = llm.generate("[ctx lang=hinglish]", q)
            assertTrue(hi, "Dheere se speed kam karke" in hi)
            assertEquals("flat_tyre answer page", 62, llm.lastManualAnswer?.page)
            val en = HybridLlm(PatternLlm(), NoServer(), manual) { online }.generate("[ctx lang=english]", q)
            assertTrue(en, "Slow down gently" in en)
        }
    }
}
