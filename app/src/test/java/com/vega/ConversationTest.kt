package com.vega

import com.vega.llm.CloudLlm
import com.vega.llm.ConversationMemory
import com.vega.llm.GemPrompt
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 8 Dec: "understand the context of the conversation so the talk connects". Every exchange is remembered (commands
 * and manual answers too, never calls or messages); follow-ups go to the online assistant with that memory and this
 * car's facts; the manual cards answer only fresh car questions online.
 */
class ConversationTest {
    private var clock = 0L
    private fun memory() = ConversationMemory(nowMs = { clock })

    @Test
    fun remembersTheLastTurnsAndForgetsAfterAQuietSpell() {
        val m = memory()
        for (i in 1..8) m.add("question $i", "answer $i")
        val msgs = m.messages()
        assertEquals(12, msgs.size) // the last 6 exchanges
        assertEquals("user" to "question 3", msgs.first())
        assertEquals("assistant" to "answer 8", msgs.last())
        clock += 11 * 60_000L
        assertTrue(m.messages().isEmpty())
    }

    @Test
    fun callsAndMessagesAreNeverRemembered() {
        assertTrue(ConversationMemory.isPrivate(listOf(VegaLine.Tool("msg.draft", mapOf("to" to "Rohan")))))
        assertTrue(ConversationMemory.isPrivate(listOf(VegaLine.Tool("call.dial", mapOf("name" to "Mom")))))
        assertFalse(ConversationMemory.isPrivate(listOf(VegaLine.Tool("media.search", mapOf("query" to "arijit singh")))))
    }

    @Test
    fun followUpsAreToldFromFreshQuestions() {
        val m = memory()
        assertFalse("nothing said yet", m.isFollowUp("who is he"))
        m.add("what tyre pressure should I keep", "Front 26 to 28 psi…")
        assertTrue(m.isFollowUp("where can I fill air"))
        assertTrue(m.isFollowUp("and what if I'm carrying four people and some luggage in the back"))
        assertTrue(m.isFollowUp("aur peeche wale tyre mein kitni hawa daalni chahiye"))
        assertFalse(m.isFollowUp("how do I check the engine oil level on this car properly"))
        clock += 4 * 60_000L
        assertFalse("too long ago", m.isFollowUp("where can I fill air"))
    }

    private class Recorder : LlmEngine {
        val asked = mutableListOf<String>()
        override suspend fun generate(ctxLine: String, userText: String): String { asked += userText; return "<say>From the cloud.</say>" }
    }

    @Test
    fun onlineTheCardsAnswerOnlyFreshCarQuestions() = runBlocking {
        val m = memory()
        val cloud = Recorder()
        val llm = HybridLlm(PatternLlm(), cloud, ManualFixture.manual(), m) { true }
        // A fresh car question: the card, instantly.
        assertTrue(llm.generate("[ctx lang=english]", "what tyre pressure should I keep").contains("26 to 28 psi"))
        assertNotNull(llm.lastManualAnswer)
        m.add("what tyre pressure should I keep", "Front tyres 26 to 28 psi…")
        // A follow-up: the cloud, which has the conversation (not the AC air-vent card it used to get).
        assertEquals("<say>From the cloud.</say>", llm.generate("[ctx lang=english]", "where can i fill air"))
        // Everyday talk is never a car card ("mood kharab" got a suspension answer).
        m.clear()
        assertEquals("<say>From the cloud.</say>", llm.generate("[ctx lang=hinglish]", "aaj mera mood bahut kharab hai"))
        assertNull(llm.lastManualAnswer)
        assertEquals(listOf("where can i fill air", "aaj mera mood bahut kharab hai"), cloud.asked)
    }

    @Test
    fun offlineEverydayTalkStillGetsNoCarCard() = runBlocking {
        val llm = HybridLlm(PatternLlm(), Recorder(), ManualFixture.manual(), memory()) { false }
        for (q in listOf("aaj mera mood bahut kharab hai", "i got a promotion today", "office mein boss ne bahut daanta")) {
            llm.generate("[ctx lang=hinglish]", q)
            assertNull("$q got ${llm.lastManualAnswer?.text}", llm.lastManualAnswer)
        }
    }

    @Test
    fun theCloudHearsTheConversationAndThisCarsFacts() = runBlocking {
        val prompt = GemPrompt(listOf(File("src/main/assets/llm/gem_prompt.txt"), File("app/src/main/assets/llm/gem_prompt.txt")).first { it.exists() }.readText())
        val m = memory()
        m.add("the battery light came on", "If the battery light stays on while driving, the battery isn't charging.")
        var sent = JSONObject()
        val fake = FakeCloud { body -> sent = body; "<say>Usually a loose alternator belt.</say>" }
        try {
            val llm = CloudLlm(fake.url, "k", "m", "none", prompt, m, carFacts = { listOf("It's usually a loose or broken alternator belt.") }) { _, _ -> null }
            assertEquals("<say>Usually a loose alternator belt.</say>", llm.generate("[ctx lang=english]", "what could be the reason"))
        } finally {
            fake.close()
        }
        val msgs = sent.getJSONArray("messages")
        assertEquals("the battery light came on", msgs.getJSONObject(1).getString("content"))
        assertEquals("assistant", msgs.getJSONObject(2).getString("role"))
        assertEquals("what could be the reason", msgs.getJSONObject(msgs.length() - 1).getString("content"))
        val system = msgs.getJSONObject(0).getString("content")
        assertTrue("CAR MANUAL EXCERPTS:\n[1] It's usually a loose or broken alternator belt." in system)
        assertTrue("warm, cool and very friendly" in system && "CONVERSATION:" in system)
    }
}

/** A one-request stand-in for the cloud model's chat endpoint, on this PC. */
class FakeCloud(reply: (JSONObject) -> String) : AutoCloseable {
    private val socket = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
    val url = "http://127.0.0.1:${socket.localPort}/v1"
    private val worker = kotlin.concurrent.thread {
        socket.accept().use { s ->
            val input = s.getInputStream().bufferedReader()
            input.readLine()
            var length = 0
            while (true) {
                val line = input.readLine()
                if (line.isNullOrEmpty()) break
                val (k, v) = line.split(":", limit = 2).map { it.trim() }
                if (k.equals("Content-Length", true)) length = v.toInt()
            }
            val body = JSONObject(String(CharArray(length).also { var n = 0; while (n < length) n += input.read(it, n, length - n) }))
            val out = JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("message",
                JSONObject().put("content", reply(body))))).toString().toByteArray()
            s.getOutputStream().apply {
                write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray())
                write(out); flush()
            }
        }
    }

    override fun close() { worker.join(2_000); socket.close() }
}
