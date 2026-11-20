package com.vega.ui.theme

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vega.data.VegaSettings
import com.vega.R
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Night: the company's charcoal and copper look (warm amber accent on near-black). Each state keeps its own
// colour, and the orb also changes shape or glyph per state, so colour never works alone.

data class VegaPalette(
    val listening: Color, val thinkingStart: Color, val thinkingEnd: Color,
    val speaking: Color, val success: Color, val warning: Color, val danger: Color,
    val surface: Color, val text: Color, val textSecondary: Color, val outline: Color,
)

val VegaNight = VegaPalette(
    listening = Color(0xFFE8A45C) /* amber */, thinkingStart = Color(0xFFB8732F) /* copper */, thinkingEnd = Color(0xFFF2C78F) /* gold */,
    speaking = Color(0xFFD9B88E) /* sand */, success = Color(0xFF7DBE86), warning = Color(0xFFE9C15A),
    danger = Color(0xFFE4574E), surface = Color(0xEB161618) /* 92% */, text = Color(0xFFF3EFE9),
    textSecondary = Color(0xFF9B968F), outline = Color(0x14FFFFFF) /* 8% white */,
)

val VegaDay = VegaPalette(
    listening = Color(0xFF8D491B), thinkingStart = Color(0xFFA65A27), thinkingEnd = Color(0xFFAD642A),
    speaking = Color(0xFF865737), success = Color(0xFF267143), warning = Color(0xFF956000),
    danger = Color(0xFFB52E26), surface = Color(0xFFFFFCF7), text = Color(0xFF25231F),
    textSecondary = Color(0xFF656159), outline = Color(0x2425231F),
)

val LocalVegaPalette = staticCompositionLocalOf { VegaNight }
val VegaBackground: Color @Composable get() = if (LocalVegaPalette.current == VegaDay) Color(0xFFF0EDE6) else Color(0xFF121416)

// Bundled SIL Open Font License families; no network font downloads at runtime.
val NotoSans = FontFamily(Font(R.font.noto_sans), Font(R.font.noto_sans_devanagari))

object VegaType {
    val Greeting = TextStyle(fontFamily = NotoSans, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 48.sp)
    val CardBody = TextStyle(fontFamily = NotoSans, fontWeight = FontWeight.Normal, fontSize = 32.sp, lineHeight = 42.sp)
    val Caption = TextStyle(fontFamily = NotoSans, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 38.sp)
    val CardTitle = TextStyle(fontFamily = NotoSans, fontWeight = FontWeight.SemiBold, fontSize = 28.sp)
    val Button = TextStyle(fontFamily = NotoSans, fontWeight = FontWeight.SemiBold, fontSize = 28.sp)
    val Toast = TextStyle(fontFamily = NotoSans, fontWeight = FontWeight.Medium, fontSize = 24.sp)
    val Hint = TextStyle(fontFamily = NotoSans, fontWeight = FontWeight.Normal, fontSize = 22.sp)
}

object VegaShape {
    val Card = RoundedCornerShape(28.dp)
    val Pill = RoundedCornerShape(50)
}

object VegaSize {
    val OrbIdle = 56.dp
    val OrbActive = 120.dp
    val OrbCompanion = 300.dp
    val EdgeMargin = 24.dp
    val CardMaxWidth = 760.dp
    val CardPadding = 24.dp
    val MinTouch = 76.dp
    val ButtonMinWidth = 160.dp
    val Gap = 16.dp
}

object VegaMotion {
    const val WakeMs = 250
    const val CardMs = 220
    const val ThinkingTurnMs = 2200
    const val SuccessFlashMs = 300
    const val ToastVisibleMs = 2500
    const val CaptionHideMs = 3000
}

@Composable
fun VegaAppTheme(settings: VegaSettings, content: @Composable () -> Unit) {
    val day by settings.daylight.collectAsStateWithLifecycle()
    val appearance by settings.appearance.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val family = remember(context) { FontFamily(VegaFonts.typeface(context)) }
    val owner = LocalLifecycleOwner.current
    val systemDay = !isSystemInDarkTheme()
    DisposableEffect(appearance, owner, systemDay) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val light = manager.getDefaultSensor(Sensor.TYPE_LIGHT)
        var candidate: Boolean? = null
        val handler = Handler(Looper.getMainLooper())
        var pending: Runnable? = null
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                val desired = when { event.values[0] > 600f -> true; event.values[0] < 200f -> false; else -> null }
                if (candidate == desired) return
                pending?.let(handler::removeCallbacks)
                candidate = desired
                // Also works with sensors that emit only when the light changes.
                pending = desired?.let { day -> Runnable { settings.updateDaylight(day) }.also { handler.postDelayed(it, 2500) } }
            }
        }
        fun register() {
            if (appearance == "auto" && light != null) manager.registerListener(listener, light, SensorManager.SENSOR_DELAY_NORMAL)
        }
        settings.updateDaylight(systemDay)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) register()
            if (event == Lifecycle.Event.ON_PAUSE) { manager.unregisterListener(listener); pending?.let(handler::removeCallbacks); candidate = null }
        }
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) register()
        onDispose { manager.unregisterListener(listener); pending?.let(handler::removeCallbacks); owner.lifecycle.removeObserver(observer) }
    }
    val p = if (day) VegaDay else VegaNight
    val background = if (day) Color(0xFFF0EDE6) else Color(0xFF121416)
    val colors = if (day) lightColorScheme(primary = p.listening, onPrimary = p.surface, background = background, onBackground = p.text, surface = p.surface, onSurface = p.text, onSurfaceVariant = p.textSecondary, error = p.danger, outline = p.outline)
    else darkColorScheme(
            primary = p.listening,
            onPrimary = background,
            secondary = p.speaking,
            background = background,
            onBackground = p.text,
            surface = Color(0xFF161618),
            onSurface = p.text,
            onSurfaceVariant = p.textSecondary,
            error = p.danger,
            outline = p.textSecondary,
        )
    CompositionLocalProvider(LocalVegaPalette provides p) {
        MaterialTheme(colorScheme = colors, typography = androidx.compose.material3.Typography(
            bodyLarge = VegaType.CardBody.copy(fontFamily = family, fontSize = 20.sp, lineHeight = 28.sp),
            bodySmall = VegaType.Hint.copy(fontFamily = family, fontSize = 16.sp, lineHeight = 24.sp),
            labelLarge = VegaType.Button.copy(fontFamily = family, fontSize = 18.sp),
        ), content = content)
    }
}
