package com.vega

import com.vega.knowledge.Gloss
import com.vega.knowledge.ManualAnswer
import com.vega.knowledge.ManualCards
import com.vega.knowledge.ManualKnowledge
import com.vega.knowledge.ManualPassage
import com.vega.knowledge.ManualSearch
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The shipped answer cards, with the sentence model's vectors for the test questions taken from
 * src/test/resources/manual (written by manual-cards/tools/build_cards.py, which runs the real model).
 * The model itself needs the Android ONNX runtime, so JVM tests use these instead.
 */
object ManualFixture {
    fun file(path: String) = listOf(File(path), File("app/$path")).first { it.exists() }

    val gloss: Gloss by lazy { Gloss.parse(file("src/main/assets/manuals/gloss.json").readText()) }

    fun cards(): ManualCards = ManualCards.parse(
        file("src/main/assets/manuals/manual-cards.json").readText(),
        file("src/main/assets/manuals/manual-cards.vec").readBytes(), gloss, BuildConfig.VEGA_CAR,
    )!!

    class Query(val set: String, val text: String, val gold: String, val gloss: String, val ids: LongArray,
                val glossIds: LongArray, val card: String?, val score: Double, val absent: String?, val vectors: List<FloatArray>)

    val threshold: Double by lazy { JSONObject(file("src/test/resources/manual/queries.json").readText()).getDouble("threshold") }

    val queries: List<Query> by lazy {
        val doc = JSONObject(file("src/test/resources/manual/queries.json").readText())
        val dims = JSONObject(file("src/main/assets/manuals/manual-cards.json").readText()).getJSONObject("model").getInt("dims")
        val buf = ByteBuffer.wrap(file("src/test/resources/manual/queries.vec").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val all = Array(buf.remaining() / dims) { FloatArray(dims).also { buf.get(it) } }
        val rows = doc.getJSONArray("queries")
        (0 until rows.length()).map { i ->
            val q = rows.getJSONObject(i)
            fun ids(key: String) = q.getJSONArray(key).let { a -> LongArray(a.length()) { a.getLong(it) } }
            val v = q.getInt("vec")
            Query(q.getString("set"), q.getString("q"), q.getString("gold"), q.getString("gloss"), ids("ids"), ids("gloss_ids"),
                q.optString("card").takeIf { !q.isNull("card") }, q.getDouble("score"),
                q.optString("absent").takeIf { !q.isNull("absent") },
                if (v < 0) emptyList() else listOf(all[v], all[v + 1]))
        }
    }

    /** The model's vector for a question (or its gloss) the build script embedded; null for anything else. */
    private val known: Map<String, FloatArray> by lazy {
        val m = HashMap<String, FloatArray>()
        for (q in queries) if (q.vectors.isNotEmpty()) { m[q.text] = q.vectors[0]; m.putIfAbsent(q.gloss, q.vectors[1]) }
        m
    }
    val missing = mutableSetOf<String>()

    fun embed(text: String): FloatArray = known[text] ?: run { missing += text; throw NoSuchElementException(text) }

    /** Like OfflineManual: cards first, then the manual's own text. Questions without a fixture vector skip the cards. */
    fun manual(): ManualKnowledge {
        val cards = cards()
        val doc = JSONObject(file("src/main/assets/manuals/offline-manual.json").readText())
        val rows = doc.getJSONArray("passages")
        val search = ManualSearch(doc.getString("title"), (0 until rows.length()).map { i ->
            rows.getJSONObject(i).let { ManualPassage(it.getInt("page"), it.getString("section"), it.getString("text")) }
        })
        var now = 0L
        return object : ManualKnowledge {
            override fun quickAnswer(question: String, hinglish: Boolean) =
                runCatching { cards.reply(question, hinglish, now++, ::embed) }.getOrNull()
            override fun answer(question: String) = search.answer(question)
            override fun missingAnswer(hinglish: Boolean) = ManualAnswer("I couldn't find that in the car manual.", search.title)
            override fun clearContext() = cards.forget()
            override fun isLiveQuestion(question: String) = cards.skip.any { it.containsMatchIn(question.lowercase()) }
        }
    }
}
