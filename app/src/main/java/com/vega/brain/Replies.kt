package com.vega.brain

/** Spoken and toast text (design rule 5: confirmations come from templates, never the model). */
object Replies {
    const val DIDNT_CATCH = "Sorry, I didn't catch that."
    const val SPEECH_STUCK = "Sorry, I couldn't hear that. Please try again."
    const val CANT_YET = "Sorry, I can't do that yet."
    const val NO_INTERNET = "That needs the internet, and I'm offline right now. I can still control the car, play music, navigate, call and message."
    // The rules didn't understand and the server can't be reached. The internet may be fine (4 Dec: the Hindi reply
    // said "internet nahi mil raha" while the phone was online and only the PC server was missing).
    const val ONLINE_UNAVAILABLE = "Sorry, I didn't understand that, and my online brain isn't reachable right now. I can still control the car, play music, navigate, call and message."
    const val MISSING_PERMISSION = "I need a permission for that. You can allow it in Gem's Settings."
    const val APP_MISSING = "That app isn't installed."
    const val MIC_PERMISSION = "Gem needs microphone permission."
    const val HELP = "You can ask me to play music, navigate, call or message someone, open apps, or control the AC and windows."
    const val WEATHER_LATER = "Weather needs the online service, which isn't set up yet."
    const val SELECT_NOT_READY = "Please tap the one you want. Choosing by number is coming soon."
    const val MEDIA_INFO_NOT_READY = "I can't see what's playing yet."
    const val NAV_STOP_NOT_READY = "I can't stop navigation yet. Please tap the X in Maps."
    const val NOTHING_TO_CHOOSE = "There's nothing to choose from right now."
    const val NO_DRAFT = "There's no message open."
    const val DRAFT_CANCELLED = "Okay, I've cancelled the message."
    const val ASK_EDIT = "What should I add or change?"
    const val ASK_RECIPIENT = "Who should I send it to?"
    const val ASK_NUMBER = "Which number should I call?"
    const val ASK_DEST = "Where would you like to go?"
    const val ASK_WHAT_TO_PLAY = "What would you like to play?"
    const val ASK_APP = "Which app?"
    const val READ_MESSAGES_LATER = "Reading your messages is coming soon."
    const val NEED_WRITE_SETTINGS = "Please allow Gem to change system settings, then ask again."

    fun greeting(name: String, hour: Int) = when (hour) {
        in 4..11 -> "Good morning, $name!"
        in 12..16 -> "Good afternoon, $name!"
        else -> "Good evening, $name!"
    }

    fun goodbye(name: String) = "Bye $name, have a great day!"

    // Apps and system
    fun opening(label: String) = "Opening $label."
    fun closing(label: String) = "Closing $label."
    fun appNotFound(name: String) = "I couldn't find an app called $name."
    fun openingSettings(label: String) = "Opening $label settings."
    fun volume(pct: Int) = "Volume $pct%"
    fun brightness(pct: Int) = "Brightness $pct%"

    // Media
    fun mediaResults(query: String, app: String) = "Here's $query on $app. Which one?"
    fun playingOn(query: String, app: String) = "Playing $query on $app."
    fun mediaToast(action: String) = when (action) {
        "pause" -> "Paused"
        "play", "resume" -> "Playing"
        "next" -> "Next"
        "prev", "previous" -> "Previous"
        else -> "Done"
    }

    // Navigation
    fun navigatingTo(dest: String) = "Starting navigation to $dest."
    fun navigatingVia(dest: String, via: String) = "Starting navigation to $dest, with a stop at $via."
    // Maps picked the stop from its name alone; it may be a different place with a similar name.
    const val CHECK_STOP = "Please check the stop in Maps."
    fun placeNotSaved(name: String) = "Your $name address isn't saved yet. Add it in the Gem AI app."
    fun nearby(what: String) = "Showing $what near you. Which one?"
    fun traffic(place: String?) =
        if (place == null) "Here's the traffic around you on Maps. Red means slow." else "Here's the traffic near $place on Maps. Red means slow."

    // Calls and contacts
    fun calling(name: String) = "Calling $name."
    fun contactNotFound(name: String) = "I couldn't find $name in your contacts."
    fun whichContact(names: List<String>) = "I found ${spokenList(names)}. Which one?"
    fun noSuchOption(count: Int) = "Please say a number from 1 to $count."

    // Messages
    fun askBody(name: String) = "What should the message to $name say?"
    fun draftReady(name: String, body: String, app: String? = null) =
        "${app?.let { "$it message" } ?: "Message"} to $name: ${body.trimEnd('.', '!', '?')}. Should I send it?"
    fun draftUpdated(body: String) = "Now it says: ${body.trimEnd('.', '!', '?')}. Send it?"
    fun readDraft(name: String, body: String) = "Your message to $name says: ${body.trimEnd('.', '!', '?')}."
    fun sending(name: String) = "Sending to $name."
    fun whatsappReady(name: String) = "I've opened WhatsApp with your message to $name. Please tap send."
    /** Telegram and Instagram can't be pointed at a chat, so the user picks the person. */
    fun shareReady(app: String, name: String) = "I've opened $app with your message. Choose $name and tap send."
    fun appMissing(app: String) = "$app isn't installed on this device."
    fun askChannel(name: String) = "Should I send it to $name on WhatsApp, SMS, Telegram or Instagram?"
    fun privacy(mode: PrivacyMode) = when (mode) {
        PrivacyMode.ON -> "Privacy is on. I'll only say who messaged."
        PrivacyMode.OFF -> "Privacy is off. I'll read messages aloud."
        PrivacyMode.ASK -> "Okay, I'll ask before reading messages."
    }

    // Car (simulated)
    fun window(pos: String, pct: Int) = when {
        pct <= 0 -> "Closing ${windowLabel(pos)}."
        pct >= 100 -> "Opening ${windowLabel(pos)} fully."
        else -> "Opening ${windowLabel(pos)} to $pct%."
    }
    fun windowNudged(pos: String, opening: Boolean) = if (opening) "Opening ${windowLabel(pos)} a little." else "Closing ${windowLabel(pos)} a little."
    fun acPower(on: Boolean) = if (on) "Turning the AC on." else "Turning the AC off."
    fun acTemp(temp: Int, turnedOn: Boolean) = if (turnedOn) "AC on at $temp degrees." else "Setting the AC to $temp degrees."
    fun fan(level: Int) = "Fan speed $level."
    fun ambient(color: String) = "Ambient light set to $color."
    fun notSupported(feature: com.vega.vehicle.Feature) = when (feature) {
        com.vega.vehicle.Feature.WINDOWS -> "I can't control the windows in this car."
        com.vega.vehicle.Feature.CLIMATE -> "I can't control the climate in this car."
        com.vega.vehicle.Feature.AMBIENT -> "This car doesn't have ambient lights I can change."
        else -> "This car doesn't share that with me."
    }
    fun doorsOpen(doors: Set<String>) = "Open: " + spokenList(doors.map { if (it == "boot") "the boot" else "the ${it.replace('_', ' ')} door" }) + "."

    private fun windowLabel(pos: String) = when (pos) {
        "all" -> "all the windows"
        "front" -> "the front windows"
        "rear" -> "the rear windows"
        "rear_left" -> "the rear left window"
        "rear_right" -> "the rear right window"
        "passenger" -> "the passenger window"
        else -> "the driver window"
    }

    private fun spokenList(items: List<String>) = when (items.size) {
        0 -> ""
        1 -> items[0]
        else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
    }
}
