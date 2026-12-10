package com.vega.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import com.vega.ui.MainActivity

/**
 * Starts Gem AI and greets the driver when the head unit boots. Many head units don't reboot on ignition;
 * the vendor's ACC on/off broadcasts (found on day 1) should also be routed to GREET and GOODBYE.
 *
 * Android gives a microphone service started from the background (like here, at boot) only silence, so
 * "Hey Gem" never woke it on the IVI (7 Dec). With "Appear on top" allowed we may open our screen at boot
 * instead; it starts the service with a working mic and then goes back to the home screen.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            if (Settings.canDrawOverlays(context)) {
                context.startActivity(
                    Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(MainActivity.EXTRA_BOOT, true),
                )
            } else {
                context.startForegroundService(Intent(context, VegaService::class.java).setAction(VegaService.ACTION_GREET))
            }
        } catch (e: Exception) {
            Log.w("Vega", "Start at boot was blocked", e)
        }
    }
}
