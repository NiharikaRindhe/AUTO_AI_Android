package com.vega.ui.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.compose.ui.graphics.toArgb
import com.vega.brain.VegaState
import com.vega.ui.theme.VegaNight
import com.vega.ui.theme.VegaPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Gem AI's copper orb with a small face. The orb breathes when idle, swells with the driver's voice while
 * listening and bobs while speaking; the eyes show a [Mood] picked from the state and the last reply.
 * Shared by the app and the floating overlay. Hidden views stop animating; frames are capped at about 30 fps.
 */
class CopperOrbView(context: Context) : View(context) {
    var palette: VegaPalette = VegaNight
        set(value) { field = value; invalidate() }
    var state = VegaState.IDLE
        set(value) {
            if (field == value) return
            field = value
            contentDescription = "Gem ${value.name.lowercase()}. Tap to speak"
            syncAnimation()
            invalidate()
        }
    /** Gem AI's last reply and the driver's last words; they choose the expression while speaking. */
    var reply = ""
    var heard = ""
    var level = 0f
        set(value) { field = value.coerceIn(0f, 1f) }

    private var shownLevel = 0f
    private var drift = 1f
    private var tintMix = 0f
    private var frameAt = 0L
    private val face = Face()
    private var nextBlinkAt = SystemClock.uptimeMillis() + 2_500
    private var blinkStart = 0L
    private var gradient: RadialGradient? = null
    private var gradientColor = 0
    private var gradientSize = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val rect = RectF()
    // AGSL shaders need Android 13; Android 12 phones get the plain copper gradient.
    private val shader = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
    else try { RuntimeShader(SOURCE) } catch (error: IllegalArgumentException) {
        Log.w("VegaOrb", "AGSL unavailable; using copper gradient", error); null
    }
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 12_000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val now = SystemClock.uptimeMillis()
            if (now - frameAt >= 32) { frameAt = now; invalidate() }
        }
    }

    init { contentDescription = "Gem ready. Tap to speak"; isFocusable = true }

    private fun syncAnimation() {
        if (isAttachedToWindow && isShown && windowVisibility == VISIBLE && ValueAnimator.areAnimatorsEnabled()) {
            if (!animator.isStarted) animator.start()
        } else animator.cancel()
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); syncAnimation() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); syncAnimation() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); syncAnimation() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val diameter = minOf(width, height).toFloat()
        val phase = (animator.animatedValue as? Float ?: 0f) * 2f * PI.toFloat()
        val now = SystemClock.uptimeMillis()
        shownLevel += ((if (state == VegaState.LISTENING) level else 0f) - shownLevel) * .3f
        val mood = moodFor(state, reply, heard)
        val speaking = state == VegaState.SPEAKING
        // Speech has no level of its own here, so a syllable-like bounce stands in for it.
        val talk = if (speaking) (.5f + .5f * sin(phase * 34f)) * (.6f + .4f * sin(phase * 9f)) else 0f

        val tint = when (mood) {
            Mood.HAPPY -> if (state == VegaState.DONE || state == VegaState.IN_CALL) palette.success else palette.listening
            Mood.SAD -> if (state == VegaState.ERROR) palette.danger else palette.listening
            Mood.SLEEPY -> palette.textSecondary
            else -> palette.listening
        }
        val energy = when (state) {
            VegaState.LISTENING -> .35f + shownLevel * .65f
            VegaState.SPEAKING -> .45f + talk * .3f
            VegaState.THINKING -> .7f
            else -> .1f
        }
        // Size change, in the shader's units (orb radius ≈ 0.62).
        val pulse = when (state) {
            VegaState.LISTENING -> .02f + shownLevel * .09f + .01f * sin(phase * 12f)
            VegaState.SPEAKING -> talk * .025f
            VegaState.THINKING -> .012f * sin(phase * 18f)
            else -> .012f * sin(phase * 3f) // slow breathing
        }
        val radiusUnits = .62f + pulse
        val radius = radiusUnits * diameter / 2f
        // The orb floats around its space: wide and slow when idle, calmer while busy.
        drift += ((when (state) {
            VegaState.IDLE, VegaState.DONE -> 1f
            VegaState.LISTENING -> .35f
            else -> .6f
        }) - drift) * .05f
        val dx = drift * (.09f * sin(phase * 2f) + .03f * sin(phase * 5f))
        val dy = drift * .05f * sin(phase * 3f + 1f)
        val ox = cx + dx * diameter / 2f
        val oy = cy + dy * diameter / 2f
        // Copper unless the mood asks for green, red or grey.
        tintMix += ((if (tint == palette.listening) 0f else 1f) - tintMix) * .15f

        if (shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            shader.setFloatUniform("resolution", width.toFloat(), height.toFloat())
            shader.setFloatUniform("time", phase)
            shader.setFloatUniform("energy", energy)
            shader.setFloatUniform("radius", radiusUnits)
            shader.setFloatUniform("listen", if (state == VegaState.LISTENING) 1f else 0f)
            shader.setFloatUniform("level", shownLevel)
            shader.setFloatUniform("offset", dx, dy)
            shader.setFloatUniform("tintMix", tintMix)
            shader.setColorUniform("tint", tint.toArgb())
            paint.shader = shader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        } else {
            paint.shader = fallbackGradient(tint.toArgb(), diameter)
            canvas.save()
            canvas.translate(ox - cx, oy - cy)
            canvas.drawCircle(cx, cy, radius, paint)
            canvas.restore()
        }
        paint.shader = null

        // Blink now and then while awake.
        if (now >= nextBlinkAt && mood != Mood.SLEEPY && mood != Mood.HAPPY) { blinkStart = now; nextBlinkAt = now + 2_800 + Random.nextLong(2_600) }
        val blinkT = (now - blinkStart) / 160f
        val blink = if (blinkT in 0f..1f) abs(blinkT * 2f - 1f) else 1f

        face.target(mood, phase, shownLevel)
        face.step()
        // Eyes glance the way the orb is moving.
        val glance = drift * .05f * kotlin.math.cos(phase * 2f) * radius
        drawFace(canvas, ox + glance, oy + radius * .02f, radius, blink, talk, phase)
    }

    private fun drawFace(canvas: Canvas, cx: Float, cy: Float, r: Float, blink: Float, talk: Float, phase: Float) {
        val f = face
        val color = Color.rgb(255, 244, 228)
        ink.color = color
        line.color = color
        val gap = r * .30f
        val ex = f.lookX * r
        val ey = f.lookY * r - r * .06f
        for (side in intArrayOf(-1, 1)) {
            val x = cx + side * gap + ex
            val y = cy + ey
            val scale = if (side == 1) f.rightScale else 1f
            val open = if (side == 1) f.open * f.rightOpen else f.open
            val w = r * .15f * f.width * scale
            val h = r * .30f * f.height * scale * open * blink
            canvas.save()
            // Positive tilt drops the outer ends (droopy, sad eyes).
            canvas.rotate(side * f.tilt, x, y)
            if (f.smile > .05f) {
                // Happy: "^" arcs, fading in over the pill shape.
                line.strokeWidth = r * .08f
                line.alpha = (255 * f.smile).toInt()
                rect.set(x - r * .17f, y - r * .06f, x + r * .17f, y + r * .2f)
                canvas.drawArc(rect, 200f, 140f, false, line)
            }
            if (f.smile < .95f) {
                ink.alpha = (255 * (1f - f.smile)).toInt()
                val hh = maxOf(h, r * .05f)
                rect.set(x - w / 2f, y - hh / 2f, x + w / 2f, y + hh / 2f)
                val corner = minOf(w, hh) / 2f
                canvas.drawRoundRect(rect, corner, corner, ink)
            }
            canvas.restore()
            // Worried brows: short lines over the eyes, inner ends raised.
            if (f.brow > .05f) {
                line.strokeWidth = r * .06f
                line.alpha = (255 * f.brow).toInt()
                val by = y - r * .30f * f.height / 2f - r * .14f
                canvas.save()
                canvas.rotate(side * 18f, x, by)
                canvas.drawLine(x - r * .11f, by, x + r * .11f, by, line)
                canvas.restore()
            }
        }
        val mx = cx + ex * .6f
        val my = cy + r * .30f + ey * .4f
        // Talking: a small bar that opens with the speech bounce.
        if (f.mouth > .02f) {
            ink.alpha = (255 * f.mouth).toInt()
            val mw = r * .22f * (1f - talk * .25f)
            val mh = r * (.035f + talk * .09f) * f.mouth
            rect.set(mx - mw / 2f, my - mh / 2f, mx + mw / 2f, my + mh / 2f)
            canvas.drawRoundRect(rect, mh / 2f, mh / 2f, ink)
        }
        // Sad: a frown.
        if (f.frown > .05f) {
            line.strokeWidth = r * .06f
            line.alpha = (255 * f.frown).toInt()
            rect.set(mx - r * .16f, my - r * .02f, mx + r * .16f, my + r * .22f)
            canvas.drawArc(rect, 205f, 130f, false, line)
        }
        // Concerned: a small "o".
        if (f.oMouth > .05f) {
            line.strokeWidth = r * .05f
            line.alpha = (255 * f.oMouth).toInt()
            canvas.drawCircle(mx, my + r * .02f, r * .06f * (1f + talk * .25f), line)
        }
        // Thinking: three dots pulsing one after another.
        if (f.dots > .05f) {
            for (i in 0..2) {
                val beat = (sin(phase * 24f - i * 1.1f) + 1f) / 2f
                ink.alpha = (255 * f.dots * (.35f + .65f * beat)).toInt()
                canvas.drawCircle(mx + (i - 1) * r * .13f, my - r * .02f * beat, r * .045f, ink)
            }
        }
        ink.alpha = 255
        line.alpha = 255
    }

    /** Face shape, eased toward each mood's target so expressions morph instead of jumping. */
    private class Face {
        var open = 1f; var width = 1f; var height = 1f; var lookX = 0f; var lookY = 0f; var tilt = 0f
        var smile = 0f; var rightScale = 1f; var rightOpen = 1f; var mouth = 0f; var frown = 0f; var oMouth = 0f
        var brow = 0f; var dots = 0f
        private val t = FloatArray(14)

        fun target(mood: Mood, phase: Float, level: Float) {
            // open, width, height, lookX, lookY, tilt, smile, rightScale, rightOpen, mouth, frown, oMouth, brow, dots
            val v = when (mood) {
                Mood.NEUTRAL -> floatArrayOf(1f, 1f, 1f, .04f * sin(phase * 2f), 0f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0f)
                Mood.LISTENING -> floatArrayOf(1f, 1.1f, 1.15f + level * .25f, 0f, -.03f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0f)
                Mood.THINKING -> floatArrayOf(.85f, .95f, .9f, .1f, -.15f, 0f, 0f, 1f, .4f, 0f, 0f, 0f, 0f, 1f)
                Mood.TALKING -> floatArrayOf(1f, 1f, 1f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 0f)
                Mood.HAPPY -> floatArrayOf(1f, 1.1f, 1f, 0f, -.02f, 0f, 1f, 1f, 1f, 1f, 0f, 0f, 0f, 0f)
                Mood.CURIOUS -> floatArrayOf(1f, 1f, 1f, .06f, -.03f, 0f, 0f, 1.35f, 1f, 0f, 0f, 0f, 0f, 0f)
                // Flat, slanted eyes low on the face, and a frown.
                Mood.SAD -> floatArrayOf(1f, 1.7f, .36f, 0f, .1f, 22f, 0f, 1f, 1f, 0f, 1f, 0f, 0f, 0f)
                // Wide eyes, raised worried brows, a small "o".
                Mood.CONCERNED -> floatArrayOf(1f, 1.1f, 1.1f, 0f, .03f, 0f, 0f, 1f, 1f, 0f, 0f, 1f, 1f, 0f)
                Mood.SLEEPY -> floatArrayOf(.12f, 1.2f, 1f, 0f, .05f, 0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f, 0f)
            }
            v.copyInto(t)
        }

        fun step(k: Float = .22f) {
            open += (t[0] - open) * k; width += (t[1] - width) * k; height += (t[2] - height) * k
            lookX += (t[3] - lookX) * k; lookY += (t[4] - lookY) * k; tilt += (t[5] - tilt) * k
            smile += (t[6] - smile) * k; rightScale += (t[7] - rightScale) * k; rightOpen += (t[8] - rightOpen) * k
            mouth += (t[9] - mouth) * k; frown += (t[10] - frown) * k; oMouth += (t[11] - oMouth) * k
            brow += (t[12] - brow) * k; dots += (t[13] - dots) * k
        }
    }

    private fun fallbackGradient(color: Int, diameter: Float): RadialGradient? {
        if (gradient == null || gradientColor != color || gradientSize != diameter) {
            gradientColor = color
            gradientSize = diameter
            gradient = RadialGradient(width / 2f - diameter * .12f, height / 2f - diameter * .12f, diameter * .48f,
                intArrayOf(Color.rgb(240, 208, 167), Color.rgb(173, 129, 89), Color.rgb(77, 53, 41)), null, Shader.TileMode.CLAMP)
        }
        return gradient
    }

    private companion object {
        const val SOURCE = """
            uniform float2 resolution;
            uniform float time;
            uniform float energy;
            uniform float radius;
            uniform float listen;
            uniform float level;
            uniform float2 offset;
            uniform float tintMix;
            layout(color) uniform half4 tint;
            half4 main(float2 fragCoord) {
                float2 uv = (fragCoord - resolution * 0.5) / min(resolution.x, resolution.y) * 2.0 - offset;
                float d = length(uv);
                float mask = 1.0 - smoothstep(radius - 0.01, radius + 0.01, d);
                float2 p = uv / radius;
                float z = sqrt(max(0.0, 1.0 - dot(p,p)));
                // Matte copper lit from the top left: light, mid, dark.
                float light = max(0.0, dot(normalize(float3(p, z)), normalize(float3(-0.6, -0.7, 0.9))));
                half3 hi = half3(0.94, 0.82, 0.65);
                half3 mid = half3(0.70, 0.51, 0.35);
                half3 dark = half3(0.28, 0.19, 0.15);
                half3 copper = mix(dark, mid, half(smoothstep(0.05, 0.7, light)));
                copper = mix(copper, hi, half(smoothstep(0.78, 1.0, light)));
                half3 tinted = mix(tint.rgb * half(0.3), tint.rgb, half(smoothstep(0.05, 0.9, light)));
                copper = mix(copper, tinted, half(tintMix));
                // A faint moving sheen so the surface feels alive.
                float flow = sin(p.x * 5.0 + sin(p.y * 4.0 + time) * 1.5 + time * 2.0);
                float sheen = pow(0.5 + 0.5 * sin(p.y * 8.0 + flow * 2.0 - time * 3.0), 10.0);
                copper += half3(1.0, 0.92, 0.8) * half(sheen * (0.04 + energy * 0.06));
                // Listening: three wavy lines circle the orb and swell with the voice level,
                // with soft ripples spreading out behind them. Nothing is drawn outside the orb otherwise.
                float a = atan(uv.y, uv.x);
                float amp = 0.012 + level * 0.07;
                float wave = 0.0;
                for (int i = 0; i < 3; i++) {
                    float fi = float(i);
                    float w = radius + 0.07 + fi * 0.012
                        + amp * (0.6 * sin(a * (4.0 + fi) + time * (5.0 + fi * 2.0) + fi * 2.1)
                               + 0.4 * sin(a * (9.0 - fi * 2.0) - time * (8.0 - fi) + fi));
                    wave += (1.0 - smoothstep(0.004, 0.014, abs(d - w))) * (0.8 - fi * 0.18);
                }
                float ripple = 0.0;
                for (int i = 0; i < 3; i++) {
                    float t = fract(time / 6.2831853 * 10.0 + float(i) / 3.0);
                    float rr = radius + 0.1 + t * 0.24;
                    ripple += (1.0 - smoothstep(0.004, 0.02, abs(d - rr))) * (1.0 - t) * (0.2 + level * 0.3);
                }
                float2 sp = uv + offset;
                ripple = (wave + ripple) * listen * (1.0 - smoothstep(0.86, 0.98, length(sp)));
                float alpha = max(mask, ripple);
                half3 line = mix(mid, tint.rgb, half(tintMix));
                half3 rgb = mix(line, copper, half(mask));
                return half4(rgb * half(alpha), half(alpha));
            }
        """
    }
}
