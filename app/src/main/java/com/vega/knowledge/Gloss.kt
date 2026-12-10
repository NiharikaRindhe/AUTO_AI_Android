package com.vega.knowledge

import org.json.JSONObject

/**
 * Hinglish -> English words, so the English sentence model understands "tyre ki hawa kitni honi chahiye".
 * The table is assets/manuals/gloss.json; the rules match manual-cards/tools/gloss.py exactly
 * (ManualCardsTest compares them on every test question).
 */
class Gloss(private val words: Map<String, String>, private val drop: Set<String>) {

    fun apply(text: String): String {
        val low = text.lowercase()
        val rest = REST.containsMatchIn(low)
        return WORD.findAll(low).map { it.value }.filter { it !in drop }
            .map { w -> if (!rest && (w == "break" || w == "breaks")) "brake" else w }
            .map { words[it] ?: it }
            .joinToString(" ")
    }

    companion object {
        val WORD = Regex("[a-z0-9]+")
        // "take a break" is rest; anywhere else a driver's "break" is the brake.
        private val REST = Regex("""\b(take|need|have|taking) a break\b""")

        /** The question as plain lower-case words, to tell whether glossing changed anything. */
        fun plain(text: String) = WORD.findAll(text.lowercase()).joinToString(" ") { it.value }

        fun parse(json: String): Gloss {
            val doc = JSONObject(json)
            require(doc.getInt("version") == 1) { "Unknown gloss table version" }
            val table = doc.getJSONObject("gloss")
            val drop = doc.getJSONArray("drop")
            return Gloss(table.keys().asSequence().associateWith { table.getString(it) }, (0 until drop.length()).map(drop::getString).toSet())
        }
    }
}
