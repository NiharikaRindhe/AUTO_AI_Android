package com.vega.speech

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.vega.brain.Hinglish
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Stand-in until Piper voices: the system TextToSpeech engine in English (India), switching to the Hindi voice
 * for Hinglish replies when the device has one.
 */
class AndroidTts(context: Context) : TextToSpeechEngine {
    private val app = context.applicationContext
    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, CancellableContinuation<Unit>>()
    // Google's engine has natural Indian English and Hindi voices; the phone's default (Samsung on the test phone)
    // sounded foreign in Hindi. The default engine stays the fallback.
    private val tts = if (isInstalled(GOOGLE_TTS)) {
        TextToSpeech(app, { status -> ready.complete(status == TextToSpeech.SUCCESS) }, GOOGLE_TTS)
    } else {
        TextToSpeech(app) { status -> ready.complete(status == TextToSpeech.SUCCESS) }
    }

    private fun isInstalled(pkg: String) = runCatching { app.packageManager.getPackageInfo(pkg, 0) }.isSuccess
    private var configured = false
    private var gender = "female"
    private var hindiOk = false
    private var speakingHindi = false

    init {
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId)
        })
    }

    override suspend fun speak(text: String, hindi: Boolean) {
        if (text.isBlank() || !ready.await()) return
        if (!configured) configure()
        val useHindi = hindi && hindiOk
        if (useHindi != speakingHindi) {
            speakingHindi = useHindi
            if (useHindi) tts.setLanguage(HINDI) else tts.setLanguage(INDIAN)
            applyVoice()
        }
        // The Hindi voice reads Devanagari properly; English words are left for it to read in English.
        val spoken = if (useHindi) Devanagari.forSpeech(text, Hinglish::detect) else text
        val id = UUID.randomUUID().toString()
        suspendCancellableCoroutine<Unit> { cont ->
            pending[id] = cont
            cont.invokeOnCancellation { if (pending.remove(id) != null) tts.stop() }
            if (tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) finish(id)
        }
    }

    override fun stop() {
        tts.stop()
        pending.keys.toList().forEach(::finish)
    }

    override fun setVoice(gender: String) {
        this.gender = gender
        if (configured) applyVoice()
    }

    override fun release() {
        stop()
        tts.shutdown()
    }

    private fun configure() {
        configured = true
        hindiOk = tts.isLanguageAvailable(HINDI) >= TextToSpeech.LANG_AVAILABLE
        Log.d("Vega", if (hindiOk) "Hindi voice ready" else "No Hindi voice; Hinglish replies use the English (India) voice")
        if (tts.setLanguage(INDIAN) < TextToSpeech.LANG_AVAILABLE) tts.setLanguage(Locale.US)
        applyVoice()
    }

    // The best Indian voice: Google's online voices are neural and sound natural; offline ones are the fallback.
    // The engine doesn't label gender, so male/female is a best effort. Piper has real male and female models.
    private fun applyVoice() {
        val online = internet()
        val voices = tts.voices.orEmpty()
            .filter { it.locale.language == (if (speakingHindi) "hi" else "en") && it.locale.country == "IN" }
            .filter { online || !it.isNetworkConnectionRequired }
            .filterNot { it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true }
        val best = voices.maxOfOrNull { it.quality } ?: return
        val top = voices.filter { it.quality == best }
            // Same quality: the online (neural) one first, then a steady order by name.
            .sortedWith(compareByDescending<android.speech.tts.Voice> { it.isNetworkConnectionRequired }.thenBy { it.name })
        val pick = if (gender == "male") top.last() else top.first()
        tts.setVoice(pick)
        tts.setPitch(if (gender == "male") 0.9f else 1.0f)
        Log.d("Vega", "Voice: ${pick.name} (quality ${pick.quality}${if (pick.isNetworkConnectionRequired) ", online" else ""}) of ${voices.size}")
    }

    private fun internet(): Boolean = runCatching {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(false)

    private companion object {
        const val GOOGLE_TTS = "com.google.android.tts"
        val INDIAN: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
        val HINDI: Locale = Locale.Builder().setLanguage("hi").setRegion("IN").build()
    }

    private fun finish(id: String?) {
        if (id != null) pending.remove(id)?.resume(Unit)
    }
}
