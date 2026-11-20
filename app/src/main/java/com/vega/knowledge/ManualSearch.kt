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
    fun answer(question: String): ManualAnswer?
    fun missingAnswer(): ManualAnswer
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
        val speech = "From $title, PDF page ${hit.page}: ${hit.text} Check that page for the full instructions."
        return ManualAnswer(speech, title, hit.page, hit.text)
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
        private val LIGHT_TYPES = setOf("oil", "pressure", "battery", "brake", "temperature", "coolant", "engine", "fuel", "abs", "airbag", "headlight", "headlights", "turn", "hazard")
        fun terms(text: String): List<String> {
            val normalized = text.lowercase().replace('’', '\'').replace("won't", "not").replace("doesn't", "not").replace("can't", "not").replace("cannot", "not")
            return WORD.findAll(normalized).map { ALIASES[it.value] ?: it.value }.filter { it !in STOP && (it.length > 2 || it == "ac") }.toList()
        }
        fun isCarQuestion(text: String): Boolean = Regex("\\b(car|vehicle|manual|engine|tyres?|tires?|battery|brakes?|coolant|radiator|overheat\\w*|warning|dashboard|oil|fuel|clutch|gear|steering|headlight\\w*|wiper\\w*|fuse\\w*|seat\\s*belt|puncture|flat\\s+tyre)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }
}
