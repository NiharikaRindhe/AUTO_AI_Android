package com.vega.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.vega.VegaApp
import com.vega.service.VegaService
import com.vega.ui.overlay.OrbOverlay
import com.vega.ui.theme.VegaAppTheme

/** Main screen. First launch shows a one-time welcome that asks for permissions; after that they live in Settings. */
class MainActivity : ComponentActivity() {
    private val assistant by lazy { (application as VegaApp).assistant }
    private var refresh by mutableIntStateOf(0)

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val firstTime = !assistant.settings.welcomeDone
        assistant.settings.welcomeDone = true
        refresh++
        startIfNeeded()
        if (firstTime) askOverlayOnce()
    }

    /**
     * "Appear on top" is not an Android dialog, so the welcome never asked for it and the floating orb never showed
     * on a new phone (4 Dec). Open its settings page once; after that it stays under Settings → Permissions.
     */
    private fun askOverlayOnce() {
        if (Settings.canDrawOverlays(this) || OVERLAY in assistant.settings.askedPermissions) return
        assistant.settings.askedPermissions += OVERLAY
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val tick = refresh
            val rows = remember(tick) { permissionRows() }
            // Someone who already allowed the microphone (an update from an older build) skips the welcome.
            val welcome = remember(tick) { !assistant.settings.welcomeDone && !granted(Manifest.permission.RECORD_AUDIO) }
            VegaAppTheme(assistant.settings) {
                SetupScreen(
                    assistant = assistant,
                    permissions = rows,
                    showWelcome = welcome,
                    onAllow = ::allow,
                    onWelcomeContinue = { request(permissionRows().flatMap { it.permissions }) },
                    onWelcomeSkip = { assistant.settings.welcomeDone = true; refresh++ },
                    onStartService = ::startVega,
                    onStopService = {
                        stoppedByDriver = true
                        stopService(Intent(this, VegaService::class.java))
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh++ // overlay permission is granted on a separate settings screen
        OrbOverlay.appOnScreen.value = true
        startIfNeeded()
        // Already past the welcome (installed before this fix): ask once now.
        if (assistant.settings.welcomeDone || granted(Manifest.permission.RECORD_AUDIO)) askOverlayOnce()
    }

    // Android refuses a microphone service started in the background, which includes the start at boot.
    // The wake word runs inside that service, so start it now that the app is on screen.
    private fun startIfNeeded() {
        if (stoppedByDriver) return
        val micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val boot = intent?.getBooleanExtra(EXTRA_BOOT, false) == true
        intent?.removeExtra(EXTRA_BOOT)
        if (VegaService.running.value && !(VegaService.startedInBackground && micOk)) {
            // Already running: poke it so it draws the floating orb if "Appear on top" was just turned on.
            if (Settings.canDrawOverlays(this)) startService(vegaService(null))
            return
        }
        if (!micOk) return
        // Started at boot or by Android, its mic is silent and "Hey Gem" never wakes it: start it again from here.
        if (VegaService.running.value) stopService(Intent(this, VegaService::class.java))
        startForegroundService(vegaService(if (boot) VegaService.ACTION_GREET else null))
        // Opened at boot only so the service gets a working mic: go back to the head unit's home screen.
        if (boot) window.decorView.postDelayed({ moveTaskToBack(true) }, 2000)
    }

    private fun vegaService(action: String?) =
        Intent(this, VegaService::class.java).setAction(action).putExtra(VegaService.EXTRA_FROM_APP, true)

    override fun onPause() {
        OrbOverlay.appOnScreen.value = false
        super.onPause()
    }

    private fun startVega() {
        if (!granted(Manifest.permission.RECORD_AUDIO)) {
            allow(permissionRows().first())
            return
        }
        stoppedByDriver = false
        startForegroundService(vegaService(VegaService.ACTION_GREET))
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** What Settings → Permissions lists. The microphone must stay first: the dashboard reads it as the essential one. */
    private fun permissionRows(): List<PermissionRow> {
        fun row(title: String, detail: String, icon: ImageVector, permissions: List<String>, granted: Boolean = permissions.all(::granted)) =
            PermissionRow(title, detail, icon, permissions, granted)
        return listOfNotNull(
            row("Microphone", "Hears “Hey Gem” and what you ask", VegaIcons.Mic, listOf(Manifest.permission.RECORD_AUDIO)),
            row("Contacts", "Finds people by name for calls and messages", VegaIcons.Person, listOf(Manifest.permission.READ_CONTACTS)),
            row("Phone calls", "Places and answers calls hands-free", VegaIcons.Phone, listOf(Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS)),
            row("SMS", "Sends only the messages you approve", VegaIcons.Message, listOf(Manifest.permission.SEND_SMS)),
            // Both are asked together so Android can offer "approximate"; either one is enough for weather and maps.
            row("Location", "Local weather and directions", VegaIcons.Place,
                listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)),
            // Android 12 has no notification permission; asking for it there would never be granted.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                row("Notifications", "Shows that Gem is ready in the background", VegaIcons.Bell, listOf(Manifest.permission.POST_NOTIFICATIONS))
            else null,
            row("Show over other apps", "Keeps the orb above maps and music", VegaIcons.Layers, emptyList(), Settings.canDrawOverlays(this)),
        )
    }

    /** Asks Android for a row's permissions, or opens the app's system settings once Android has stopped asking. */
    private fun allow(row: PermissionRow) {
        if (row.permissions.isEmpty()) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val asked = assistant.settings.askedPermissions
        val blocked = row.permissions.filterNot(::granted).all { it in asked && !shouldShowRequestPermissionRationale(it) }
        if (blocked) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        else request(row.permissions)
    }

    private fun request(permissions: List<String>) {
        assistant.settings.askedPermissions += permissions
        permissionRequest.launch(permissions.toTypedArray())
    }

    companion object {
        private var stoppedByDriver = false // the Power button; lasts until the app process ends
        private const val OVERLAY = "overlay" // marks "Appear on top" as asked, next to the Android permissions
        /** Opened by [com.vega.service.BootReceiver]: start the service with a working mic, greet, then step aside. */
        const val EXTRA_BOOT = "boot"
    }
}
