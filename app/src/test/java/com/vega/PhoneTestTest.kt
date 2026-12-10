package com.vega

import com.vega.brain.Brain
import com.vega.brain.ChoiceKind
import com.vega.brain.Contact
import com.vega.brain.DialogContext
import com.vega.brain.PendingContact
import com.vega.knowledge.ManualAnswer
import com.vega.knowledge.ManualKnowledge
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import com.vega.speech.Devanagari
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What failed in the 19 Nov test on the Android 12 phone, as the Hindi recognizer wrote it. */
class PhoneTestTest {
    private class Remote : LlmEngine {
        var calls = 0
        override suspend fun generate(ctxLine: String, userText: String): String { calls++; return "<say>from the server</say>" }
    }

    // Like the real offline manual: no match gives the "no confident match" answer, never null.
    private class Manual : ManualKnowledge {
        override fun answer(question: String) = missingAnswer()
        override fun missingAnswer(hinglish: Boolean) = ManualAnswer("I couldn't find a confident match in the installed car manual.", "Test manual")
    }

    private val remote = Remote()
    private val brain = Brain(HybridLlm(PatternLlm(), remote, Manual()))

    private fun lines(text: String, ctx: DialogContext = DialogContext()) = runBlocking { brain.decide(text, ctx) }.lines

    private fun assertTool(text: String, name: String, vararg args: Pair<String, String>, ctx: DialogContext = DialogContext()) {
        val t = lines(text, ctx).filterIsInstance<VegaLine.Tool>().single()
        assertEquals("$text → ${t.toDsl()}", name, t.name)
        args.forEach { (k, v) -> assertEquals("$text → ${t.toDsl()}", v, t.arg(k)) }
    }

    @Test
    fun commandsThatMissed() {
        assertTool("hai please open whatsapp", "app.open", "name" to "whatsapp")
        assertTool("play Hanuman Chalisa on Yutub", "media.search", "app" to "youtube", "query" to "Hanuman Chalisa")
        assertTool("Hanuman Chalisa play kariye youtube par", "media.search", "app" to "youtube", "query" to "Hanuman Chalisa")
        assertTool("youtube par Hanuman Chalisa play kariye", "media.search", "app" to "youtube", "query" to "Hanuman Chalisa")
        assertTool("open spotify aur play Sahib", "media.search", "app" to "spotify", "query" to "Sahib")
        assertTool("open whatsapp aur message Yash good morning", "msg.draft", "to" to "Yash", "body" to "good morning", "app" to "whatsapp")
        assertTool("please navigate me to Pune railway station", "nav.to", "dest" to "Pune railway station")
        assertTool("Faind mein Nearbi gas station", "nav.nearby", "what" to "gas station")
        assertTool(Devanagari.toRoman("फाइंड में नेअरबी गैस स्टेशन"), "nav.nearby", "what" to "gas station")
    }

    // 2 Dec test on the new phone: "send message to yash I am coming late today on whatsapp" sent
    // "I am coming late today on whatsapp". The app said at the end picks the channel and leaves the message.
    @Test
    fun appNamedAtTheEndOfAMessage() {
        fun draft(text: String): Pair<String, String?> {
            val t = lines(text).filterIsInstance<VegaLine.Tool>().single()
            assertEquals(text, "msg.draft", t.name)
            val (body, appAtEnd) = com.vega.actions.MessageActions.appAtEnd(t.arg("body").orEmpty())
            return body to (t.arg("app") ?: appAtEnd)
        }
        assertEquals("I am coming late today" to "whatsapp", draft("send message to yash I am coming late today on whatsapp"))
        assertEquals("I am coming late today" to "whatsapp", draft("send message to Yash I am coming late today on WhatsApp."))
        assertEquals("reaching in 10 minutes" to "whatsapp", draft("message yash reaching in 10 minutes via whatsapp please"))
        assertEquals("on my way" to "telegram", draft("text Yash on my way using Telegram"))
        assertEquals("main late aa rahi hoon" to "whatsapp", draft("Yash ko message bhejo ki main late aa rahi hoon whatsapp pe"))
        assertEquals("main late hoon" to "sms", draft("Yash ko message bhejo main late hoon sms se bhejo"))
        // Still part of the message.
        assertEquals("call me on whatsapp" to null, com.vega.actions.MessageActions.appAtEnd("call me on whatsapp"))
        assertEquals("I am coming late today" to null, draft("send message to yash I am coming late today"))
        // Named first, still fine.
        assertEquals("I am coming late today" to "whatsapp", draft("send message to yash on whatsapp I am coming late today"))
    }

    // 4 Dec: with the internet on, the Hindi reply said "internet nahi mil raha" when only the PC server was missing.
    @Test
    fun serverMissingIsNotCalledNoInternet() {
        val hindi = com.vega.brain.Hinglish.translate(com.vega.brain.Replies.ONLINE_UNAVAILABLE)
        assertEquals("Maaf kijiye, yeh samajh nahi aaya, aur abhi online server se connect nahi ho pa raha. " +
            "Car, music, navigation, call aur message sab chalega.", hindi)
        assertTrue(!hindi.contains("internet"))
    }

    // 3 Dec home test: the same message sometimes got "I can't reach my online brain": speech-to-text wrote it
    // differently and the offline rules missed it. Every one of these must be the same WhatsApp draft.
    @Test
    fun otherWaysOfAskingForTheSameMessage() {
        val want = "I will come late tomorrow" to "whatsapp"
        for (said in listOf(
            "message yash I will come late tomorrow on whatsapp",
            "Messages Yash I will come late tomorrow on WhatsApp",
            "massage Yash I will come late tomorrow on WhatsApp",
            "Message. Yash, I will come late tomorrow on WhatsApp",
            "Hey Jim message Yash I will come late tomorrow on WhatsApp",
            "message for Yash I will come late tomorrow on WhatsApp",
            "message Yash I will come late tomorrow on what's app",
            "message Yash I will come late tomorrow on what's up",
            "send message on WhatsApp to Yash I will come late tomorrow",
            "let Yash know on WhatsApp that I will come late tomorrow",
            "send Yash a message I will come late tomorrow on WhatsApp",
            "message Yash I will come late tomorrow. On WhatsApp.",
        )) {
            val t = lines(said).filterIsInstance<VegaLine.Tool>().single()
            assertEquals(said, "msg.draft", t.name)
            assertEquals(said, "Yash", t.arg("to")!!.replaceFirstChar { it.uppercase() })
            val (body, appAtEnd) = com.vega.actions.MessageActions.appAtEnd(t.arg("body").orEmpty())
            assertEquals(said, want, body.replaceFirstChar { it.uppercase() } to (t.arg("app") ?: appAtEnd))
        }
        // No app named: Gem asks which one.
        for (said in listOf("drop a message to Yash I will come late tomorrow", "inform Yash that I will come late tomorrow",
                            "let Yash know that I will come late tomorrow", "write to Yash I will come late tomorrow")) {
            assertTool(said, "msg.draft", "to" to "Yash", "body" to "I will come late tomorrow")
        }
        for (said in listOf("Yash ko WhatsApp karo ki main kal late aaunga", "WhatsApp pe Yash ko bolo main kal late aaunga",
                            "whatsapp pe Yash ko message bhejo main kal late aaunga")) {
            assertTool(said, "msg.draft", "to" to "Yash", "app" to "whatsapp", "body" to "main kal late aaunga")
        }
        // Not messages.
        assertTool("let me know the weather", "weather.get")
        assertTool("message Yash hey what's up", "msg.draft", "body" to "hey what's up")
    }

    // 1 Dec phone test: a stop on the way, and "bas … tak" ("just up to …") left in the destination.
    @Test
    fun destinationsFromTheFirstDecemberTest() {
        assertTool("take me to Hinjewadi Metro station and also I just stop near Wakad", "nav.to",
            "dest" to "Hinjewadi Metro station", "via" to "Wakad")
        assertTool("navigate to Hinjewadi Metro station and stop near Wakad", "nav.to", "dest" to "Hinjewadi Metro station", "via" to "Wakad")
        assertTool("take me to Hinjewadi metro station via Wakad", "nav.to", "dest" to "Hinjewadi metro station", "via" to "Wakad")
        assertTool("take me to Hinjewadi metro station, I want to make a stop at the Wakad bridge", "nav.to",
            "dest" to "Hinjewadi metro station", "via" to "Wakad bridge")
        assertTool("bus Hinjewadi Metro Station Tak chalo", "nav.to", "dest" to "Hinjewadi Metro Station")
        assertTool("bas Hinjewadi metro station tak le chalo", "nav.to", "dest" to "Hinjewadi metro station")
        assertTool("Wakad hote hue Hinjewadi metro station le chalo", "nav.to", "dest" to "Hinjewadi metro station", "via" to "Wakad")
        // Must stay as they were
        assertTool("bus stand tak le chalo", "nav.to", "dest" to "bus stand")
        assertTool("take me to Pune railway station", "nav.to", "dest" to "Pune railway station")
        assertTool("take me to the bus stop", "nav.to", "dest" to "bus stop")
        assertTool("take me to the bus stop near Wakad", "nav.to", "dest" to "bus stop near Wakad")
        assertTool("take me to Hinjewadi stopping at Wakad", "nav.to", "dest" to "Hinjewadi", "via" to "Wakad")
        assertTrue(com.vega.brain.Hinglish.detect("Wakad hote hue Hinjewadi metro station le chalo"))
        val plain = lines("take me to Phoenix mall").filterIsInstance<VegaLine.Tool>().single()
        assertEquals(null, plain.arg("via"))
        assertEquals("Wakad hote hue Hinjewadi ke liye navigation shuru kar diya.",
            com.vega.brain.Hinglish.translate(com.vega.brain.Replies.navigatingVia("Hinjewadi", "Wakad")))
        // 3 Dec home test: "adding a stop", and Maps picked another PG for the stop.
        assertTool("take me to the hinjewadi metro station and adding a stop near comfort stay pg", "nav.to",
            "dest" to "hinjewadi metro station", "via" to "comfort stay pg")
        assertTool("take me to Hinjewadi metro station and add a stop at Comfort Stay PG", "nav.to",
            "dest" to "Hinjewadi metro station", "via" to "Comfort Stay PG")
        assertTrue(com.vega.actions.NavActions.sameName("comfort stay pg", "Comfort Stay PG", null, "Comfort Stay PG, Hinjawadi, Pune, Maharashtra 411057"))
        assertTrue(!com.vega.actions.NavActions.sameName("comfort stay pg", "Elite Living PG", null, "Elite Living PG, Hinjawadi, Pune"))
        assertTrue(!com.vega.actions.NavActions.sameName("comfort stay pg", "411057", null, "Hinjawadi, Pune, Maharashtra 411057"))
        assertEquals("Wakad hote hue Hinjewadi ke liye navigation shuru kar diya. Maps mein stop ek baar check kar lijiye.",
            com.vega.brain.Hinglish.translate(com.vega.brain.Replies.navigatingVia("Hinjewadi", "Wakad") + " " + com.vega.brain.Replies.CHECK_STOP))
    }

    // English spoken to the Hindi recognizer, exactly as the phone wrote it (screenshots, 19 Nov 10:01–10:03).
    @Test
    fun englishWrittenInDevanagari() {
        val whatsapp = Devanagari.toRoman("ओपन व्हाट्सएप और मैसेज यश गुड मॉर्निंग")
        assertEquals("open whatsapp aur message Yash good morning", whatsapp)
        assertTool(whatsapp, "msg.draft", "to" to "Yash", "body" to "good morning", "app" to "whatsapp")

        val youtube = Devanagari.toRoman("यूट्यूब पर हनुमान चालीसा प्ले करिए")
        assertEquals("youtube par Hanuman Chalisa play kariye", youtube)
        assertTool(youtube, "media.search", "app" to "youtube", "query" to "Hanuman Chalisa")

        // "and" written as एंड (15:26 test): was read as "End" and the whole line became one app name.
        val insta = Devanagari.toRoman("ओपन इंस्टाग्राम एंड मैसेज पिंग हेलो")
        assertEquals("open instagram and message", insta.substringBefore(" message") + " message")
        assertTool(insta, "msg.draft", "app" to "instagram")

        assertTool(Devanagari.toRoman("नेविगेट मी टुवर्ड्स नागपुर"), "nav.to", "dest" to "Nagpur")
        assertTool("navigate me towards Nagpur", "nav.to", "dest" to "Nagpur")
        assertTool("okay no navigate me to Lalbagcha Raja", "nav.to", "dest" to "Lalbagcha Raja")
        assertTool("open Yutub and play hum Sath Sath hain", "media.search", "app" to "youtube", "query" to "hum Sath Sath hain")
        assertTool(Devanagari.toRoman("हम साथ साथ हैं चलाइए यूट्यूब पर"), "media.search", "app" to "youtube")
        assertTool(Devanagari.toRoman("यूट्यूब ओपन करिए और हम साथ साथ हैं गाना चलाइए"), "media.search", "app" to "youtube")
        assertTool("E Sahab ko call kariye", "call.place", "to" to "E Sahab")
        // Left is the passenger side in Indian cars (the server opened the driver's window).
        assertTool("Gadi ki left side ki window neeche kariye", "win.set", "pos" to "passenger", "pct" to "100")
        assertTool("left side ki window kholiye", "win.set", "pos" to "passenger")
        // Cold means warmer, never cooler (the server lowered it by 2).
        assertTool("mujhe thandi lag rahi hai kuch kariye", "hvac.temp", "val" to "26")
        assertTool("mujhe bahut garmi ho rahi hai kuch kariye", "hvac.temp", "val" to "22")
        assertTool("whatsapp open kariye", "app.open", "name" to "whatsapp")
        // Not a contact called "open".
        val group = lines("whatsapp open kariye aur Sies Grup mein Likhie hello Gais")
        assertTrue(group.toString(), group.none { it is VegaLine.Tool && it.arg("to") == "open" })
        assertEquals("don't put Hinjewadi after every location", Devanagari.toRoman("डोंट पुट हिंजेवाड़ी आफ्टर एवरी लोकेशन"))
        assertTool(Devanagari.toRoman("ओके नेविगेट मी टू नागपुर जंक्शन"), "nav.to", "dest" to "Nagpur junction")

        val nearby = Devanagari.toRoman("फाइंड में नेआर्बी गैस स्टेशन")
        assertTool(nearby, "nav.nearby", "what" to "gas station")
    }

    // English-first test, 20 Nov: whole sentences as the recognizer wrote them.
    @Test
    fun longEnglishSentences() {
        assertTool("okay okay so before that I want to Call Yash", "call.place", "to" to "Yash")
        assertTool("I want to call Yash", "call.place", "to" to "Yash")
        assertTool("okay so I want to go to Leela Super Speciality Hospital today so can you navigate me to that",
            "nav.to", "dest" to "Leela Super Speciality Hospital")
        assertTool("I am heading towards Leela Super Speciality Hospital", "nav.to", "dest" to "Leela Super Speciality Hospital")
        assertTool("open WhatsApp and message Yash how are you", "msg.draft", "to" to "Yash", "body" to "how are you")
    }

    // The server's advice next to a command is kept; its narration of the command is not (it would be said twice).
    @Test
    fun adviceStaysNarrationGoes() {
        class Says(val raw: String) : LlmEngine { override suspend fun generate(ctxLine: String, userText: String) = raw }
        fun said(raw: String) = runBlocking { Brain(Says(raw)).decide("something new", DialogContext()) }.lines
        val advice = said("<t>hvac.temp delta=-2</t><say>Actually, increasing the temperature will make the car warmer; lower it to cool down.</say>")
        assertEquals(2, advice.size)
        val narration = said("<t>nav.to dest=\"Lalbagcha Raja\"</t><say>Setting navigation to Lalbagcha Raja.</say>")
        assertEquals(1, narration.size)
    }

    // "Which one?" with Baba Bsnl, Baba❤️ and Dad (15:27 test): the name said inside a longer reply picks it.
    @Test
    fun aContactNameInsideTheReplyPicksIt() {
        fun picking() = DialogContext().apply {
            pendingContact = PendingContact(PendingContact.Kind.MESSAGE,
                listOf(Contact("Baba Bsnl", "1"), Contact("Baba❤️", "2"), Contact("Dad", "3")), body = "hello", channel = "whatsapp")
            choosing = ChoiceKind.CONTACT
        }
        assertTool("message Baba on whatsapp", "contact.select", "index" to "2", ctx = picking())
        assertTool("message on Baba", "contact.select", "index" to "2", ctx = picking())
        assertTool("Baba heart", "contact.select", "index" to "2", ctx = picking())
        assertTool("message Baba Hart", "contact.select", "index" to "2", ctx = picking())
        assertTool("Baba BSNL wala", "contact.select", "index" to "1", ctx = picking())
        assertTool("Dad", "contact.select", "index" to "3", ctx = picking())
    }

    @Test
    fun aTitleAfterWhichOneIsANewSearch() {
        val ctx = DialogContext().apply { choosing = ChoiceKind.MEDIA }
        assertTool("Lamha Lamha", "media.search", "query" to "Lamha Lamha", ctx = ctx)
        // Chat right after "Which one?" is still chat, not a song search.
        for (chat in listOf("सुप्रभात", "आप कैसे हो")) {
            val picking = DialogContext().apply { choosing = ChoiceKind.MEDIA }
            assertTrue(chat, lines(Devanagari.toRoman(chat), picking).none { it is VegaLine.Tool })
        }
        // A car question right after a song search is a question, not a title (2 Dec phone test, offline).
        val offline = Brain(HybridLlm(PatternLlm(), remote, Manual(), canUseNetwork = { false }))
        for (q in listOf("what tyre pressure should I keep", "which petrol should I use", "how do I open the bonnet", "petrol kitna hai")) {
            val picking = DialogContext().apply { choosing = ChoiceKind.MEDIA }
            val got = runBlocking { offline.decide(q, picking) }.lines
            assertTrue("$q → $got", got.none { it is VegaLine.Tool && it.name == "media.search" })
        }
    }

    @Test
    fun notUnderstoodGoesToTheServerNotTheManual() {
        val before = remote.calls
        assertEquals(listOf<VegaLine>(VegaLine.Say("from the server")), lines("tell me something interesting"))
        assertEquals(before + 1, remote.calls)
        // Online, car questions go to the server too: it has the manuals and the conversation.
        assertEquals(listOf<VegaLine>(VegaLine.Say("from the server")), lines("how do I change the engine oil"))
        assertEquals(before + 2, remote.calls)
        // Offline, the phone's own manual answers.
        val offline = Brain(HybridLlm(PatternLlm(), remote, Manual(), canUseNetwork = { false }))
        val car = runBlocking { offline.decide("how do I change the engine oil", DialogContext()) }.lines.single() as VegaLine.Say
        assertTrue(car.text.startsWith("I couldn't find a confident match"))
        assertEquals(before + 2, remote.calls)
    }
}
