package com.vega.actions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import android.util.Log
import com.vega.brain.DialogContext
import com.vega.llm.VegaLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * "weather today / kal ka mausam / weather in Mumbai": Open-Meteo (free, no key) straight from the car's own
 * internet, so it works without the Gem AI server. Only coordinates or the asked city name leave the car.
 */
class WeatherActions(private val context: Context) {

    private data class Spot(val lat: Double, val lon: Double, val name: String?)

    suspend fun handle(tool: VegaLine.Tool, ctx: DialogContext): ActionResult = withContext(Dispatchers.IO) {
        val hindi = ctx.hinglish
        val tomorrow = tool.arg("day") == "tomorrow"
        val asked = tool.arg("place")?.trim()?.takeIf { it.isNotEmpty() }
        try {
            val spot = (if (asked != null) city(asked) else here())
                ?: return@withContext ActionResult(false, if (asked != null) notFound(asked, hindi) else noLocation(hindi))
            val forecast = forecast(spot, day = if (tomorrow) 1 else 0) ?: return@withContext ActionResult(false, offline(hindi))
            ActionResult(true, WeatherReport.speak(forecast, spot.name, tomorrow, hindi))
        } catch (e: Exception) {
            Log.w("Vega", "weather failed: ${e.javaClass.simpleName}")
            ActionResult(false, offline(hindi))
        }
    }

    private fun here(): Spot? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) return null
        val lm = context.getSystemService(LocationManager::class.java)
        // "fused" is often missing from getProviders() on Android 12 although it holds the freshest fix.
        val providers = (listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER) + lm.allProviders).distinct()
        val loc = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time } ?: return null
        val name = runCatching {
            @Suppress("DEPRECATION")
            Geocoder(context, Locale.getDefault()).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.locality
        }.getOrNull()
        return Spot(loc.latitude, loc.longitude, name)
    }

    private fun city(name: String): Spot? {
        val json = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name=" + Uri.encode(name))
            ?: return null
        val first = JSONObject(json).optJSONArray("results")?.optJSONObject(0) ?: return null
        return Spot(first.getDouble("latitude"), first.getDouble("longitude"), first.optString("name", name))
    }

    /** [day] 0 is today, 1 tomorrow. */
    private fun forecast(spot: Spot, day: Int): Forecast? {
        val json = get(
            "https://api.open-meteo.com/v1/forecast?latitude=${spot.lat}&longitude=${spot.lon}" +
                "&current=temperature_2m,weather_code" +
                "&daily=temperature_2m_min,temperature_2m_max,weather_code,precipitation_probability_max" +
                "&timezone=auto&forecast_days=2",
        ) ?: return null
        val root = JSONObject(json)
        val current = root.optJSONObject("current")
        val daily = root.getJSONObject("daily")
        return Forecast(
            nowTemp = current?.optDouble("temperature_2m")?.takeIf { !it.isNaN() },
            nowCode = current?.optInt("weather_code", -1)?.takeIf { it >= 0 },
            minTemp = daily.getJSONArray("temperature_2m_min").getDouble(day),
            maxTemp = daily.getJSONArray("temperature_2m_max").getDouble(day),
            dayCode = daily.getJSONArray("weather_code").getInt(day),
            rainChance = daily.optJSONArray("precipitation_probability_max")?.optInt(day, -1)?.takeIf { it >= 0 },
        )
    }

    // Open-Meteo is in Europe; on a weak Wi-Fi in the 20 Nov test half the packets were lost, so one retry.
    private fun get(url: String): String? {
        repeat(2) { attempt ->
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                return if (conn.responseCode != 200) null else conn.inputStream.bufferedReader().use { it.readText() }
            } catch (e: java.io.IOException) {
                if (attempt == 1) throw e
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun noLocation(hindi: Boolean) =
        if (hindi) "Aapki location nahi mil rahi. Shehar ka naam bataiye, jaise 'Pune ka mausam'."
        else "I can't get your location. Tell me the city, like 'weather in Pune'."

    private fun notFound(place: String, hindi: Boolean) =
        if (hindi) "$place ka mausam nahi mila." else "I couldn't find the weather for $place."

    private fun offline(hindi: Boolean) =
        if (hindi) "Abhi mausam nahi mil raha. Internet check kijiye." else "I can't get the weather right now. Please check the internet."
}
