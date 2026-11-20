package com.vega.data

import android.content.Context
import com.vega.brain.PrivacyMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small synchronous settings store. Move to DataStore once settings start changing from several places. */
class VegaSettings(context: Context) {
    private val prefs = context.getSharedPreferences("vega", Context.MODE_PRIVATE)
    private val _appearance = MutableStateFlow(prefs.getString("appearance", "night") ?: "night")
    val appearance = _appearance.asStateFlow()
    private val _daylight = MutableStateFlow(false)
    val daylight = _daylight.asStateFlow()

    fun setAppearance(value: String) {
        if (value !in listOf("auto", "day", "night")) return
        prefs.edit().putString("appearance", value).apply()
        _appearance.value = value
        _daylight.value = if (value == "auto") ambientDay else value == "day"
    }

    private var ambientDay = false
    fun updateDaylight(day: Boolean) {
        ambientDay = day
        _daylight.value = when (_appearance.value) { "day" -> true; "night" -> false; else -> day }
    }

    var interfaceSounds: Boolean
        get() = prefs.getBoolean("interface_sounds", true)
        set(value) = prefs.edit().putBoolean("interface_sounds", value).apply()

    var driverName: String
        get() = prefs.getString("driver", "Niharika") ?: "Niharika"
        set(value) = prefs.edit().putString("driver", value.trim()).apply()

    var homeAddress: String
        get() = prefs.getString("home", "") ?: ""
        set(value) = prefs.edit().putString("home", value.trim()).apply()

    var officeAddress: String
        get() = prefs.getString("office", "") ?: ""
        set(value) = prefs.edit().putString("office", value.trim()).apply()

    /** "youtube" or "spotify", used when the user says just "play …". */
    var defaultMediaApp: String
        get() = prefs.getString("media_app", "youtube") ?: "youtube"
        set(value) = prefs.edit().putString("media_app", value).apply()

    /** "female" or "male". */
    var voice: String
        get() = prefs.getString("voice", "female") ?: "female"
        set(value) = prefs.edit().putString("voice", value).apply()

    /** Listen for "Hello Vega" while the service runs. */
    var wakeWord: Boolean
        get() = prefs.getBoolean("wake_word", true)
        set(value) = prefs.edit().putBoolean("wake_word", value).apply()

    var privacy: PrivacyMode
        get() = PrivacyMode.entries.firstOrNull { it.key == prefs.getString("privacy", null) } ?: PrivacyMode.ASK
        set(value) = prefs.edit().putString("privacy", value.key).apply()
}
