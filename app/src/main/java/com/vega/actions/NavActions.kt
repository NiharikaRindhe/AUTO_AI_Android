package com.vega.actions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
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
        "nav.to" -> tool.arg("dest")?.let { PlaceName.tidy(it) }?.let { navigate(it, it, tool.arg("via")?.let(PlaceName::tidy)) }
            ?: ActionResult(false, Replies.ASK_DEST)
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
            val loc = lastLocation() ?: return destination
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

    private fun lastLocation(): Location? {
        if (context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
    }

    /**
     * Maps guesses a stop given as text, worse than a destination: "Comfort Stay PG" became "Elite Living PG"
     * (3 Dec home test). When the phone finds a place with that name near the driver, the stop goes as its exact
     * position (true); otherwise as text (false), and the driver is asked to check it in Maps.
     */
    @Suppress("DEPRECATION")
    private fun stop(via: String): Pair<String, Boolean> = try {
        val here = lastLocation()
        val geocoder = Geocoder(context, Locale.getDefault())
        val found = if (here != null) {
            geocoder.getFromLocationName(via, 5, here.latitude - AREA, here.longitude - AREA, here.latitude + AREA, here.longitude + AREA)
        } else {
            geocoder.getFromLocationName(via, 5)
        }
        val exact = found?.firstOrNull { sameName(via, it.featureName, it.premises, it.getAddressLine(0)) }
        if (exact != null) String.format(Locale.US, "%.6f,%.6f", exact.latitude, exact.longitude) to true else withCity(via) to false
    } catch (e: Exception) {
        withCity(via) to false
    }

    private fun navigate(destination: String, label: String, via: String? = null): ActionResult {
        // Maps URLs "dir" searches places (stations, malls); google.navigation:q= geocodes addresses and
        // falls back to the city for "Pune railway station". A stop on the way goes in "waypoints".
        val (stopAt, exact) = via?.let(::stop) ?: (null to true)
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(
                "https://www.google.com/maps/dir/?api=1&travelmode=driving&dir_action=navigate&destination=" +
                    Uri.encode(withCity(destination)) + (stopAt?.let { "&waypoints=" + Uri.encode(it) } ?: ""),
            ),
        )
        context.launch(forMaps(intent))
        val reply = if (via == null) Replies.navigatingTo(label) else Replies.navigatingVia(label, via)
        return ActionResult(true, if (exact) reply else "$reply ${Replies.CHECK_STOP}")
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
     * traffic as words, so Gem AI shows it rather than guessing.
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

    companion object {
        private const val AREA = 0.3 // degrees around the driver (about 30 km) to look for a stop

        private val WORD = Regex("""[\p{L}\p{N}]+""")
        private val FILLER = setOf("the", "a", "an", "near", "at", "of")

        /** Every word the driver said ("Comfort Stay PG") is in the name or address the phone found. */
        fun sameName(spoken: String, vararg found: String?): Boolean {
            val want = WORD.findAll(spoken.lowercase()).map { it.value }.filter { it !in FILLER }.toList()
            val have = found.filterNotNull().flatMap { f -> WORD.findAll(f.lowercase()).map { it.value }.toList() }.toSet()
            return want.isNotEmpty() && want.all { it in have }
        }
    }
}
