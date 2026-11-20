package com.vega

import com.vega.actions.Forecast
import com.vega.actions.WeatherReport
import com.vega.brain.Brain
import com.vega.brain.DialogContext
import com.vega.llm.HybridLlm
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {
    private val brain = Brain(HybridLlm(PatternLlm(), null, null))

    private fun tool(text: String): VegaLine.Tool =
        runBlocking { brain.decide(text, DialogContext()) }.lines.filterIsInstance<VegaLine.Tool>().single()

    @Test
    fun dayAndPlaceAreUnderstood() {
        tool("what's the weather").let { assertEquals("weather.get", it.name); assertNull(it.arg("day")); assertNull(it.arg("place")) }
        tool("weather in Mumbai tomorrow").let { assertEquals("Mumbai", it.arg("place")); assertEquals("tomorrow", it.arg("day")) }
        tool("will it rain tomorrow").let { assertEquals("tomorrow", it.arg("day")); assertNull(it.arg("place")) }
        tool("Pune ka mausam kaisa hai").let { assertEquals("Pune", it.arg("place")) }
        tool("kal Mumbai ka mausam kaisa rahega").let { assertEquals("Mumbai", it.arg("place")); assertEquals("tomorrow", it.arg("day")) }
        // News is not a song to play.
        val news = runBlocking { brain.decide("aaj ki khabar sunao", DialogContext()) }.lines
        assertTrue(news.toString(), news.none { it is VegaLine.Tool && it.name == "media.search" })
        tool("kal ka mausam kaisa rahega").let { assertEquals("tomorrow", it.arg("day")); assertNull(it.arg("place")) }
        tool("mujhe aaj ka weather janna hai aap bata sakte hain").let { assertNull(it.arg("place")); assertNull(it.arg("day")) }
        tool("can you tell me the weather").let { assertNull(it.arg("place")) }
        // The AC's temperature is not the weather.
        val ac = runBlocking { brain.decide("AC ka tapmaan 22 kar do", DialogContext()) }.lines
        assertTrue(ac.toString(), ac.none { it is VegaLine.Tool && it.name == "weather.get" })
    }

    @Test
    fun spokenInEnglishOrHinglish() {
        val sunny = Forecast(nowTemp = 28.4, nowCode = 0, minTemp = 18.2, maxTemp = 31.0, dayCode = 1, rainChance = 10)
        assertEquals("It's 28 degrees and clear in Pune right now. Today 18 to 31 degrees.", WeatherReport.speak(sunny, "Pune", false, false))
        assertEquals("Pune mein abhi 28 degree hai, aasmaan saaf hai. Aaj 18 se 31 degree rahega.", WeatherReport.speak(sunny, "Pune", false, true))
        val wet = sunny.copy(dayCode = 63, rainChance = 80)
        assertEquals("Tomorrow in Mumbai: rainy, 18 to 31 degrees. Rain is likely, 80 percent chance.", WeatherReport.speak(wet, "Mumbai", true, false))
        assertEquals("Kal Mumbai mein baarish ka mausam hai, 18 se 31 degree rahega. Baarish ki sambhavna 80 percent hai, chhata saath rakhiye.",
            WeatherReport.speak(wet, "Mumbai", true, true))
    }
}
