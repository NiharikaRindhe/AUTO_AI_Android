package com.vega.speech

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * Stand-in until sherpa-onnx: Android's recognizer, online when there is internet, on-device otherwise.
 * English (India) comes first with Hindi alongside: English is written in English letters and Hindi words in
 * Roman letters; any Devanagari that still comes back goes through [Devanagari.toRoman]. Without a pack the language
 * falls back through [LANGUAGES]; whichever recognizer and language worked is kept for the next turn.
 */
class AndroidSpeechToText(private val context: Context) : SpeechToText {
    private val hasOnDevice = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    private var onDevice = hasOnDevice
    private var recognizer: SpeechRecognizer? = null
    private var listener: SpeechToText.Listener? = null
    private var hotwords: List<String> = emptyList()
    private var language = 0
    private var retried = false
    private var packMissing = false
    private var reconnects = 0
    private var service: ComponentName? = null

    // Online speech is far better with English and Hindi mixed in one sentence; on-device is the offline fallback.
    private fun internet(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(false)

    override fun start(hotwords: List<String>, listener: SpeechToText.Listener) {
        this.listener = listener
        this.hotwords = hotwords
        retried = false
        reconnects = 0
        val wantOnDevice = hasOnDevice && !internet()
        if (wantOnDevice != onDevice) {
            onDevice = wantOnDevice
            language = 0
            recognizer?.destroy()
            recognizer = null
        }
        // A pack may have been downloaded since the last failure, so start from the preferred language again.
        // Online, always English (India) + Hindi again: a fallback picked while the phone was offline (en-GB,
        // the only offline pack on the test phone) stuck for the rest of the day (2 Dec).
        if (packMissing || (!onDevice && internet())) language = 0
        packMissing = false
        begin()
    }

    private fun begin() {
        val r = recognizer ?: create().also { recognizer = it }
        r.startListening(request())
    }

    private fun request() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGES[language])
        if (LANGUAGES[language] == ENGLISH) {
            // English in English letters; Hindi words are still recognised (Google writes them in Roman letters).
            putExtra(EXTRA_ADDITIONAL_LANGUAGES, arrayOf(HINDI))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, arrayListOf(ENGLISH, HINDI))
            }
        }
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        // Only the on-device recognizer is offline; asking the online one to prefer offline makes it refuse Hindi.
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        // No EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS: on-device recognizers count it from the
        // start, so a short value closes the mic before the driver begins speaking.
        if (hotwords.isNotEmpty()) putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(hotwords))
    }

    private fun create(): SpeechRecognizer {
        val other = service
        return when {
            onDevice -> SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            other != null -> SpeechRecognizer.createSpeechRecognizer(context, other)
            else -> SpeechRecognizer.createSpeechRecognizer(context)
        }.apply { setRecognitionListener(callbacks) }
    }

    // Recognition apps on the device, the Google app first: it is the steadiest online recognizer.
    private fun recognitionApps(): List<ComponentName> =
        runCatching {
            context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
                .sortedByDescending { it.packageName == GOOGLE_APP }
        }.getOrDefault(emptyList())

    /**
     * The speech service went away (e.g. Google updated it while Gem AI was running) and the old connection is dead.
     * First a fresh connection; if that fails too, the next recognition app (online), kept for later turns.
     */
    private fun reconnect(error: Int): Boolean {
        if (reconnects >= MAX_RECONNECTS) return false
        reconnects++
        if (reconnects > 1) {
            val apps = recognitionApps()
            if (apps.isNotEmpty()) {
                service = apps[(reconnects - 2) % apps.size]
                onDevice = false
                language = 0
            }
        }
        Log.d("Vega", "Speech service disconnected (error $error); reconnecting${service?.let { " to ${it.packageName}" } ?: ""}")
        recognizer?.destroy()
        recognizer = null
        begin()
        return true
    }

    override fun stop() {
        recognizer?.stopListening()
    }

    override fun cancel() {
        listener = null
        recognizer?.cancel()
    }

    override fun release() {
        listener = null
        recognizer?.destroy()
        recognizer = null
    }

    private val callbacks = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            val also = if (LANGUAGES[language] == ENGLISH) " + $HINDI" else ""
            Log.d("Vega", "Listening in ${LANGUAGES[language]}$also${if (onDevice) " (on device)" else " (online)"}")
        }
        override fun onBeginningOfSpeech() {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onRmsChanged(rmsdB: Float) {
            listener?.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
        }

        override fun onEndOfSpeech() {
            listener?.onEndOfSpeech()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!text.isNullOrBlank()) listener?.onPartial(text)
        }

        override fun onResults(results: Bundle?) {
            val l = listener ?: return
            listener = null
            l.onFinal(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
        }

        override fun onError(error: Int) {
            if (error in SERVICE_GONE && listener != null && reconnect(error)) return
            val lang = LANGUAGES[language]
            // The internet dropped mid-turn: the on-device recognizer, English first.
            if (!onDevice && hasOnDevice && error in NO_NETWORK) {
                Log.d("Vega", "Online speech unavailable (error $error); using on-device")
                switchTo(onDevice = true, language = 0)
                return
            }
            // No pack for this language on the device: ask for it in the background (Android 13+).
            if (error in NO_LANGUAGE_PACK && onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { recognizer?.triggerModelDownload(request()) }
            }
            if (error in NO_LANGUAGE_PACK && language < LANGUAGES.lastIndex) {
                Log.d("Vega", "No $lang speech pack${if (onDevice) " on device" else ""}; trying ${LANGUAGES[language + 1]}")
                language++
                begin()
                return
            }
            if (onDevice && !retried && error in ON_DEVICE_UNSUPPORTED) {
                retried = true
                onDevice = false
                language = 0
                recognizer?.destroy()
                recognizer = null
                begin()
                return
            }
            packMissing = error in NO_LANGUAGE_PACK
            // Never keep a connection that has failed this way: the next turn starts with a fresh one.
            if (error in SERVICE_GONE) {
                recognizer?.destroy()
                recognizer = null
            }
            val l = listener ?: return
            listener = null
            l.onError(
                noSpeech = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                message = describe(error),
            )
        }
    }

    private fun switchTo(onDevice: Boolean, language: Int) {
        this.onDevice = onDevice
        this.language = language
        recognizer?.destroy()
        recognizer = null
        begin()
    }

    private companion object {
        const val HINDI = "hi-IN"
        const val ENGLISH = "en-IN"
        // English (India) first with Hindi alongside; Hindi alone only if English isn't available.
        val LANGUAGES = listOf(ENGLISH, HINDI, "en-GB", "en-US")
        // Google's recognizer: extra languages it may hear in the same sentence (no public constant before Android 14).
        const val EXTRA_ADDITIONAL_LANGUAGES = "android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES"
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
        const val MAX_RECONNECTS = 3

        // The recognition service died or the connection to it broke (11 = server disconnected, 5 = client).
        val SERVICE_GONE = setOf(SpeechRecognizer.ERROR_SERVER_DISCONNECTED, SpeechRecognizer.ERROR_CLIENT)

        val NO_NETWORK = setOf(SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER)

        val NO_LANGUAGE_PACK = setOf(
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
        )

        val ON_DEVICE_UNSUPPORTED = setOf(
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
            SpeechRecognizer.ERROR_SERVER,
        )

        fun describe(error: Int) = when (error) {
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "No internet for speech recognition."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Gem needs microphone permission."
            SpeechRecognizer.ERROR_AUDIO -> "Microphone problem."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Try again."
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED, SpeechRecognizer.ERROR_CLIENT ->
                "The phone's speech service stopped. Try again."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "No Hindi or English speech pack on this device. Download one in Settings → Speech."
            else -> "Speech recognition failed ($error)."
        }
    }
}
