package com.vega.llm

import android.content.Context
import com.vega.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * TEST BUILDS ONLY: the app calls the cloud model (NVIDIA Nemotron) itself, without the Gem AI server, so the
 * team's own IVI can try the online assistant anywhere with internet (7 Dec). The key comes from
 * local.properties (git-ignored) into debug builds only; release builds get no key and use the server.
 * Anyone with a debug APK can read the key out of it: replace the key if such an APK ever leaves the team.
 *
 * Does what the server does: Gem's instructions (assets/llm/gem_prompt.txt), web facts and news ([WebFacts]),
 * and the safety filter on the reply ([ReplyFilter]). The driver's name never leaves the car.
 */
class CloudLlm(
    private val baseUrl: String,
    private val key: String,
    private val model: String,
    private val reasoningEffort: String,
    private val prompt: GemPrompt,
    /** The whole conversation (commands and manual answers too), filled in by the Assistant after each turn. */
    private val memory: ConversationMemory = ConversationMemory(),
    /** This car's facts for a car question (the closest manual answer cards). */
    private val carFacts: (String) -> List<String> = { emptyList() },
    private val webLookup: (String, String) -> WebFacts.Result? = WebFacts::lookup,
) : LlmEngine {

    override suspend fun generate(ctxLine: String, userText: String): String = withContext(Dispatchers.IO) {
        val turns = memory.messages()
        // A short follow-up ("it comes when I take a turn") belongs to the question before it.
        val lastUser = memory.lastDriver()
        val followUp = lastUser.isNotEmpty() && userText.split(' ').size <= 8
        val searchText = if (followUp) "$lastUser $userText" else userText
        val aboutCar = GemPrompt.CAR_WORDS.containsMatchIn(searchText)
        val kind = WebFacts.wanted(userText, aboutCar)
        // "how old is he" after "who is virat kohli" must search for Virat Kohli, not "old he".
        val found = kind?.let { webLookup(if (followUp && ConversationMemory.REFERS_BACK.containsMatchIn(userText)) searchText else userText, it) }
        val facts = if (aboutCar) carFacts(searchText) else emptyList()
        val ctx = DRIVER.replace(ctxLine, "drv=Driver")
        val body = JSONObject()
            .put("model", model)
            .put("messages", prompt.messages(userText, ctx, turns, found, facts))
            .put("max_tokens", 160)
            .put("temperature", 0.3)
            .put("stream", false)
        // Nemotron thinks before answering by default: ~3 s instead of ~0.7 s. Voice can't wait for that.
        if (reasoningEffort.isNotBlank()) body.put("reasoning_effort", reasoningEffort)
        // The cloud sometimes stalls on one request for 8 s or more while the next one answers at once (8 Dec, 2 of 60
        // turns): wait a little, then ask once more.
        val raw = try {
            post(body, FIRST_TRY_MS)
        } catch (e: java.net.SocketTimeoutException) {
            post(body, SECOND_TRY_MS)
        }
        ReplyFilter.toDsl(raw, userText).first
    }

    private fun post(body: JSONObject, readTimeoutMs: Int): String {
        val conn = (URL("$baseUrl/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = readTimeoutMs // a voice reply that takes longer is worse than "I'm offline"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $key")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Cloud model: HTTP ${conn.responseCode}")
            val reply = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            return reply.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content").trim()
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 3_000
        private const val FIRST_TRY_MS = 4_500
        private const val SECOND_TRY_MS = 5_000
        private val DRIVER = Regex("""drv=\S+""")

        /** Null unless this build carries a cloud key (debug builds with vega.llm.key in local.properties). */
        fun fromBuildConfig(context: Context, memory: ConversationMemory, carFacts: (String) -> List<String>): CloudLlm? {
            if (BuildConfig.VEGA_LLM_KEY.isBlank() || BuildConfig.VEGA_LLM_URL.isBlank()) return null
            val prompt = GemPrompt(context.assets.open("llm/gem_prompt.txt").use { it.reader().readText() })
            return CloudLlm(BuildConfig.VEGA_LLM_URL.trimEnd('/'), BuildConfig.VEGA_LLM_KEY, BuildConfig.VEGA_LLM_MODEL,
                BuildConfig.VEGA_LLM_REASONING, prompt, memory, carFacts)
        }
    }
}
