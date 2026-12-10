package com.vega.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vega.vehicle.CarState
import com.vega.brain.Assistant
import com.vega.brain.Caption
import com.vega.brain.MessageDraft
import com.vega.brain.VegaState
import com.vega.data.TraceLog
import com.vega.service.VegaService
import com.vega.ui.theme.LocalVegaPalette
import com.vega.ui.theme.VegaBackground
import com.vega.ui.theme.VegaDay
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private enum class Page(val title: String, val icon: ImageVector) {
    DRIVE("Drive", VegaIcons.Home), CAR("My car", VegaIcons.Car), MANUAL("Manual", VegaIcons.Book),
    MESSAGES("Messages", VegaIcons.Message), CALLS("Calls", VegaIcons.Phone),
    HISTORY("Conversation", VegaIcons.History), SETTINGS("Settings", VegaIcons.Tune), MORE("More", VegaIcons.More),
}

@Composable
internal fun VegaDashboard(
    assistant: Assistant,
    permissions: List<PermissionRow>,
    onAllow: (PermissionRow) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(Page.DRIVE) }
    val focus = false
    val state by assistant.state.collectAsStateWithLifecycle()
    val caption by assistant.caption.collectAsStateWithLifecycle()
    val level by assistant.level.collectAsStateWithLifecycle()
    val car by assistant.car.state.collectAsStateWithLifecycle()
    val draft by assistant.draft.collectAsStateWithLifecycle()
    val running by VegaService.running.collectAsStateWithLifecycle()
    val turns = rememberTurns(caption)
    val palette = LocalVegaPalette.current
    // The microphone is the one permission Gem cannot work without, so only it earns a dot on the menu.
    val micRow = permissions.first()
    val attention = !micRow.granted
    BackHandler(enabled = page != Page.DRIVE) { page = Page.DRIVE }

    BoxWithConstraints(Modifier.fillMaxSize().background(VegaBackground).imePadding()) {
        val wide = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            val home = page == Page.DRIVE
            if (wide && !home) NavigationRail(page, attention) { page = it }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                DashboardHeader(running, home, wide, attention && home, { page = if (home) Page.MORE else Page.DRIVE }, if (running) onStopService else onStartService)
                if (home) {
                    HomePage(assistant, state, level, caption, draft, wide, micRow.granted) { onAllow(micRow) }
                } else AnimatedContent(
                    targetState = page,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                    modifier = Modifier.weight(1f).fillMaxWidth(), label = "page",
                ) { shown ->
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = if (wide) 28.dp else 20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Spacer(Modifier.height(2.dp))
                        when (shown) {
                            Page.DRIVE -> Unit
                            Page.CAR -> {
                                PageHeading("Your car, at a glance.", "Explore the car and adjust its simulated controls.")
                                VehiclePanel(assistant, car, true, if (wide) 320 else 250)
                                ClimateControls(assistant, car)
                                CarCard(car)
                            }
                            Page.MANUAL -> ManualPage(assistant, caption)
                            Page.MESSAGES -> MessagesPage(assistant, draft, caption)
                            Page.CALLS -> CallsPage(assistant, caption)
                            Page.HISTORY -> {
                                PageHeading("Your conversation.", "This session stays here while Gem is open.")
                                TypeCard(assistant, state)
                                if (turns.isEmpty()) EmptyCard("A fresh start", "Speak to Gem or type a question to begin.", VegaIcons.History)
                                else GlassCard { turns.forEach { Exchange(it) } }
                            }
                            Page.SETTINGS -> {
                                PageHeading("Make Gem yours.", "Your voice, your preferences, your drive.")
                                PermissionsCard(permissions, onAllow)
                                AppearanceCard(assistant)
                                SettingsCard(assistant)
                                val traces by TraceLog.entries.collectAsStateWithLifecycle()
                                ActivityCard(traces)
                            }
                            Page.MORE -> {
                                PageHeading("Your driving companion.", "Everything else, one tap away.")
                                listOf(Page.MESSAGES, Page.CALLS, Page.HISTORY, Page.SETTINGS).forEach { destination ->
                                    ActionTile(destination.title, when (destination) {
                                        Page.MESSAGES -> "Prepare a message and review before sending"
                                        Page.CALLS -> "Call a saved contact with your voice"
                                        Page.HISTORY -> "Read replies or type to Gem"
                                        else -> if (attention) "Gem needs the microphone. Tap to allow." else "Appearance, voice and permissions"
                                    }, destination.icon, badge = destination == Page.SETTINGS && attention) { page = destination }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
                if (!wide && !home) {
                    Row(
                        Modifier.fillMaxWidth().background(palette.surface).padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        listOf(Page.DRIVE, Page.CAR, Page.MANUAL, Page.MORE).forEach { destination ->
                            NavItem(destination, page == destination || destination == Page.MORE && page in listOf(Page.MESSAGES, Page.CALLS, Page.HISTORY, Page.SETTINGS), Modifier.weight(1f), badge = attention && destination == Page.MORE) { page = destination }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationRail(selected: Page, attention: Boolean, onSelect: (Page) -> Unit) {
    val p = LocalVegaPalette.current
    Column(
        Modifier.width(100.dp).fillMaxHeight().background(p.surface).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BrandMark(52.dp)
        Spacer(Modifier.height(20.dp))
        Page.entries.filter { it != Page.MORE }.forEach { page -> NavItem(page, page == selected, badge = attention && page == Page.SETTINGS) { onSelect(page) } }
    }
}

@Composable
private fun NavItem(page: Page, selected: Boolean, modifier: Modifier = Modifier, badge: Boolean = false, onClick: () -> Unit) {
    val p = LocalVegaPalette.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.semantics { this.selected = selected }.heightIn(min = Ui.Touch).fillMaxWidth().onFocusChanged { focused = it.isFocused }.clip(shape)
            .background(if (selected) p.listening.copy(alpha = .12f) else Color.Transparent)
            .border(1.dp, if (selected || focused) p.listening.copy(alpha = .7f) else Color.Transparent, shape)
            .clickable(role = Role.Tab, onClickLabel = page.title, onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            Icon(page.icon, null, Modifier.size(26.dp), tint = if (selected) p.listening else p.textSecondary)
            if (badge) AttentionDot(Modifier.align(Alignment.TopEnd).offset(4.dp, (-2).dp))
        }
        Text(page.title, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) p.text else p.textSecondary, maxLines = 1)
    }
}

@Composable
private fun DashboardHeader(running: Boolean, home: Boolean, wide: Boolean, badge: Boolean, onMenu: () -> Unit, onPower: () -> Unit) {
    val p = LocalVegaPalette.current
    var time by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { time = LocalDateTime.now(); delay(30_000) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = if (wide) 28.dp else 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(Modifier.weight(1f)) {
            Text("GEM AI", fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = 5.sp, color = p.text)
            Text(time.format(DateTimeFormatter.ofPattern("EEE, d MMM  •  HH:mm")), style = Ui.Section.copy(fontSize = 10.sp, letterSpacing = 1.sp), color = p.textSecondary)
        }
        GhostIconButton(if (home) VegaIcons.Menu else VegaIcons.Home, if (home) "Open menu" else "Back to home", onMenu, badge = badge)
        GhostIconButton(VegaIcons.Power, if (running) "Stop Gem" else "Start Gem", onPower)
    }
}

@Composable
private fun PageHeading(title: String, subtitle: String) {
    val p = LocalVegaPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = Ui.Hero.copy(fontSize = 30.sp, lineHeight = 38.sp), color = p.text, modifier = Modifier.semantics { heading() })
        Text(subtitle, style = Ui.Body, color = p.textSecondary)
    }
}

@Composable
private fun HomePage(
    assistant: Assistant, state: VegaState, level: Float, caption: Caption, draft: MessageDraft?, wide: Boolean,
    micAllowed: Boolean, onAllowMic: () -> Unit,
) {
    val p = LocalVegaPalette.current
    val wake by assistant.wakeListening.collectAsStateWithLifecycle()
    val hint = when (state) {
        VegaState.LISTENING -> "Go ahead, I'm listening."
        VegaState.THINKING -> "One moment…"
        VegaState.SPEAKING -> " "
        VegaState.CONFIRMING -> "Say “send” or “cancel”."
        VegaState.CHOOSING -> "Say “number one”, “number two”…"
        else -> when {
            !micAllowed -> "Tap the orb so Gem can hear you."
            wake -> "Say “Hey Gem”. I'll take it from here."
            else -> "Tap the orb to speak to Gem."
        }
    }
    Box(Modifier.fillMaxSize().padding(horizontal = if (wide) 28.dp else 20.dp)) {
        Column(Modifier.fillMaxSize()) {
            PageHeading("Hello, ${assistant.settings.driverName.substringBefore(' ')}.", hint)
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The orb takes all the room the words leave; the copper sphere fills about 60% of its box.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    VegaOrb(state, level, minOf(maxHeight, maxWidth, 460.dp), if (micAllowed) assistant::toggleListening else onAllowMic, caption.vega, caption.user)
                }
                // Fixed room for the words, so the orb keeps its size when a reply appears.
                Column(Modifier.height(96.dp).widthIn(max = 760.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (caption.user.isNotEmpty()) Text("“${caption.user}”", style = Ui.Small, color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (caption.vega.isNotEmpty()) Text(
                        caption.vega, style = Ui.BodyStrong.copy(fontSize = 20.sp, lineHeight = 28.sp), color = p.text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
                    )
                }
                draft?.let { Box(Modifier.widthIn(max = 720.dp)) { DraftCard(it, assistant::submitText) } }
            }
        }
    }
}

@Composable
private fun ReplyCard(caption: Caption, focus: Boolean = false) {
    val p = LocalVegaPalette.current
    GlassCard(title = if (caption.manualAnswer?.page != null) "From your car manual" else "Gem") {
        Text(caption.vega, style = Ui.BodyStrong.copy(fontSize = if (focus) 24.sp else 22.sp, lineHeight = if (focus) 34.sp else 32.sp), color = p.text,
            maxLines = if (focus) 5 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ActionTile(title: String, detail: String, icon: ImageVector, badge: Boolean = false, onClick: () -> Unit) {
    val p = LocalVegaPalette.current
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.clip(Ui.CardShape).background(p.surface)
        .border(1.dp, if (focused) p.listening else p.outline, Ui.CardShape).clickable(role = Role.Button, onClick = onClick).padding(22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, Modifier.size(30.dp), tint = p.listening)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = Ui.BodyStrong, color = p.text)
            Text(detail, style = Ui.Small, color = p.textSecondary)
        }
        if (badge) AttentionDot()
        Icon(VegaIcons.Arrow, null, tint = p.textSecondary)
    }
}

@Composable
private fun QuickTile(title: String, detail: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalVegaPalette.current
    Column(modifier.clip(Ui.CardShape).background(p.surface).border(1.dp, p.outline, Ui.CardShape).clickable(role = Role.Button, onClick = onClick).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(28.dp), tint = p.listening)
        Text(title, style = Ui.BodyStrong, color = p.text)
        Text(detail, style = Ui.Small, color = p.textSecondary)
    }
}

@Composable
private fun EmptyCard(title: String, detail: String, icon: ImageVector) {
    val p = LocalVegaPalette.current
    GlassCard {
        Icon(icon, null, Modifier.size(32.dp), tint = p.listening)
        Text(title, style = Ui.Title, color = p.text)
        Text(detail, style = Ui.Body, color = p.textSecondary)
    }
}

@Composable
private fun VehiclePanel(assistant: Assistant, car: CarState, interactive: Boolean, height: Int) {
    val p = LocalVegaPalette.current
    GlassCard(title = "My car", trailing = { StatusPill("Simulation", p.warning) }) {
        if (interactive) Text("A closer connection.", style = Ui.Title, color = p.text)
        AndroidView(
            factory = { VehicleView(it) }, modifier = Modifier.fillMaxWidth().height(height.dp),
            update = { view ->
                view.day = p == VegaDay
                view.interactive = interactive
                view.carState = car
                view.onWindowTap = { key -> setWindow(assistant, car, key) }
            },
        )
        if (interactive) {
            Text("Drag to rotate · tap a side window", style = Ui.Small, color = p.textSecondary)
            car.windows.keys.chunked(2).forEach { keys ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    keys.forEach { key ->
                        val pct = car.windows[key] ?: 0
                        PillButton("${windowName(key)} · ${if (pct == 0) "Closed" else "$pct%"}", { setWindow(assistant, car, key) }, Modifier.weight(1f), primary = false)
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (car.acOn) "Climate ${car.tempC}°" else "Climate off", style = Ui.Small, color = p.text)
                Text("${car.windows.values.count { it > 0 }} windows open", style = Ui.Small, color = p.textSecondary)
            }
        }
        Text("Generic model · controls affect the simulation only", style = Ui.Small, color = p.textSecondary)
    }
}

private fun windowName(key: String) = when (key) { "driver" -> "Driver"; "passenger" -> "Passenger"; "rear_left" -> "Rear left"; else -> "Rear right" }
private fun setWindow(assistant: Assistant, car: CarState, key: String) {
    val action = if ((car.windows[key] ?: 0) > 0) "close" else "open"
    val target = if (key == "driver") "my" else windowName(key).lowercase()
    assistant.submitText("$action $target window")
}

@Composable
private fun ClimateControls(assistant: Assistant, car: CarState) {
    val p = LocalVegaPalette.current
    GlassCard(title = "Cabin comfort", trailing = { Text("Simulated", style = Ui.Small, color = p.textSecondary) }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("${car.tempC}°", style = Ui.Hero.copy(fontSize = 44.sp), color = p.text)
                Text(if (car.acOn) "Air conditioning on" else "Air conditioning off", style = Ui.Small, color = p.textSecondary)
            }
            PillButton(if (car.acOn) "Turn off" else "Turn on", { assistant.submitText(if (car.acOn) "switch off the AC" else "switch on the AC") }, primary = !car.acOn)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Cooler", { assistant.submitText("set temperature to ${(car.tempC - 1).coerceAtLeast(16)}") }, Modifier.weight(1f), primary = false)
            PillButton("Warmer", { assistant.submitText("set temperature to ${(car.tempC + 1).coerceAtMost(30)}") }, Modifier.weight(1f), primary = false)
        }
    }
}

@Composable
private fun ManualPage(assistant: Assistant, caption: Caption) {
    val p = LocalVegaPalette.current
    PageHeading("Know your car.", "Answers from your own manual, even without internet.")
    ManualCard(assistant)
    TypeCard(assistant, assistant.state.collectAsStateWithLifecycle().value)
    if (caption.manualAnswer != null && caption.vega.isNotEmpty()) ReplyCard(caption)
    Text("WHAT CAN I HELP WITH?", style = Ui.Section, color = p.textSecondary)
    listOf("Engine will not start" to "My engine will not start", "Engine overheating" to "The engine is overheating", "Tyre pressures" to "What tyre pressure should I keep?", "Warning lights" to "What does this warning light mean?").forEach { (title, query) ->
        ActionTile(title, "Look up the Nano manual", VegaIcons.Book) { assistant.submitText(query) }
    }
}

@Composable
private fun MessagesPage(assistant: Assistant, draft: MessageDraft?, caption: Caption) {
    val p = LocalVegaPalette.current
    var to by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    PageHeading("Keep in touch.", "Prepare a message. Review it before you send.")
    if (draft != null) DraftCard(draft, assistant::submitText)
    else GlassCard(title = "New message") {
        EntryField("Contact name", to) { to = it }
        EntryField("Your message", body, singleLine = false) { body = it }
        PillButton("Prepare message", { assistant.submitText("message ${to.trim()} ${body.trim()}") }, icon = VegaIcons.Message, enabled = to.isNotBlank() && body.isNotBlank())
        Text("Gem uses your saved contacts and asks for a channel. Nothing is sent by preparing a draft.", style = Ui.Small, color = p.textSecondary)
    }
    if (caption.vega.isNotEmpty()) ReplyCard(caption)
    ActionTile("Use your voice", "Say “Message Rohan I'm running late”", VegaIcons.Mic, onClick = assistant::toggleListening)
}

@Composable
private fun CallsPage(assistant: Assistant, caption: Caption) {
    val p = LocalVegaPalette.current
    var contact by rememberSaveable { mutableStateOf("") }
    PageHeading("A familiar voice.", "Call a saved contact with a name or your voice.")
    GlassCard(title = "Make a call") {
        Icon(VegaIcons.Phone, null, Modifier.size(44.dp), tint = p.listening)
        EntryField("Contact name", contact) { contact = it }
        PillButton("Call contact", { assistant.submitText("call ${contact.trim()}") }, icon = VegaIcons.Phone, enabled = contact.isNotBlank())
        Text("Uses the phone's calling app. Calling requires permission and mobile service or a supported paired-phone setup.", style = Ui.Small, color = p.textSecondary)
    }
    if (caption.vega.isNotEmpty()) ReplyCard(caption)
    ActionTile("Hands on the wheel", "Tap and say “Call Rohan”", VegaIcons.Mic, onClick = assistant::toggleListening)
}

@Composable
private fun EntryField(label: String, value: String, singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, modifier = Modifier.fillMaxWidth().heightIn(min = Ui.Touch), singleLine = singleLine,
        minLines = if (singleLine) 1 else 3, shape = RoundedCornerShape(20.dp), textStyle = Ui.Body)
}

@Composable
private fun AppearanceCard(assistant: Assistant) {
    val s = assistant.settings
    val p = LocalVegaPalette.current
    val appearance by s.appearance.collectAsStateWithLifecycle()
    var sounds by remember { mutableStateOf(s.interfaceSounds) }
    GlassCard(title = "Look & feel") {
        Segmented("Display", listOf("night", "day", "auto"), appearance, s::setAppearance)
        Text("Automatic uses ambient light while Gem is visible; devices without a light sensor follow the system theme. Headlight data is not connected.", style = Ui.Small, color = p.textSecondary)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Assistant tones", style = Ui.BodyStrong, color = p.text)
                Text("Short cues for listening, done and errors", style = Ui.Small, color = p.textSecondary)
            }
            Switch(sounds, { sounds = it; s.interfaceSounds = it }, modifier = Modifier.size(Ui.Touch))
        }
        Text("Noto Sans · Devanagari font support included. Hindi speech and translated screens are not enabled.", style = Ui.Small, color = p.textSecondary)
    }
}
