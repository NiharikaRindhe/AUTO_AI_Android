package com.vega

import com.vega.brain.Brain
import com.vega.brain.DialogContext
import com.vega.brain.Hinglish
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import com.vega.speech.Devanagari
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevanagariTest {
    private val brain = Brain(HybridLlm(PatternLlm(), object : LlmEngine {
        override suspend fun generate(ctxLine: String, userText: String): String =
            throw AssertionError("Hindi commands must work offline: $userText")
    }))

    /** What the Hindi recognizer writes → the command Gem AI runs. */
    private fun assertTool(hindi: String, name: String, vararg args: Pair<String, String>) {
        val roman = Devanagari.toRoman(hindi)
        val t = runBlocking { brain.decide(roman, DialogContext()) }.lines.filterIsInstance<VegaLine.Tool>().single()
        assertEquals("$hindi → $roman → ${t.toDsl()}", name, t.name)
        args.forEach { (k, v) -> assertEquals("$hindi → $roman → ${t.toDsl()}", v, t.arg(k)) }
    }

    @Test
    fun wordsBecomeRuleSpellings() {
        assertEquals("ac on kar do", Devanagari.toRoman("एसी ऑन कर दो"))
        assertEquals("driver ki khidki thodi khol do", Devanagari.toRoman("ड्राइवर की खिड़की थोड़ी खोल दो"))
        // Nukta written separately, or left out, gives the same word.
        assertEquals("khidki", Devanagari.toRoman("खिड़की"))
        assertEquals("khidki", Devanagari.toRoman("खिडकी"))
        // English typed in Latin letters passes through.
        assertEquals("AC on kar do", Devanagari.toRoman("AC on कर दो"))
        assertEquals("ac 22 degree par kar do", Devanagari.toRoman("एसी २२ डिग्री पर कर दो"))
    }

    @Test
    fun chatFromTheVoiceTest() {
        // What the Hindi recognizer wrote during the 18 Nov voice test.
        assertEquals("aaj ka tapmaan bataiye", Devanagari.toRoman("आज का तापमान बताइए"))
        assertEquals("tell me aaj ka weather", Devanagari.toRoman("टेल मी आज का वेदर"))
        assertEquals("bataiye today's weather", Devanagari.toRoman("बताइए टुडे'ज़ वेदर"))
        assertEquals("suprabhat", Devanagari.toRoman("सुप्रभात"))
        assertTrue(Hinglish.detect(Devanagari.toRoman("आज का तापमान बताइए")))
        assertTrue(Hinglish.detect(Devanagari.toRoman("टेल मी आज का वेदर")))
    }

    @Test
    fun unknownWordsAreSpelledBySound() {
        assertEquals("Hadapsar", Devanagari.toRoman("हडपसर"))
        assertEquals("Rohan", Devanagari.toRoman("रोहन"))
        assertEquals("Suresh", Devanagari.toRoman("सुरेश"))
        assertEquals("Pune", Devanagari.toRoman("पुणे"))
    }

    @Test
    fun hindiSpeechRunsCommands() {
        assertTool("एसी ऑन कर दो", "hvac.power", "on" to "true")
        assertTool("एसी 22 डिग्री पर कर दो", "hvac.temp", "val" to "22")
        assertTool("मुझे गर्मी लग रही है", "hvac.temp", "val" to "22")
        assertTool("सारी खिड़कियां बंद करो", "win.set", "pos" to "all", "pct" to "0")
        assertTool("ड्राइवर की खिड़की थोड़ी खोल दो", "win.adjust", "pos" to "driver", "delta" to "20")
        assertTool("हडपसर ले चलो", "nav.to", "dest" to "Hadapsar")
        assertTool("घर ले चलो", "nav.saved", "name" to "home")
        assertTool("पास में पेट्रोल पंप ढूंढो", "nav.nearby", "what" to "petrol pump")
        assertTool("रोहन को कॉल करो", "call.place", "to" to "Rohan")
        assertTool("गाना चलाओ", "media.ctrl", "action" to "play")
        assertTool("आवाज़ कम करो", "volume.set", "dir" to "down")
        assertTool("कितना पेट्रोल बचा है", "car.status", "what" to "fuel")
    }

    @Test
    fun conversationFixesFromTheVoiceTest() {
        // Chat replies come from the server when online; these are the offline answers.
        val offline = { hindi: String -> runBlocking { PatternLlm().generate("", Devanagari.toRoman(hindi)) } }
        assertEquals("<say>Suprabhat! Bataiye, aaj kahan chalein?</say>", offline("सुप्रभात"))
        assertTrue(offline("मैं बहुत थक गई हूं").startsWith("<say>Thoda break"))
        val say = { hindi: String -> runBlocking { brain.decide(Devanagari.toRoman(hindi), DialogContext()) }.lines }
        assertTool("आज का तापमान बताइए", "weather.get")
        assertTool("टेल मी आज का वेदर", "weather.get")
        assertTool("एसी का तापमान 24 पर कर दो", "hvac.temp", "val" to "24")
        assertEquals("Abhi main mausam nahi dekh sakti.", Hinglish.translate(com.vega.brain.Replies.WEATHER_LATER))
        // A joke goes to the chat model, not to YouTube.
        assertTrue(runCatching { say("मुझे एक चुटकुला सुनाओ") }.isFailure)
        assertTrue(Hinglish.detect(Devanagari.toRoman("एसी 22 डिग्री पर कर दो"), spokeHindi = true))
        assertEquals("AC chalu kar diya, 22 degree par.", Hinglish.translate("AC on at 22 degrees."))
    }

    @Test
    fun englishSaidInHindiStillWorks() {
        assertTool("टर्न ऑन द एसी", "hvac.power", "on" to "true")
        assertFalse(Hinglish.detect(Devanagari.toRoman("टर्न ऑन द एसी")))
        assertTrue(Hinglish.detect(Devanagari.toRoman("एसी ऑन कर दो")))
    }

    @Test
    fun hindiRepliesAreSpokenInDevanagari() {
        assertEquals("AC चालू कर दिया.", Devanagari.forSpeech("AC chalu kar diya.", Hinglish::detect))
        assertEquals(
            "Rohan को call लग रहा है.",
            Devanagari.forSpeech("Rohan ko call lag raha hai.", Hinglish::detect),
        )
        // English sentences are left alone, even inside a Hinglish reply.
        assertEquals("The capital of France is Paris.", Devanagari.forSpeech("The capital of France is Paris.", Hinglish::detect))
    }
}
