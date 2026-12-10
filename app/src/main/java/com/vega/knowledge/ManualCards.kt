package com.vega.knowledge

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ln

/**
 * Short spoken answers covering the whole car manual, matched to the driver's question however it is worded,
 * in English or Hinglish, fully offline. Built from manual-cards/<car>/ by manual-cards/tools/build_cards.py,
 * whose matcher this mirrors (ManualCardsTest checks both decide the same on every test question):
 *
 * 1. A feature the manual never mentions ("sunroof") -> [Result.NotInManual], never the nearest card.
 * 2. Each card scores its best question similarity (sentence model) to the driver's words and to their English
 *    gloss, plus a small keyword bonus. The best card answers when it reaches the threshold.
 */
class ManualCards(
    val title: String,
    val cards: List<Card>,
    private val rows: Array<FloatArray>,
    private val owner: IntArray,
    private val absent: List<Pair<String, Regex>>,
    private val gloss: Gloss,
    private val stop: Set<String>,
    val threshold: Double,
    private val lexicalWeight: Double,
) {
    class Card(val id: String, val page: Int, val questions: List<String>, val answer: String, val answerHinglish: String)

    sealed interface Result {
        data class Answer(val card: Card, val score: Double) : Result
        /** The manual doesn't mention it, e.g. "a sunroof". */
        data class NotInManual(val feature: String) : Result
        data class Unsure(val best: Card, val score: Double) : Result
        /** Live information ("petrol price today", news, weather): for the online assistant, never a card. */
        data object NotForCards : Result
    }

    /** Set by [parse]; see manual-cards/<car>/skip.txt. */
    var skip: List<Regex> = emptyList()
        private set
    /** Set by [parse]; see manual-cards/<car>/car_words.txt. Never matches until set. */
    private var carWords = Regex("(?!)")
    private var carMargin = 0.0

    private val docs = cards.map { c -> gloss.apply(c.questions.joinToString(" ") + " " + c.answer).split(' ').filter { it.isNotEmpty() && it !in stop } }
    private val df = HashMap<String, Int>().also { m -> docs.forEach { d -> d.toSet().forEach { w -> m[w] = (m[w] ?: 0) + 1 } } }
    private val averageLength = docs.sumOf { it.size }.toDouble() / docs.size

    /** The words the sentence model reads: the driver's own, and the English gloss when it differs. */
    fun textsToEmbed(question: String): List<String> {
        val g = gloss.apply(question)
        return if (g != Gloss.plain(question)) listOf(question, g) else listOf(question)
    }

    fun notInManual(question: String): String? {
        val low = question.lowercase()
        return absent.firstOrNull { it.second.containsMatchIn(low) }?.first
    }

    /** [vectors]: the model's vectors for [textsToEmbed], in the same order. */
    fun match(question: String, vectors: List<FloatArray>): Result {
        notInManual(question)?.let { return Result.NotInManual(it) }
        if (skip.any { it.containsMatchIn(question.lowercase()) }) return Result.NotForCards
        val best = scores(question, vectors)
        val i = best.indices.maxBy { best[it] }
        // Everyday talk without a car word needs a clearer match: its score counts carMargin lower.
        val low = question.lowercase()
        val score = best[i] - if (carWords.containsMatchIn(low) || carWords.containsMatchIn(gloss.apply(question))) 0.0 else carMargin
        return if (score >= threshold) Result.Answer(cards[i], score) else Result.Unsure(cards[i], score)
    }

    private fun scores(question: String, vectors: List<FloatArray>): DoubleArray {
        val v0 = vectors[0]
        val v1 = vectors.getOrElse(1) { v0 }
        val best = DoubleArray(cards.size) { -1.0 }
        for (r in rows.indices) {
            val s = maxOf(dot(rows[r], v0), dot(rows[r], v1))
            if (s > best[owner[r]]) best[owner[r]] = s
        }
        val lex = lexical(question)
        val top = lex.max()
        if (top > 0) for (i in best.indices) best[i] += lexicalWeight * lex[i] / top
        return best
    }

    /**
     * This car's facts for the online assistant: the few cards closest to a car question, even when none is sure
     * enough to answer alone (8 Dec: online, "and with four people and luggage?" got made-up tyre pressures and
     * "where does coolant go?" got "open the bonnet", but this car's engine is at the back).
     */
    fun closest(question: String, vectors: List<FloatArray>, count: Int = 3): List<Card> {
        if (notInManual(question) != null || skip.any { it.containsMatchIn(question.lowercase()) }) return emptyList()
        val s = scores(question, vectors)
        val order = s.indices.sortedByDescending { s[it] }
        val top = s[order.first()]
        if (top < threshold - RELATED_MARGIN) return emptyList()
        return order.take(count).filter { s[it] >= top - 0.08 }.map { cards[it] }
    }

    private var previousQuestion = ""
    private var previousAt = 0L

    /**
     * What Gem says: the card's answer in the driver's language, or "the manual doesn't mention a sunroof".
     * Null when no card is sure. [embed] runs the sentence model; [nowMs] is for follow-ups ("and the rear ones?"),
     * which are read together with the question before, for 5 minutes.
     */
    @Synchronized
    fun reply(question: String, hinglish: Boolean, nowMs: Long, embed: (String) -> FloatArray): ManualAnswer? {
        // A feature the manual never mentions needs no model run.
        fun ask(q: String) = match(q, if (notInManual(q) != null || skip.any { it.containsMatchIn(q.lowercase()) }) emptyList() else textsToEmbed(q).map(embed))
        var result = ask(question)
        if (result is Result.Unsure && FOLLOW_UP.containsMatchIn(question.trim()) && previousQuestion.isNotBlank() && nowMs - previousAt in 0..300_000L) {
            result = ask("$previousQuestion $question")
        }
        return when (result) {
            is Result.Answer -> {
                previousQuestion = question.takeLast(300); previousAt = nowMs
                val text = if (hinglish) result.card.answerHinglish else result.card.answer
                ManualAnswer(text, title, result.card.page, text)
            }
            is Result.NotInManual -> {
                forget()
                val feature = result.feature
                ManualAnswer(
                    if (hinglish) "Is gaadi ke manual mein ${feature.removePrefix("a ").removePrefix("an ")} ka zikr nahi hai, shayad yeh gaadi mein nahi hai."
                    // "airbags" are plural: "may not have them" (8 Dec).
                    else "I couldn't find $feature in this car's manual, so the car may not have ${if (feature.endsWith("s") && !feature.startsWith("a ")) "them" else "it"}.",
                    title,
                )
            }
            is Result.Unsure, Result.NotForCards -> null
        }
    }

    @Synchronized
    fun forget() { previousQuestion = ""; previousAt = 0 }

    private fun lexical(question: String): DoubleArray {
        val words = gloss.apply(question).split(' ').filter { it.isNotEmpty() && it !in stop }.distinct()
        val n = docs.size
        return DoubleArray(n) { j ->
            val d = docs[j]
            var s = 0.0
            for (w in words) {
                val tf = d.count { it == w }
                if (tf > 0) {
                    val f = df.getValue(w)
                    s += ln(1 + (n - f + 0.5) / (f + 0.5)) * tf * 2.2 / (tf + 1.2 * (0.25 + 0.75 * d.size / averageLength))
                }
            }
            s
        }
    }

    private fun dot(a: FloatArray, b: FloatArray): Double {
        var s = 0.0
        for (k in a.indices) s += a[k] * b[k]
        return s
    }

    companion object {
        /** How far below the answer threshold a card still counts as related background for the online assistant. */
        const val RELATED_MARGIN = 0.12
        private val FOLLOW_UP = Regex("^(and|what about|how about|what if|and what|with a full load|aur|uska|iska)\\b", RegexOption.IGNORE_CASE)

        /** Null when the cards are for another car; throws when the files are broken. */
        fun parse(json: String, vectors: ByteArray, gloss: Gloss, carId: String): ManualCards? {
            val doc = JSONObject(json)
            require(doc.getInt("version") == 1) { "Unknown manual cards version" }
            if (doc.getString("car") != carId) return null
            val dims = doc.getJSONObject("model").getInt("dims")
            val cardRows = doc.getJSONArray("cards")
            require(cardRows.length() in 1..2000) { "Invalid card count" }
            val cards = (0 until cardRows.length()).map { i ->
                val c = cardRows.getJSONObject(i)
                val q = c.getJSONArray("q")
                Card(c.getString("id"), c.getInt("page"), (0 until q.length()).map(q::getString),
                    c.getString("a"), c.getString("ah"))
            }
            val ownerJson = doc.getJSONArray("rows")
            val owner = IntArray(ownerJson.length()) { ownerJson.getInt(it) }
            require(owner.all { it in cards.indices }) { "Card vector points at no card" }
            require(vectors.size == owner.size * dims * 4) { "Card vectors don't match the cards" }
            val buf = ByteBuffer.wrap(vectors).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            val rows = Array(owner.size) { FloatArray(dims).also { buf.get(it) } }
            val absentJson = doc.getJSONArray("absent")
            val absent = (0 until absentJson.length()).map { i ->
                absentJson.getJSONObject(i).let { it.getString("name") to Regex(it.getString("regex")) }
            }
            val stopJson = doc.getJSONArray("stop")
            val skipJson = doc.optJSONArray("skip") ?: org.json.JSONArray()
            return ManualCards(doc.getString("title"), cards, rows, owner, absent, gloss,
                (0 until stopJson.length()).map(stopJson::getString).toSet(),
                doc.getDouble("threshold"), doc.getDouble("lexical_weight"))
                .also { m ->
                    m.skip = (0 until skipJson.length()).map { Regex(skipJson.getString(it)) }
                    doc.optString("car_words").takeIf { it.isNotEmpty() }?.let { m.carWords = Regex(it) }
                    m.carMargin = doc.optDouble("car_margin", 0.0)
                }
        }
    }
}
