package com.vega.actions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.vega.brain.NameMatcher
import com.vega.brain.Replies
import com.vega.llm.VegaLine

class AppActions(private val context: Context) {
    private val pm = context.packageManager

    fun handle(tool: VegaLine.Tool): ActionResult = when (tool.name) {
        "app.open" -> open(tool.arg("name"))
        "app.close" -> close(tool.arg("name"))
        else -> ActionResult(false, Replies.CANT_YET)
    }

    private fun open(name: String?): ActionResult {
        if (name == null) return ActionResult(false, Replies.ASK_APP)
        val app = find(name) ?: return ActionResult(false, Replies.appNotFound(name))
        val intent = pm.getLaunchIntentForPackage(app.packageName) ?: return ActionResult(false, Replies.appNotFound(name))
        context.launch(intent)
        return ActionResult(true, Replies.opening(app.label))
    }

    // A normal app can't close other apps. Going home is the closest we get without system rights (risk table, day 1).
    private fun close(name: String?): ActionResult {
        context.launch(homeIntent())
        return ActionResult(true, Replies.closing(name?.let { find(it)?.label ?: it } ?: "the app"))
    }

    private data class Launchable(val label: String, val packageName: String)

    // Reading every app's label takes ~4 s on an older phone, so the list is kept for a minute.
    @Volatile private var cached: List<Launchable> = emptyList()
    @Volatile private var cachedAt = 0L

    // Filled in the background at start, so the first "open spotify" is quick too.
    init { Thread({ runCatching { installedApps() } }, "vega-apps").start() }

    private fun installedApps(): List<Launchable> {
        val now = android.os.SystemClock.elapsedRealtime()
        if (cached.isNotEmpty() && now - cachedAt < 60_000) return cached
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        // The flags object is Android 13+; Android 12 test phones use the older call.
        val found = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.queryIntentActivities(launcher, 0)
        }
        cached = found.map { Launchable(it.loadLabel(pm).toString(), it.activityInfo.packageName) }.distinctBy { it.packageName }
        cachedAt = now
        return cached
    }

    private fun find(name: String): Launchable? {
        val key = name.lowercase().trim()
        val apps = installedApps()

        KNOWN[key]?.let { pkg -> apps.firstOrNull { it.packageName == pkg }?.let { return it } }
        return apps
            .map { it to NameMatcher.closeness(key, it.label) }
            .filter { it.second >= 0.8 }
            .maxByOrNull { it.second }
            ?.first
            ?: bySound(key, apps)
    }

    /**
     * The Hindi recognizer's spellings keep the consonants but change the vowels: "Ubar" (Uber), "Yutub" (YouTube).
     * Same consonants and only one such app, so it's not a guess.
     */
    private fun bySound(key: String, apps: List<Launchable>): Launchable? {
        val want = skeleton(key)
        if (want.length < 3) return null
        return apps.filter { skeleton(it.label) == want }.singleOrNull()
    }

    private fun skeleton(s: String): String {
        val letters = s.lowercase().filter { it in 'a'..'z' }
        if (letters.isEmpty()) return ""
        // Keep the first letter (Uber → u), drop later vowels and y/w/h, merge doubles.
        return (letters.first() + letters.drop(1).filterNot { it in "aeiouyhw" })
            .replace(Regex("(.)\\1+"), "$1")
    }

    private companion object {
        val KNOWN = mapOf(
            "youtube" to Packages.YOUTUBE,
            "you tube" to Packages.YOUTUBE,
            // How the Hindi recognizer's spellings come out in Roman letters.
            "yutub" to Packages.YOUTUBE,
            "yutube" to Packages.YOUTUBE,
            "yu tube" to Packages.YOUTUBE,
            "you tub" to Packages.YOUTUBE,
            "utube" to Packages.YOUTUBE,
            "spotifi" to Packages.SPOTIFY,
            "whatsap" to Packages.WHATSAPP,
            "watsapp" to Packages.WHATSAPP,
            "spotify" to Packages.SPOTIFY,
            "maps" to Packages.MAPS,
            "map" to Packages.MAPS,
            "google maps" to Packages.MAPS,
            "whatsapp" to Packages.WHATSAPP,
            "whats app" to Packages.WHATSAPP,
            "whatsapp business" to Packages.WHATSAPP_BUSINESS,
            "telegram" to Packages.TELEGRAM,
            "instagram" to Packages.INSTAGRAM,
            "insta" to Packages.INSTAGRAM,
            "messages" to Packages.MESSAGES,
            "message" to Packages.MESSAGES,
            "messaging" to Packages.MESSAGES,
            "sms" to Packages.MESSAGES,
            "text messages" to Packages.MESSAGES,
            "phone" to "com.google.android.dialer",
            "dialer" to "com.google.android.dialer",
            "contacts" to "com.google.android.contacts",
            "chrome" to "com.android.chrome",
            "settings" to "com.android.settings",
            "play store" to "com.android.vending",
            "youtube music" to "com.google.android.apps.youtube.music",
            "jiosaavn" to "com.jio.media.jiobeats",
            "gaana" to "com.gaana",
        )
    }
}
