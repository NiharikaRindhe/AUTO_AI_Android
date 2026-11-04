package com.vega.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vega.brain.VegaState
import com.vega.ui.theme.VegaNight
import kotlin.math.PI
import kotlin.math.sin

// Building blocks for the setup screen: charcoal cards, copper accents. The car overlay keeps its own
// larger sizes (VegaType, VegaSize).

internal object Ui {
    val CardShape = RoundedCornerShape(20.dp)
    val CardTop = Color(0xFF19191C)
    val CardBottom = Color(0xFF141416)
    val Hairline = Color(0x14FFFFFF)
    val Subtle = Color(0x0AFFFFFF)
    val Field = Color(0xFF111113)
    val Amber = Color(0xFFE8A45C)
    val OnAmber = Color(0xFF1C1206) // dark ink on amber buttons, as in the brand screens
    val Accent = Brush.linearGradient(listOf(Color(0xFFF2B871), Color(0xFFD88F45)))

    // Copper sphere: highlight, body, shadow side.
    val CopperLight = Color(0xFFF7D3A2)
    val Copper = Color(0xFFD08A45)
    val CopperDeep = Color(0xFF7A4219)
    val CopperEdge = Color(0xFF3A200D)

    val Hero = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp)
    val Title = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp)
    val Section = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 1.8.sp)
    val Body = TextStyle(fontSize = 16.sp, lineHeight = 22.sp)
    val BodyStrong = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp)
    val Small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
    val Metric = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp)
}

internal fun VegaState.color(): Color = when (this) {
    VegaState.IDLE -> VegaNight.thinkingStart
    VegaState.LISTENING, VegaState.CONFIRMING, VegaState.CHOOSING -> VegaNight.listening
    VegaState.THINKING -> VegaNight.thinkingEnd
    VegaState.SPEAKING -> VegaNight.speaking
    VegaState.IN_CALL, VegaState.DONE -> VegaNight.success
    VegaState.ERROR, VegaState.MUTED -> VegaNight.danger
}

internal fun VegaState.label(): String = when (this) {
    VegaState.IDLE -> "Ready"
    VegaState.LISTENING -> "Listening…"
    VegaState.THINKING -> "Thinking…"
    VegaState.SPEAKING -> "Speaking"
    VegaState.CONFIRMING -> "Waiting for “send” or “cancel”"
    VegaState.CHOOSING -> "Pick an option"
    VegaState.IN_CALL -> "On a call"
    VegaState.DONE -> "Done"
    VegaState.ERROR -> "Couldn't do that"
    VegaState.MUTED -> "Mic muted"
}

/** Card with a faint vertical gradient, hairline border and an optional small-caps title row. */
@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(Ui.CardShape)
            .background(Brush.verticalGradient(listOf(Ui.CardTop, Ui.CardBottom)))
            .border(1.dp, Ui.Hairline, Ui.CardShape)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title.uppercase(), style = Ui.Section, color = VegaNight.textSecondary, modifier = Modifier.weight(1f))
                trailing?.invoke()
            }
        }
        content()
    }
}

/**
 * The copper orb with a sound-wave mark. The bars follow the voice level while listening, pulse while
 * speaking, and a gold arc circles while thinking; questions, done and errors swap the bars for a glyph.
 * It animates only while Vega is busy, so an idle screen draws nothing.
 */
@Composable
internal fun VegaOrb(state: VegaState, level: Float, size: Dp, onClick: () -> Unit) {
    val ring by animateColorAsState(state.color(), tween(400), label = "orbRing")
    val shownLevel by animateFloatAsState(level, tween(120), label = "orbLevel")
    val active = state != VegaState.IDLE && state != VegaState.MUTED
    val phase = remember { Animatable(0f) }
    LaunchedEffect(active) {
        while (active) {
            phase.animateTo(1f, tween(2400, easing = LinearEasing))
            phase.snapTo(0f)
        }
    }
    val glyph = glyph(state)
    // Always alive: the sphere breathes and floats, its glow blinks, and a ring ripples outward.
    val idle = rememberInfiniteTransition(label = "orbIdle")
    val breathe by idle.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val drift by idle.animateFloat(-1f, 1f, infiniteRepeatable(tween(2800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
    val ripple by idle.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "ripple")
    val sizePx = with(LocalDensity.current) { size.toPx() }

    Box(
        Modifier.size(size).clip(CircleShape).clickable(onClickLabel = "Talk to Vega", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val p = phase.value
            val core = r * (0.48f + 0.03f * breathe) * when (state) {
                VegaState.LISTENING -> 1f + 0.12f * shownLevel
                VegaState.SPEAKING -> 1f + 0.04f * sin(p * 2 * PI * 6).toFloat()
                else -> 1f
            }
            val center = center + Offset(0f, drift * r * 0.05f)
            // Warm glow that blinks softly, a ripple ring, and faint halo rings.
            drawCircle(Brush.radialGradient(listOf(Ui.Amber.copy(alpha = 0.14f + 0.2f * breathe), Color.Transparent), center, r), r, center)
            drawCircle(ring.copy(alpha = 0.4f * (1f - ripple)), core + (r * 0.95f - core) * ripple, center, style = Stroke(1.5.dp.toPx()))
            for (i in 1..3) drawCircle(ring.copy(alpha = 0.10f - i * 0.025f), core + i * r * 0.13f, center, style = Stroke(1.dp.toPx()))
            if (state == VegaState.LISTENING) {
                drawCircle(ring.copy(alpha = 0.55f), core + r * 0.08f + r * 0.2f * shownLevel, center, style = Stroke(1.5.dp.toPx()))
            }
            // The sphere: light from the upper left.
            drawCircle(
                Brush.radialGradient(
                    listOf(Ui.CopperLight, Ui.Copper, Ui.CopperDeep, Ui.CopperEdge),
                    center + Offset(-core * 0.35f, -core * 0.45f),
                    core * 1.55f,
                ),
                core,
                center,
            )
            drawCircle(Ui.CopperLight.copy(alpha = 0.35f), core, center, style = Stroke(1.dp.toPx()))
            if (state != VegaState.IDLE) drawCircle(ring.copy(alpha = 0.7f), core + 2.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
            if (state == VegaState.THINKING) {
                val arc = core + r * 0.2f
                drawArc(
                    color = VegaNight.thinkingEnd,
                    startAngle = 360f * p,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = center - Offset(arc, arc),
                    size = Size(arc * 2, arc * 2),
                    style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            if (glyph == null) {
                // Sound-wave mark: five rounded bars.
                val heights = floatArrayOf(0.28f, 0.55f, 0.8f, 0.55f, 0.28f)
                val barW = core * 0.09f
                val gap = core * 0.09f
                val startX = center.x - 2 * (barW + gap) - barW / 2
                heights.forEachIndexed { i, base ->
                    val live = when (state) {
                        VegaState.LISTENING -> 0.6f + 0.6f * shownLevel
                        VegaState.SPEAKING -> 0.7f + 0.35f * sin((p * 6 + i * 0.7f) * 2 * PI).toFloat()
                        else -> 0.85f + 0.15f * sin((ripple + i * 0.2f) * 2 * PI).toFloat()
                    }
                    val h = core * base * live.coerceIn(0.3f, 1.15f)
                    drawRoundRect(
                        color = Color(0xFFFFF3E2).copy(alpha = 0.92f),
                        topLeft = Offset(startX + i * (barW + gap), center.y - h / 2),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2),
                    )
                }
            }
        }
        glyph?.let {
            Text(
                it,
                color = Color(0xFFFFF3E2),
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.2f).sp,
                modifier = Modifier.graphicsLayer { translationY = drift * sizePx * 0.025f },
            )
        }
    }
}

private fun glyph(state: VegaState) = when (state) {
    VegaState.DONE -> "✓"
    VegaState.ERROR -> "!"
    VegaState.CONFIRMING, VegaState.CHOOSING -> "?"
    VegaState.MUTED -> "×"
    else -> null
}

/**
 * Brand mark: Vega is one of the brightest stars in the night sky, so a copper four-point star
 * with a small companion sparkle, on a dark tile with a copper edge.
 */
@Composable
internal fun BrandMark(size: Dp) {
    val shape = RoundedCornerShape(size * 0.3f)
    Canvas(
        Modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF26221E), Color(0xFF121214))))
            .border(1.dp, Ui.Copper.copy(alpha = 0.45f), shape),
    ) {
        fun star(c: Offset, r: Float) = Path().apply {
            moveTo(c.x, c.y - r)
            quadraticTo(c.x, c.y, c.x + r, c.y)
            quadraticTo(c.x, c.y, c.x, c.y + r)
            quadraticTo(c.x, c.y, c.x - r, c.y)
            quadraticTo(c.x, c.y, c.x, c.y - r)
            close()
        }
        val c = center + Offset(-this.size.width * 0.04f, this.size.height * 0.04f)
        val r = this.size.minDimension * 0.36f
        drawCircle(Brush.radialGradient(listOf(Ui.Amber.copy(alpha = 0.45f), Color.Transparent), c, r * 1.1f), r * 1.1f, c)
        drawPath(star(c, r), Brush.linearGradient(listOf(Ui.CopperLight, Ui.Copper, Ui.CopperDeep), c - Offset(r, r), c + Offset(r, r)))
        drawPath(star(c + Offset(r * 0.95f, -r * 0.95f), r * 0.28f), Ui.CopperLight)
    }
}

/** Coloured dot plus label, in an outlined pill. */
@Composable
internal fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(text, style = Ui.Small.copy(fontWeight = FontWeight.Medium), color = VegaNight.text)
    }
}

/** Pill button. Primary ones are amber with dark ink; the rest are quiet outlines. */
@Composable
internal fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .then(if (primary) Modifier.background(Ui.Accent) else Modifier.background(Ui.Subtle).border(1.dp, Ui.Hairline, shape))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        val content = when {
            !enabled -> VegaNight.textSecondary
            primary -> Ui.OnAmber
            else -> VegaNight.text
        }
        icon?.let { Icon(it, null, Modifier.size(18.dp), tint = content) }
        Text(text, style = Ui.BodyStrong.copy(fontWeight = FontWeight.SemiBold), color = content)
    }
}

/** Square-ish icon button; [filled] makes it amber with dark ink, like the send button in the brand screens. */
@Composable
internal fun RoundIconButton(icon: ImageVector, description: String, onClick: () -> Unit, filled: Boolean, enabled: Boolean = true, tint: Color? = null) {
    val shape = RoundedCornerShape(12.dp)
    val on = filled && enabled
    Box(
        Modifier
            .size(44.dp)
            .clip(shape)
            .then(
                when {
                    tint != null -> Modifier.background(tint)
                    on -> Modifier.background(Ui.Accent)
                    else -> Modifier.background(Ui.Subtle).border(1.dp, Ui.Hairline, shape)
                },
            )
            .clickable(enabled = enabled, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            description,
            Modifier.size(20.dp),
            tint = when {
                on -> Ui.OnAmber
                enabled -> VegaNight.text
                else -> VegaNight.textSecondary
            },
        )
    }
}

/** Thin rounded progress bar. */
@Composable
internal fun Meter(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(Ui.Subtle)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(50)).background(color))
    }
}

private fun icon(name: String, path: String) =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(path), fill = SolidColor(Color.White)).build()

internal object VegaIcons {
    val Mic = icon(
        "mic",
        "M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z",
    )
    val Send = icon("send", "M4,11h12.17l-5.59,-5.59L12,4l8,8 -8,8 -1.41,-1.41L16.17,13H4z") // arrow, as in the brand screens
    val Check = icon("check", "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Close = icon("close", "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z")
    val Power = icon(
        "power",
        "M13,3h-2v10h2L13,3zM17.83,5.17l-1.42,1.42C17.99,7.86 19,9.81 19,12c0,3.87 -3.13,7 -7,7s-7,-3.13 -7,-7c0,-2.19 1.01,-4.14 2.58,-5.42L6.17,5.17C4.23,6.82 3,9.26 3,12c0,4.97 4.03,9 9,9s9,-4.03 9,-9c0,-2.74 -1.23,-5.18 -3.17,-6.83z",
    )
    val Tune = icon("tune", "M3,17v2h6v-2H3zM3,5v2h10V5H3zm10,16v-2h8v-2h-8v-2h-2v6h2zM7,9v2H3v2h4v2h2V9H7zm14,4v-2H11v2h10zm-6,-4h2V7h4V5h-4V3h-2v6z")
    val Back = icon("back", "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z")
    val Sparkle = icon("sparkle", "M12,2l2.4,7.6L22,12l-7.6,2.4L12,22l-2.4,-7.6L2,12l7.6,-2.4z")
}
