package com.vega.knowledge

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class ManualStatus(val ready: Boolean = false, val loading: Boolean = true, val title: String = "", val pages: Int = 0, val passages: Int = 0, val error: String = "", val cards: Int = 0)

/**
 * This car's manual, offline. First the answer cards (short spoken answers covering the whole manual, matched
 * by meaning: [ManualCards]); then, for a car question no card is sure about, a search of the manual's own text.
 * Only the bundled documents assigned to this car are loaded; a broken or mismatched document is refused.
 */
class OfflineManual(private val context: Context, private val carId: String) : ManualKnowledge {
    private val _status = MutableStateFlow(ManualStatus())
    val status = _status.asStateFlow()
    private var loaded = false
    private var search: ManualSearch? = null
    private var cards: ManualCards? = null
    private var model: SentenceModel? = null
    private var previousQuestion = ""
    private var previousAt = 0L

    @Synchronized
    fun prepare() {
        if (loaded) return
        try {
            val bytes = context.assets.open("manuals/offline-manual.json").use { readAtMost(it, 3_000_001) }
            require(bytes.size <= 3_000_000) { "Manual package is too large" }
            val document = JSONObject(String(bytes, Charsets.UTF_8))
            require(document.getInt("version") == 1 && document.getString("car") == carId) { "Manual package does not match this car configuration" }
            val title = document.getString("title").take(160)
            val pageCount = document.getInt("pdf_pages")
            require(pageCount in 1..600) { "Invalid manual page count" }
            val rows = document.getJSONArray("passages")
            require(rows.length() in 1..10_000) { "Manual contains no searchable passages" }
            var total = 0
            val passages = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                val text = row.getString("text")
                val page = row.getInt("page")
                total += text.length
                require(page in 1..pageCount && text.length in 1..5000 && total <= 2_000_000) { "Invalid manual passage" }
                ManualPassage(page, row.getString("section").take(140), text)
            }
            search = ManualSearch(title, passages)
            // Optional: without them the manual's own text still answers.
            cards = try { loadCards(title) } catch (e: Exception) {
                android.util.Log.w("VegaManual", "Manual answer cards unavailable", e); null
            }
            _status.value = ManualStatus(true, false, title, pageCount, passages.size, cards = cards?.cards?.size ?: 0)
        } catch (e: Exception) {
            _status.value = ManualStatus(loading = false, error = e.message ?: "Manual unavailable")
        }
        loaded = true
    }

    private fun loadCards(title: String): ManualCards? {
        fun asset(name: String, limit: Int) = context.assets.open("manuals/$name").use { readAtMost(it, limit) }
        val gloss = Gloss.parse(String(asset("gloss.json", 200_000), Charsets.UTF_8))
        val found = ManualCards.parse(String(asset("manual-cards.json", 3_000_000), Charsets.UTF_8), asset("manual-cards.vec", 20_000_000), gloss, carId)
            ?: return null
        require(found.title == title) { "Answer cards are for another manual" }
        val vocab = String(asset("embed/vocab.txt", 1_000_000), Charsets.UTF_8).lines().dropLastWhile { it.isEmpty() }
        model = SentenceModel(asset("embed/model.onnx", 60_000_000), WordPiece(vocab))
        return found
    }

    /**
     * A card's answer when one clearly matches, or "the manual doesn't mention a sunroof". Asked first, online or
     * offline: it is instant and written for speaking. Null when no card is sure (the online assistant or the
     * manual's text may still help).
     */
    override fun quickAnswer(question: String, hinglish: Boolean): ManualAnswer? {
        prepare()
        val engine = model ?: return null
        return try {
            cards?.reply(question, hinglish, System.nanoTime() / 1_000_000, engine::embed)
        } catch (e: Exception) {
            android.util.Log.w("VegaManual", "Answer card search failed", e); null
        }
    }

    override fun carFacts(question: String): List<String> {
        prepare()
        val deck = cards ?: return emptyList()
        val engine = model ?: return emptyList()
        return try {
            deck.closest(question, deck.textsToEmbed(question).map(engine::embed)).map { it.answer }
        } catch (e: Exception) {
            android.util.Log.w("VegaManual", "Car facts search failed", e); emptyList()
        }
    }

    override fun isLiveQuestion(question: String): Boolean {
        prepare()
        return cards?.skip?.any { it.containsMatchIn(question.lowercase()) } == true
    }

    @Synchronized
    override fun answer(question: String): ManualAnswer? {
        prepare()
        val now = System.nanoTime() / 1_000_000
        val followUp = FOLLOW_UP.containsMatchIn(question.trim())
        val query = if (followUp && previousQuestion.isNotBlank() && now - previousAt in 0..300_000L) "$previousQuestion $question" else question
        val result = search?.answer(query)
        if (result?.page != null) { previousQuestion = query.takeLast(600); previousAt = now }
        return result
    }

    override fun missingAnswer(hinglish: Boolean): ManualAnswer {
        prepare()
        return if (_status.value.ready) ManualAnswer(
            if (hinglish) "Mujhe yeh car manual mein theek se nahi mila. Thoda aur bataiye, jaise kaunsi light ya kya awaaz, ya service centre se pooch lijiye."
            else "I couldn't find that in the car manual. Could you tell me a bit more, like which light or what sound, or check with the service centre?",
            _status.value.title,
        )
        else ManualAnswer("No matching car manual is available on this device. Please install the correct manual before relying on car-specific answers.", "Manual unavailable")
    }

    @Synchronized
    override fun clearContext() { previousQuestion = ""; previousAt = 0; cards?.forget() }

    private companion object {
        val FOLLOW_UP = Regex("^(and|what about|how about|what if|and what|with a full load|aur|uska|iska)\\b", RegexOption.IGNORE_CASE)
    }
}

/** InputStream.readNBytes(n) is Android 13+; this works on the Android 12 test phone too. */
private fun readAtMost(input: java.io.InputStream, limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = input.read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
