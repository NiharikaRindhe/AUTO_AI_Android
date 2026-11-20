package com.vega

import com.vega.actions.CarActions
import com.vega.brain.Brain
import com.vega.brain.DialogContext
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.VegaLine
import com.vega.vehicle.Feature
import com.vega.vehicle.SimulatedVehicle
import com.vega.vehicle.Vehicle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleTest {
    private val offline = object : LlmEngine {
        override suspend fun generate(ctxLine: String, userText: String): String =
            throw AssertionError("Car commands must not need the server: $userText")
    }
    private val brain = Brain(HybridLlm(PatternLlm(), offline))

    private fun decide(text: String, ctx: DialogContext = DialogContext()) = runBlocking { brain.decide(text, ctx) }

    @Test
    fun feelingHotCoolsTheCarOffline() {
        val car = CarActions()
        val decision = decide("I'm feeling hot")
        val tool = decision.lines.filterIsInstance<VegaLine.Tool>().single()
        assertEquals("hvac.temp", tool.name)
        val result = car.handle(tool)
        assertTrue(result.ok)
        assertTrue(car.state.value.acOn)
        assertEquals(22, car.state.value.tempC)
    }

    @Test
    fun fuelQuestionIsAnsweredFromTheCarOffline() {
        val vehicle = SimulatedVehicle().apply { simulate(fuelPct = 30) }
        val car = CarActions(vehicle)
        val tool = decide("how much fuel do I have?").lines.filterIsInstance<VegaLine.Tool>().single()
        assertEquals("car.status", tool.name)
        assertEquals("Fuel is at 30 percent, about 150 kilometres of range.", car.handle(tool).speech)
    }

    @Test
    fun unsupportedControlsAreRefusedNotFaked() {
        val noWindows = object : Vehicle by SimulatedVehicle() {
            override fun supports(feature: Feature) = feature != Feature.WINDOWS
        }
        val car = CarActions(noWindows)
        val result = car.handle(VegaLine.Tool("win.set", mapOf("pos" to "all", "pct" to "100")))
        assertFalse(result.ok)
        assertTrue(noWindows.state.value.windows.values.all { it == 0 })
    }
}
