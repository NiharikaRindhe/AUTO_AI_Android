package com.vega.actions

import kotlin.math.roundToInt

/** What Open-Meteo returned, already parsed: pure data so the spoken sentence can be unit tested. */
data class Forecast(
    val nowTemp: Double?,
    val nowCode: Int?,
    val minTemp: Double,
    val maxTemp: Double,
    val dayCode: Int,
    val rainChance: Int?,
)

/** One or two short spoken sentences, in English or Hinglish (Roman letters, read by the Hindi voice). */
object WeatherReport {

    fun speak(f: Forecast, place: String?, tomorrow: Boolean, hinglish: Boolean): String =
        if (hinglish) hindi(f, place, tomorrow) else english(f, place, tomorrow)

    private fun english(f: Forecast, place: String?, tomorrow: Boolean): String {
        val where = place?.let { " in $it" } ?: ""
        val range = "${deg(f.minTemp)} to ${deg(f.maxTemp)} degrees"
        val rain = rainEnglish(f.rainChance)
        return if (tomorrow) {
            "Tomorrow$where: ${sky(f.dayCode)}, $range.$rain"
        } else {
            val now = f.nowTemp?.let { "It's ${deg(it)} degrees and ${sky(f.nowCode ?: f.dayCode)}$where right now. " } ?: ""
            "${now}Today ${range}.$rain"
        }
    }

    private fun hindi(f: Forecast, place: String?, tomorrow: Boolean): String {
        val where = place?.let { "$it mein " } ?: ""
        val range = "${deg(f.minTemp)} se ${deg(f.maxTemp)} degree"
        val rain = rainHindi(f.rainChance)
        return if (tomorrow) {
            "Kal ${where}${aasmaan(f.dayCode)}, $range rahega.$rain"
        } else {
            val now = f.nowTemp?.let { "${where.replaceFirstChar { c -> c.uppercase() }}abhi ${deg(it)} degree hai, ${aasmaan(f.nowCode ?: f.dayCode)}. " } ?: ""
            "${now}Aaj $range rahega.$rain"
        }
    }

    private fun deg(t: Double) = t.roundToInt()

    private fun rainEnglish(chance: Int?) = when {
        chance == null -> ""
        chance >= 60 -> " Rain is likely, $chance percent chance."
        chance >= 30 -> " Some chance of rain, $chance percent."
        else -> ""
    }

    private fun rainHindi(chance: Int?) = when {
        chance == null -> ""
        chance >= 60 -> " Baarish ki sambhavna $chance percent hai, chhata saath rakhiye."
        chance >= 30 -> " Baarish ki thodi sambhavna hai, $chance percent."
        else -> ""
    }

    // WMO weather codes, as Open-Meteo returns them.
    fun sky(code: Int): String = when (code) {
        0 -> "clear"
        1, 2 -> "partly cloudy"
        3 -> "cloudy"
        45, 48 -> "foggy"
        in 51..57 -> "drizzling"
        in 61..67, in 80..82 -> "rainy"
        in 71..77, 85, 86 -> "snowy"
        in 95..99 -> "stormy"
        else -> "mixed"
    }

    private fun aasmaan(code: Int): String = when (code) {
        0 -> "aasmaan saaf hai"
        1, 2 -> "halke baadal hain"
        3 -> "baadal chhaaye hain"
        45, 48 -> "kohra hai"
        in 51..57 -> "boonda-baandi ho rahi hai"
        in 61..67, in 80..82 -> "baarish ka mausam hai"
        in 71..77, 85, 86 -> "barf gir rahi hai"
        in 95..99 -> "aandhi-toofan ka mausam hai"
        else -> "mausam badalta hua hai"
    }
}
