package com.vega

import com.vega.actions.CarActions
import com.vega.brain.Brain
import com.vega.brain.DialogContext
import com.vega.brain.WindowConversation
import com.vega.brain.WindowTurn
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WindowConversationTest {
    private val ctx = DialogContext()
    private val car = CarActions()
    private val brain = Brain(HybridLlm(PatternLlm(), object : LlmEngine {
        override suspend fun generate(ctxLine: String, userText: String): String =
            throw AssertionError("Window corrections must not call the server: $userText")
    }))

    private fun turn(text: String): Brain.Decision = runBlocking {
        brain.decide(text, ctx).also { decision ->
            WindowConversation.onDecision(ctx, decision.lines)
            decision.lines.filterIsInstance<VegaLine.Tool>().filter { it.name.startsWith("win.") || it.name.startsWith("hvac.") }
                .forEach { assertTrue("${it.toDsl()} failed", car.handle(it, ctx).ok) }
        }
    }

    @Test
    fun notAllKeepsTheWindowContextAndAsksBeforeChangingAnything() {
        turn("open the windows")
        assertTrue(car.state.value.windows.values.all { it == 100 })
        val correction = turn("not all")
        assertEquals(Brain.Source.RULES, correction.source)
        assertEquals("win.clarify", (correction.lines.single() as VegaLine.Tool).name)
        assertTrue(ctx.windowTurn!!.awaitingTarget)
        assertTrue(car.state.value.windows.values.all { it == 100 })
        turn("only mine")
        assertEquals(mapOf("driver" to 100, "passenger" to 0, "rear_left" to 0, "rear_right" to 0), car.state.value.windows)
    }

    @Test
    fun directCorrectionDoesNotNeedAnExtraQuestion() {
        turn("open all windows halfway")
        turn("no, not all, just the front windows")
        assertEquals(mapOf("driver" to 50, "passenger" to 50, "rear_left" to 0, "rear_right" to 0), car.state.value.windows)
    }

    @Test
    fun restoresPreviousPositionsRatherThanClosingEveryOtherWindow() {
        car.handle(VegaLine.Tool("win.set", mapOf("pos" to "passenger", "pct" to "35")))
        turn("open the windows")
        turn("not all")
        turn("the rear left one")
        assertEquals(mapOf("driver" to 0, "passenger" to 35, "rear_left" to 100, "rear_right" to 0), car.state.value.windows)
    }

    @Test
    fun closingAndRepeatedCorrectionsUseTheOriginalSnapshot() {
        car.handle(VegaLine.Tool("win.set", mapOf("pos" to "all", "pct" to "75")))
        turn("close the windows")
        turn("not all")
        turn("only driver")
        assertEquals(mapOf("driver" to 0, "passenger" to 75, "rear_left" to 75, "rear_right" to 75), car.state.value.windows)
        turn("only passenger")
        assertEquals(mapOf("driver" to 75, "passenger" to 0, "rear_left" to 75, "rear_right" to 75), car.state.value.windows)
    }

    @Test
    fun incrementalCorrectionDoesNotApplyTheAdjustmentTwice() {
        turn("open the windows a little")
        turn("not all")
        turn("only mine")
        assertEquals(mapOf("driver" to 20, "passenger" to 0, "rear_left" to 0, "rear_right" to 0), car.state.value.windows)
    }

    @Test
    fun restrictionInOneSentenceAsksBeforeOpeningAnyWindows() {
        turn("open the windows but not all")
        assertTrue(car.state.value.windows.values.all { it == 0 })
        assertTrue(ctx.windowTurn!!.awaitingTarget)
        turn("the front ones")
        assertEquals(mapOf("driver" to 100, "passenger" to 100, "rear_left" to 0, "rear_right" to 0), car.state.value.windows)
    }

    @Test
    fun restrictionWithATargetInOneSentenceExecutesOnlyThatTarget() {
        turn("open windows but not all only the passenger window")
        assertEquals(mapOf("driver" to 0, "passenger" to 100, "rear_left" to 0, "rear_right" to 0), car.state.value.windows)
    }

    @Test
    fun explicitAllWithANegationStillAsksBeforeActing() {
        turn("open all windows but not all of them")
        assertTrue(car.state.value.windows.values.all { it == 0 })
        assertTrue(ctx.windowTurn!!.awaitingTarget)
    }

    @Test
    fun vagueOrNegativeAnswersDoNotGuessAWindowOrReuseAnOldTarget() {
        turn("open windows but not all")
        for (reply in listOf("yes", "not the driver window", "no driver", "only not passenger", "the left one", "not all")) {
            turn(reply)
            assertTrue(ctx.windowTurn!!.awaitingTarget)
            assertTrue(car.state.value.windows.values.all { it == 0 })
        }
        turn("cancel")
        assertNull(ctx.windowTurn)
        assertTrue(car.state.value.windows.values.all { it == 0 })
    }

    @Test
    fun unrelatedCommandClearsWindowContext() {
        turn("open the windows")
        turn("pause music")
        assertNull(ctx.windowTurn)
        val result = turn("not all")
        assertTrue(result.lines.none { it is VegaLine.Tool })
        assertTrue(car.state.value.windows.values.all { it == 100 })
    }

    @Test
    fun staleOrRestartedConversationsCannotReplayWindowCommands() {
        turn("open the windows")
        ctx.windowTurn = ctx.windowTurn!!.copy(atMs = WindowTurn.nowMs() - 120_001)
        val result = turn("not all")
        assertTrue(result.lines.none { it is VegaLine.Tool })
        assertNull(ctx.windowTurn)
        assertFalse(car.handle(VegaLine.Tool("win.correct", mapOf("pos" to "driver")), DialogContext()).ok)
    }

    @Test
    fun compoundCommandCorrectionChangesWindowsOnly() {
        turn("open my window halfway and switch off the AC")
        turn("only passenger")
        assertEquals(0, car.state.value.windows["driver"])
        assertEquals(50, car.state.value.windows["passenger"])
        assertFalse(car.state.value.acOn)
    }

    /** 8 Dec: "open window, then later 'sirf driver ki'". Hinglish and typed-chat spellings, two steps, offline. */
    @Test
    fun hinglishCorrectionsInASecondStep() {
        val cases = listOf(
            listOf("window khol do", "sirf driver ki") to mapOf("driver" to 100, "passenger" to 0, "rear_left" to 0, "rear_right" to 0),
            listOf("khidkiyan kholo", "nahi sirf meri") to mapOf("driver" to 100, "passenger" to 0, "rear_left" to 0, "rear_right" to 0),
            listOf("saari khidkiyan khol do", "sirf passenger wali") to mapOf("driver" to 0, "passenger" to 100, "rear_left" to 0, "rear_right" to 0),
            listOf("open the windows", "sirf peeche wali") to mapOf("driver" to 0, "passenger" to 0, "rear_left" to 100, "rear_right" to 100),
            listOf("windows open kro", "only driver side") to mapOf("driver" to 100, "passenger" to 0, "rear_left" to 0, "rear_right" to 0),
        )
        val wrong = cases.mapNotNull { (said, want) ->
            val c = DialogContext()
            val carNow = CarActions()
            for (text in said) runBlocking {
                brain.decide(text, c).also { d ->
                    WindowConversation.onDecision(c, d.lines)
                    d.lines.filterIsInstance<VegaLine.Tool>().filter { it.name.startsWith("win.") }.forEach { carNow.handle(it, c) }
                }
            }
            carNow.state.value.windows.takeIf { it != want }?.let { "${said.joinToString(" → ")}: $it" }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun modelCannotInventInternalCorrectionCommands() = runBlocking {
        val untrusted = Brain(object : LlmEngine {
            override suspend fun generate(ctxLine: String, userText: String) = "<t>win.correct pos=all</t><t>win.clarify</t>"
        })
        assertEquals(listOf(VegaLine.Escalate), untrusted.decide("something unrelated", DialogContext()).lines)
    }
}
