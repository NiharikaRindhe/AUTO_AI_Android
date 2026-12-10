package com.vega.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.vega.brain.VegaState
import com.vega.ui.theme.LocalVegaPalette
import com.vega.ui.theme.VegaBackground

/**
 * One line in Settings → Permissions. An empty [permissions] list means "show over other apps",
 * which Android grants on its own settings screen rather than in a dialog.
 */
internal data class PermissionRow(
    val title: String,
    val detail: String,
    val icon: ImageVector,
    val permissions: List<String>,
    val granted: Boolean,
)

/** Settings → Permissions: every permission with its state; nothing about them is shown on the home screen. */
@Composable
internal fun PermissionsCard(rows: List<PermissionRow>, onAllow: (PermissionRow) -> Unit) {
    val p = LocalVegaPalette.current
    val missing = rows.count { !it.granted }
    GlassCard(
        title = "Permissions",
        trailing = { Text(if (missing == 0) "All set" else "$missing to review", style = Ui.Small, color = if (missing == 0) p.success else p.textSecondary) },
    ) {
        rows.forEachIndexed { i, row ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Ui.Hairline))
            PermissionLine(row) { onAllow(row) }
        }
        Text("Gem uses these only while helping you. You can change them any time.", style = Ui.Small, color = p.textSecondary)
    }
}

@Composable
private fun PermissionLine(row: PermissionRow, onAllow: () -> Unit) {
    val p = LocalVegaPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = Ui.Touch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(row.icon, null, Modifier.size(24.dp), tint = if (row.granted) p.listening else p.textSecondary)
        Column(Modifier.weight(1f)) {
            Text(row.title, style = Ui.BodyStrong, color = p.text)
            Text(row.detail, style = Ui.Small, color = p.textSecondary)
        }
        if (row.granted) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(VegaIcons.Check, null, Modifier.size(18.dp), tint = p.success)
                Text("Allowed", style = Ui.Small, color = p.success)
            }
        } else PillButton("Allow", onAllow, primary = false)
    }
}

/** Shown once, on first launch: says what Gem will ask for and why, then hands over to Android's dialogs. */
@Composable
internal fun WelcomeScreen(rows: List<PermissionRow>, onContinue: () -> Unit, onSkip: () -> Unit) {
    // "Show over other apps" is optional and opens a separate system screen, so it stays in Settings.
    val asks = rows.filter { it.permissions.isNotEmpty() }
    BoxWithConstraints(Modifier.fillMaxSize().background(VegaBackground).systemBarsPadding()) {
        val landscape = maxWidth > maxHeight
        val orbLandscape = minOf(maxHeight * 0.75f, 440.dp)
        val orbPortrait = minOf(maxWidth * 0.6f, 260.dp)
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(0.9f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    VegaOrb(VegaState.IDLE, 0f, orbLandscape, {})
                }
                Box(Modifier.weight(1.1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) { WelcomeBody(asks, onContinue, onSkip) }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                VegaOrb(VegaState.IDLE, 0f, orbPortrait, {})
                Spacer(Modifier.height(24.dp))
                WelcomeBody(asks, onContinue, onSkip)
            }
        }
    }
}

@Composable
private fun WelcomeBody(asks: List<PermissionRow>, onContinue: () -> Unit, onSkip: () -> Unit) {
    val p = LocalVegaPalette.current
    Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("WELCOME TO GEM AI", style = Ui.Section, color = p.listening)
            Text("Your hands-free co-driver.", style = Ui.Hero, color = p.text)
            Text("To help on the road, Gem will ask Android for a few permissions. You can change them later in Settings.", style = Ui.Body, color = p.textSecondary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            asks.forEach { row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(p.listening.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Icon(row.icon, null, Modifier.size(22.dp), tint = p.listening)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(row.title, style = Ui.BodyStrong, color = p.text)
                        Text(row.detail, style = Ui.Small, color = p.textSecondary)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("Continue", onContinue, Modifier.widthIn(min = 180.dp))
            PillButton("Not now", onSkip, primary = false)
        }
    }
}
