package com.vega


import com.vega.llm.CloudLlm
import com.vega.llm.GemPrompt
import com.vega.llm.ReplyFilter
import com.vega.llm.WebFacts
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * The app calling the cloud model directly (test builds on our own IVI, 7 Dec). It must behave like the server:
 * same instructions, same safety filter (the server's tests, ported), same web lookups, and no driver name sent.
 */
class CloudLlmTest {
    private fun file(vararg names: String) = names.map(::File).first { it.exists() }
    private val promptText = file("src/main/assets/llm/gem_prompt.txt", "app/src/main/assets/llm/gem_prompt.txt").readText()
    private val prompt = GemPrompt(promptText)

    @Test
    fun appAndServerUseTheSameInstructions() {
        val server = file("../server/vega_server/gem_prompt.txt", "server/vega_server/gem_prompt.txt").readText()
        assertEquals("copy server/vega_server/gem_prompt.txt to app/src/main/assets/llm/", server, promptText)
        assertEquals(setOf("SYSTEM", "NO_MANUAL", "NOT_ABOUT_CAR"), GemPrompt.parse(promptText).keys)
    }

    // ----- the server's to_vega_dsl tests -----

    @Test
    fun copiedExampleTagsAreDropped() {
        val (dsl, dropped) = ReplyFilter.toDsl("<t>win.set pos=all pct=100</t><t>light.ambient color=blue</t><say>hvac.fan level=3</say>",
            "how do I open the sunroof")
        assertFalse(dsl, "<t>" in dsl)
        assertEquals(setOf("win.set", "light.ambient", "hvac.fan"), dropped.toSet())
    }

    @Test
    fun callsAndMessagesNeverComeFromTheModel() {
        for (raw in listOf("<t>call.dial name=\"Rohan\"</t><say>Calling.</say>", "<t>msg.send to=\"Rohan\" text=\"hi\"</t>")) {
            assertFalse(raw, "<t>" in ReplyFilter.toDsl(raw, "call rohan and message him").first)
        }
    }

    @Test
    fun requestedCommandIsKeptAndNotSpoken() {
        assertEquals("<t>hvac.temp delta=-2</t>", ReplyFilter.toDsl("<say>hvac.temp delta=-2</say>", "it's stuffy in here").first)
        assertEquals("<t>win.set pos=driver pct=50</t><say>Opening it.</say>",
            ReplyFilter.toDsl("<say>Opening it.</say><t>win.set pos=driver pct=50</t>", "open my window halfway").first)
        assertEquals("<t>win.set pos=passenger pct=30</t><say>Khol deti hoon.</say>",
            ReplyFilter.toDsl("<t>win.set pos=passenger pct=30</t><say>Khol deti hoon.</say>", "khidki thodi kholo").first)
    }

    @Test
    fun onlyOneCommandPerReply() {
        val dsl = ReplyFilter.toDsl("<t>hvac.power on=true</t><t>hvac.temp val=20</t><say>Done.</say>", "it's hot, turn on the ac").first
        assertEquals(1, Regex("<t>").findAll(dsl).count())
    }

    @Test
    fun markdownCitationsAndWebTalkAreNotReadAloud() {
        assertEquals("<say>Press the red triangle button.</say>", ReplyFilter.toDsl("Press the red **triangle** button [1].", "hazard lights").first)
        assertEquals("<say>The capital is Canberra.</say>", ReplyFilter.toDsl("<say>WEB RESULTS says the capital is Canberra.</say>", "capital of australia").first
            .replace("<say>the", "<say>The"))
    }

    /** Found by the live online run, 8 Dec. */
    @Test
    fun commandNamesAndRepeatsAreNotSpokenAndGaramIsAboutTemperature() {
        assertEquals("<say>Any petrol pump has air. Want me to find one?</say>",
            ReplyFilter.toDsl("<say>Any petrol pump has air. /nav.nearby Want me to find one?</say>", "where can i fill air").first)
        assertEquals("<say>Pull over somewhere safe. Take a short break.</say>",
            ReplyFilter.toDsl("<say>Pull over somewhere safe. Take a short break. Pull over somewhere safe. Take a short break.</say>", "i am sleepy").first)
        assertEquals("<t>nav.nearby what=\"petrol pump\"</t><say>Finding one.</say>",
            ReplyFilter.toDsl("<t>nav.nearby what=\"petrol pump\"</t><say>Finding one.</say>", "where can i fill air").first)
        assertEquals("<t>hvac.temp delta=2</t><say>Thoda garam kar diya.</say>",
            ReplyFilter.toDsl("<t>hvac.temp delta=2</t><say>Thoda garam kar diya.</say>", "thoda aur garam karo").first)
    }

    @Test
    fun garbledSayTagKeepsTheAnswer() {
        assertEquals("<say>Pune is known as the Oxford of the East.</say>",
            ReplyFilter.toDsl("<pune is known as the Oxford of the East.</say>", "tell me a fun fact about Pune").first)
    }

    @Test
    fun emptyOutputGetsAFallbackAndLongOnesAreCut() {
        assertTrue("say it again" in ReplyFilter.toDsl("", "hmm").first)
        val long = (1..8).joinToString(" ") { "This is sentence number $it of a long answer." }
        val words = ReplyFilter.toDsl("<say>$long</say>", "tell me about it").first.split(' ').size
        assertTrue("$words words", words <= 46)
    }

    @Test
    fun noAcCommandForAnOverheatingEngine() {
        val (dsl, dropped) = ReplyFilter.toDsl("<t>hvac.power on=true</t><say>Stop now.</say>", "the temperature needle is in the red")
        assertFalse("<t>" in dsl)
        assertEquals(listOf("hvac.power"), dropped)
        assertEquals("<t>hvac.temp delta=-2</t>", ReplyFilter.toDsl("<t>hvac.temp delta=-2</t>", "the AC is not cooling").first)
    }

    // ----- the server's web and prompt tests -----

    @Test
    fun webLookupOnlyForFactsAndNews() {
        assertEquals("wiki", WebFacts.wanted("who is the prime minister of India", aboutCar = false))
        assertEquals("wiki", WebFacts.wanted("what is the full form of NASA", aboutCar = false))
        assertEquals("wiki", WebFacts.wanted("Taj Mahal ke bare mein batao", aboutCar = false))
        assertEquals("news", WebFacts.wanted("aaj ki khabar sunao", aboutCar = false))
        assertEquals("news", WebFacts.wanted("what's the latest news", aboutCar = false))
        for (chat in listOf("how are you", "what is your name", "tell me a joke", "kaise ho", "who made you")) {
            assertNull(chat, WebFacts.wanted(chat, aboutCar = false))
        }
        assertNull(WebFacts.wanted("what does the ABS light mean", aboutCar = true))
        assertEquals("prime minister India", WebFacts.keywords("can you tell me who is the prime minister of India"))
        assertEquals("", WebFacts.keywords("what's the latest news today"))
    }

    @Test
    fun headlinesAreReadFromTheFeed() {
        val rss = "<rss><channel><title>Google News</title><item><title>Rain in Pune &amp; Mumbai - Times</title></item>" +
            "<item><title><![CDATA[Sensex up 600]]></title></item></channel></rss>"
        assertEquals(listOf("Rain in Pune & Mumbai - Times", "Sensex up 600"), WebFacts.headlines(rss))
    }

    @Test
    fun manualRefusalOnlyForCarQuestionsAndWebResultsReachThePrompt() {
        fun system(q: String, web: WebFacts.Result? = null) = prompt.messages(q, "[ctx lang=english]", emptyList(), web).getJSONObject(0).getString("content")
        val sections = GemPrompt.parse(promptText)
        assertTrue(sections.getValue("NO_MANUAL") in system("how do I open the sunroof"))
        for (chat in listOf("how are you", "tell me a joke")) assertTrue(sections.getValue("NOT_ABOUT_CAR") in system(chat))
        val s = system("what's the news", WebFacts.Result("news", "- Rain in Pune", "Google News"))
        assertTrue("WEB RESULTS (latest headlines" in s && "Rain in Pune" in s)
    }

    // ----- the whole call, against a fake cloud model on this PC -----

    @Test
    fun askingTheCloudModelSendsNoNameAndFiltersTheReply() = runBlocking {
        var request = JSONObject()
        var auth = ""
        var path = ""
        // A one-request HTTP server on this PC standing in for NVIDIA.
        val fake = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val server = thread {
            fake.accept().use { s ->
                val input = s.getInputStream().bufferedReader()
                path = input.readLine().split(' ')[1]
                var length = 0
                while (true) {
                    val line = input.readLine()
                    if (line.isNullOrEmpty()) break
                    val (k, v) = line.split(":", limit = 2).map { it.trim() }
                    if (k.equals("Content-Length", true)) length = v.toInt()
                    if (k.equals("Authorization", true)) auth = v
                }
                request = JSONObject(String(CharArray(length).also { var n = 0; while (n < length) n += input.read(it, n, length - n) }))
                val reply = JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("message",
                    JSONObject().put("content", "<t>hvac.temp delta=2</t><t>call.dial name=\"Mom\"</t><say>Garam kar deti hoon.</say>")))).toString().toByteArray()
                s.getOutputStream().apply {
                    write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${reply.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(reply); flush()
                }
            }
        }
        try {
            val llm = CloudLlm("http://127.0.0.1:${fake.localPort}/v1", "test-key", "nvidia/test-model", "none", prompt) { _, _ -> null }
            val dsl = llm.generate("[ctx t=10:30 spd=40 drv=Priya priv=normal net=1 media=none draft=none lang=hinglish]", "thand lag rahi hai")
            assertEquals("<t>hvac.temp delta=2</t><say>Garam kar deti hoon.</say>", dsl)
            assertEquals("Bearer test-key", auth)
            assertEquals("nvidia/test-model", request.getString("model"))
            assertEquals("none", request.getString("reasoning_effort"))
            val sent = request.toString()
            assertFalse("the driver's name left the car", "Priya" in sent)
            assertTrue("drv=Driver" in sent && "lang=hinglish" in sent)
            assertEquals("/v1/chat/completions", path)
        } finally {
            server.join(2_000)
            fake.close()
        }
    }
}
