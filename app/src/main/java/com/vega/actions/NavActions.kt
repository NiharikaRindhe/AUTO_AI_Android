package com.vega.actions

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.vega.brain.ChoiceKind
import com.vega.brain.DialogContext
import com.vega.brain.Replies
import com.vega.data.VegaSettings
import com.vega.llm.VegaLine

class NavActions(private val context: Context, private val settings: VegaSettings) {

    fun handle(tool: VegaLine.Tool, ctx: DialogContext): ActionResult = when (tool.name) {
        "nav.to" -> tool.arg("dest")?.let { PlaceName.tidy(it) }?.let { navigate(it, it) } ?: ActionResult(false, Replies.ASK_DEST)
        "nav.saved" -> saved(tool.arg("name") ?: "home")
        "nav.nearby" -> nearby(tool.arg("what"), ctx)
        // Picking a result in Maps needs the AccessibilityService; there is no public intent for it.
        "nav.select" -> ActionResult(false, Replies.SELECT_NOT_READY)
        "nav.stop" -> ActionResult(false, Replies.NAV_STOP_NOT_READY)
        else -> ActionResult(false, Replies.CANT_YET)
    }

    private fun navigate(destination: String, label: String): ActionResult {
        // Maps URLs "dir" searches places (stations, malls); google.navigation:q= geocodes addresses and
        // falls back to the city for "Pune railway station".
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&dir_action=navigate&destination=" + Uri.encode(destination)),
        )
        context.launch(forMaps(intent))
        return ActionResult(true, Replies.navigatingTo(label))
    }

    // Maps ignores a new destination while it is already navigating, so start it afresh each time.
    private fun forMaps(intent: Intent): Intent {
        if (context.isInstalled(Packages.MAPS)) intent.setPackage(Packages.MAPS)
        return intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    private fun saved(name: String): ActionResult {
        val (address, label) = when (name) {
            "office", "work" -> settings.officeAddress to "the office"
            else -> settings.homeAddress to "home"
        }
        return if (address.isBlank()) ActionResult(false, Replies.placeNotSaved(if (label == "home") "home" else "office"))
        else navigate(address, label)
    }

    private fun nearby(what: String?, ctx: DialogContext): ActionResult {
        if (what == null) return ActionResult(false, Replies.ASK_DEST)
        context.launch(forMaps(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(what)))))
        ctx.choosing = ChoiceKind.NAV
        return ActionResult(true, Replies.nearby(what), followUp = true)
    }
}
