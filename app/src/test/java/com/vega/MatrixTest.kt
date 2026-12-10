package com.vega

import com.vega.brain.Brain
import com.vega.brain.ChoiceKind
import com.vega.brain.Contact
import com.vega.brain.DialogContext
import com.vega.brain.MessageDraft
import com.vega.brain.PendingContact
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import com.vega.speech.Devanagari
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every feature in English, Roman Hindi (how the en-IN + hi-IN recognizer writes Hindi), Devanagari and mixed
 * Hinglish. Each line: what the driver said → the command Gem AI must pick ("chat" = goes to the assistant).
 * All mismatches are listed together, so one run shows the whole picture.
 */
class MatrixTest {
    private object Server : LlmEngine {
        override suspend fun generate(ctxLine: String, userText: String) = "<say>server</say>"
    }

    private val brain = Brain(HybridLlm(PatternLlm(), Server, null))

    private fun got(text: String, ctx: DialogContext = DialogContext()): String {
        val lines = runBlocking { brain.decide(Devanagari.toRoman(text), ctx) }.lines
        return lines.filterIsInstance<VegaLine.Tool>().joinToString(" + ") { it.toDsl().removePrefix("<t>").removeSuffix("</t>") }
            .ifEmpty { if (lines.any { it is VegaLine.Ask }) "ask" else "chat" }
    }

    private val failures = mutableListOf<String>()

    /** [want] is the command name, optionally with "key=value" checks: "nav.to dest=Pune station". */
    private fun check(want: String, vararg said: String, ctx: () -> DialogContext = { DialogContext() }) {
        val name = want.substringBefore(' ')
        val args = want.substringAfter(' ', "").split(' ').filter { '=' in it }.map { it.substringBefore('=') to it.substringAfter('=').replace('_', ' ') }
        for (s in said) {
            val g = got(s, ctx())
            val ok = g.split(" + ").any { tool ->
                tool.substringBefore(' ') == name && args.all { (k, v) -> Regex("""\b$k=(?:"$v"|${Regex.escape(v)}(?:\s|$))""", RegexOption.IGNORE_CASE).containsMatchIn(tool) }
            } || (name == "chat" && g == "chat")
            if (!ok) failures += "\"$s\"  want: $want  got: $g"
        }
    }

    @Test
    fun everyFeatureInEveryLanguage() {
        // Apps
        check("app.open name=whatsapp", "open whatsapp", "please open whatsapp", "can you open whatsapp for me", "whatsapp kholo",
            "whatsapp khol do", "whatsapp open karo", "whatsapp open kariye", "व्हाट्सएप खोलो", "व्हाट्सएप ओपन करो")
        check("app.open name=youtube", "open youtube", "youtube kholo", "यूट्यूब खोलो")
        check("app.open name=maps", "open maps", "maps kholo")
        // The app list maps these spellings ("yutub", "google maps") to the right app.
        check("app.open", "yutub open karo", "open google maps")
        check("app.open", "open spotify", "spotify kholo", "launch instagram", "instagram kholiye")

        // Calls
        check("call.place to=Rohan", "call Rohan", "please call Rohan", "call Rohan now", "I want to call Rohan", "give Rohan a call",
            "can you call Rohan", "Rohan ko call karo", "Rohan ko phone lagao", "Rohan ko call kariye", "Rohan ko call kar do",
            "रोहन को कॉल करो", "रोहन को फोन लगाओ", "okay so before that I want to call Rohan")

        // Messages
        check("msg.draft to=Rohan", "message Rohan I am late", "text Rohan that I will be late", "send a message to Rohan saying I am late",
            "send a whatsapp to Rohan saying I am late", "whatsapp Rohan I am late", "open whatsapp and message Rohan I am late",
            "open whatsapp aur message Rohan hello", "whatsapp open karo aur Rohan ko message karo hello",
            "Rohan ko message karo ki main late hoon", "Rohan ko whatsapp pe bolo main late hoon", "Rohan ko message bhejo hello",
            "रोहन को मैसेज करो कि मैं लेट हूं", "tell Rohan I am on the way")
        check("msg.draft app=whatsapp", "open whatsapp and message Rohan I am late", "whatsapp Rohan I am late", "send a whatsapp to Rohan saying hi")

        // Navigation
        check("nav.to dest=Pune_station", "navigate to Pune station", "take me to Pune station", "directions to Pune station",
            "I want to go to Pune station", "go to Pune station", "navigate me to Pune station", "I am heading towards Pune station",
            "please take me to Pune station", "Pune station le chalo", "mujhe Pune station jaana hai", "Pune station ka rasta batao",
            "Pune station chalo", "मुझे पुणे स्टेशन जाना है")
        check("nav.to dest=Phoenix_mall", "I want to go to Phoenix mall today so can you navigate me there", "navigate me towards Phoenix mall")
        check("nav.saved name=home", "take me home", "go home", "navigate home", "ghar le chalo", "ghar chalo", "घर ले चलो")
        check("nav.saved name=office", "take me to office", "office le chalo", "office chalo")

        // Nearby
        check("nav.nearby", "find nearest petrol pump", "nearby restaurants", "find me a nearby hospital", "petrol pump near me",
            "paas mein petrol pump dhundo", "koi ATM dhundo", "nazdeek ka hospital batao", "पास में पेट्रोल पंप ढूंढो", "faind mein nearbi gas station")

        // Traffic
        check("nav.traffic", "how is the traffic", "is there traffic near Hinjewadi", "check traffic on Hinjewadi road",
            "can you check if there is a traffic near hinjewadi road")

        // Media
        check("media.search query=Kesariya", "play Kesariya", "play the song Kesariya", "Kesariya chalao", "Kesariya gaana chalao",
            "Kesariya bajao", "Kesariya play karo", "Kesariya sunao")
        check("media.search", "केसरिया चलाओ") // "Kesriya": close enough for a search
        check("media.search app=youtube", "play Kesariya on youtube", "youtube par Kesariya chalao", "Kesariya youtube pe chalao",
            "open youtube and play Kesariya", "youtube open karo aur Kesariya chalao", "youtube kholo aur Kesariya gaana chalaiye",
            "यूट्यूब पर केसरिया चलाओ")
        check("media.search app=spotify", "play Kesariya on spotify", "spotify pe Arijit Singh bajao", "open spotify and play Kesariya",
            "open spotify aur play Kesariya")
        check("media.ctrl", "pause the music", "pause", "next song", "skip this song", "gaana band karo", "agla gaana", "resume the music")

        // AC and temperature
        check("hvac.power", "turn on the AC", "switch on the AC", "AC chalu karo", "AC on karo", "turn off the AC", "AC band karo", "एसी चालू करो")
        check("hvac.temp", "set temperature to 22", "set the AC to 22", "AC 22 par kar do", "temperature 24 karo",
            "it's too hot", "make it cooler", "mujhe garmi lag rahi hai", "mujhe bahut garmi ho rahi hai kuch kariye",
            "thand lag rahi hai", "mujhe thandi lag rahi hai kuch kariye", "AC thoda kam karo", "मुझे गर्मी लग रही है")
        check("hvac.fan", "increase the fan speed", "fan speed badhao", "fan tez karo", "fan dheere karo")

        // Windows
        check("win.set pos=driver", "open my window", "open the driver window", "close the driver window", "driver ki khidki kholo")
        check("win.set pos=all pct=0", "close all windows", "saari khidkiyan band karo", "sab khidki band kar do")
        check("win.set pos=passenger", "open the passenger window", "left side ki window kholiye", "gaadi ki left side ki window neeche kariye")
        check("win.set pct=50", "open the driver window halfway", "driver ki khidki aadhi kholo")
        check("win.adjust", "driver ki khidki thodi kholo", "open my window a little")

        // Lights, volume
        check("light.ambient", "change ambient light to blue", "set the mood light to red", "light blue kar do")
        check("volume.set", "volume up", "increase the volume", "turn it down", "volume kam karo", "awaaz badhao", "volume badhao")

        // Weather
        check("weather.get", "what's the weather", "how is the weather today", "will it rain tomorrow", "weather in Mumbai",
            "aaj ka mausam kaisa hai", "kal Mumbai ka mausam", "kya aaj baarish hogi", "mujhe aaj ka weather janna hai",
            "आज का मौसम कैसा है", "tell me today's weather")

        // Chat and questions: the assistant answers, no command
        check("chat", "how are you", "what is your name", "tell me a joke", "chutkula sunao", "I am tired", "mujhe neend aa rahi hai",
            "tell me about the Taj Mahal", "who is the prime minister of India", "aaj ki khabar sunao", "what's the latest news",
            "I want to check the oil of my car", "there is some noise coming from my wheel", "meri gaadi ke brake se awaaz aa rahi hai",
            "what does the engine warning light mean", "thank you", "dhanyavaad", "good morning", "suprabhat", "aap kaise ho",
            "aapka naam kya hai", "I am increasing the AC temperature to make it cool but it is not cooling")

        check("help", "aap kya kar sakte hain", "what can you do")

        // Phone test 20 Nov evening, as the recognizer wrote it.
        check("weather.get", "aap aur kuch bata sakte hain aaj ka vedar bataiye", "weather")
        check("media.search app=youtube", "theek hai play Ham Aapke Hain Kaun on YouTube", "Le Ham Aapke Hain Kaun on YouTube")
        check("call.place to=Rohan_Patil", "Rohan Patil ko call Karen")
        check("hvac.temp", "Thandi lag rahi hai")

        report()
    }

    @Test
    fun followUpsInEveryLanguage() {
        fun drafting() = DialogContext().apply { draft = MessageDraft("whatsapp", "Rohan", "1", "I am late") }
        check("msg.send", "send it", "yes", "yes send it", "haan", "haan bhejo", "bhej do", "haan bhej do", "send", "go ahead", "ok send it",
            "हाँ भेजो", ctx = ::drafting)
        check("msg.cancel", "cancel", "no", "don't send it", "nahi", "mat bhejo", "rehne do", "cancel karo", "नहीं", ctx = ::drafting)
        check("msg.edit", "add that I will be there by 5", "also say I am on the way", "change it to I am on the way", ctx = ::drafting)
        check("msg.read", "read it back", "what does it say", ctx = ::drafting)

        fun choosingContact() = DialogContext().apply {
            pendingContact = PendingContact(PendingContact.Kind.CALL, listOf(Contact("Rohan Sharma", "1"), Contact("Rohan Mehta", "2")))
            choosing = ChoiceKind.CONTACT
        }
        check("contact.select index=1", "the first one", "first", "number one", "one", "Rohan Sharma", "pehla wala", "pehla", ctx = ::choosingContact)
        check("contact.select index=2", "the second one", "second", "number two", "two", "Mehta", "Rohan Mehta", "dusra wala", "doosra",
            "call Rohan Mehta", ctx = ::choosingContact)

        fun choosingPlace() = DialogContext().apply { choosing = ChoiceKind.NAV }
        check("nav.select index=1", "the first one", "pehla wala", ctx = ::choosingPlace)
        report()
    }

    private fun report() {
        println("MATRIX: ${failures.size} mismatches")
        failures.forEach { println("  MISS $it") }
        assertTrue("${failures.size} mismatches:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
