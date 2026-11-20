package com.vega.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vega.vehicle.CarState
import com.vega.brain.Assistant
import com.vega.brain.Caption
import com.vega.brain.MessageDraft
import com.vega.brain.PrivacyMode
import com.vega.brain.VegaState
import com.vega.data.TraceLog
import com.vega.ui.theme.LocalVegaPalette

private val AMBIENT = mapOf(
    "blue" to Color(0xFF3B82F6), "red" to Color(0xFFEF4444), "green" to Color(0xFF22C55E),
    "purple" to Color(0xFFA855F7), "orange" to Color(0xFFF97316), "yellow" to Color(0xFFEAB308),
    "pink" to Color(0xFFEC4899), "white" to Color(0xFFF9FAFB), "cyan" to Color(0xFF22D3EE),
)

@Composable
fun SetupScreen(
    assistant: Assistant,
    missingPermissions: List<String>,
    canDrawOverlays: Boolean,
    onGrantPermissions: () -> Unit,
    onGrantOverlay: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
) {
    VegaDashboard(assistant, missingPermissions, canDrawOverlays, onGrantPermissions, onGrantOverlay, onStartService, onStopService)
}

@Composable
internal fun SetupCard(missing: List<String>, canDrawOverlays: Boolean, onGrantPermissions: () -> Unit, onGrantOverlay: () -> Unit) {
    val done = listOf(missing.isEmpty(), canDrawOverlays).count { it }
    GlassCard(title = "Finish setup", trailing = { Text("$done of 2", style = Ui.Small, color = LocalVegaPalette.current.textSecondary) }) {
        SetupStep(
            "Permissions",
            if (missing.isEmpty()) "Microphone, contacts, calls, SMS and location" else "Missing: " + missing.joinToString { readable(it) },
            missing.isEmpty(),
            "Grant",
            onGrantPermissions,
        )
        SetupStep("Show over other apps", "Lets the orb float above maps and music", canDrawOverlays, "Allow", onGrantOverlay)
    }
}

internal fun readable(permission: String) =
    permission.substringAfterLast('.').lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
internal fun SetupStep(title: String, detail: String, done: Boolean, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (done) LocalVegaPalette.current.success.copy(alpha = 0.18f) else Ui.Subtle)
                .border(1.dp, if (done) LocalVegaPalette.current.success.copy(alpha = 0.5f) else Ui.Hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(VegaIcons.Check, null, Modifier.size(16.dp), tint = LocalVegaPalette.current.success)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Ui.BodyStrong, color = LocalVegaPalette.current.text)
            Text(detail, style = Ui.Small, color = if (done) LocalVegaPalette.current.textSecondary else LocalVegaPalette.current.warning)
        }
        if (!done) PillButton(action, onClick)
    }
}

/** Keeps the whole conversation from the assistant's single live caption (it only holds the latest exchange). */
@Composable
internal fun rememberTurns(caption: Caption): List<Caption> {
    val turns = remember { mutableStateListOf<Caption>() }
    LaunchedEffect(caption) {
        val last = turns.lastOrNull()
        when {
            caption.user.isEmpty() && caption.vega.isEmpty() -> Unit // mic just opened
            last == null -> turns += caption
            caption.user.isEmpty() && caption.vega == last.vega -> Unit // follow-up listening keeps the last reply
            last.vega.isEmpty() -> turns[turns.lastIndex] = caption.copy(user = caption.user.ifEmpty { last.user })
            caption.user == last.user && caption.vega.isNotEmpty() -> turns[turns.lastIndex] = caption
            else -> turns += caption
        }
        while (turns.size > 30) turns.removeAt(0)
    }
    return turns
}

@Composable
internal fun Exchange(caption: Caption) {
    if (caption.user.isNotEmpty()) {
        Bubble(
            caption.user,
            Alignment.End,
            RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp),
            Ui.Field,
            Ui.Hairline,
            if (caption.userFinal) LocalVegaPalette.current.text else LocalVegaPalette.current.textSecondary,
        )
    }
    if (caption.vega.isNotEmpty()) {
        Bubble(
            caption.vega,
            Alignment.Start,
            RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
            Ui.Amber.copy(alpha = 0.08f),
            Ui.Amber.copy(alpha = 0.28f),
            LocalVegaPalette.current.text,
        )
        caption.manualAnswer?.let { evidence ->
            Text(
                if (evidence.page != null) "OFFLINE MANUAL · ${evidence.title} · PDF page ${evidence.page}" else evidence.title,
                style = Ui.Small, color = Ui.Amber,
            )
        }
    }
}

/** Typing, for testing and for when speaking isn't possible; lives on the details screen. */
@Composable
internal fun TypeCard(assistant: Assistant, state: VegaState) {
    var input by rememberSaveable { mutableStateOf("") }
    fun submit() {
        if (input.isNotBlank()) {
            assistant.submitText(input)
            input = ""
        }
    }
    GlassCard(title = "Type to Vega") {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Ui.Field)
                .border(1.dp, Ui.Hairline, RoundedCornerShape(14.dp))
                .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = Ui.Body.copy(color = LocalVegaPalette.current.text),
                cursorBrush = SolidColor(LocalVegaPalette.current.listening),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                decorationBox = { field ->
                    if (input.isEmpty()) Text("What would you like to know?", style = Ui.Body, color = LocalVegaPalette.current.textSecondary)
                    field()
                },
            )
            RoundIconButton(VegaIcons.Send, "Run command", ::submit, filled = true, enabled = input.isNotBlank())
            RoundIconButton(
                VegaIcons.Mic,
                "Talk",
                assistant::toggleListening,
                filled = false,
                tint = if (state == VegaState.LISTENING) Ui.Amber.copy(alpha = 0.3f) else null,
            )
        }
    }
}

@Composable
internal fun Bubble(text: String, align: Alignment.Horizontal, shape: RoundedCornerShape, fill: Color, border: Color, color: Color) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = align) {
        Text(
            text,
            style = Ui.Body,
            color = color,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .clip(shape)
                .background(fill)
                .border(1.dp, border, shape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
internal fun DraftCard(draft: MessageDraft, submit: (String) -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Ui.Field).border(1.dp, LocalVegaPalette.current.listening.copy(alpha = 0.35f), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("${draft.channel.ifEmpty { "message" }.uppercase()} · to ${draft.contactName}", style = Ui.Section, color = LocalVegaPalette.current.listening)
        Text(draft.body.ifEmpty { "(empty message)" }, style = Ui.Body, color = LocalVegaPalette.current.text)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Send", { submit("send it") }, icon = VegaIcons.Send)
            PillButton("Cancel", { submit("cancel") }, primary = false, icon = VegaIcons.Close)
        }
    }
}

@Composable
internal fun CarCard(car: CarState) {
    GlassCard(title = "Car", trailing = { Text("Simulated", style = Ui.Small, color = LocalVegaPalette.current.textSecondary) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Climate", if (car.acOn) LocalVegaPalette.current.listening else null) {
                Text(if (car.acOn) "${car.tempC}°" else "Off", style = Ui.Metric, color = LocalVegaPalette.current.text)
                Text(if (car.acOn) "AC on" else "AC off", style = Ui.Small, color = LocalVegaPalette.current.textSecondary)
            }
            Tile("Fan", null) {
                Text("${car.fan}", style = Ui.Metric, color = LocalVegaPalette.current.text)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    for (i in 1..5) {
                        Box(
                            Modifier
                                .size(width = 6.dp, height = (6 + i * 2).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i <= car.fan) LocalVegaPalette.current.listening else Ui.Hairline),
                        )
                    }
                }
            }
            val glow = AMBIENT[car.ambient.lowercase()] ?: LocalVegaPalette.current.listening
            Tile("Ambient", glow) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(glow))
                Text(car.ambient.replaceFirstChar { it.uppercase() }, style = Ui.Small, color = LocalVegaPalette.current.textSecondary)
            }
        }
        Text("WINDOWS", style = Ui.Section, color = LocalVegaPalette.current.textSecondary)
        car.windows.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { (pos, pct) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(pos.replace('_', ' ').replaceFirstChar { it.uppercase() }, style = Ui.Small, color = LocalVegaPalette.current.textSecondary, modifier = Modifier.weight(1f))
                            Text(if (pct == 0) "Closed" else "$pct%", style = Ui.Small.copy(fontWeight = FontWeight.Medium), color = LocalVegaPalette.current.text)
                        }
                        Meter(pct / 100f, LocalVegaPalette.current.listening)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RowScope.Tile(label: String, accent: Color?, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .weight(1f)
            .clip(shape)
            .background(accent?.copy(alpha = 0.1f) ?: Ui.Subtle)
            .border(1.dp, accent?.copy(alpha = 0.3f) ?: Ui.Hairline, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label, style = Ui.Small, color = LocalVegaPalette.current.textSecondary)
        content()
    }
}

@Composable
internal fun ActivityCard(traces: List<TraceLog.Entry>) {
    GlassCard(title = "Activity", trailing = { if (traces.isNotEmpty()) Text("${traces.size}", style = Ui.Small, color = LocalVegaPalette.current.textSecondary) }) {
        if (traces.isEmpty()) {
            Text("Commands you run show up here with their timings.", style = Ui.Body, color = LocalVegaPalette.current.textSecondary)
        }
        traces.take(8).forEachIndexed { i, e ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Ui.Hairline))
            val ms = responseMs(e.stages) ?: e.totalMs
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(e.text, style = Ui.BodyStrong, color = LocalVegaPalette.current.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Badge(e.source, LocalVegaPalette.current.textSecondary)
                    Badge(
                        if (ms < 1000) "$ms ms" else "%.1f s".format(ms / 1000f),
                        when {
                            ms < 1000 -> LocalVegaPalette.current.success
                            ms < 2500 -> LocalVegaPalette.current.warning
                            else -> LocalVegaPalette.current.warning
                        },
                    )
                }
                Text(outcome(e.stages), style = Ui.Small, color = LocalVegaPalette.current.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private val STAGE = Regex("""([a-z]+(?:\.[a-z]+)?)@(\d+)ms(?:\((ok|failed)\))?""")

/** Time until Vega had decided and acted; speaking the reply takes longer but isn't waiting time. */
internal fun responseMs(stages: String): Long? =
    STAGE.findAll(stages).filter { it.groupValues[1] != "spoken" }.maxOfOrNull { it.groupValues[2].toLong() }

/** "win.set@713ms(ok)" -> "Window ✓"; a spoken-only reply -> "Answered" (from the car manual when the server used it). */
internal fun outcome(stages: String): String {
    val actions = STAGE.findAll(stages).filter { it.groupValues[3].isNotEmpty() }
        .map { "${ACTION_NAMES[it.groupValues[1].substringBefore('.')] ?: it.groupValues[1]} ${if (it.groupValues[3] == "ok") "✓" else "✗"}" }
        .distinct().toList()
    return when {
        "manual@" in stages -> "Answered from offline manual"
        actions.isNotEmpty() -> actions.joinToString(" · ")
        "rules" in stages -> "Answered instantly"
        else -> "Answered by Vega"
    }
}

@Composable
internal fun ManualCard(assistant: Assistant) {
    val status by assistant.manual.status.collectAsStateWithLifecycle()
    GlassCard(title = "Your offline car manual") {
        Text(if (status.ready) status.title else if (status.loading) "Loading your manual..." else "Manual unavailable", style = Ui.Body, color = LocalVegaPalette.current.text)
        Text(
            if (status.ready) "Your ${status.pages}-page manual is saved on this device. Ask about symptoms, warning lights or maintenance. Matching answers include the PDF source page."
            else if (status.loading) "Preparing local manual lookup."
            else "Install the manual package matching this car configuration.",
            style = Ui.Small, color = LocalVegaPalette.current.textSecondary,
        )
        Text("Available offline · online web search is not available yet.", style = Ui.Small, color = Ui.Amber)
    }
}

private val ACTION_NAMES = mapOf(
    "win" to "Window", "hvac" to "Climate", "light" to "Ambient light", "media" to "Media", "nav" to "Navigation",
    "call" to "Call", "msg" to "Message", "contact" to "Contact", "app" to "App", "volume" to "Volume", "set" to "Settings",
)

@Composable
internal fun Badge(text: String, color: Color) {
    Text(
        text,
        style = Ui.Small.copy(fontWeight = FontWeight.Medium),
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
internal fun SettingsCard(assistant: Assistant) {
    val s = assistant.settings
    GlassCard(title = "Preferences") {
        SettingField("Driver name", s.driverName) { s.driverName = it }
        SettingField("Home address", s.homeAddress) { s.homeAddress = it }
        SettingField("Office address", s.officeAddress) { s.officeAddress = it }
        Segmented("Default media app", listOf("youtube", "spotify"), s.defaultMediaApp) { s.defaultMediaApp = it }
        Segmented("Voice", listOf("female", "male"), s.voice) { assistant.setVoice(it) }
        Segmented("Wake word “Hello Vega”", listOf("on", "off"), if (s.wakeWord) "on" else "off") { assistant.setWakeWord(it == "on") }
        Segmented("Read messages aloud", PrivacyMode.entries.map { it.key }, s.privacy.key) { key ->
            s.privacy = PrivacyMode.entries.first { it.key == key }
        }
    }
}

@Composable
internal fun SettingField(label: String, initial: String, onChange: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf(initial) }
    OutlinedTextField(
        value = value,
        onValueChange = {
            value = it
            onChange(it)
        },
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = LocalVegaPalette.current.listening,
            unfocusedBorderColor = Ui.Hairline,
            focusedLabelColor = LocalVegaPalette.current.listening,
            unfocusedLabelColor = LocalVegaPalette.current.textSecondary,
            focusedContainerColor = Ui.Field,
            unfocusedContainerColor = Ui.Field,
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = Ui.Touch),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Segmented(label: String, options: List<String>, initial: String, onPick: (String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = Ui.Small, color = LocalVegaPalette.current.textSecondary)
        FlowRow(
            Modifier.clip(RoundedCornerShape(50)).background(Ui.Field).border(1.dp, Ui.Hairline, RoundedCornerShape(50)).padding(4.dp),
        ) {
            options.forEach { option ->
                val on = option == selected
                Text(
                    option.replaceFirstChar { it.uppercase() },
                    style = Ui.Small.copy(fontWeight = FontWeight.Medium),
                    color = if (on) LocalVegaPalette.current.text else LocalVegaPalette.current.textSecondary,
                    modifier = Modifier
                        .heightIn(min = Ui.Touch)
                        .clip(RoundedCornerShape(50))
                        // Chosen option: amber outline and a soft amber tint, like "Answer mode" in the brand screens.
                        .then(
                            if (on) Modifier.background(Ui.Amber.copy(alpha = 0.12f)).border(1.dp, Ui.Amber.copy(alpha = 0.7f), RoundedCornerShape(50))
                            else Modifier,
                        )
                        .clickable {
                            selected = option
                            onPick(option)
                        }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                )
            }
        }
    }
}
