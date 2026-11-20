package com.vega.actions

import com.vega.brain.Replies
import com.vega.brain.DialogContext
import com.vega.brain.WindowConversation
import com.vega.brain.WindowTurn
import com.vega.llm.VegaLine
import com.vega.vehicle.CAR_WINDOWS
import com.vega.vehicle.CarState
import com.vega.vehicle.Feature
import com.vega.vehicle.SimulatedVehicle
import com.vega.vehicle.Vehicle
import kotlinx.coroutines.flow.StateFlow

/** Windows, climate, light and car status, through the [Vehicle] layer (simulated until the CAN box is connected). */
class CarActions(val vehicle: Vehicle = SimulatedVehicle()) {

    val state: StateFlow<CarState> get() = vehicle.state
    private val _state get() = vehicle.state

    fun handle(tool: VegaLine.Tool, ctx: DialogContext? = null): ActionResult {
        feature(tool.name)?.let { if (!vehicle.supports(it)) return ActionResult(false, Replies.notSupported(it)) }
        val before = _state.value.windows.toMap()
        val result = when (tool.name) {
        "car.status" -> status(tool.arg("what"))
        "win.clarify" -> {
            val request = if (tool.arg("op") == "set") {
                WindowTurn(VegaLine.Tool("win.set", mapOf("pos" to "all", "pct" to (tool.arg("pct") ?: "100"))), before, emptySet())
            } else ctx?.windowTurn?.takeIf { it.isFresh() }
            if (request == null || ctx == null) ActionResult(false, "Please give the full window request.")
            else {
                ctx.windowTurn = request.copy(awaitingTarget = true, atMs = WindowTurn.nowMs())
                ActionResult(true, WindowConversation.QUESTION, followUp = true)
            }
        }
        "win.correct" -> correct(tool, ctx)
        "win.cancel" -> {
            ctx?.windowTurn = null
            ActionResult(true, "Okay. I won't make any further window changes.")
        }
        "win.set" -> {
            val pos = position(tool.arg("pos"))
            val pct = (tool.int("pct") ?: 100).coerceIn(0, 100)
            setWindows(pos) { pct }
            ActionResult(true, Replies.window(pos, pct))
        }
        "win.adjust" -> {
            val pos = position(tool.arg("pos"))
            val delta = tool.int("delta") ?: 20
            setWindows(pos) { (it + delta).coerceIn(0, 100) }
            ActionResult(true, Replies.windowNudged(pos, delta > 0))
        }
        "hvac.power" -> {
            val on = tool.bool("on") ?: true
            vehicle.setAc(on)
            ActionResult(true, Replies.acPower(on))
        }
        "hvac.temp" -> {
            val current = _state.value
            val target = (tool.int("val") ?: (current.tempC + (tool.int("delta") ?: 0))).coerceIn(16, 30)
            vehicle.setTemp(target)
            ActionResult(true, Replies.acTemp(target, turnedOn = !current.acOn))
        }
        "hvac.fan" -> {
            val current = _state.value.fan
            val level = (tool.int("level") ?: (current + if (tool.arg("dir") == "down") -1 else 1)).coerceIn(0, 5)
            vehicle.setFan(level)
            ActionResult(true, Replies.fan(level))
        }
        "light.ambient" -> {
            val color = tool.arg("color") ?: "blue"
            vehicle.setAmbient(color)
            ActionResult(true, Replies.ambient(color))
        }
        else -> ActionResult(false, Replies.CANT_YET)
        }
        if (result.ok && tool.name in setOf("win.set", "win.adjust") && ctx != null) {
            ctx.windowTurn = WindowTurn(tool, before, targets(position(tool.arg("pos"))).toSet())
        }
        return result
    }

    private fun correct(tool: VegaLine.Tool, ctx: DialogContext?): ActionResult {
        val recent = ctx?.windowTurn?.takeIf { it.isFresh() }
            ?: return ActionResult(false, "That window request is no longer active. Please give the full command.")
        val pos = tool.arg("pos")?.takeIf { it in CAR_WINDOWS || it in GROUPS }
            ?: return ActionResult(true, WindowConversation.QUESTION, followUp = true)
        val selected = targets(pos).toSet()
        // Correct the previous operation, not another incremental change. Preserve positions from before it.
        vehicle.setWindows(_state.value.windows.mapValues { (key, current) ->
            val original = recent.before[key] ?: current
            when {
                key in selected && recent.request.name == "win.adjust" -> (original + (recent.request.int("delta") ?: 20)).coerceIn(0, 100)
                key in selected -> (recent.request.int("pct") ?: 100).coerceIn(0, 100)
                key in recent.affected -> original
                else -> current
            }
        })
        ctx.windowTurn = recent.copy(request = recent.request.copy(args = recent.request.args + ("pos" to pos)), affected = recent.affected + selected, awaitingTarget = false, atMs = WindowTurn.nowMs())
        val reply = if (recent.request.name == "win.adjust") Replies.windowNudged(pos, (recent.request.int("delta") ?: 20) > 0) else Replies.window(pos, recent.request.int("pct") ?: 100)
        return ActionResult(true, "$reply The other simulated windows are at their positions from before that request.")
    }

    private fun status(what: String?): ActionResult {
        val s = _state.value
        return when (what) {
            "doors" -> ActionResult(true, if (s.doorsOpen.isEmpty()) "All doors are closed." else Replies.doorsOpen(s.doorsOpen))
            "range" -> ActionResult(true, "About ${s.rangeKm} kilometres of range left.")
            "climate" -> ActionResult(true, if (s.acOn) "The AC is on at ${s.tempC} degrees, fan ${s.fan}." else "The AC is off.")
            else -> ActionResult(true, "Fuel is at ${s.fuelPct} percent, about ${s.rangeKm} kilometres of range.")
        }
    }

    private fun feature(tool: String): Feature? = when {
        tool.startsWith("win.") -> Feature.WINDOWS
        tool.startsWith("hvac.") -> Feature.CLIMATE
        tool.startsWith("light.") -> Feature.AMBIENT
        else -> null
    }

    private fun position(raw: String?): String =
        raw?.takeIf { it in CAR_WINDOWS || it in GROUPS } ?: "driver"

    private companion object {
        val GROUPS = setOf("all", "front", "rear")
    }

    private fun setWindows(pos: String, change: (Int) -> Int) {
        val selected = targets(pos)
        vehicle.setWindows(_state.value.windows.filterKeys { it in selected }.mapValues { (_, v) -> change(v) })
    }

    private fun targets(pos: String): List<String> = when (pos) {
            "all" -> CAR_WINDOWS
            "front" -> listOf("driver", "passenger")
            "rear" -> listOf("rear_left", "rear_right")
            else -> listOf(pos)
    }
}
