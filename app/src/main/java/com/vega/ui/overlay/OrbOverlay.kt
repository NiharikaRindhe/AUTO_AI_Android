package com.vega.ui.overlay

import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vega.brain.Assistant
import com.vega.brain.VegaState
import com.vega.ui.MainActivity
import com.vega.ui.theme.VegaMotion
import com.vega.ui.theme.VegaNight
import com.vega.ui.theme.VegaDay
import com.vega.ui.theme.VegaSize
import com.vega.ui.theme.VegaType
import com.vega.ui.theme.VegaFonts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Orb and caption strip drawn over other apps. It starts bottom-right (nearest the driver in right-hand-drive
 * cars), drifts slowly around the screen while idle and can be dragged anywhere. Tap the orb to talk, tap
 * again to stop, long-press to open the Gem app.
 */
class OrbOverlay(private val context: Context, private val assistant: Assistant) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var root: View? = null
    private var scope: CoroutineScope? = null
    private var callbacks: ComponentCallbacks? = null

    fun show() {
        if (root != null || !Settings.canDrawOverlays(context)) return
        val density = context.resources.displayMetrics.density
        fun px(value: Dp) = (value.value * density).toInt()
        val palette = VegaNight

        // Click listeners stay for accessibility services; touches go through the drag handler below.
        val orb = CopperOrbView(context).apply {
            setOnClickListener { assistant.toggleListening() }
            setOnLongClickListener {
                context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }
        }
        val caption = TextView(context).apply {
            typeface = VegaFonts.typeface(context)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, VegaType.Caption.fontSize.value)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = px(VegaSize.CardMaxWidth)
            setPadding(px(VegaSize.CardPadding), px(12.dp), px(VegaSize.CardPadding), px(12.dp))
            background = GradientDrawable().apply {
                cornerRadius = 999f * density
                setColor(palette.surface.toArgb())
                setStroke(maxOf(1, density.toInt()), palette.outline.toArgb())
            }
            visibility = View.GONE
        }
        val orbSize = px(VegaSize.OrbActive)
        val margin = px(VegaSize.EdgeMargin)
        val gap = px(VegaSize.Gap)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(orb, LinearLayout.LayoutParams(orbSize, orbSize))
        }
        val params = WindowManager.LayoutParams(
            WRAP_CONTENT, WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Lay the window out inside the status/navigation bars and any notch, so x/y below are in that free area.
            fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        }

        // Position is kept as fractions of the free area, so it still fits after rotation.
        var fx = assistant.settings.orbX.coerceIn(0f, 1f)
        var fy = assistant.settings.orbY.coerceIn(0f, 1f)
        var onRight: Boolean? = null
        fun freeArea(): IntArray {
            val metrics = windowManager.currentWindowMetrics
            val bars = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val w = metrics.bounds.width() - bars.left - bars.right
            val h = metrics.bounds.height() - bars.top - bars.bottom
            return intArrayOf(maxOf(0, w - orbSize - 2 * margin), maxOf(0, h - orbSize - 2 * margin))
        }
        fun place() {
            val (rangeX, rangeY) = freeArea()
            val orbLeft = margin + (fx * rangeX).toInt()
            val right = fx >= 0.5f
            // The caption opens towards the middle of the screen, and the window is anchored on the orb's
            // side so the orb does not move when the caption appears or disappears.
            if (right != onRight) {
                onRight = right
                row.removeView(caption)
                val lp = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    if (right) marginEnd = gap else marginStart = gap
                }
                row.addView(caption, if (right) 0 else 1, lp)
            }
            params.gravity = Gravity.TOP or if (right) Gravity.END else Gravity.START
            // With END gravity x is the gap between the orb's right side and the area's right edge.
            params.x = if (right) rangeX + 2 * margin - orbLeft else orbLeft
            params.y = margin + (fy * rangeY).toInt()
            if (root != null) windowManager.updateViewLayout(row, params)
        }
        place()
        windowManager.addView(row, params)
        root = row

        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startFx = 0f; var startFy = 0f
        var dragging = false; var longPressed = false; var touching = false
        val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean { orb.performClick(); return true }
            override fun onLongPress(e: MotionEvent) { if (!dragging) { longPressed = true; orb.performLongClick() } }
        })
        orb.setOnTouchListener { _, e ->
            if (!dragging) taps.onTouchEvent(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startFx = fx; startFy = fy; dragging = false; longPressed = false
                    touching = true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!dragging && !longPressed && dx * dx + dy * dy > slop * slop) {
                        dragging = true
                        // Stop the pending tap / long-press now that this is a drag.
                        taps.onTouchEvent(MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL })
                    }
                    if (dragging) {
                        val (rangeX, rangeY) = freeArea()
                        fx = if (rangeX > 0) (startFx + dx / rangeX).coerceIn(0f, 1f) else startFx
                        fy = if (rangeY > 0) (startFy + dy / rangeY).coerceIn(0f, 1f) else startFy
                        place()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touching = false
                    if (dragging) {
                        dragging = false
                        assistant.settings.orbX = fx
                        assistant.settings.orbY = fy
                    }
                }
            }
            true
        }
        callbacks = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) { if (root != null) row.post { place() } }
            @Deprecated("Deprecated in Java") override fun onLowMemory() = Unit
        }.also { context.registerComponentCallbacks(it) }

        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope = it }
        s.launch { assistant.state.collect { orb.state = it } }
        s.launch { assistant.level.collect { orb.level = it } }
        s.launch { assistant.caption.collect { orb.reply = it.vega; orb.heard = it.user } }
        s.launch { assistant.settings.daylight.collect { day ->
            val p = if (day) VegaDay else VegaNight
            orb.palette = p
            caption.setTextColor(p.text.toArgb())
            (caption.background as GradientDrawable).setColor(p.surface.toArgb())
        } }
        // Gem AI's own screen has the big orb and the conversation, so the floating one steps aside there.
        s.launch { appOnScreen.collect { row.visibility = if (it) View.GONE else View.VISIBLE } }

        // While idle the orb glides slowly to a new spot every few seconds, so it never covers one part of
        // the screen for long. It holds still while touched, while Gem listens, thinks or speaks, and while
        // the caption is up, so it is easy to tap and read.
        fun canWander() = !touching && assistant.state.value == VegaState.IDLE &&
            row.visibility == View.VISIBLE && caption.visibility != View.VISIBLE
        s.launch {
            val speed = px(48.dp).toFloat() // pixels per second
            val minHop = px(120.dp).toFloat()
            while (true) {
                delay(2_500L + Random.nextLong(2_500))
                if (!canWander()) continue
                val (rangeX, rangeY) = freeArea()
                val tx = Random.nextFloat(); val ty = Random.nextFloat()
                val fromX = fx; val fromY = fy
                val distance = hypot((tx - fromX) * rangeX, (ty - fromY) * rangeY)
                if (distance < minHop) continue
                val duration = (distance / speed * 1000).toLong().coerceIn(4_000L, 18_000L)
                val start = SystemClock.uptimeMillis()
                while (canWander()) {
                    val t = ((SystemClock.uptimeMillis() - start).toFloat() / duration).coerceAtMost(1f)
                    val eased = t * t * (3f - 2f * t)
                    fx = fromX + (tx - fromX) * eased
                    fy = fromY + (ty - fromY) * eased
                    place()
                    if (t >= 1f) break
                    delay(33) // about 30 fps
                }
                if (!dragging) { assistant.settings.orbX = fx; assistant.settings.orbY = fy }
            }
        }
        s.launch {
            var hideJob: Job? = null
            combine(assistant.caption, assistant.state) { c, st -> c to st }.collect { (c, st) ->
                hideJob?.cancel()
                val text = c.vega.ifEmpty { c.user }
                if (text.isEmpty()) {
                    caption.visibility = View.GONE
                    return@collect
                }
                caption.text = if (c.vega.isEmpty()) "“$text”" else text
                val partial = c.vega.isEmpty() && !c.userFinal
                val currentPalette = if (assistant.settings.daylight.value) VegaDay else VegaNight
                caption.setTextColor((if (partial) currentPalette.textSecondary else currentPalette.text).toArgb())
                caption.visibility = View.VISIBLE
                if (st == VegaState.IDLE) {
                    hideJob = launch {
                        delay(VegaMotion.CaptionHideMs.toLong())
                        caption.visibility = View.GONE
                    }
                }
            }
        }
    }

    fun hide() {
        callbacks?.let { context.unregisterComponentCallbacks(it) }
        callbacks = null
        scope?.cancel()
        scope = null
        root?.let { windowManager.removeView(it) }
        root = null
    }

    companion object {
        /** Set by MainActivity while its screen is in front. */
        val appOnScreen = MutableStateFlow(false)
    }
}
