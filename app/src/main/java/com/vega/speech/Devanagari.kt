package com.vega.speech

/**
 * Hindi in two scripts.
 *
 * [toRoman]: the Hindi recognizer (hi-IN) writes Devanagari, even for English words ("एसी ऑन कर दो"), but
 * Gem AI's rules match Roman Hinglish ("ac on kar do"). Common words come from a word list spelled the way
 * the rules expect; anything else (names, places) is transliterated by sound.
 *
 * [forSpeech]: Gem AI's Hinglish replies are written in Roman letters for the screen. The Hindi voice reads
 * Devanagari properly, so the Hindi words are swapped back for speaking; English words stay as they are.
 */
object Devanagari {

    private val RUN = Regex("[\\u0900-\\u097F]+")
    private val HAS = Regex("[\\u0900-\\u097F]")
    private val APOSTROPHE = Regex("(?<=[\\u0900-\\u097F])['’](?=[\\u0900-\\u097F])")

    fun has(text: String) = HAS.containsMatchIn(text)

    fun toRoman(text: String): String {
        if (!has(text)) return text
        // "टुडे'ज़" (today's): an apostrophe inside a Devanagari word would split it in two.
        return RUN.replace(text.replace(APOSTROPHE, "")) { m -> word(m.value) }
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun word(w: String): String {
        if (w == "।" || w == "॥") return "."
        // Words spelled by sound are mostly names and places: "Rohan", "Hadapsar".
        return WORDS[key(w)] ?: sound(w).replaceFirstChar { it.uppercase() }
    }

    // Nukta and chandrabindu vary between recognizers, so lookups ignore them.
    private fun key(w: String) = buildString {
        for (c in w) when (c) {
            '़', '‌', '‍' -> Unit
            'ँ' -> append('ं')
            in NUKTA_BASE -> append(NUKTA_BASE[c])
            else -> append(c)
        }
    }

    private class Unit_(val cons: String, var vowel: String, var inherent: Boolean, var nasal: Boolean = false)

    /** Letter-by-letter, with the usual Hindi rule for dropping the silent "a" (राम → ram, करना → karna). */
    private fun sound(w: String): String {
        val units = mutableListOf<Unit_>()
        val out = StringBuilder()
        fun flush() {
            if (units.isEmpty()) return
            if (units.size > 1 && units.last().inherent && !units.last().nasal) units.last().vowel = ""
            for (i in units.size - 2 downTo 1) {
                val u = units[i]
                if (u.inherent && !u.nasal && u.cons.isNotEmpty() &&
                    units[i + 1].cons.isNotEmpty() && units[i + 1].vowel.isNotEmpty() && units[i - 1].vowel.isNotEmpty()
                ) u.vowel = ""
            }
            units.forEach { out.append(it.cons).append(it.vowel).append(if (it.nasal) "n" else "") }
            units.clear()
        }
        for (c in w) {
            val last = units.lastOrNull()
            when {
                c in DIGITS -> { flush(); out.append('0' + (c - '०')) }
                c in CONSONANTS -> units += Unit_(CONSONANTS.getValue(c), "a", inherent = true)
                c in NUKTA_FORMS -> units += Unit_(NUKTA_FORMS.getValue(c), "a", inherent = true)
                c == '़' -> last?.let { u -> NUKTA_OF[u.cons]?.let { units[units.lastIndex] = Unit_(it, u.vowel, u.inherent) } }
                c in MATRAS -> last?.apply { vowel = MATRAS.getValue(c); inherent = false }
                c == '्' -> last?.apply { vowel = ""; inherent = false }
                c == 'ं' || c == 'ँ' -> last?.nasal = true
                c == 'ः' -> last?.apply { vowel += "h"; inherent = false }
                c in VOWELS -> units += Unit_("", VOWELS.getValue(c), inherent = false)
                c == 'ॐ' -> units += Unit_("", "om", inherent = false)
                else -> Unit
            }
        }
        flush()
        return out.toString()
    }

    /** Roman Hinglish → Devanagari for the Hindi voice. Only sentences that are Hinglish are touched. */
    fun forSpeech(text: String, isHinglish: (String) -> Boolean): String =
        text.split(SENTENCE).joinToString(" ") { sentence ->
            if (!isHinglish(sentence)) sentence
            else ROMAN_WORD.replace(sentence) { m -> SPEAK[m.value.lowercase()] ?: m.value }
        }

    private val SENTENCE = Regex("""(?<=[.?!])\s+""")
    private val ROMAN_WORD = Regex("[A-Za-z]+")

    private val DIGITS = '०'..'९'

    private val VOWELS = mapOf(
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ऋ' to "ri",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऍ' to "e",
    )
    private val MATRAS = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e",
    )
    private val CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "n",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
    )
    // Precomposed nukta letters.
    private val NUKTA_FORMS = mapOf(
        'क़' to "k", 'ख़' to "kh", 'ग़' to "g", 'ज़' to "z", 'ड़' to "d", 'ढ़' to "dh", 'फ़' to "f", 'य़' to "y",
    )
    private val NUKTA_BASE = mapOf(
        'क़' to 'क', 'ख़' to 'ख', 'ग़' to 'ग', 'ज़' to 'ज',
        'ड़' to 'ड', 'ढ़' to 'ढ', 'फ़' to 'फ', 'य़' to 'य',
    )
    private val NUKTA_OF = mapOf("j" to "z", "f" to "f", "k" to "k", "g" to "g", "d" to "d", "dh" to "dh", "kh" to "kh")

    // Devanagari spelling → the Roman spelling the rules use. Keys are written as recognizers usually spell them;
    // lookups ignore nukta and chandrabindu.
    private val WORDS: Map<String, String> = listOf(
        // Hindi
        "है" to "hai", "हैं" to "hain", "हो" to "ho", "था" to "tha", "थी" to "thi", "थे" to "the",
        "करो" to "karo", "करें" to "karein", "करिए" to "kariye", "करिये" to "kariye", "कीजिए" to "kijiye", "कीजिये" to "kijiye",
        "कर" to "kar", "करदो" to "kardo", "करना" to "karna", "करके" to "karke", "करूं" to "karoon", "करूँ" to "karoon",
        "दो" to "do", "दीजिए" to "dijiye", "दीजिये" to "dijiye", "दे" to "de", "देना" to "dena", "दिया" to "diya", "दी" to "di",
        "को" to "ko", "की" to "ki", "का" to "ka", "के" to "ke", "में" to "mein", "मे" to "mein", "से" to "se", "पे" to "pe",
        "पर" to "par", "तक" to "tak", "बाय" to "bye","साइड" to "side", "साईड" to "side", "खोलिए" to "kholiye", "खोलिये" to "kholiye", "ओनली" to "only", "नॉट" to "not", "डोंट" to "don't", "डोन्ट" to "don't", "पुट" to "put",
        "आफ्टर" to "after", "एवरी" to "every", "लोकेशन" to "location", "हिंजेवाड़ी" to "Hinjewadi", "हिंजवडी" to "Hinjewadi", "टुवर्ड्स" to "towards", "टुवार्ड्स" to "towards", "टूवर्ड्स" to "towards", "टुवर्ड" to "toward", "टोवर्ड्स" to "towards", "जंक्शन" to "junction", "जंकशन" to "junction", "और" to "aur", "एंड" to "and", "एन्ड" to "and", "ऐंड" to "and", "ऐन्ड" to "and", "अँड" to "and", "लिए" to "liye", "लिये" to "liye", "कि" to "ki", "या" to "ya",
        "मुझे" to "mujhe", "मेरा" to "mera", "मेरी" to "meri", "मेरे" to "mere", "मैं" to "main", "हम" to "hum",
        "आप" to "aap", "आपका" to "aapka", "तुम" to "tum", "तुम्हारा" to "tumhara",
        "क्या" to "kya", "कितना" to "kitna", "कितनी" to "kitni", "कितने" to "kitne", "कौन" to "kaun", "कौनसा" to "kaunsa",
        "कहां" to "kahan", "कहाँ" to "kahan", "कैसे" to "kaise", "कैसी" to "kaisi", "कैसा" to "kaisa", "क्यों" to "kyun", "कब" to "kab",
        "नहीं" to "nahi", "नही" to "nahi", "हां" to "haan", "हाँ" to "haan", "हा" to "haan", "जी" to "ji", "मत" to "mat",
        "भाई" to "bhai", "यार" to "yaar", "अच्छा" to "accha", "ठीक" to "theek", "बस" to "bas", "अभी" to "abhi",
        "चलो" to "chalo", "चलाओ" to "chalao", "चला" to "chala", "चालू" to "chalu", "चलिए" to "chaliye", "चलिये" to "chaliye",
        "चलाइए" to "chalaiye", "चलाइये" to "chalaiye", "चलाईए" to "chalaiye", "चलाएं" to "chalayen", "चलाए" to "chalaye",
        "बजाइए" to "bajaiye", "बजाइये" to "bajaiye", "सुनाइए" to "sunaiye", "लगाइए" to "lagaiye",
        "चलना" to "chalna", "चलें" to "chalein", "ले" to "le", "जाना" to "jaana", "जाओ" to "jao",
        "थोड़ा" to "thoda", "थोड़ी" to "thodi", "थोडा" to "thoda", "थोडी" to "thodi", "सा" to "sa", "सी" to "si",
        "ज्यादा" to "zyada", "जादा" to "zyada", "बहुत" to "bahut", "कम" to "kam",
        "बढ़ाओ" to "badhao", "बढ़ा" to "badha", "बढ़ाइए" to "badhaiye", "घटाओ" to "ghatao", "घटा" to "ghata",
        "गर्मी" to "garmi", "गरमी" to "garmi", "गरम" to "garam", "गर्म" to "garam",
        "ठंड" to "thand", "ठंडा" to "thanda", "ठंडी" to "thandi", "ठण्ड" to "thand", "सर्दी" to "sardi", "ठंडक" to "thandak",
        "लग" to "lag", "रही" to "rahi", "रहा" to "raha", "रहे" to "rahe", "लगा" to "laga", "लगाओ" to "lagao",
        "आवाज" to "awaaz", "आवाज़" to "awaaz", "गाना" to "gaana", "गाने" to "gaane", "बजाओ" to "bajao", "सुनाओ" to "sunao",
        "खोलो" to "kholo", "खोल" to "khol", "बंद" to "band", "बन्द" to "band", "खुला" to "khula", "खुली" to "khuli",
        "खिड़की" to "khidki", "खिड़कियां" to "khidkiyan", "खिड़कियाँ" to "khidkiyan", "खिडकी" to "khidki", "शीशा" to "sheesha", "शीशे" to "sheeshe",
        "दरवाजा" to "darwaza", "दरवाजे" to "darwaze", "दरवाज़ा" to "darwaza", "दरवाज़े" to "darwaze",
        "आगे" to "aage", "पीछे" to "peeche", "सारी" to "saari", "सारे" to "saare", "सब" to "sab", "सभी" to "sabhi",
        "आधा" to "aadha", "आधी" to "aadhi", "पूरी" to "poori", "पूरा" to "poora", "नीचे" to "neeche", "ऊपर" to "upar",
        "घर" to "ghar", "दफ्तर" to "daftar", "पास" to "paas", "नजदीक" to "nazdeek", "सबसे" to "sabse", "वाला" to "wala",
        "वाली" to "wali", "वाले" to "wale", "रास्ता" to "rasta",
        "ढूंढो" to "dhundo", "ढूँढो" to "dhundo", "ढूंढ" to "dhoondh", "ढूंढिए" to "dhoondhiye", "बताओ" to "batao",
        "बताइए" to "bataiye", "बताइये" to "bataiye", "बता" to "bata", "दिखाओ" to "dikhao", "दिखा" to "dikha",
        "भेजो" to "bhejo", "भेज" to "bhej", "बोलो" to "bolo", "बोल" to "bol", "चाहिए" to "chahiye", "चाहिये" to "chahiye",
        "रखो" to "rakho", "रख" to "rakh", "अगला" to "agla", "पिछला" to "pichla", "रोको" to "roko", "रोक" to "rok", "रुको" to "ruko",
        "धीमा" to "dheema", "धीमी" to "dheemi", "तेज" to "tez", "तेज़" to "tez", "मिलाओ" to "milao", "मिला" to "mila",
        "नमस्ते" to "namaste", "नमस्कार" to "namaste", "शुक्रिया" to "shukriya", "धन्यवाद" to "dhanyavaad",
        "कुछ" to "kuch", "रहने" to "rehne", "छोड़ो" to "chhodo", "छोडो" to "chhodo", "नाम" to "naam", "हाल" to "haal",
        "सकती" to "sakti", "सकते" to "sakte", "सकता" to "sakta", "बत्ती" to "batti", "टंकी" to "tanki", "तेल" to "tel",
        "बचा" to "bacha", "बची" to "bachi", "चलेगी" to "chalegi", "प्रतिशत" to "percent",
        "आज" to "aaj", "कल" to "kal", "तापमान" to "tapmaan", "मौसम" to "mausam", "बारिश" to "baarish", "धूप" to "dhoop",
        "सुप्रभात" to "suprabhat", "शुभ" to "shubh", "रात्रि" to "ratri", "एक" to "ek", "दो" to "do", "तीन" to "teen",
        "थक" to "thak", "गई" to "gayi", "गयी" to "gayi", "गया" to "gaya", "हूं" to "hoon", "हूँ" to "hoon", "भी" to "bhi",
        "तो" to "toh", "अब" to "ab", "बात" to "baat", "समय" to "samay", "टाइम" to "time", "भारत" to "bharat",
        "राजधानी" to "rajdhani", "मैंने" to "maine", "आपको" to "aapko", "आपने" to "aapne", "अपना" to "apna", "बढ़िया" to "badhiya",
        "मजा" to "maza", "मज़ा" to "maza", "चुटकुला" to "chutkula", "कहानी" to "kahani", "नींद" to "neend",
        "भूख" to "bhook", "खाना" to "khana", "चाय" to "chai", "पानी" to "paani", "दिन" to "din", "रात" to "raat",
        "सुबह" to "subah", "शाम" to "shaam", "क्यूं" to "kyun", "किधर" to "kidhar", "इधर" to "idhar", "उधर" to "udhar",
        // English the Hindi recognizer writes in Devanagari
        "वेदर" to "weather", "टुडे" to "today", "टुडेज" to "today's", "टुमारो" to "tomorrow", "टेल" to "tell", "मी" to "me",
        "जोक" to "joke", "न्यूज" to "news", "ट्रैफिक" to "traffic", "मॉर्निंग" to "morning", "इवनिंग" to "evening",
        "फाइन" to "fine", "नाइस" to "nice", "ग्रेट" to "great", "वेलकम" to "welcome", "हेल्प" to "help", "कैन" to "can",
        "डू" to "do", "आर" to "are", "माय" to "my", "योर" to "your", "नेम" to "name", "विद" to "with", "फॉर" to "for",
        // English words the Hindi recognizer writes in Devanagari
        "एसी" to "ac", "ऑन" to "on", "ओन" to "on", "ऑफ" to "off", "ओपन" to "open", "क्लोज" to "close",
        "विंडो" to "window", "विंडोज" to "windows", "टेंपरेचर" to "temperature", "टेम्परेचर" to "temperature", "टेंप" to "temp",
        "फैन" to "fan", "स्पीड" to "speed", "डिग्री" to "degree", "परसेंट" to "percent", "पर्सेंट" to "percent",
        "ड्राइवर" to "driver", "पैसेंजर" to "passenger", "सेट" to "set", "ऑफिस" to "office", "होम" to "home",
        "म्यूजिक" to "music", "सॉन्ग" to "song", "सॉंग" to "song", "प्ले" to "play", "पॉज" to "pause", "नेक्स्ट" to "next",
        "स्टॉप" to "stop", "वॉल्यूम" to "volume", "म्यूट" to "mute", "कॉल" to "call", "फोन" to "phone",
        "मैसेज" to "message", "मेसेज" to "message", "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp", "वॉट्सऐप" to "whatsapp",
        "टेलीग्राम" to "telegram", "इंस्टाग्राम" to "instagram", "इंस्टा" to "insta", "एसएमएस" to "sms",
        "नेविगेट" to "navigate", "नेविगेशन" to "navigation", "पेट्रोल" to "petrol", "पंप" to "pump", "फ्यूल" to "fuel",
        "डोर" to "door", "डोर्स" to "doors", "रेंज" to "range", "स्टेशन" to "station", "रेलवे" to "railway",
        "एयरपोर्ट" to "airport", "होटल" to "hotel", "रेस्टोरेंट" to "restaurant", "हॉस्पिटल" to "hospital", "अस्पताल" to "hospital",
        "पार्किंग" to "parking", "यूट्यूब" to "youtube", "स्पॉटिफाई" to "spotify", "स्पोटिफाई" to "spotify",
        "गूगल" to "google", "मैप्स" to "maps", "मैप" to "map", "ऐप" to "app", "एप" to "app", "ओके" to "okay",
        "थैंक" to "thank", "थैंक्स" to "thanks", "यू" to "you", "प्लीज" to "please", "टर्न" to "turn", "द" to "the", "टू" to "to",
        "ऑल" to "all", "व्हाट" to "what", "इज" to "is", "हाउ" to "how", "मच" to "much", "लेफ्ट" to "left", "राइट" to "right",
        "फ्रंट" to "front", "रियर" to "rear", "लाइट" to "light", "स्टेटस" to "status", "ब्रेक" to "break", "कार" to "car",
        "हेलो" to "hello", "हेल्लो" to "hello", "हाय" to "hi", "गुड" to "good", "मॉर्निंग" to "morning", "नाइट" to "night",
        "कैंसल" to "cancel", "सेंड" to "send", "इट" to "it", "येस" to "yes", "नो" to "no", "अप" to "up", "डाउन" to "down",
        "बिट" to "bit", "लिटिल" to "little", "मोर" to "more", "फुल" to "full", "सॉरी" to "sorry", "स्टार्ट" to "start",
        "नियरेस्ट" to "nearest", "नियरबाय" to "nearby", "गैस" to "gas", "चार्जिंग" to "charging", "कॉफी" to "coffee",
        "कूल" to "cool", "फाइंड" to "find", "नेअरबी" to "nearby", "नियरबी" to "nearby", "नियरबाय" to "nearby",
        "यूटुब" to "youtube", "यूट्यूब" to "youtube", "यूटूब" to "youtube", "गैस" to "gas", "वेगा" to "vega", "ड्राइव" to "drive", "ब्लूटूथ" to "bluetooth", "रेडियो" to "radio",
    ).associate { (dev, roman) -> key(dev) to roman }

    // Roman Hinglish → Devanagari, for speaking Gem AI's replies. English words are left for the voice to read in English.
    private val SPEAK: Map<String, String> = mapOf(
        "hai" to "है", "hain" to "हैं", "ho" to "हो", "hoga" to "होगा", "hoon" to "हूँ", "kar" to "कर", "diya" to "दिया",
        "di" to "दी", "do" to "दो", "doon" to "दूँ", "par" to "पर", "pe" to "पे", "ki" to "की", "ka" to "का", "ke" to "के",
        "ko" to "को", "mein" to "में", "se" to "से", "aur" to "और", "ya" to "या", "liye" to "लिए", "le" to "ले",
        "chalu" to "चालू", "band" to "बंद", "khol" to "खोल", "poori" to "पूरी", "thodi" to "थोड़ी", "thoda" to "थोड़ा",
        "khidki" to "खिड़की", "khidkiyan" to "खिड़कियाँ", "khidkiyon" to "खिड़कियों", "saari" to "सारी", "saare" to "सारे",
        "aage" to "आगे", "peeche" to "पीछे", "baayi" to "बाईं", "daayi" to "दाईं", "badlaav" to "बदलाव", "nahi" to "नहीं",
        "theek" to "ठीक", "lagbhag" to "लगभग", "chal" to "चल", "sakte" to "सकते", "bachi" to "बची", "bacha" to "बचा",
        "darwaze" to "दरवाज़े", "darwaza" to "दरवाज़ा", "dikki" to "डिक्की", "khule" to "खुले", "khula" to "खुला",
        "kam" to "कम", "bahut" to "बहुत", "sirf" to "सिर्फ़", "paas" to "पास", "dhoondh" to "ढूँढ", "dhyan" to "ध्यान",
        "dijiye" to "दीजिए", "aap" to "आप", "aapke" to "आपके", "aapki" to "आपकी", "ghante" to "घंटे", "rahe" to "रहे",
        "raha" to "रहा", "rahi" to "रही", "lijiye" to "लीजिए", "rukne" to "रुकने", "jagah" to "जगह", "shuru" to "शुरू",
        "yeh" to "यह", "rahe" to "रहे", "kahan" to "कहाँ", "jaana" to "जाना", "kya" to "क्या", "chalaun" to "चलाऊँ",
        "kaunsa" to "कौनसा", "chahiye" to "चाहिए", "lag" to "लग", "mila" to "मिला", "mile" to "मिले", "mujhe" to "मुझे",
        "likhna" to "लिखना", "bhej" to "भेज", "bhejun" to "भेजूँ", "kisko" to "किसको", "bhejna" to "भेजना",
        "lagaun" to "लगाऊँ", "koi" to "कोई", "baat" to "बात", "maaf" to "माफ़", "kijiye" to "कीजिए", "samajh" to "समझ",
        "aaya" to "आया", "abhi" to "अभी", "payega" to "पाएगा", "mil" to "मिल", "lekin" to "लेकिन", "sab" to "सब",
        "chalega" to "चलेगा", "mujhse" to "मुझसे", "gaana" to "गाना", "chalane" to "चलाने", "kholne" to "खोलने",
        "main" to "मैं", "badhiya" to "बढ़िया", "bataiye" to "बताइए", "chalein" to "चलें", "driving" to "ड्राइविंग",
        "degree" to "डिग्री", "percent" to "परसेंट", "kilometre" to "किलोमीटर", "petrol" to "पेट्रोल", "range" to "रेंज",
        "navigation" to "नेविगेशन", "fan" to "फ़ैन", "speed" to "स्पीड", "kahin" to "कहीं", "accha" to "अच्छा",
        "haan" to "हाँ", "ji" to "जी", "kaise" to "कैसे", "aapka" to "आपका", "swagat" to "स्वागत", "namaste" to "नमस्ते",
        "shukriya" to "शुक्रिया", "zaroor" to "ज़रूर", "bilkul" to "बिल्कुल", "chalo" to "चलो", "tak" to "तक",
        "kuch" to "कुछ", "aur" to "और", "batao" to "बताओ", "sakti" to "सकती", "hoon" to "हूँ", "ab" to "अब",
        "pehle" to "पहले", "baad" to "बाद", "samay" to "समय", "din" to "दिन", "raat" to "रात", "subah" to "सुबह",
        "achha" to "अच्छा", "bhi" to "भी", "toh" to "तो", "kab" to "कब", "kyun" to "क्यों", "sabse" to "सबसे",
    )
}
