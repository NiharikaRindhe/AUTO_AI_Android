package com.vega.llm

import android.os.SystemClock
import com.vega.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The Vega server (server/ in this repo): conversation and car-manual answers. The LLM key lives only on
 * the server; the app holds the server address and its own device token (local.properties, not in git).
 */
class RemoteLlm(private val baseUrl: String, private val token: String, private val car: String) : LlmEngine {
    // Recent turns, so follow-ups like "and the rear ones?" make sense. Forgotten after a quiet spell.
    private val history = ArrayDeque<Pair<String, String>>()
    private var lastTurnAt = 0L

    override suspend fun generate(ctxLine: String, userText: String): String = withContext(Dispatchers.IO) {
        val turns = synchronized(history) {
            if (SystemClock.elapsedRealtime() - lastTurnAt > HISTORY_TTL_MS) history.clear()
            JSONArray(history.map { (role, content) -> JSONObject().put("role", role).put("content", content) })
        }
        val body = JSONObject()
            .put("text", userText)
            .put("ctx", ctxLine)
            .put("driver", DRIVER.find(ctxLine)?.groupValues?.get(1).orEmpty())
            .put("car", car)
            .put("history", turns)
        val conn = (URL("$baseUrl/v1/chat").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS // a voice reply that takes longer is worse than "I'm offline"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Vega server: HTTP ${conn.responseCode}")
            val dsl = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getString("dsl")
            remember(userText, dsl)
            dsl
        } finally {
            conn.disconnect()
        }
    }

    private fun remember(userText: String, dsl: String) {
        val said = CommandParser.parse(dsl).filterIsInstance<VegaLine.Say>().joinToString(" ") { it.text }
        synchronized(history) {
            history.addLast("user" to userText)
            if (said.isNotEmpty()) history.addLast("assistant" to said)
            while (history.size > MAX_HISTORY) history.removeFirst()
            lastTurnAt = SystemClock.elapsedRealtime()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 2_000
        private const val READ_TIMEOUT_MS = 6_000
        private const val MAX_HISTORY = 6
        private const val HISTORY_TTL_MS = 5 * 60_000L
        private val DRIVER = Regex("""drv=(\S+)""")

        /** Null when no server is configured: Vega then runs fully offline on its rules. */
        fun fromBuildConfig(): RemoteLlm? = BuildConfig.VEGA_SERVER_URL.trimEnd('/').takeIf { it.isNotBlank() }
            ?.let { RemoteLlm(it, BuildConfig.VEGA_DEVICE_TOKEN, BuildConfig.VEGA_CAR) }
    }
}
