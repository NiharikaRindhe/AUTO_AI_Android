package com.vega.vehicle

import kotlinx.coroutines.flow.StateFlow

val CAR_WINDOWS = listOf("driver", "passenger", "rear_left", "rear_right")
val CAR_DOORS = listOf("driver", "passenger", "rear_left", "rear_right", "boot")

/** Everything Gem AI knows about the car. Controls (windows, climate, light) and read-only signals. */
data class CarState(
    val windows: Map<String, Int> = CAR_WINDOWS.associateWith { 0 },
    val acOn: Boolean = false,
    val tempC: Int = 24,
    val fan: Int = 2,
    val ambient: String = "blue",
    val fuelPct: Int = 62,
    val rangeKm: Int = 310,
    val speedKmh: Int = 0,
    val doorsOpen: Set<String> = emptySet(),
)

enum class Feature { WINDOWS, CLIMATE, AMBIENT, FUEL, SPEED, DOORS }

/**
 * The only way Gem AI talks to the car. [SimulatedVehicle] today; the head unit's CAN-box SDK (or the
 * vendor's MCU broadcasts) goes behind this same interface, so the brain, alerts and UI stay unchanged.
 *
 * Commands are requests: the car may refuse or clamp them, and [state] always shows what the car reports.
 */
interface Vehicle {
    val state: StateFlow<CarState>

    /** True when no real car is connected. Shown in the UI and spoken where it matters. */
    val simulated: Boolean

    /** What this car can do or report. Generic head units differ; never promise an unsupported feature. */
    fun supports(feature: Feature): Boolean

    fun setWindows(positions: Map<String, Int>)
    fun setAc(on: Boolean)
    fun setTemp(celsius: Int)
    fun setFan(level: Int)
    fun setAmbient(color: String)
}
