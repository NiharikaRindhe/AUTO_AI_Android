package com.vega.llm

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Live facts for cloud answers, a port of server/vega_server/web.py: Wikipedia summaries (via DuckDuckGo) for
 * general knowledge, Google News for news. Free sources without a key. Only the search words leave the car
 * (no driver name, no context), and nothing is fetched for car questions or plain chat.
 */
object WebFacts {
    data class Result(val kind: String, val text: String, val source: String)

    private val NEWS = Regex(
        """\b(news|headlines?|khabar|khabre\w*|samachar|latest|happening|happened|kya hua|what'?s new|score|match|election\w*|results?)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val QUESTION = Regex(
        """\b(who|what|when|where|which|why|how (?:many|much|old|far|big|tall|long)|tell me about|explain|define|""" +
            """meaning|full form|capital|population|kaun|kya hai|kya hota|kab|kahan|kitn\w+|batao|bataiye|bata sakte|""" +
            """ke bare mein|ke baare mein|matlab)\b""",
        RegexOption.IGNORE_CASE,
    )
    // Chat that needs no lookup even though it is a question.
    private val SMALL_TALK = Regex(
        """\b(how are you|kaise ho|kaisi ho|your name|tumhara naam|aapka naam|who are you|""" +
            """what can you do|kya kar sakt\w+|joke|chutkula|kahani|story|who (made|built|created) you|""" +
            """are you (a |an )?(robot|ai|human)|(tumhe|tumhein|aapko) kisne banaya)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val FILLER = Regex(
        """\b(can|could|would|will|you|u|please|tell|me|about|what|who|whom|whose|when|where|which|why|how|is|are|was|""" +
            """were|the|a|an|of|do|does|did|i|my|know|explain|define|give|some|info|information|kya|hai|hain|tha|thi|kaun|""" +
            """kab|kahan|batao|bataiye|bata|sakte|sakti|ho|aap|mujhe|ke|ki|ka|bare|baare|mein|me|hota|hoti|matlab|""" +
            """okay|ok|hey|vega|search|find|look|up|today|aaj|latest|news|khabar|khabrein|samachar|sunao|sunaiye|suniye|full|form|""" +
            """headlines?|current|abhi|kal|yesterday|happening|happened|hua|hui)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** "news", "wiki" or null. */
    fun wanted(text: String, aboutCar: Boolean): String? = when {
        aboutCar || SMALL_TALK.containsMatchIn(text) -> null
        NEWS.containsMatchIn(text) -> "news"
        QUESTION.containsMatchIn(text) -> "wiki"
        else -> null
    }

    fun keywords(text: String): String {
        val words = FILLER.replace(Regex("""'s\b|[^\w\s-]""").replace(text, " "), " ")
        return Regex("""\s+""").replace(words, " ").trim()
    }

    /** Null when nothing was found or the lookup failed (the model then says it couldn't check). */
    fun lookup(text: String, kind: String): Result? = try {
        if (kind == "news") news(keywords(text)) else wiki(keywords(text))
    } catch (e: Exception) {
        null
    }

    private fun wiki(query: String): Result? {
        if (query.isEmpty()) return null
        val found = JSONObject(get("https://api.duckduckgo.com/?format=json&no_html=1&skip_disambig=1&q=" + enc(query)))
        val abstract = found.optString("AbstractText").trim()
        if (abstract.isNotEmpty()) {
            val title = found.optString("Heading").ifBlank { query }
            return Result("wiki", "$title: ${abstract.take(900)}", found.optString("AbstractSource").ifBlank { "DuckDuckGo" })
        }
        val answer = (found.opt("Answer") as? String)?.trim().orEmpty()
        if (answer.isNotEmpty()) return Result("wiki", answer.take(400), "DuckDuckGo")
        return news(query)
    }

    private fun news(query: String, count: Int = 5): Result? {
        val url = if (query.isNotEmpty()) "https://news.google.com/rss/search?hl=en-IN&gl=IN&ceid=IN:en&q=" + enc(query)
        else "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"
        val titles = headlines(get(url)).take(count)
        if (titles.isEmpty()) return null
        return Result("news", titles.joinToString("\n") { "- $it" }, "Google News")
    }

    /** Item titles from an RSS feed (the channel's own title is not an item). */
    fun headlines(rss: String): List<String> = Regex("""<item\b.*?</item>""", RegexOption.DOT_MATCHES_ALL).findAll(rss).mapNotNull { item ->
        Regex("""<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL).find(item.value)?.groupValues?.get(1)
            ?.removePrefix("<![CDATA[")?.removeSuffix("]]>")?.let(::unescape)?.trim()?.takeIf { it.isNotEmpty() }
    }.toList()

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2_500
            readTimeout = 3_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "GemAICarAssistant/0.1 (in-car voice assistant)")
        }
        try {
            if (conn.responseCode != 200) throw java.io.IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
