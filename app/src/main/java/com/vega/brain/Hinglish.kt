package com.vega.brain

/**
 * Gem AI answers in the driver's language. Speech recognition writes Hinglish in Roman letters, and the
 * Indian English voice reads Roman Hinglish well, so replies stay in Roman letters too (no Devanagari).
 *
 * [detect] decides per turn; [translate] rewrites Gem AI's fixed English replies. Names, places, song titles
 * and message text pass through unchanged. A sentence without a Hinglish version stays in English.
 */
object Hinglish {

    // Words that are Hindi, not English. "do", "main", "band", "par", "le", "to" are left out on purpose.
    private val HINDI = setOf(
        "hai", "hain", "karo", "kardo", "kijiye", "karna", "karein", "karoon", "chalao", "bajao", "lagao", "kholo", "khol",
        "ko", "ki", "ka", "ke", "mein", "mujhe", "mera", "meri", "mere", "kya", "kitna", "kitni", "kitne", "nahi", "nahin",
        "haan", "ji", "bhai", "yaar", "chalo", "chalu", "thoda", "thodi", "zyada", "jyada", "badhao", "ghatao", "garmi", "garam",
        "thand", "thanda", "awaaz", "awaz", "gaana", "gana", "gaane", "ghar", "jana", "jaana", "hoon", "raha", "rahi", "rahe",
        "tum", "aap", "batao", "bataiye", "dhundo", "dhoondo", "dhoondho", "kahan", "kaise", "kyun", "kyon", "accha", "acha",
        "theek", "thik", "bas", "abhi", "wala", "wali", "bhejo", "pe", "tak", "aur", "liye", "sunao", "khidki", "khidkiyan",
        "darwaza", "darwaze", "namaste", "shukriya", "dhanyavaad", "dhanyawad", "bolo", "chahiye", "lag", "kam", "paas",
        "sabse", "rakho", "dikhao", "agla", "pichla", "roko", "dheema", "tez", "bacha", "hoga", "hogi", "rehne",
        "kar", "karde", "kariye", "dijiye", "diya", "dena", "chala", "laga", "rakh", "chaliye", "chalna", "dhoondh",
        "khidkiyaan", "sheesha", "thandi", "sardi", "bahut", "ghanta", "kab", "kaun", "kaunsa", "kuch", "toh",
        "aaj", "kal", "mausam", "tapmaan", "suprabhat", "baarish", "thak", "gayi", "sunao", "kahani", "chutkula", "rajdhani",
        "hote", "hue", "huye", "hokar", "hoke", "rukna", "rukiye", "ruko", "seedha", "sidha", "sirf",
    )
    private val WORD = Regex("[a-z]+")

    /** [spokeHindi]: the Hindi recognizer heard it, so one Hindi word is enough ("AC 22 degree par kar do"). */
    fun detect(text: String, spokeHindi: Boolean = false): Boolean {
        val words = WORD.findAll(text.lowercase()).map { it.value }.toList()
        if (words.isEmpty()) return false
        val hindi = words.count { it in HINDI }
        // One Hindi word in a long English sentence ("call ji-hoon") is not Hinglish.
        return hindi >= 2 || (hindi == 1 && (words.size <= 4 || spokeHindi))
    }

    private val WINDOWS = listOf(
        "all the windows" to "saari khidkiyan",
        "the front windows" to "aage ki khidkiyan",
        "the rear windows" to "peeche ki khidkiyan",
        "the rear left window" to "peeche baayi khidki",
        "the rear right window" to "peeche daayi khidki",
        "the passenger window" to "passenger ki khidki",
        "the driver window" to "driver ki khidki",
    )

    private fun windows(label: String) = WINDOWS.firstOrNull { it.first == label }?.second ?: label

    // Most specific first. Each pattern matches one whole sentence of a fixed reply from Replies.
    private val SENTENCES: List<Pair<Regex, (MatchResult) -> String>> = listOf(
        // 8 Dec: the first sentence stayed English ("That needs the internet… Car, music… sab chalega").
        r("""That needs the internet, and I'm offline right now\.""") { "Iske liye internet chahiye, aur abhi main offline hoon." },
        r("""Sorry, I couldn't hear that\.""") { "Maaf kijiye, mujhe sunai nahi diya." },
        r("""Please try again\.""") { "Phir se boliye." },
        r("""Turning the AC on\.""") { "AC chalu kar diya." },
        r("""Turning the AC off\.""") { "AC band kar diya." },
        r("""AC on at (\d+) degrees\.""") { "AC chalu kar diya, ${it.v(1)} degree par." },
        r("""Setting the AC to (\d+) degrees\.""") { "AC ${it.v(1)} degree par set kar diya." },
        r("""Fan speed (\d)\.""") { "Fan speed ${it.v(1)} kar di." },
        r("""Opening (.+?) fully\.""") { "${windows(it.v(1)).cap()} poori khol di." },
        r("""Opening (.+?) to (\d+)%\.""") { "${windows(it.v(1)).cap()} ${it.v(2)} percent khol di." },
        r("""Opening (.+?) a little\.""") { "${windows(it.v(1)).cap()} thodi khol di." },
        r("""Closing (.+?) a little\.""") { "${windows(it.v(1)).cap()} thodi band kar di." },
        r("""Closing (the .+? windows?|all the windows)\.""") { "${windows(it.v(1)).cap()} band kar di." },
        r("""Ambient light set to (\w+)\.""") { "Ambient light ${it.v(1)} kar di." },
        r("""Okay\. I won't make any further window changes\.""") { "Theek hai, khidkiyon mein aur badlaav nahi hoga." },

        r("""Fuel is at (\d+) percent, about (\d+) kilometres of range\.""") { "Petrol ${it.v(1)} percent hai, lagbhag ${it.v(2)} kilometre chal sakte hain." },
        r("""About (\d+) kilometres of range left\.""") { "Lagbhag ${it.v(1)} kilometre ki range bachi hai." },
        r("""All doors are closed\.""") { "Saare darwaze band hain." },
        r("""Open: (.+)\.""") { m ->
            val list = m.v(1).replace("the boot", "dikki").replace(Regex("""the ([a-z ]+?) door"""), "$1 ka darwaza").replace(" and ", " aur ")
            "${list.cap()} ${if (" aur " in list) "khule hain" else "khula hai"}."
        },
        r("""The AC is on at (\d+) degrees, fan (\d)\.""") { "AC ${it.v(1)} degree par chalu hai, fan ${it.v(2)} par." },
        r("""The AC is off\.""") { "AC band hai." },
        r("""Fuel is low, about (\d+) kilometres left\.""") { "Petrol kam hai, lagbhag ${it.v(1)} kilometre ka bacha hai." },
        r("""Fuel is very low, about (\d+) kilometres left\.""") { "Petrol bahut kam hai, sirf ${it.v(1)} kilometre ka bacha hai." },
        r("""Shall I find the nearest petrol pump\?""") { "Paas ka petrol pump dhoondh doon?" },
        r("""Careful, .+ open\.""") { "Dhyan dijiye, darwaza khula hai." },
        r("""You've been driving for two hours\.""") { "Aap do ghante se drive kar rahe hain." },
        r("""How about a short break\?""") { "Thoda break le lijiye?" },
        r("""I can find a place to stop\.""") { "Rukne ki jagah dhoondh doon?" },

        r("""Starting navigation to (.+), with a stop at (.+)\.""") { "${it.v(2)} hote hue ${it.v(1)} ke liye navigation shuru kar diya." },
        r("""Starting navigation to (.+)\.""") { "${it.v(1)} ke liye navigation shuru kar diya." },
        r("""Please check the stop in Maps\.""") { "Maps mein stop ek baar check kar lijiye." },
        r("""Showing (.+) near you\.""") { "Yeh rahe aapke paas ke ${it.v(1)}." },
        r("""Where would you like to go\?""") { "Kahan jaana hai?" },
        r("""Playing (.+) on (\w+)\.""") { "${it.v(2)} par ${it.v(1)} chala diya." },
        r("""Here's (.+) on (\w+)\.""") { "${it.v(2)} par ${it.v(1)} ke results." },
        r("""What would you like to play\?""") { "Kya chalaun?" },
        r("""Which one\?""") { "Kaunsa chahiye?" },
        r("""Which app\?""") { "Kaunsa app?" },

        r("""Calling (.+)\.""") { "${it.v(1)} ko call lag raha hai." },
        r("""I couldn't find (.+) in your contacts\.""") { "${it.v(1)} contacts mein nahi mila." },
        r("""I found (.+)\.""") { "Mujhe ${it.v(1).replace(" and ", " aur ")} mile." },
        r("""What should the message to (.+) say\?""") { "${it.v(1)} ko message mein kya likhna hai?" },
        r("""Should I send it\?|Send it\?""") { "Bhej doon?" },
        r("""Sending to (.+)\.""") { "${it.v(1)} ko bhej diya." },
        r("""Should I send it to (.+) on WhatsApp, SMS, Telegram or Instagram\?""") { "${it.v(1)} ko WhatsApp, SMS, Telegram ya Instagram, kahan bhejun?" },
        r("""Okay, I've cancelled the message\.""") { "Theek hai, message cancel kar diya." },
        r("""Who should I send it to\?""") { "Kisko bhejna hai?" },
        r("""Which number should I call\?""") { "Kaunsa number lagaun?" },

        r("""Opening (.+)\.""") { "${it.v(1)} khol diya." },
        r("""Okay\.""") { "Theek hai." },
        r("""Weather needs the online service, which isn't set up yet\.""") { "Abhi main mausam nahi dekh sakti." },
        r("""You're welcome!""") { "Koi baat nahi!" },
        r("""Sorry, I didn't catch that\.""") { "Maaf kijiye, samajh nahi aaya." },
        r("""Sorry, I can't do that yet\.""") { "Maaf kijiye, yeh abhi nahi ho payega." },
        r("""Sorry, I didn't understand that, and my online brain isn't reachable right now\.""") {
            "Maaf kijiye, yeh samajh nahi aaya, aur abhi online server se connect nahi ho pa raha."
        },
        r("""I can still control the car, play music, navigate, call and message\.""") {
            "Car, music, navigation, call aur message sab chalega."
        },
        r("""You can ask me to play music, navigate, call or message someone, open apps, or control the AC and windows\.""") {
            "Aap mujhse gaana chalane, navigation, call, message, apps kholne, ya AC aur khidkiyon ke liye bol sakte hain."
        },
    )

    /** Rewrites each fixed English sentence; anything else is kept as it is. */
    fun translate(reply: String): String {
        if (reply.isBlank()) return reply
        return split(reply).joinToString(" ") { sentence ->
            SENTENCES.firstNotNullOfOrNull { (regex, build) -> regex.matchEntire(sentence)?.let(build) } ?: sentence
        }
    }

    // Splits after ". ", "? " and "! ", but keeps a draft ("Message to Rohan: I'm late. Should I send it?") readable.
    private val BOUNDARY = Regex("""(?<=[.?!])\s+""")
    private fun split(text: String) = text.trim().split(BOUNDARY).filter { it.isNotBlank() }

    private fun r(pattern: String, build: (MatchResult) -> String) = Regex(pattern) to build
    private fun MatchResult.v(i: Int) = groupValues[i]
    private fun String.cap() = replaceFirstChar { it.uppercase() }
}
