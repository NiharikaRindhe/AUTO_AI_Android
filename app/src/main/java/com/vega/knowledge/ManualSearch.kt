package com.vega.knowledge

import com.vega.llm.VegaLine
import kotlin.math.ln

data class ManualPassage(val page: Int, val section: String, val text: String)
data class ManualAnswer(val text: String, val title: String, val page: Int? = null, val excerpt: String? = null) {
    // PDF text is evidence, never executable assistant markup.
    fun toDsl() = VegaLine.Say(spoken(text).replace('<', '‹').replace('>', '›')).toDsl()

    companion object {
        // Read aloud while driving: the first two sentences (the full passage stays in [excerpt] for the screen).
        private const val MAX_SPOKEN = 260

        fun spoken(text: String): String {
            if (text.length <= MAX_SPOKEN) return text
            val cut = text.take(MAX_SPOKEN)
            val end = Regex("""[.!?](?=\s)""").findAll(cut).map { it.range.last }.lastOrNull { it > 60 }
            return if (end != null) cut.take(end + 1) else cut.substringBeforeLast(' ') + "…"
        }
    }
}

interface ManualKnowledge {
    /**
     * A short spoken answer written from the manual (an answer card) when one clearly matches; asked first, online
     * or offline. [hinglish]: answer in Roman Hinglish, as the driver spoke.
     */
    fun quickAnswer(question: String, hinglish: Boolean = false): ManualAnswer? = null
    /** The manual's own text, for a car question no card is sure about. */
    fun answer(question: String): ManualAnswer?
    fun missingAnswer(hinglish: Boolean = false): ManualAnswer
    /** Live information (prices, news, weather): never from the manual, even with car words in it. */
    fun isLiveQuestion(question: String): Boolean = false
    /** This car's facts (card answers) related to a car question, for the online assistant to answer from. */
    fun carFacts(question: String): List<String> = emptyList()
    fun clearContext() {}
}

/** Small lexical retrieval index. No embeddings, model runtime, server or internet is needed. */
class ManualSearch(val title: String, private val passages: List<ManualPassage>) {
    private val terms = passages.map { terms(it.text).groupingBy { term -> term }.eachCount() }
    private val lengths = terms.map { it.values.sum().coerceAtLeast(1) }
    private val averageLength = lengths.average().takeIf { it.isFinite() && it > 0 } ?: 1.0
    private val frequencies = mutableMapOf<String, Int>().also { counts ->
        terms.forEach { document -> document.keys.forEach { term -> counts[term] = (counts[term] ?: 0) + 1 } }
    }

    fun find(question: String): ManualPassage? {
        val base = terms(question).distinct()
        val overheating = "engine" in base && "overheat" in base
        val query = (base + if (overheating) listOf("coolant", "temperature") else emptyList()).distinct()
        if (query.isEmpty() || passages.isEmpty()) return null
        val where = WHERE.containsMatchIn(question)
        val musicQuestion = MUSIC.containsMatchIn(question)
        val ranked = passages.indices.mapNotNull { index ->
            val document = terms[index]
            val matched = query.filter { it in document }
            // Prefer evidence that covers the question, rather than a single common word such as 'engine'.
            val meaningful = matched.filter { it !in setOf("not", "engine", "light", "warning", "check") }
            val specific = query.filter { it !in setOf("not", "engine", "light", "warning", "check") }
            if (matched.isEmpty() || meaningful.isEmpty() && (specific.isNotEmpty() || matched.size < 2)) return@mapNotNull null
            if (query.size >= 3 && matched.size < 2) return@mapNotNull null
            if (matched.size.toDouble() / query.size < 0.6) return@mapNotNull null
            var score = 0.0
            for (term in matched) {
                val df = frequencies[term] ?: 0
                val idf = ln(1.0 + (passages.size - df + 0.5) / (df + 0.5))
                val tf = document[term]!!.toDouble()
                score += idf * tf * 2.2 / (tf + 1.2 * (0.25 + 0.75 * lengths[index] / averageLength))
            }
            score *= matched.size.toDouble() / query.size
            val heading = terms(passages[index].section).toSet()
            score *= 1.0 + matched.count { it in heading && it != "not" } * 0.5
            if (("not" in query || "overheat" in query) && passages[index].section.contains("trouble", ignoreCase = true)) score *= 1.3
            if ("pressure" in query && Regex("\\b(psi|kpa|bar)\\b|kg/cm", RegexOption.IGNORE_CASE).containsMatchIn(passages[index].text)) score *= 2.0
            if (overheating && ENGINE_WARNING.containsMatchIn(passages[index].text)) score *= 2.0
            // "where is the jack": the car jack (p63, "Jack is located below co-driver seat"), not the radio's AUX jack.
            if (where && LOCATED.containsMatchIn(passages[index].text)) score *= 1.5
            if (!musicQuestion && MUSIC.containsMatchIn(passages[index].section + " " + passages[index].text)) score *= 0.25
            // For this symptom, an explicit driving warning must not be buried under a gauge description.
            val urgency = if (overheating && ENGINE_WARNING.containsMatchIn(passages[index].text)) 1 else 0
            Triple(index, score, urgency)
        }.sortedWith(compareByDescending<Triple<Int, Double, Int>> { it.third }.thenByDescending { it.second })
        val best = ranked.firstOrNull() ?: return null
        if (best.second < 1.0) return null
        return passages[best.first]
    }

    fun answer(question: String): ManualAnswer? {
        val query = terms(question).toSet()
        if ("light" in query && query.none { it in LIGHT_TYPES }) {
            return ManualAnswer("Which warning light do you mean? Please name it or describe its symbol, for example oil pressure, battery or brake.", title)
        }
        val hit = find(question) ?: return null
        val focusTerms = if (WHERE.containsMatchIn(question)) query + setOf("located", "location") else query
        var body = forSpeech(focus(hit.text, focusTerms))
        // What to do comes first: for "the engine is overheating" the spoken part ended before "Avoid driving" (2 Dec).
        SAFETY.find(hit.text)?.value?.trim()?.let { advice -> body = advice + " " + body.replace(advice, "").trim() }
        // Just the answer: "From Nano owner manual, PDF page 57: …" sounded like a document, not a co-driver (3 Dec).
        return ManualAnswer(body, title, hit.page, hit.text)
    }

    /** PDF text as it would be read aloud: no page numbers, CAPS headings, bullets, half sentences or repeated units. */
    private fun forSpeech(text: String): String {
        var t = text.replace(PAGE_AND_HEADING, "").replace(ALT_UNITS, "").replace('•', ' ').replace('�', ' ')
            // Step letters and numbers from lists ("C. Now crank the engine. D. If the engine …").
            .replace(LIST_MARKER, "").replace(Regex("""\s{2,}"""), " ").trim()
        // A passage cut out of the middle of a sentence ("melted wire. Remove blown fuse …"): start at the next one.
        if (t.firstOrNull()?.isLowerCase() == true) {
            val end = Regex("""[.!?:]\s+(?=[A-Z])""").find(t)
            if (end != null && end.range.last < 120) t = t.substring(end.range.last + 1)
        }
        // A one- or two-word scrap before the first full sentence ("Engine. If the engine does not start …").
        t = t.replace(Regex("""^[A-Za-z]+(?:\s[A-Za-z]+)?\.\s+(?=[A-Z])"""), "")
        return t.replace(Regex("""\bCAUTION\b"""), "Caution:").replace(Regex("""\bNOTICE\b"""), "Note:")
            .replaceFirstChar { it.uppercase() }
    }

    /**
     * Only the first sentences are read aloud, so start where the answer is. For "what tyre pressure" the passage
     * began with tread wear and the spoken part stopped before "Front 26-28 psi" (2 Dec phone test).
     */
    private fun focus(text: String, query: Set<String>): String {
        val lower = text.lowercase()
        val figure = if (query.any { it in WANTS_FIGURE }) FIGURE.find(text) else null
        val anchor = if (figure != null) {
            // Back to the question word just before the figure ("Tyre pressure : Front 26-28 psi").
            val from = maxOf(0, figure.range.first - 120)
            query.mapNotNull { q -> lower.substring(from, figure.range.first).lastIndexOf(q).takeIf { it >= 0 }?.plus(from) }.minOrNull()
                ?: maxOf(0, figure.range.first - 40)
        } else {
            // The first place where most question words are close together ("Location of Jack : Jack is located …").
            val starts = query.flatMap { q -> Regex(Regex.escape(q)).findAll(lower).map { it.range.first }.toList() }.sorted()
            val best = starts.maxByOrNull { p -> query.count { q -> lower.indexOf(q, p).let { it in p..p + 100 } } * 10_000 - p }
            if (best == null || best < 120 || query.count { q -> lower.indexOf(q, best).let { it in best..best + 100 } } < 2) return text
            best
        }
        if (anchor <= 0) return text
        // Start at a word, never in the middle of one.
        val start = text.lastIndexOf(' ', anchor - 1).let { if (it < 0) 0 else it + 1 }
        return text.substring(start).replaceFirstChar { it.uppercase() }
    }

    companion object {
        private val WORD = Regex("[a-z0-9]+")
        private val ENGINE_WARNING = Regex("""\b(?:engine|coolant|temperature|overheat\w*)\b[\s\S]{0,450}?\b(?:avoid driving|stop the engine|stop driving)\b""", RegexOption.IGNORE_CASE)
        private val STOP = setOf("a", "an", "the", "i", "my", "me", "we", "our", "you", "your", "it", "its", "is", "are", "was", "were", "be", "been", "do", "does", "did", "have", "has", "had", "can", "could", "would", "should", "will", "what", "which", "when", "where", "why", "how", "if", "then", "to", "of", "for", "from", "in", "on", "at", "with", "and", "or", "as", "this", "that", "these", "those", "about", "please", "tell", "say", "says", "manual", "car", "vehicle", "nano", "problem", "help", "need", "keep", "maintain", "recommended", "recommend", "correct", "check", "getting", "happens")
        private val ALIASES = mapOf(
            "tires" to "tyre", "tire" to "tyre", "tyres" to "tyre", "pressures" to "pressure",
            "overheating" to "overheat", "overheated" to "overheat", "overheats" to "overheat",
            "starting" to "start", "started" to "start", "starts" to "start", "cranking" to "crank",
            "brakes" to "brake", "braking" to "brake", "lamps" to "light", "lamp" to "light", "lights" to "light",
            "indicators" to "indicator", "warnings" to "warning", "batteries" to "battery", "changing" to "change",
            "punctured" to "puncture", "punctures" to "puncture", "fuses" to "fuse", "wipers" to "wiper",
        )
        private val WHERE = Regex("""^\s*(?:where|kahan|kaha)\b|\bwhere\s+(?:is|are|do|can)\b|\bkahan\s+(?:hai|hain|milega|milegi)\b""", RegexOption.IGNORE_CASE)
        private val LOCATED = Regex("""\b(?:located|location)\b""", RegexOption.IGNORE_CASE)
        // A sentence telling the driver to stop: read first.
        private val SAFETY = Regex("""(?<=^|[.!?]\s)(?=[A-Z])[^.!?]*\b(?:avoid driving|stop the engine|stop driving|do not drive|don't drive|switch off the engine)\b[^.!?]*[.!?]""", RegexOption.IGNORE_CASE)
        private val MUSIC = Regex("""\b(?:radio|aux|tuner|usb|cd|mp3|fm|bluetooth|infotainment|music|song|songs)\b""", RegexOption.IGNORE_CASE)
        // "6161 INCASE OF EMERGENCYIF YOU HAVE A FLAT TYRE Location …": page number and CAPS heading at the start.
        private val PAGE_AND_HEADING = Regex("""^\s*\d{1,4}\s+(?:[A-Z&][A-Z&’'(),/\-]*\s+)*""")
        // "26-28 psi /1.7-1.9 kg/cm 2": the same figure again in other units.
        private val LIST_MARKER = Regex("""(?<=^|[.:]\s)(?:[A-H]|\d{1,2})\s?\.\s+(?=[A-Z])""")
        private val ALT_UNITS =Regex("""\s*/\s*[\d.]+(?:\s*-\s*[\d.]+)?\s*kg/cm\s*2?""")
        // Questions that want a number, and the numbers with units a manual gives.
        private val WANTS_FIGURE = setOf("pressure", "petrol", "fuel", "octane", "capacity", "oil", "coolant", "grade", "litre", "litres")
        private val FIGURE = Regex("""\b\d[\d.,]*(?:\s*-\s*\d[\d.,]*)?\s*(?:psi|kg/cm|litres?|liters?|ltrs?|ron|kpa|bar|rpm|nm)\b""", RegexOption.IGNORE_CASE)
        private val LIGHT_TYPES = setOf("oil", "pressure", "battery", "brake", "temperature", "coolant", "engine", "fuel", "abs", "airbag", "headlight", "headlights", "turn", "hazard")
        fun terms(text: String): List<String> {
            val normalized = text.lowercase().replace('’', '\'').replace("won't", "not").replace("doesn't", "not").replace("can't", "not").replace("cannot", "not")
            return WORD.findAll(normalized).map { ALIASES[it.value] ?: it.value }.filter { it !in STOP && (it.length > 2 || it == "ac") }.toList()
        }
        // "petrol", "bonnet", "jack" … were missing, so "which petrol should I use" went nowhere offline (2 Dec).
        private val CAR_WORDS = Regex(
            "\\b(car|vehicle|manual|engine|tyres?|tires?|battery|brakes?|coolant|radiator|overheat\\w*|warning|dashboard|oil|fuel|" +
                "petrol|diesel|octane|clutch|gear|steering|headlight\\w*|wiper\\w*|fuse\\w*|seat\\s*belt|puncture|flat\\s+tyre|" +
                "bonnet|hood|boot|dicky|dickey|jack|spare|stepney|bulbs?|horn|abs|airbags?|odometer|speedometer|tachometer|" +
                "mileage|service|servicing|defog\\w*|demist\\w*|gaadi|gadi)\\b",
            RegexOption.IGNORE_CASE,
        )
        fun isCarQuestion(text: String): Boolean = CAR_WORDS.containsMatchIn(text)
    }
}
