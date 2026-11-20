package com.vega

import com.vega.actions.CarActions
import com.vega.brain.Brain
import com.vega.brain.DialogContext
import com.vega.brain.Hinglish
import com.vega.brain.Replies
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HinglishTest {
    private val brain = Brain(HybridLlm(PatternLlm(), object : LlmEngine {
        override suspend fun generate(ctxLine: String, userText: String): String =
            throw AssertionError("Hinglish commands must work offline: $userText")
    }))

    private fun tool(text: String, ctx: DialogContext = DialogContext()): VegaLine.Tool =
        runBlocking { brain.decide(text, ctx) }.lines.filterIsInstance<VegaLine.Tool>().single()

    private fun assertTool(text: String, name: String, vararg args: Pair<String, String>) {
        val t = tool(text)
        assertEquals("$text → ${t.toDsl()}", name, t.name)
        args.forEach { (k, v) -> assertEquals("$text → ${t.toDsl()}", v, t.arg(k)) }
    }

    @Test
    fun climateCommands() {
        assertTool("AC chalu karo", "hvac.power", "on" to "true")
        assertTool("AC band kar do", "hvac.power", "on" to "false")
        assertTool("AC 22 par kar do", "hvac.temp", "val" to "22")
        assertTool("temperature thoda kam karo", "hvac.temp", "delta" to "-2")
        assertTool("AC thoda badhao", "hvac.temp", "delta" to "2")
        assertTool("mujhe bahut garmi lag rahi hai", "hvac.temp", "val" to "22")
        assertTool("thand lag rahi hai", "hvac.temp", "val" to "26")
        assertTool("car thoda thanda karo", "hvac.temp", "delta" to "-2")
        assertTool("fan tez karo", "hvac.fan", "dir" to "up")
        assertTool("fan 3 par kar do", "hvac.fan", "level" to "3")
    }

    @Test
    fun windowCommands() {
        assertTool("khidki khol do", "win.set", "pos" to "driver", "pct" to "100")
        assertTool("saari khidkiyan band karo", "win.set", "pos" to "all", "pct" to "0")
        assertTool("driver ki khidki thodi khol do", "win.adjust", "pos" to "driver", "delta" to "20")
        assertTool("peeche ki window aadhi kholo", "win.set", "pos" to "rear", "pct" to "50")
    }

    @Test
    fun navigationMediaAndCalls() {
        assertTool("Hadapsar railway station le chalo", "nav.to", "dest" to "Hadapsar railway station")
        assertTool("mujhe ghar le chalo", "nav.saved", "name" to "home")
        assertTool("paas mein petrol pump dhundo", "nav.nearby", "what" to "petrol pump")
        assertTool("gaana band karo", "media.ctrl", "action" to "pause")
        assertTool("agla gaana", "media.ctrl", "action" to "next")
        assertTool("awaaz badhao", "volume.set", "dir" to "up")
        assertTool("Rohan ko call karo", "call.place", "to" to "Rohan")
        assertTool("Rohan ko whatsapp pe message bhejo ki main late hoon", "msg.draft", "to" to "Rohan", "app" to "whatsapp", "body" to "main late hoon")
        assertTool("kitna petrol bacha hai", "car.status", "what" to "fuel")
    }

    @Test
    fun detectsHinglishButNotEnglish() {
        assertTrue(Hinglish.detect("AC chalu karo"))
        assertTrue(Hinglish.detect("mujhe garmi lag rahi hai"))
        assertTrue(Hinglish.detect("haan"))
        assertTrue(Hinglish.detect("AC 22 par kar do"))
        assertTrue(Hinglish.detect("fan 3 par kar do"))
        assertFalse(Hinglish.detect("turn on the AC"))
        assertFalse(Hinglish.detect("navigate to Hadapsar railway station"))
        assertFalse(Hinglish.detect("do you know the main road"))
    }

    @Test
    fun fixedRepliesAreTranslatedAndNamesKept() {
        assertEquals("AC 22 degree par set kar diya.", Hinglish.translate(Replies.acTemp(22, turnedOn = false)))
        assertEquals("Saari khidkiyan poori khol di.", Hinglish.translate(Replies.window("all", 100)))
        assertEquals("Hadapsar railway station ke liye navigation shuru kar diya.", Hinglish.translate(Replies.navigatingTo("Hadapsar railway station")))
        assertEquals(
            "Petrol kam hai, lagbhag 70 kilometre ka bacha hai. Paas ka petrol pump dhoondh doon?",
            Hinglish.translate("Fuel is low, about 70 kilometres left. Shall I find the nearest petrol pump?"),
        )
        // Unknown sentences stay as they are.
        assertEquals("The capital of France is Paris.", Hinglish.translate("The capital of France is Paris."))
    }

    @Test
    fun fuelAnswerInHinglish() {
        val car = CarActions().apply { (vehicle as com.vega.vehicle.SimulatedVehicle).simulate(fuelPct = 30) }
        val reply = car.handle(tool("petrol kitna hai")).speech!!
        assertEquals("Petrol 30 percent hai, lagbhag 150 kilometre chal sakte hain.", Hinglish.translate(reply))
    }

    @Test
    fun statusAndDoorsInHinglish() {
        assertTool("AC ka status kya hai", "car.status", "what" to "climate")
        assertEquals("Driver ka darwaza khula hai.", Hinglish.translate(Replies.doorsOpen(setOf("driver"))))
        assertEquals("Driver ka darwaza aur dikki khule hain.", Hinglish.translate(Replies.doorsOpen(linkedSetOf("driver", "boot"))))
    }

    @Test
    fun englishCommandsStillWork() {
        assertTool("turn on the AC", "hvac.power", "on" to "true")
        assertTool("open all the windows", "win.set", "pos" to "all", "pct" to "100")
        assertTool("navigate to Hadapsar railway station", "nav.to", "dest" to "Hadapsar railway station")
    }
}
