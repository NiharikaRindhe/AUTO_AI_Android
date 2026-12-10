package com.vega.llm

import com.vega.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The Gem AI server (server/ in this repo): conversation and car-manual answers. The LLM key lives only on
 * the server; the app holds the server address and its own device token (local.properties, not in git).
 */
class RemoteLlm(
    private val baseUrl: String,
    private val token: String,
    private val car: String,
    /** The whole conversation (commands and manual answers too), filled in by the Assistant after each turn. */
    private val memory: ConversationMemory = ConversationMemory(),
) : LlmEngine {

    override suspend fun generate(ctxLine: String, userText: String): String = withContext(Dispatchers.IO) {
        val turns = JSONArray(memory.messages().map { (role, content) -> JSONObject().put("role", role).put("content", content) })
        // The driver's name stays in the car: the cloud model only ever hears "Driver".
        val body = JSONObject()
            .put("text", userText)
            .put("ctx", DRIVER.replace(ctxLine, "drv=Driver"))
            .put("driver", "Driver")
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
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Gem AI server: HTTP ${conn.responseCode}")
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getString("dsl")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 2_000
        private const val READ_TIMEOUT_MS = 6_000
        private val DRIVER = Regex("""drv=(\S+)""")

        /** Null when no server is configured: Gem AI then runs fully offline on its rules. */
        fun fromBuildConfig(memory: ConversationMemory): RemoteLlm? = BuildConfig.VEGA_SERVER_URL.trimEnd('/').takeIf { it.isNotBlank() }
            ?.let { RemoteLlm(it, BuildConfig.VEGA_DEVICE_TOKEN, BuildConfig.VEGA_CAR, memory) }
    }
}
