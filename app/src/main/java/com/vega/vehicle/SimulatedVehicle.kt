package com.vega.vehicle

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A car in memory, for the emulator, demos and tests. Signals (fuel, speed, doors) change only through
 * [simulate], e.g. from adb:
 *   adb shell am start-foreground-service -n com.vega/.service.VegaService -a com.vega.action.SIMULATE --ei fuel 12 --ei speed 60
 */
class SimulatedVehicle : Vehicle {
    private val _state = MutableStateFlow(CarState())
    override val state: StateFlow<CarState> = _state.asStateFlow()
    override val simulated = true

    override fun supports(feature: Feature) = true

    override fun setWindows(positions: Map<String, Int>) =
        _state.update { s -> s.copy(windows = s.windows + positions.filterKeys { it in CAR_WINDOWS }.mapValues { it.value.coerceIn(0, 100) }) }

    override fun setAc(on: Boolean) = _state.update { it.copy(acOn = on) }
    override fun setTemp(celsius: Int) = _state.update { it.copy(acOn = true, tempC = celsius.coerceIn(MIN_TEMP, MAX_TEMP)) }
    override fun setFan(level: Int) = _state.update { it.copy(fan = level.coerceIn(0, MAX_FAN)) }
    override fun setAmbient(color: String) = _state.update { it.copy(ambient = color) }

    /** Range follows fuel (about 500 km on a full tank) unless given. */
    fun simulate(fuelPct: Int? = null, speedKmh: Int? = null, door: String? = null, doorOpen: Boolean = true) = _state.update { s ->
        val fuel = fuelPct?.coerceIn(0, 100) ?: s.fuelPct
        s.copy(
            fuelPct = fuel,
            rangeKm = if (fuelPct != null) fuel * FULL_TANK_KM / 100 else s.rangeKm,
            speedKmh = speedKmh?.coerceIn(0, 250) ?: s.speedKmh,
            doorsOpen = when {
                door == null || door !in CAR_DOORS -> s.doorsOpen
                doorOpen -> s.doorsOpen + door
                else -> s.doorsOpen - door
            },
        )
    }

    companion object {
        const val MIN_TEMP = 16
        const val MAX_TEMP = 30
        const val MAX_FAN = 5
        const val FULL_TANK_KM = 500
    }
}
