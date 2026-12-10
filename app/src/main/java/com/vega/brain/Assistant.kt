package com.vega.brain

import android.Manifest
import android.content.Context
import android.os.SystemClock
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.vega.actions.ActionExecutor
import com.vega.actions.CarActions
import com.vega.vehicle.SimulatedVehicle
import com.vega.vehicle.Vehicle
import com.vega.actions.has
import com.vega.audio.AudioFocus
import com.vega.audio.InterfaceSounds
import com.vega.data.Trace
import com.vega.data.TraceLog
import com.vega.data.VegaSettings
import com.vega.BuildConfig
import com.vega.knowledge.OfflineManual
import com.vega.knowledge.ManualAnswer
import com.vega.llm.HybridLlm
import com.vega.llm.LlmEngine
import com.vega.llm.PatternLlm
import com.vega.llm.CloudLlm
import com.vega.llm.ConversationMemory
import com.vega.llm.RemoteLlm
import com.vega.llm.VegaLine
import com.vega.speech.AndroidSpeechToText
import com.vega.speech.AndroidTts
import com.vega.speech.Devanagari
import com.vega.speech.BargeIn
import com.vega.speech.SpeechToText
import com.vega.speech.TextToSpeechEngine
import com.vega.speech.WakeWord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

/** What the caption strip shows: the user's words (grey while partial) and Gem AI's reply. */
data class Caption(val user: String = "", val userFinal: Boolean = true, val vega: String = "", val manualAnswer: ManualAnswer? = null)

/**
 * The assistant state machine: listen → decide → act → reply. One instance for the app's lifetime.
 * All public functions must be called on the main thread.
 */
class Assistant(private val app: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = VegaSettings(app)
    /** The car. Simulated until the head unit's CAN-box adapter is written; everything else uses this interface. */
    val vehicle: Vehicle = SimulatedVehicle()
    val car = CarActions(vehicle)
    private val contacts = ContactResolver(app)
    private val dialog = DialogContext()
    val manual = OfflineManual(app, BuildConfig.VEGA_CAR)
    // The server when it can be reached, the phone's own manual otherwise. A server on this device's own address
    // is the PC over the USB cable (adb reverse): reachable without any internet.
    // Test builds with a cloud key call the cloud model directly (CloudLlm) and need real internet.
    // Every exchange of this drive (commands and manual answers too), so follow-ups like "who is he?" connect.
    private val memory = ConversationMemory()
    private val cloud = CloudLlm.fromBuildConfig(app, memory, manual::carFacts)
    private val serverOverUsb = cloud == null &&
        Regex("""^https?://(127\.0\.0\.1|localhost)(:\d+)?(/|$)""").containsMatchIn(BuildConfig.VEGA_SERVER_URL)
    private val llm = HybridLlm(PatternLlm(), cloud ?: RemoteLlm.fromBuildConfig(memory), manual, memory) {
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        serverOverUsb ||
            connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
    private val brain = Brain(llm)
    private val executor = ActionExecutor(app, settings, contacts, car)
    private val tts: TextToSpeechEngine = AndroidTts(app)
    private val focus = AudioFocus(app)
    private var stt: SpeechToText? = null
    private val wake = WakeWord(app) { onWake() }
    private val barge = BargeIn(app) { onBarge() }
    private var serviceRunning = false

    private val _wakeListening = MutableStateFlow(false)
    /** True while "Hey Gem" can wake Gem AI (service on, setting on, Gem AI idle). */
    val wakeListening: StateFlow<Boolean> = _wakeListening.asStateFlow()
    /** Mic level and best score while listening, or what is wrong ("mic is silent"…), for the setup screen. */
    val wakeStatus: StateFlow<String> get() = wake.status

    @Volatile private var hotwords: List<String> = emptyList()
    private var listening = false
    private var turn: Job? = null
    private var flashJob: Job? = null
    private var listenWatch: Job? = null
    @Volatile private var lastSpeechSign = 0L
    private var stopAskedAt = 0L

    private val _state = MutableStateFlow(VegaState.IDLE)
    val state: StateFlow<VegaState> = _state.asStateFlow()

    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _caption = MutableStateFlow(Caption())
    val caption: StateFlow<Caption> = _caption.asStateFlow()

    private val _draft = MutableStateFlow<MessageDraft?>(null)
    val draft: StateFlow<MessageDraft?> = _draft.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) { manual.prepare() }
        tts.setVoice(settings.voice)
        scope.launch {
            state.collect {
                if (settings.interfaceSounds) InterfaceSounds.play(it)
                if (it.holdsAudioFocus) focus.acquire() else focus.release()
                updateWake()
                if (it == VegaState.SPEAKING && serviceRunning) barge.start() else barge.stop()
            }
        }
        scope.launch { vehicle.state.collect { dialog.speedKmh = it.speedKmh } }
        refreshHotwords()
    }

    /** The service owns the microphone in the background, so the wake word runs only while it does. */
    fun setServiceRunning(running: Boolean) {
        serviceRunning = running
        updateWake()
    }

    fun setWakeWord(enabled: Boolean) {
        settings.wakeWord = enabled
        updateWake()
    }

    // Only while idle: the mic belongs to speech-to-text while listening, and Gem AI must not wake itself while speaking.
    private fun updateWake() {
        val on = serviceRunning && settings.wakeWord && !listening && _state.value == VegaState.IDLE
        if (on) wake.start() else wake.stop()
        _wakeListening.value = on
    }

    private fun onWake() {
        if (listening || !serviceRunning) return
        turn?.cancel()
        startListening(followUp = false)
        wokenByWakeWord = true
    }

    // Set when "Hey Gem" opened the mic; cleared once anything is heard or the driver taps.
    private var wokenByWakeWord = false

    /** The driver started talking while Gem AI was speaking: stop Gem AI and listen. */
    private fun onBarge() {
        if (_state.value != VegaState.SPEAKING || listening) return
        turn?.cancel()
        startListening(followUp = false)
    }

    /** A typed command (setup screen or adb) goes through exactly the same path as speech. */
    fun submitText(text: String) {
        if (text.isBlank()) return
        startTurn(text.trim(), TraceLog.begin(text.trim(), "typed"))
    }

    /** Orb tap or steering button: start listening, or finish listening if already on. Interrupts Gem AI's speech. */
    fun toggleListening() {
        if (listening) {
            // A second tap, or a recognizer that ignores "stop": end it now (8 Dec, IVI offline: stuck on Listening,
            // the orb did nothing).
            val now = SystemClock.elapsedRealtime()
            if (now - stopAskedAt < STOP_GRACE_MS) {
                forceStopListening(Replies.SPEECH_STUCK)
                return
            }
            stopAskedAt = now
            stt?.stop()
            scope.launch {
                delay(STOP_GRACE_MS)
                if (listening && SystemClock.elapsedRealtime() - stopAskedAt >= STOP_GRACE_MS) forceStopListening(Replies.SPEECH_STUCK)
            }
            return
        }
        turn?.cancel()
        startListening(followUp = false)
    }

    /** Test and demo hook for the simulated car (adb or the dashboard). Ignored once a real car is connected. */
    fun simulate(fuelPct: Int? = null, speedKmh: Int? = null, door: String? = null, doorOpen: Boolean = true) {
        (vehicle as? SimulatedVehicle)?.simulate(fuelPct, speedKmh, door, doorOpen)
    }

    fun greet() = sayAlone(Replies.greeting(settings.driverName, LocalTime.now().hour))

    fun goodbye() = sayAlone(Replies.goodbye(settings.driverName))

    fun setVoice(gender: String) {
        settings.voice = gender
        tts.setVoice(gender)
    }

    private fun startListening(followUp: Boolean) {
        if (!app.has(Manifest.permission.RECORD_AUDIO)) {
            showError(Replies.MIC_PERMISSION)
            return
        }
        flashJob?.cancel()
        tts.stop()
        wokenByWakeWord = false // onWake sets it again right after
        val recognizer = stt ?: AndroidSpeechToText(app).also { stt = it }
        listening = true
        updateWake() // hand the mic to speech-to-text
        // Follow-ups keep CONFIRMING / CHOOSING on the orb so the user knows what Gem AI is waiting for.
        if (!followUp) _state.value = VegaState.LISTENING
        _caption.value = if (followUp) _caption.value.copy(user = "", userFinal = false) else Caption(userFinal = false)

        var speechEndAt = 0L
        val startedAt = SystemClock.elapsedRealtime()
        lastSpeechSign = startedAt
        // Watchdog: offline, the IVI's recognizer sometimes never answers (8 Dec) and Gem showed "Listening"
        // forever. No mic level or words for a while, or far too long a turn: give up and go back to idle.
        listenWatch?.cancel()
        listenWatch = scope.launch {
            while (listening) {
                delay(1_000)
                val now = SystemClock.elapsedRealtime()
                if (listening && (now - lastSpeechSign > SILENT_RECOGNIZER_MS || now - startedAt > MAX_LISTEN_MS)) {
                    Log.w("Vega", "Speech recognizer stopped answering; giving up")
                    forceStopListening(Replies.SPEECH_STUCK)
                }
            }
        }
        // The wake-word loop must have let go of the mic first, or the recognizer hears silence.
        scope.launch {
            withContext(Dispatchers.IO) {
                wake.awaitStopped()
                barge.awaitStopped()
            }
            if (!listening) return@launch // cancelled while waiting
            recognizer.start(hotwords, object : SpeechToText.Listener {
            override fun onPartial(text: String) {
                lastSpeechSign = SystemClock.elapsedRealtime()
                // The Hindi recognizer writes English words in Devanagari too; show them in Roman letters.
                _caption.value = Caption(user = Devanagari.toRoman(text), userFinal = false)
            }

            override fun onLevel(level: Float) {
                lastSpeechSign = SystemClock.elapsedRealtime()
                _level.value = level
            }

            override fun onEndOfSpeech() {
                speechEndAt = SystemClock.elapsedRealtime()
            }

            override fun onFinal(text: String) {
                listenWatch?.cancel()
                listening = false
                _level.value = 0f
                if (text.isBlank()) {
                    nothingHeard(followUp)
                    return
                }
                wokenByWakeWord = false
                val trace = TraceLog.begin(text, "voice", if (speechEndAt > 0) speechEndAt else SystemClock.elapsedRealtime())
                trace.mark("stt")
                startTurn(text, trace)
            }

            override fun onError(noSpeech: Boolean, message: String) {
                Log.d("Vega", "Speech recognition ended: $message (noSpeech=$noSpeech)")
                listenWatch?.cancel()
                listening = false
                _level.value = 0f
                if (noSpeech) nothingHeard(followUp) else showError(message)
            }
            })
        }
        refreshHotwords()
    }

    /** Ends a listen the recognizer won't end: drops it, says so, and gives the mic back to "Hey Gem". */
    private fun forceStopListening(message: String) {
        if (!listening) return
        listenWatch?.cancel()
        listening = false
        stopAskedAt = 0L
        _level.value = 0f
        stt?.cancel()
        stt?.release() // a hung recognizer is not reused
        stt = null
        updateWake()
        showError(if (dialog.hinglish) Hinglish.translate(message) else message)
    }

    private fun nothingHeard(followUp: Boolean) {
        // Woken by "Hey Gem" and then nobody spoke: almost always a false wake (talk, music). Go back quietly, with no
        // error tone or "didn't catch that", and be stricter for a while (5 Dec: false wakes at home).
        if (!followUp && wokenByWakeWord) {
            wokenByWakeWord = false
            wake.falseWake()
            _caption.value = Caption()
            _state.value = VegaState.IDLE
            return
        }
        // Google's online recognizer gives up after ~1.5 s of silence: too short to answer "Should I send it?".
        // Listen once more before closing.
        if (followUp && !followUpRetried) {
            followUpRetried = true
            startListening(followUp = true)
            return
        }
        // After a question, silence just closes the mic; the draft or choices stay open for the next tap.
        if (followUp) _state.value = VegaState.IDLE else showError(if (dialog.hinglish) Hinglish.translate(Replies.DIDNT_CATCH) else Replies.DIDNT_CATCH)
    }

    private var followUpRetried = false

    private fun startTurn(text: String, trace: Trace) {
        turn?.cancel()
        if (listening) {
            stt?.cancel()
            listening = false
        }
        tts.stop()
        flashJob?.cancel()
        turn = scope.launch { runTurn(text, trace) }
    }

    private suspend fun runTurn(text: String, trace: Trace) {
        // The Hindi recognizer writes Devanagari; the rules and the caption use Roman Hinglish.
        val heard = Devanagari.toRoman(text)
        _caption.value = Caption(user = heard)
        _state.value = VegaState.THINKING
        dialog.driverName = settings.driverName
        dialog.privacy = settings.privacy
        if (heard != text) trace.mark("roman", heard)
        dialog.hinglish = Hinglish.detect(heard, spokeHindi = Devanagari.has(text)) // before deciding: the server reads it from the ctx line

        val decision = withContext(Dispatchers.Default) { brain.decide(heard, dialog) }
        trace.mark("decide", "${decision.source.name.lowercase()} ${decision.raw}")
        WindowConversation.onDecision(dialog, decision.lines)
        if (decision.lines.any { it is VegaLine.Tool }) manual.clearContext()

        // A new request closes any old list of choices, unless this *is* the choice.
        if (decision.lines.none { it is VegaLine.Tool && it.name.endsWith(".select") }) {
            dialog.choosing = null
            dialog.pendingContact = null
        }
        // Safety: a new, unrelated command drops the open draft, so a later "yes" can't send a forgotten message.
        // Misheard speech (escalate) and Gem AI's own questions about the draft keep it.
        if (dialog.draft != null && decision.lines.none { it is VegaLine.Tool && it.name.startsWith("msg.") || it is VegaLine.Ask || it == VegaLine.Escalate }) {
            dialog.draft = null
        }

        val speech = mutableListOf<String>()
        val toasts = mutableListOf<String>()
        var asked = false
        var failed = false
        for (line in decision.lines) {
            when (line) {
                is VegaLine.Tool -> {
                    val result = executor.execute(line, dialog)
                    trace.mark(line.name, if (result.ok) "ok" else "failed")
                    result.speech?.let(speech::add)
                    result.toast?.let(toasts::add)
                    asked = asked || result.followUp
                    failed = failed || !result.ok
                }
                is VegaLine.Say -> {
                    speech += line.text
                    // The assistant asked the driver something ("When did you last change the oil?"): keep listening.
                    if (decision.source == Brain.Source.LLM && line.text.trimEnd().endsWith("?")) asked = true
                }
                is VegaLine.Ask -> {
                    speech += line.text
                    asked = true
                }
                VegaLine.Escalate -> {
                    speech += Replies.CANT_YET
                    failed = true
                }
            }
        }
        _draft.value = dialog.draft

        // Same language as the driver. The server already answers Hinglish in Hinglish; this covers fixed replies.
        val reply = speech.joinToString(" ").let { if (dialog.hinglish) Hinglish.translate(it) else it }
        val evidence = llm.lastManualAnswer.takeIf { decision.source == Brain.Source.LLM }
        if (evidence != null) trace.mark("manual", "PDF page ${evidence.page ?: "unavailable"}")
        _caption.value = _caption.value.copy(vega = reply.ifEmpty { toasts.joinToString(" · ") }, manualAnswer = evidence)
        Log.d("Vega", "[${trace.id}] reply: ${_caption.value.vega}")
        // Remember the exchange for follow-ups, except calls and messages (contacts and message text stay private).
        if (!ConversationMemory.isPrivate(decision.lines) && dialog.draft == null && !failed) {
            memory.add(heard, _caption.value.vega)
        }
        if (reply.isNotEmpty()) {
            _state.value = VegaState.SPEAKING
            tts.speak(reply, hindi = dialog.hinglish)
            trace.mark("spoken")
        }
        trace.finish()

        when {
            asked -> {
                _state.value = when {
                    dialog.draft != null -> VegaState.CONFIRMING
                    dialog.choosing != null -> VegaState.CHOOSING
                    else -> VegaState.LISTENING
                }
                followUpRetried = false
                startListening(followUp = true)
            }
            failed -> showError(null)
            else -> flash(VegaState.DONE, SUCCESS_FLASH_MS)
        }
    }

    private fun sayAlone(text: String) {
        turn?.cancel()
        turn = scope.launch {
            _caption.value = Caption(vega = text)
            Log.d("Vega", "reply: $text")
            _state.value = VegaState.SPEAKING
            tts.speak(text)
            _state.value = VegaState.IDLE
        }
    }

    private fun showError(message: String?) {
        if (message != null) _caption.value = Caption(vega = message)
        flash(VegaState.ERROR, ERROR_FLASH_MS)
    }

    private fun flash(state: VegaState, ms: Long) {
        flashJob?.cancel()
        _state.value = state
        flashJob = scope.launch {
            delay(ms)
            if (_state.value == state) _state.value = VegaState.IDLE
        }
    }

    private fun refreshHotwords() {
        scope.launch(Dispatchers.IO) { hotwords = contacts.hotwords() }
    }

    private companion object {
        const val SUCCESS_FLASH_MS = 300L
        const val SILENT_RECOGNIZER_MS = 7_000L // no mic level or words at all: the recognizer is hung
        const val MAX_LISTEN_MS = 20_000L
        const val STOP_GRACE_MS = 1_500L
        const val ERROR_FLASH_MS = 1200L
    }
}
