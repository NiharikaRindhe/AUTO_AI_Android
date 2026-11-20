package com.vega.knowledge

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class ManualStatus(val ready: Boolean = false, val loading: Boolean = true, val title: String = "", val pages: Int = 0, val passages: Int = 0, val error: String = "")

/** Only the bundled document assigned to this car is loaded; a broken or mismatched document is refused. */
class OfflineManual(private val context: Context, private val carId: String) : ManualKnowledge {
    private val _status = MutableStateFlow(ManualStatus())
    val status = _status.asStateFlow()
    private var loaded = false
    private var search: ManualSearch? = null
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
            _status.value = ManualStatus(true, false, title, pageCount, passages.size)
        } catch (e: Exception) {
            _status.value = ManualStatus(loading = false, error = e.message ?: "Manual unavailable")
        }
        loaded = true
    }

    @Synchronized
    override fun answer(question: String): ManualAnswer? {
        prepare()
        val now = System.nanoTime() / 1_000_000
        val followUp = Regex("^(and|what about|how about|what if|and what|with a full load)\\b", RegexOption.IGNORE_CASE).containsMatchIn(question.trim())
        val query = if (followUp && previousQuestion.isNotBlank() && now - previousAt in 0..300_000L) "$previousQuestion $question" else question
        val result = search?.answer(query)
        if (result?.page != null) { previousQuestion = query.takeLast(600); previousAt = now }
        return result
    }

    override fun missingAnswer(): ManualAnswer {
        prepare()
        return if (_status.value.ready) ManualAnswer("I couldn't find a confident match in the installed car manual. Please describe the symptom or warning light more specifically, or check with the service centre.", _status.value.title)
        else ManualAnswer("No matching car manual is available on this device. Please install the correct manual before relying on car-specific answers.", "Manual unavailable")
    }

    @Synchronized
    override fun clearContext() { previousQuestion = ""; previousAt = 0 }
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
