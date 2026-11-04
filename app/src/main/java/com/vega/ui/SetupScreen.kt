package com.vega.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vega.actions.CarSimActions
import com.vega.brain.Assistant
import com.vega.brain.Caption
import com.vega.brain.MessageDraft
import com.vega.brain.PrivacyMode
import com.vega.brain.Replies
import com.vega.brain.VegaState
import com.vega.data.TraceLog
import com.vega.service.VegaService
import com.vega.ui.theme.VegaBackground
import com.vega.ui.theme.VegaNight
import java.time.LocalTime

private val SAMPLES = listOf(
    "play hanuman chalisa on youtube",
    "pause",
    "take me to pune railway station",
    "find the nearest petrol pump",
    "call rohan",
    "message rohan I'm coming late",
    "add that I'll reach by 7",
    "send it",
    "it's too hot",
    "open my window halfway and switch off the AC",
    "how are you",
)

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
    val state by assistant.state.collectAsStateWithLifecycle()
    val level by assistant.level.collectAsStateWithLifecycle()
    val caption by assistant.caption.collectAsStateWithLifecycle()
    val draft by assistant.draft.collectAsStateWithLifecycle()
    val car by assistant.car.state.collectAsStateWithLifecycle()
    val traces by TraceLog.entries.collectAsStateWithLifecycle()
    val running by VegaService.running.collectAsStateWithLifecycle()
    val turns = rememberTurns(caption)
    var details by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = details) { details = false }

    val setup = @Composable {
        if (missingPermissions.isNotEmpty() || !canDrawOverlays) {
            SetupCard(missingPermissions, canDrawOverlays, onGrantPermissions, onGrantOverlay)
        }
    }
    val topBar = @Composable {
        TopBar(running, if (running) onStopService else onStartService, details) { details = !details }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(VegaBackground).drawBehind { backdrop() }) {
        val wide = maxWidth >= 840.dp
        val gutter = if (wide) 24.dp else 16.dp
        if (!details) {
            // Short screens (a phone on its side) get a smaller orb so the conversation still fits below it.
            val short = maxHeight < 560.dp
            VoiceHome(assistant, state, level, turns, draft, wide, short, Modifier.padding(horizontal = gutter), topBar, setup)
        } else if (wide) {
            // Head unit: typing and suggestions on the left, car and diagnostics on the right.
            Row(Modifier.fillMaxSize().padding(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ScrollColumn(Modifier.weight(1.15f)) {
                    topBar()
                    setup()
                    TypeCard(assistant, state)
                    Suggestions(assistant::submitText)
                }
                ScrollColumn(Modifier.weight(1f)) {
                    CarCard(car)
                    ActivityCard(traces)
                    SettingsCard(assistant)
                }
            }
        } else {
            ScrollColumn(Modifier.fillMaxWidth().padding(horizontal = gutter)) {
                topBar()
                setup()
                TypeCard(assistant, state)
                Suggestions(assistant::submitText)
                CarCard(car)
                ActivityCard(traces)
                SettingsCard(assistant)
            }
        }
    }
}

// A faint copper warmth in the corners keeps the charcoal from looking flat.
private fun DrawScope.backdrop() {
    drawCircle(
        Brush.radialGradient(listOf(Ui.Copper.copy(alpha = 0.07f), Color.Transparent), Offset(0f, 0f), size.maxDimension * 0.5f),
        size.maxDimension * 0.5f,
        Offset(0f, 0f),
    )
    drawCircle(
        Brush.radialGradient(listOf(Ui.Copper.copy(alpha = 0.05f), Color.Transparent), Offset(size.width, size.height), size.maxDimension * 0.45f),
        size.maxDimension * 0.45f,
        Offset(size.width, size.height),
    )
}

@Composable
private fun ScrollColumn(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TopBar(running: Boolean, onToggleService: () -> Unit, details: Boolean, onToggleDetails: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BrandMark(40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("VEGA", style = Ui.Title.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.22.em), color = VegaNight.text)
            Text("THE VOICE OF YOUR CAR", style = Ui.Section.copy(fontSize = 9.sp, letterSpacing = 0.2.em), color = Ui.Amber.copy(alpha = 0.85f))
        }
        if (running) StatusPill("Live", VegaNight.success)
        if (details) RoundIconButton(VegaIcons.Back, "Back to Vega", onToggleDetails, filled = false)
        else RoundIconButton(VegaIcons.Tune, "Car and settings", onToggleDetails, filled = false)
        // Amber when Vega is off, so starting it is the obvious next step.
        RoundIconButton(VegaIcons.Power, if (running) "Stop Vega" else "Start Vega", onToggleService, filled = !running)
    }
}

@Composable
private fun SetupCard(missing: List<String>, canDrawOverlays: Boolean, onGrantPermissions: () -> Unit, onGrantOverlay: () -> Unit) {
    val done = listOf(missing.isEmpty(), canDrawOverlays).count { it }
    GlassCard(title = "Finish setup", trailing = { Text("$done of 2", style = Ui.Small, color = VegaNight.textSecondary) }) {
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

private fun readable(permission: String) =
    permission.substringAfterLast('.').lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
private fun SetupStep(title: String, detail: String, done: Boolean, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (done) VegaNight.success.copy(alpha = 0.18f) else Ui.Subtle)
                .border(1.dp, if (done) VegaNight.success.copy(alpha = 0.5f) else Ui.Hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(VegaIcons.Check, null, Modifier.size(16.dp), tint = VegaNight.success)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Ui.BodyStrong, color = VegaNight.text)
            Text(detail, style = Ui.Small, color = if (done) VegaNight.textSecondary else VegaNight.warning)
        }
        if (!done) PillButton(action, onClick)
    }
}

/** Voice first: a big living orb, what Vega is doing, and the conversation so far. */
@Composable
private fun VoiceHome(
    assistant: Assistant,
    state: VegaState,
    level: Float,
    turns: List<Caption>,
    draft: MessageDraft?,
    wide: Boolean,
    short: Boolean,
    modifier: Modifier,
    topBar: @Composable () -> Unit,
    setup: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(if (short) 12.dp else 20.dp))
        topBar()
        Box(Modifier.widthIn(max = 760.dp).padding(top = 12.dp)) { setup() }
        OrbAndStatus(assistant, state, level, draft, if (short) 120.dp else if (wide) 230.dp else 200.dp, wide && !short)
        Column(
            Modifier.weight(1f).widthIn(max = 820.dp).fillMaxWidth().padding(top = if (short) 10.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConversationLog(turns, Modifier.weight(1f))
            draft?.let { DraftCard(it, assistant::submitText) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OrbAndStatus(assistant: Assistant, state: VegaState, level: Float, draft: MessageDraft?, orbSize: Dp, wide: Boolean) {
    val wakeListening by assistant.wakeListening.collectAsStateWithLifecycle()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        VegaOrb(state, level, orbSize, assistant::toggleListening)
        Text(
            when (state) {
                VegaState.LISTENING -> "I'm listening…"
                VegaState.THINKING -> "One moment…"
                VegaState.SPEAKING -> "Vega is speaking"
                VegaState.CONFIRMING, VegaState.CHOOSING -> "Waiting for your answer"
                else -> Replies.greeting(assistant.settings.driverName.substringBefore(' '), LocalTime.now().hour).removeSuffix("!") + "."
            },
            style = Ui.Hero.copy(fontSize = if (wide) 30.sp else 26.sp),
            color = VegaNight.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            when {
                state == VegaState.LISTENING -> "Speak naturally — tap the orb when you're done"
                state == VegaState.CONFIRMING && draft?.channel?.isEmpty() == true -> "Say WhatsApp, Telegram, Instagram or SMS"
                state == VegaState.CONFIRMING -> "Say “send it”, “change it” or “cancel”"
                wakeListening -> "Say “Hello Vega” or tap the orb"
                else -> "Tap the orb and speak"
            },
            style = Ui.Body,
            color = VegaNight.textSecondary,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Keeps the whole conversation from the assistant's single live caption (it only holds the latest exchange). */
@Composable
private fun rememberTurns(caption: Caption): List<Caption> {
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
private fun ConversationLog(turns: List<Caption>, modifier: Modifier) {
    if (turns.isEmpty()) {
        Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("TRY SAYING", style = Ui.Section, color = VegaNight.textSecondary)
            listOf("“It's too hot in here”", "“Open my window halfway”", "“What tyre pressure should I keep?”", "“Take me home”").forEach {
                Text(it, style = Ui.Body, color = VegaNight.text.copy(alpha = 0.8f))
            }
        }
        return
    }
    val scroll = rememberScrollState()
    val last = turns.last()
    LaunchedEffect(turns.size, last.user, last.vega) { scroll.animateScrollTo(scroll.maxValue) }
    Column(modifier.fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        turns.forEach { Exchange(it) }
    }
}

@Composable
private fun Exchange(caption: Caption) {
    if (caption.user.isNotEmpty()) {
        Bubble(
            caption.user,
            Alignment.End,
            RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp),
            Color(0xFF232326),
            Ui.Hairline,
            if (caption.userFinal) VegaNight.text else VegaNight.textSecondary,
        )
    }
    if (caption.vega.isNotEmpty()) {
        Bubble(
            caption.vega,
            Alignment.Start,
            RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
            Ui.Amber.copy(alpha = 0.08f),
            Ui.Amber.copy(alpha = 0.28f),
            VegaNight.text,
        )
    }
}

/** Typing, for testing and for when speaking isn't possible; lives on the details screen. */
@Composable
private fun TypeCard(assistant: Assistant, state: VegaState) {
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
                textStyle = Ui.Body.copy(color = VegaNight.text),
                cursorBrush = SolidColor(VegaNight.listening),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                decorationBox = { field ->
                    if (input.isEmpty()) Text("What would you like to know?", style = Ui.Body, color = VegaNight.textSecondary)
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
private fun Bubble(text: String, align: Alignment.Horizontal, shape: RoundedCornerShape, fill: Color, border: Color, color: Color) {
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
private fun DraftCard(draft: MessageDraft, submit: (String) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Ui.Field).border(1.dp, VegaNight.listening.copy(alpha = 0.35f), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("${draft.channel.ifEmpty { "message" }.uppercase()} · to ${draft.contactName}", style = Ui.Section, color = VegaNight.listening)
        Text(draft.body.ifEmpty { "(empty message)" }, style = Ui.Body, color = VegaNight.text)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Send", { submit("send it") }, icon = VegaIcons.Send)
            PillButton("Cancel", { submit("cancel") }, primary = false, icon = VegaIcons.Close)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(submit: (String) -> Unit) {
    GlassCard(title = "Try saying") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SAMPLES.forEach { sample ->
                Text(
                    sample,
                    style = Ui.Small.copy(fontWeight = FontWeight.Medium),
                    color = VegaNight.text,
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Ui.Subtle)
                        .border(1.dp, Ui.Hairline, RoundedCornerShape(50))
                        .clickable { submit(sample) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun CarCard(car: CarSimActions.CarState) {
    GlassCard(title = "Car", trailing = { Text("Simulated", style = Ui.Small, color = VegaNight.textSecondary) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Climate", if (car.acOn) VegaNight.listening else null) {
                Text(if (car.acOn) "${car.tempC}°" else "Off", style = Ui.Metric, color = VegaNight.text)
                Text(if (car.acOn) "AC on" else "AC off", style = Ui.Small, color = VegaNight.textSecondary)
            }
            Tile("Fan", null) {
                Text("${car.fan}", style = Ui.Metric, color = VegaNight.text)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    for (i in 1..5) {
                        Box(
                            Modifier
                                .size(width = 6.dp, height = (6 + i * 2).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i <= car.fan) VegaNight.listening else Ui.Hairline),
                        )
                    }
                }
            }
            val glow = AMBIENT[car.ambient.lowercase()] ?: VegaNight.listening
            Tile("Ambient", glow) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(glow))
                Text(car.ambient.replaceFirstChar { it.uppercase() }, style = Ui.Small, color = VegaNight.textSecondary)
            }
        }
        Text("WINDOWS", style = Ui.Section, color = VegaNight.textSecondary)
        car.windows.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { (pos, pct) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(pos.replace('_', ' ').replaceFirstChar { it.uppercase() }, style = Ui.Small, color = VegaNight.textSecondary, modifier = Modifier.weight(1f))
                            Text(if (pct == 0) "Closed" else "$pct%", style = Ui.Small.copy(fontWeight = FontWeight.Medium), color = VegaNight.text)
                        }
                        Meter(pct / 100f, VegaNight.listening)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Tile(label: String, accent: Color?, content: @Composable ColumnScope.() -> Unit) {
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
        Text(label, style = Ui.Small, color = VegaNight.textSecondary)
        content()
    }
}

@Composable
private fun ActivityCard(traces: List<TraceLog.Entry>) {
    GlassCard(title = "Activity", trailing = { if (traces.isNotEmpty()) Text("${traces.size}", style = Ui.Small, color = VegaNight.textSecondary) }) {
        if (traces.isEmpty()) {
            Text("Commands you run show up here with their timings.", style = Ui.Body, color = VegaNight.textSecondary)
        }
        traces.take(8).forEachIndexed { i, e ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Ui.Hairline))
            val ms = responseMs(e.stages) ?: e.totalMs
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(e.text, style = Ui.BodyStrong, color = VegaNight.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Badge(e.source, VegaNight.textSecondary)
                    Badge(
                        if (ms < 1000) "$ms ms" else "%.1f s".format(ms / 1000f),
                        when {
                            ms < 1000 -> VegaNight.success
                            ms < 2500 -> VegaNight.warning
                            else -> VegaNight.danger
                        },
                    )
                }
                Text(outcome(e.stages), style = Ui.Small, color = VegaNight.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private val STAGE = Regex("""([a-z]+(?:\.[a-z]+)?)@(\d+)ms(?:\((ok|failed)\))?""")

/** Time until Vega had decided and acted; speaking the reply takes longer but isn't waiting time. */
private fun responseMs(stages: String): Long? =
    STAGE.findAll(stages).filter { it.groupValues[1] != "spoken" }.maxOfOrNull { it.groupValues[2].toLong() }

/** "win.set@713ms(ok)" -> "Window ✓"; a spoken-only reply -> "Answered" (from the car manual when the server used it). */
private fun outcome(stages: String): String {
    val actions = STAGE.findAll(stages).filter { it.groupValues[3].isNotEmpty() }
        .map { "${ACTION_NAMES[it.groupValues[1].substringBefore('.')] ?: it.groupValues[1]} ${if (it.groupValues[3] == "ok") "✓" else "✗"}" }
        .distinct().toList()
    return when {
        actions.isNotEmpty() -> actions.joinToString(" · ")
        "rules" in stages -> "Answered instantly"
        else -> "Answered by Vega AI"
    }
}

private val ACTION_NAMES = mapOf(
    "win" to "Window", "hvac" to "Climate", "light" to "Ambient light", "media" to "Media", "nav" to "Navigation",
    "call" to "Call", "msg" to "Message", "contact" to "Contact", "app" to "App", "volume" to "Volume", "set" to "Settings",
)

@Composable
private fun Badge(text: String, color: Color) {
    Text(
        text,
        style = Ui.Small.copy(fontWeight = FontWeight.Medium),
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun SettingsCard(assistant: Assistant) {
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
private fun SettingField(label: String, initial: String, onChange: (String) -> Unit) {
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
            focusedBorderColor = VegaNight.listening,
            unfocusedBorderColor = Ui.Hairline,
            focusedLabelColor = VegaNight.listening,
            unfocusedLabelColor = VegaNight.textSecondary,
            focusedContainerColor = Ui.Field,
            unfocusedContainerColor = Ui.Field,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Segmented(label: String, options: List<String>, initial: String, onPick: (String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = Ui.Small, color = VegaNight.textSecondary)
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Ui.Field).border(1.dp, Ui.Hairline, RoundedCornerShape(50)).padding(4.dp),
        ) {
            options.forEach { option ->
                val on = option == selected
                Text(
                    option.replaceFirstChar { it.uppercase() },
                    style = Ui.Small.copy(fontWeight = FontWeight.Medium),
                    color = if (on) VegaNight.text else VegaNight.textSecondary,
                    modifier = Modifier
                        .heightIn(min = 36.dp)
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
