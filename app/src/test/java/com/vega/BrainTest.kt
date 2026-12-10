package com.vega

import com.vega.actions.PlaceName
import com.vega.brain.Brain
import com.vega.brain.ChoiceKind
import com.vega.brain.Contact
import com.vega.brain.ContactMatch
import com.vega.brain.DialogContext
import com.vega.brain.MessageDraft
import com.vega.brain.NameMatcher
import com.vega.llm.CommandParser
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class BrainTest {
    private val brain = Brain(PatternLlm())

    private fun decide(text: String, ctx: DialogContext = DialogContext()) =
        runBlocking { brain.decide(text, ctx, LocalTime.of(18, 40)) }

    private fun tool(name: String, vararg args: Pair<String, String>) = VegaLine.Tool(name, mapOf(*args))

    @Test
    fun parsesTheGuideExamples() {
        assertEquals(
            listOf(tool("win.set", "pos" to "driver", "pct" to "50"), tool("hvac.power", "on" to "false")),
            CommandParser.parse("<t>win.set pos=driver pct=50</t><t>hvac.power on=false</t>"),
        )
        assertEquals(
            tool("media.search", "app" to "youtube", "query" to "hanuman chalisa"),
            CommandParser.parse("""<t>media.search app=youtube query="hanuman chalisa"</t>""").single(),
        )
        assertEquals(VegaLine.Say("I'm great, Niharika!"), CommandParser.parse("<say>I'm great, Niharika!</say>").single())
        assertEquals(VegaLine.Escalate, CommandParser.parse("<esc/>").single())
    }

    @Test
    fun dslRoundTrips() {
        val t = tool("msg.draft", "to" to "rohan", "body" to "I'm coming late")
        assertEquals(t, CommandParser.parse(t.toDsl()).single())
    }

    @Test
    fun contextHeaderMatchesTheGuide() {
        assertEquals(
            "[ctx t=18:40 spd=0 drv=Niharika priv=ask net=0 media=none draft=none lang=english]",
            DialogContext().toCtxLine(LocalTime.of(18, 40)),
        )
    }

    @Test
    fun fixedPhrasesSkipTheLlm() {
        val d = decide("Pause!")
        assertEquals(Brain.Source.RULES, d.source)
        assertEquals(tool("media.ctrl", "action" to "pause"), d.lines.single())
    }

    @Test
    fun youtubeSearch() {
        assertEquals(
            tool("media.search", "app" to "youtube", "query" to "Hanuman Chalisa"),
            decide("Hey Vega, play Hanuman Chalisa on YouTube").lines.single(),
        )
        assertEquals(
            tool("media.search", "app" to "youtube", "query" to "Hanuman Chalisa"),
            decide("Hey Gem, play Hanuman Chalisa on YouTube").lines.single(),
        )
    }

    private fun assertAllMean(expected: VegaLine, vararg phrasings: String) {
        phrasings.forEach { assertEquals("“$it”", expected, decide(it).lines.single()) }
    }

    @Test
    fun youtubeSearchVariations() {
        assertAllMean(
            tool("media.search", "app" to "youtube", "query" to "hanuman chalisa"),
            "hey can you please play hanuman chalisa on youtube",
            "hey vega, play hanuman chalisa on youtube",
            "can you play hanuman chalisa on youtube",
            "could you put on hanuman chalisa on youtube for me?",
            "Vega play hanuman chalisa on youtube please",
            "please play the song hanuman chalisa on youtube",
            "I want to listen to hanuman chalisa on youtube",
            "I'd like to hear hanuman chalisa on youtube",
            "search youtube for hanuman chalisa",
            "open youtube and play hanuman chalisa",
            "play on youtube hanuman chalisa",
            "youtube pe hanuman chalisa chalao",
            "hanuman chalisa youtube pe bajao",
        )
    }

    @Test
    fun navigationVariations() {
        assertAllMean(
            tool("nav.to", "dest" to "pune railway station"),
            "can you take me to pune railway station",
            "hey vega, I want to go to pune railway station",
            "how do I get to pune railway station",
            "please navigate to pune railway station",
            "let's go to pune railway station",
            "show me the way to pune railway station",
        )
        assertAllMean(tool("nav.saved", "name" to "home"), "can you take me home please", "I want to go home", "how do I get home")
        assertAllMean(
            tool("nav.nearby", "what" to "petrol pump"),
            "can you find the nearest petrol pump",
            "hey, where is the nearest petrol pump",
            "help me find the nearest petrol pump",
        )
    }

    @Test
    fun callAndMessageVariations() {
        assertAllMean(
            tool("call.place", "to" to "rohan"),
            "can you call rohan",
            "please call rohan for me",
            "make a call to rohan",
            "give rohan a call",
            "call to rohan",
            "rohan ko call karo",
        )
        assertAllMean(
            tool("msg.draft", "to" to "rohan", "body" to "I'm coming late"),
            "can you message rohan I'm coming late",
            "hey vega, please text rohan that I'm coming late",
            "send a message to rohan saying I'm coming late",
        )
    }

    @Test
    fun messagingApps() {
        val whatsapp = tool("msg.draft", "to" to "rohan", "body" to "i will come in 5 min", "app" to "whatsapp")
        assertAllMean(
            whatsapp,
            "open whatsapp and message rohan i will come in 5 min",
            "open whatsapp and send rohan i will come in 5 min",
            "open whatsapp and send a message to rohan that i will come in 5 min",
            "message rohan on whatsapp i will come in 5 min",
            "send rohan a message on whatsapp that i will come in 5 min",
            "whatsapp rohan i will come in 5 min",
            "send a whatsapp message to rohan saying i will come in 5 min",
            "hey vega, can you message rohan on whatsapp i will come in 5 min",
        )
        assertAllMean(
            tool("msg.draft", "to" to "rohan", "body" to "i will come in 5 min", "app" to "telegram"),
            "open telegram and message rohan i will come in 5 min",
            "message rohan on telegram i will come in 5 min",
            "telegram rohan i will come in 5 min",
        )
        assertAllMean(
            tool("msg.draft", "to" to "rohan", "body" to "i will come in 5 min", "app" to "instagram"),
            "open insta and message rohan i will come in 5 min",
            "open instagram and text rohan i will come in 5 min",
            "message rohan on instagram i will come in 5 min",
        )
        assertAllMean(
            tool("msg.draft", "to" to "rohan", "body" to "i will come in 5 min", "app" to "sms"),
            "open sms and message rohan i will come in 5 min",
            "open messages and text rohan i will come in 5 min",
            "send an sms to rohan i will come in 5 min",
            "sms rohan i will come in 5 min",
        )
        // No app named: Gem AI must not pick one itself.
        assertAllMean(
            tool("msg.draft", "to" to "rohan", "body" to "i will come in 5 min"),
            "text rohan i will come in 5 min",
            "message rohan i will come in 5 min",
            "tell rohan that i will come in 5 min",
        )
        assertAllMean(tool("msg.draft", "to" to "rohan", "app" to "whatsapp"), "message rohan on whatsapp")
        // Full names before "on <app>"; without an app the action layer splits the name using contacts.
        assertAllMean(
            tool("msg.draft", "to" to "rohan patil", "body" to "see you tonight", "app" to "whatsapp"),
            "message rohan patil on whatsapp see you tonight",
            "send rohan patil a message on whatsapp saying see you tonight",
        )
        assertAllMean(tool("msg.draft", "to" to "rohan patil", "app" to "whatsapp"), "message rohan patil on whatsapp")
        assertAllMean(tool("app.open", "name" to "insta"), "open insta")
        assertTrue(decide("open whatsapp and tell me a joke").lines.none { it is VegaLine.Tool && it.name == "msg.draft" })
    }

    @Test
    fun askedWhichAppTheAnswerPicksIt() {
        val ctx = DialogContext().apply { draft = MessageDraft("", "Rohan Patil", "9876543210", "I will come in 5 min") }
        assertEquals(tool("msg.channel", "app" to "whatsapp"), decide("on whatsapp", ctx).lines.single())
        assertEquals(tool("msg.channel", "app" to "whatsapp"), decide("WhatsApp please", ctx).lines.single())
        assertEquals(tool("msg.channel", "app" to "sms"), decide("send it as an SMS", ctx).lines.single())
        assertEquals(tool("msg.channel", "app" to "sms"), decide("normal message", ctx).lines.single())
        assertEquals(tool("msg.channel", "app" to "telegram"), decide("telegram", ctx).lines.single())
        assertEquals(tool("msg.channel", "app" to "instagram"), decide("insta", ctx).lines.single())
        assertEquals(tool("msg.cancel"), decide("cancel", ctx).lines.single())
        // "send it" before an app is chosen reaches msg.send, which asks for the app instead of sending.
        assertEquals(tool("msg.send"), decide("send it", ctx).lines.single())
        // Unrelated commands still work while the question is open.
        val empty = DialogContext().apply { draft = MessageDraft("", "Rohan Patil", "9876543210", "") }
        assertEquals(tool("media.ctrl", "action" to "pause"), decide("pause", empty).lines.single())
    }

    @Test
    fun carVariations() {
        assertAllMean(tool("hvac.power", "on" to "false"), "can you switch off the AC", "please turn the AC off", "hey vega turn off the ac please")
        assertAllMean(tool("hvac.temp", "val" to "22"), "it's so hot in here", "I'm feeling too hot", "bahut garmi hai")
        assertAllMean(tool("hvac.temp", "delta" to "-2"), "can you make it a bit cooler", "cool down the car")
        assertAllMean(tool("win.set", "pos" to "driver", "pct" to "50"), "could you open my window halfway please")
        assertEquals(
            listOf(tool("win.set", "pos" to "driver", "pct" to "50"), tool("hvac.power", "on" to "false")),
            decide("hey vega can you open my window halfway and please switch off the AC").lines,
        )
    }

    @Test
    fun destinationsAreTidiedForMaps() {
        assertEquals("Pune railway station", PlaceName.tidy("the railway station of Pune"))
        assertEquals("Pune railway station", PlaceName.tidy("railway station in pune"))
        assertEquals("Mumbai airport", PlaceName.tidy("the airport at Mumbai"))
        assertEquals("Nashik main bus stand", PlaceName.tidy("the main bus stand of Nashik"))
        assertEquals("Gateway of India", PlaceName.tidy("the Gateway of India"))
        assertEquals("pune railway station", PlaceName.tidy("pune railway station"))
    }

    @Test
    fun severalSentencesInOneGo() {
        assertEquals(
            listOf(tool("hvac.temp", "delta" to "-2")),
            decide("it is getting so hot in here, can you cool down the car").lines,
        )
        assertEquals(
            tool("msg.draft", "to" to "rohan", "body" to "I'm coming late"),
            decide("message rohan, I'm coming late").lines.single(),
        )
    }

    @Test
    fun fixedPhraseVariations() {
        assertAllMean(tool("media.ctrl", "action" to "pause"), "can you pause the music", "hey vega, pause it please", "please pause")
        assertAllMean(tool("volume.set", "dir" to "up"), "could you turn up the volume", "volume up please")
        val ctx = DialogContext().apply { draft = MessageDraft("sms", "Rohan", "9876543210", "I'm coming late") }
        assertEquals(tool("msg.send"), decide("yes please send it", ctx).lines.single())
        assertEquals(tool("msg.send"), decide("ok vega, send it now", ctx).lines.single())
    }

    @Test
    fun smallTalkStillWorks() {
        assertTrue(decide("hi").lines.single() is VegaLine.Say)
        assertTrue(decide("hey vega, how are you").lines.single() is VegaLine.Say)
    }

    @Test
    fun navigation() {
        assertEquals(tool("nav.to", "dest" to "pune railway station"), decide("take me to pune railway station").lines.single())
        assertEquals(tool("nav.nearby", "what" to "petrol pump"), decide("find the nearest petrol pump").lines.single())
        assertEquals(tool("nav.saved", "name" to "home"), decide("take me home").lines.single())
    }

    @Test
    fun compoundCommand() {
        assertEquals(
            listOf(tool("win.set", "pos" to "driver", "pct" to "50"), tool("hvac.power", "on" to "false")),
            decide("open my window halfway and switch off the AC").lines,
        )
    }

    @Test
    fun itsTooHotTurnsOnTheAc() {
        assertEquals(tool("hvac.temp", "val" to "22"), decide("it's too hot").lines.single())
    }

    @Test
    fun numberPicksFromOpenResults() {
        val ctx = DialogContext().apply { choosing = ChoiceKind.NAV }
        assertEquals(tool("nav.select", "index" to "2"), decide("the second one", ctx).lines.single())
    }

    @Test
    fun sendNeedsAnOpenDraft() {
        assertTrue(decide("send it").lines.none { it is VegaLine.Tool && it.name == "msg.send" })
        val ctx = DialogContext().apply { draft = MessageDraft("sms", "Rohan", "9876543210", "I'm coming late") }
        assertEquals(tool("msg.send"), decide("send it", ctx).lines.single())
    }

    @Test
    fun draftFlow() {
        assertEquals(
            tool("msg.draft", "to" to "rohan", "body" to "I'm coming late"),
            decide("message rohan I'm coming late").lines.single(),
        )
        val ctx = DialogContext().apply { draft = MessageDraft("sms", "Rohan", "9876543210", "I'm coming late") }
        assertEquals(
            tool("msg.edit", "op" to "append", "text" to "I'll reach by 7"),
            decide("and add that I'll reach by 7", ctx).lines.single(),
        )
    }

    @Test
    fun tellMeAJokeIsNotAMessage() {
        assertTrue(decide("tell me a joke").lines.single() is VegaLine.Say)
    }

    @Test
    fun indianNameSpellings() {
        val contacts = listOf(
            Contact("Gargee Joshi", "1"), Contact("Rohan Patil", "2"), Contact("Rohan Shah", "3"), Contact("Mummy", "4"),
        )
        assertEquals(ContactMatch.One(contacts[0]), NameMatcher.match("gargi", contacts))
        assertEquals(ContactMatch.One(contacts[1]), NameMatcher.match("rohan patil", contacts))
        assertEquals(ContactMatch.One(contacts[3]), NameMatcher.match("mom", contacts))
        assertTrue(NameMatcher.match("rohan", contacts) is ContactMatch.Many)
        assertEquals(ContactMatch.None, NameMatcher.match("priya", contacts))
    }
}
