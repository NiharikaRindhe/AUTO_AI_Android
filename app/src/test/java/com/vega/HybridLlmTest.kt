package com.vega

import com.vega.brain.Replies
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class HybridLlmTest {
    private val ctx = "[ctx t=10:30 spd=0 drv=Niharika priv=off net=1 media=none draft=none]"

    private class FakeRemote(private val reply: String? = "<say>From the manual.</say>") : LlmEngine {
        val asked = mutableListOf<String>()
        override suspend fun generate(ctxLine: String, userText: String): String {
            asked += userText
            return reply ?: throw IOException("offline")
        }
    }

    private fun run(text: String, remote: FakeRemote?) = runBlocking { HybridLlm(PatternLlm(), remote).generate(ctx, text) }

    @Test
    fun carCommandsStayOnTheDevice() {
        val remote = FakeRemote()
        assertTrue(run("open my window halfway and switch off the AC", remote).contains("win.set"))
        assertTrue(run("take me to pune railway station", remote).contains("nav.to"))
        assertTrue(run("message rohan on whatsapp i am late", remote).contains("msg.draft"))
        assertEquals(emptyList<String>(), remote.asked)
    }

    @Test
    fun manualQuestionsAndChatGoOnline() {
        val remote = FakeRemote()
        assertEquals("<say>From the manual.</say>", run("what tyre pressure should I keep", remote))
        assertEquals("<say>From the manual.</say>", run("how are you", remote)) // natural, not the canned line
        assertEquals(listOf("what tyre pressure should I keep", "how are you"), remote.asked)
    }

    @Test
    fun offlineFallsBackGracefully() {
        val offline = FakeRemote(reply = null)
        assertEquals(VegaLine.Say(Replies.ONLINE_UNAVAILABLE).toDsl(), run("what tyre pressure should I keep", offline))
        assertTrue(run("how are you", offline).contains("I'm great")) // canned small talk still works
    }

    @Test
    fun noServerConfiguredMeansFullyOffline() {
        assertEquals(VegaLine.Escalate.toDsl(), run("what tyre pressure should I keep", null))
    }
}
