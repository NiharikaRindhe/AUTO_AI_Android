package com.vega.actions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import com.vega.brain.ChoiceKind
import com.vega.brain.DialogContext
import com.vega.brain.Replies
import com.vega.data.VegaSettings
import com.vega.llm.VegaLine
import java.util.Locale

class NavActions(private val context: Context, private val settings: VegaSettings) {

    fun handle(tool: VegaLine.Tool, ctx: DialogContext): ActionResult = when (tool.name) {
        "nav.to" -> tool.arg("dest")?.let { PlaceName.tidy(it) }?.let { navigate(it, it) } ?: ActionResult(false, Replies.ASK_DEST)
        "nav.saved" -> saved(tool.arg("name") ?: "home")
        "nav.nearby" -> nearby(tool.arg("what"), ctx)
        "nav.traffic" -> traffic(tool.arg("place"))
        // Picking a result in Maps needs the AccessibilityService; there is no public intent for it.
        "nav.select" -> ActionResult(false, Replies.SELECT_NOT_READY)
        "nav.stop" -> ActionResult(false, Replies.NAV_STOP_NOT_READY)
        else -> ActionResult(false, Replies.CANT_YET)
    }

    // Maps picks the first match with no sense of where the driver is: "Hadapsar railway station" alone
    // led to a stop in Kasarwadi. Adding the driver's city makes it pick the right one.
    @Suppress("DEPRECATION")
    private fun withCity(destination: String): String {
        if (destination.contains(',')) return destination
        return try {
            if (context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return destination
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } ?: return destination
            val geocoder = Geocoder(context, Locale.getDefault())
            @Suppress("DEPRECATION")
            val city = geocoder.getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.locality
            if (city.isNullOrBlank() || destination.contains(city, ignoreCase = true) || namesOtherPlace(geocoder, destination)) destination
            else "$destination, $city"
        } catch (e: Exception) {
            destination
        }
    }

    /**
     * "Nagpur" or "Nagpur junction" from Pune: the destination itself names a city or state, so adding the
     * driver's own area ("Nagpur, Hinjewadi") would send Maps to a local shop called Nagpur (19 Nov phone test).
     */
    private fun namesOtherPlace(geocoder: Geocoder, destination: String): Boolean = try {
        @Suppress("DEPRECATION")
        val a = geocoder.getFromLocationName(destination, 1)?.firstOrNull()
        listOfNotNull(a?.locality, a?.subAdminArea, a?.adminArea)
            .any { it.isNotBlank() && destination.contains(it, ignoreCase = true) }
    } catch (e: Exception) {
        false
    }

    private fun navigate(destination: String, label: String): ActionResult {
        // Maps URLs "dir" searches places (stations, malls); google.navigation:q= geocodes addresses and
        // falls back to the city for "Pune railway station".
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&dir_action=navigate&destination=" + Uri.encode(withCity(destination))),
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

    /**
     * "is there traffic near Hinjewadi road": Maps with the traffic layer at that place. No free service reports
     * traffic as words, so Vega shows it rather than guessing.
     */
    private fun traffic(place: String?): ActionResult {
        val center = place?.let { name ->
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale.getDefault()).getFromLocationName(withCity(name), 1)?.firstOrNull()
            }.getOrNull()?.let { "&center=${it.latitude},${it.longitude}&zoom=14" }
        } ?: ""
        val url = "https://www.google.com/maps/@?api=1&map_action=map&layer=traffic$center"
        context.launch(forMaps(Intent(Intent.ACTION_VIEW, Uri.parse(url))))
        return ActionResult(true, Replies.traffic(place))
    }

    private fun nearby(what: String?, ctx: DialogContext): ActionResult {
        if (what == null) return ActionResult(false, Replies.ASK_DEST)
        context.launch(forMaps(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(what)))))
        ctx.choosing = ChoiceKind.NAV
        return ActionResult(true, Replies.nearby(what), followUp = true)
    }
}
