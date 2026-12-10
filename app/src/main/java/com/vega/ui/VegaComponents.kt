package com.vega.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.vega.ui.theme.LocalVegaPalette
import com.vega.ui.theme.VegaDay
import com.vega.ui.overlay.CopperOrbView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// Building blocks for the setup screen: charcoal cards, copper accents. The car overlay keeps its own
// larger sizes (VegaType, VegaSize).

internal object Ui {
    val Touch: Dp @Composable get() = if (LocalConfiguration.current.screenWidthDp >= 840) 76.dp else 64.dp
    val CardShape = RoundedCornerShape(28.dp)
    val CardTop: Color @Composable get() = if (LocalVegaPalette.current == VegaDay) Color(0xFFFFFCF7) else Color(0xFF1D2023)
    val CardBottom: Color @Composable get() = if (LocalVegaPalette.current == VegaDay) Color(0xFFF8F4ED) else Color(0xFF181B1E)
    val Hairline: Color @Composable get() = if (LocalVegaPalette.current == VegaDay) Color(0x2425231F) else Color(0x1FFFFFFF)
    val Subtle: Color @Composable get() = if (LocalVegaPalette.current == VegaDay) Color(0x0A25231F) else Color(0x0AFFFFFF)
    val Field: Color @Composable get() = if (LocalVegaPalette.current == VegaDay) Color(0xFFF0EAE0) else Color(0xFF121416)
    val Amber: Color @Composable get() = LocalVegaPalette.current.listening
    val OnAmber = Color(0xFF1C1206) // dark ink on amber buttons, as in the brand screens
    val Accent: Brush @Composable get() = Brush.linearGradient(listOf(Color(0xFFF2B871), Color(0xFFD88F45)))

    // Copper sphere: highlight, body, shadow side.
    val CopperLight = Color(0xFFF7D3A2)
    val Copper = Color(0xFFD08A45)
    val CopperDeep = Color(0xFF7A4219)
    val CopperEdge = Color(0xFF3A200D)

    val Hero = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp)
    val Title = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp)
    val Section = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 1.8.sp)
    val Body: TextStyle @Composable get() = TextStyle(fontSize = if (LocalConfiguration.current.screenWidthDp >= 840) 22.sp else 20.sp, lineHeight = 30.sp)
    val BodyStrong: TextStyle @Composable get() = Body.copy(fontWeight = FontWeight.Medium)
    val Small = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)
    val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
    val Metric = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp)
}

@Composable
internal fun VegaState.color(): Color = when (this) {
    VegaState.IDLE -> LocalVegaPalette.current.thinkingStart
    VegaState.LISTENING, VegaState.CONFIRMING, VegaState.CHOOSING -> LocalVegaPalette.current.listening
    VegaState.THINKING -> LocalVegaPalette.current.thinkingEnd
    VegaState.SPEAKING -> LocalVegaPalette.current.speaking
    VegaState.IN_CALL, VegaState.DONE -> LocalVegaPalette.current.success
    VegaState.ERROR -> LocalVegaPalette.current.danger
    VegaState.MUTED -> LocalVegaPalette.current.textSecondary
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
                Text(title.uppercase(), style = Ui.Section, color = LocalVegaPalette.current.textSecondary, modifier = Modifier.weight(1f))
                trailing?.invoke()
            }
        }
        content()
    }
}

/** Uses the same lifecycle-aware AGSL view as the floating assistant. */
@Composable
internal fun VegaOrb(state: VegaState, level: Float, size: Dp, onClick: () -> Unit, reply: String = "", heard: String = "") {
    val palette = LocalVegaPalette.current
    AndroidView(
        factory = { context -> CopperOrbView(context) },
        modifier = Modifier.size(size),
        update = { view ->
            view.palette = palette
            view.state = state
            view.level = level
            view.reply = reply
            view.heard = heard
            view.setOnClickListener { onClick() }
        },
    )
}

/**
 * Brand mark: Vega is one of the brightest stars in the night sky, so a copper four-point star
 * with a small companion sparkle, on a dark tile with a copper edge.
 */
@Composable
internal fun BrandMark(size: Dp) {
    val shape = RoundedCornerShape(size * 0.3f)
    val amber = Ui.Amber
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
        drawCircle(Brush.radialGradient(listOf(amber.copy(alpha = 0.45f), Color.Transparent), c, r * 1.1f), r * 1.1f, c)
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
        Text(text, style = Ui.Small.copy(fontWeight = FontWeight.Medium), color = LocalVegaPalette.current.text)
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
    val shape = RoundedCornerShape(50)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 2.dp else 0.dp, if (focused) Ui.Amber else Color.Transparent, shape)
            .heightIn(min = Ui.Touch)
            .clip(shape)
            .then(if (primary && enabled) Modifier.background(Ui.Accent) else Modifier.background(Ui.Subtle).border(1.dp, Ui.Hairline, shape))
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        val content = when {
            !enabled -> LocalVegaPalette.current.textSecondary
            primary -> Ui.OnAmber
            else -> LocalVegaPalette.current.text
        }
        icon?.let { Icon(it, null, Modifier.size(24.dp), tint = content) }
        Text(text, style = Ui.BodyStrong.copy(fontWeight = FontWeight.SemiBold), color = content)
    }
}

/** Square-ish icon button; [filled] makes it amber with dark ink, like the send button in the brand screens. */
@Composable
internal fun RoundIconButton(icon: ImageVector, description: String, onClick: () -> Unit, filled: Boolean, enabled: Boolean = true, tint: Color? = null) {
    val shape = RoundedCornerShape(50)
    var focused by remember { mutableStateOf(false) }
    val on = filled && enabled
    Box(
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .border(if (focused) 2.dp else 0.dp, if (focused) Ui.Amber else Color.Transparent, shape)
            .size(Ui.Touch)
            .clip(shape)
            .then(
                when {
                    tint != null -> Modifier.background(tint)
                    on -> Modifier.background(Ui.Accent)
                    else -> Modifier.background(Ui.Subtle).border(1.dp, Ui.Hairline, shape)
                },
            )
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            description,
            Modifier.size(26.dp),
            tint = when {
                on -> Ui.OnAmber
                enabled -> LocalVegaPalette.current.text
                else -> LocalVegaPalette.current.textSecondary
            },
        )
    }
}

/** Quiet icon button for the home screen: just the icon, a faint ring, full-size touch target. */
@Composable
internal fun GhostIconButton(icon: ImageVector, description: String, onClick: () -> Unit, badge: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .size(Ui.Touch)
            .onFocusChanged { focused = it.isFocused }
            .clip(CircleShape)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).border(1.dp, if (focused) Ui.Amber else Ui.Hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, Modifier.size(20.dp), tint = LocalVegaPalette.current.textSecondary)
        }
        if (badge) AttentionDot(Modifier.offset(15.dp, (-15).dp))
    }
}

/** Small amber dot: something in Settings needs the driver's OK. */
@Composable
internal fun AttentionDot(modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).clip(CircleShape).background(Ui.Amber))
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
    val Menu = icon("menu", "M4,6h16v2H4zM4,11h16v2H4zM4,16h10v2H4z")
    val Home = icon("home","M12,3L2,12h3v9h6v-6h2v6h6v-9h3L12,3z")
    val Car = icon("car", "M5,5h14l3,9v6h-3v-2H5v2H2v-6l3,-9zM6.5,7L5,12h14l-1.5,-5h-11zM6,14a1.5,1.5 0,1 0,0 3a1.5,1.5 0,1 0,0 -3zM18,14a1.5,1.5 0,1 0,0 3a1.5,1.5 0,1 0,0 -3z")
    val Book = icon("book", "M4,3h15v18H4V3zM6,5v14h11V5H6zM8,7h7v2H8zM8,11h7v2H8z")
    val Phone = icon("phone", "M6.6,10.8c1.5,3 3.6,5.1 6.6,6.6l2.2,-2.2c.3,-.3 .7,-.4 1,-.2 1.1,.4 2.3,.6 3.6,.6 .6,0 1,.4 1,1V20c0,.6 -.4,1 -1,1C10.6,21 3,13.4 3,4c0,-.6 .4,-1 1,-1h3.5c.6,0 1,.4 1,1 0,1.2 .2,2.4 .6,3.6 .1,.4 0,.8 -.3,1l-2.2,2.2z")
    val Message = icon("message", "M3,3h18v14H7l-4,4V3zM5,5v11l1,-1h13V5H5zM7,7h10v2H7zM7,11h7v2H7z")
    val History = icon("history", "M12,3a9,9 0,1 1,-9 9H1l3,-4 3,4H5a7,7 0,1 0,7 -7V3zM11,7h2v5l3,2 -1,1.5 -4,-2.5V7z")
    val More = icon("more", "M5,10a2,2 0,1 0,0 4a2,2 0,1 0,0 -4zM12,10a2,2 0,1 0,0 4a2,2 0,1 0,0 -4zM19,10a2,2 0,1 0,0 4a2,2 0,1 0,0 -4z")
    val Focus = icon("focus", "M3,3h6v2H5v4H3V3zM15,3h6v6h-2V5h-4V3zM3,15h2v4h4v2H3v-6zM19,15h2v6h-6v-2h4v-4zM12,8a4,4 0,1 0,0 8a4,4 0,1 0,0 -8z")
    val Keyboard = icon("keyboard", "M2,5h20v14H2V5zM4,7v10h16V7H4zM6,9h2v2H6zM10,9h2v2h-2zM14,9h2v2h-2zM6,13h12v2H6z")
    val Arrow = icon("arrow", "M5,11h10l-4,-4 1.5,-1.5L19,12l-6.5,6.5L11,17l4,-4H5z")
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
    val Person = icon("person", "M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4zM12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z")
    val Place = icon("place", "M12,2C8.13,2 5,5.13 5,9c0,5.25 7,13 7,13s7,-7.75 7,-13c0,-3.87 -3.13,-7 -7,-7zM12,11.5c-1.38,0 -2.5,-1.12 -2.5,-2.5s1.12,-2.5 2.5,-2.5 2.5,1.12 2.5,2.5 -1.12,2.5 -2.5,2.5z")
    val Bell = icon("bell", "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z")
    val Layers = icon("layers", "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74zM12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z")
    val Sparkle = icon("sparkle", "M12,2l2.4,7.6L22,12l-7.6,2.4L12,22l-2.4,-7.6L2,12l7.6,-2.4z")
}
