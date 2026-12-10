package com.vega.speech

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * "Hey Gem" with our own trained model ([HeyGemModel], openWakeWord style, assets/wake).
 *
 * Listens on its own thread while started. On a hit it releases the mic first, then calls [onWake]
 * on the main thread, so speech-to-text gets the mic to itself. Main thread only for start/stop.
 */
class WakeWord(private val context: Context, private val onWake: (keyword: String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var generation = 0 // each loop runs only while its generation is current
    private var worker: Thread? = null
    private var model: HeyGemModel? = null // touched only by the worker thread, one at a time

    val isRunning: Boolean get() = running

    private val _status = kotlinx.coroutines.flow.MutableStateFlow("Off")
    /** What the wake word is doing, for the setup screen: listening with mic level and best score, or what is wrong. */
    val status: kotlinx.coroutines.flow.StateFlow<String> = _status

    fun start() {
        if (running) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _status.value = "Needs microphone permission"
            return
        }
        running = true
        val gen = ++generation
        val previous = worker
        worker = Thread({
            previous?.join() // the last loop may still be closing its AudioRecord
            listen(gen)
        }, "vega-wake").apply { start() }
    }

    /** Returns at once; the loop lets go of the mic within one 100 ms read. */
    fun stop() {
        running = false
        generation++
    }

    /** Blocks (call off the main thread) until the loop has closed its AudioRecord, so the next user of the mic gets real audio. */
    // 1.5 s: some head units take longer than a phone to close the mic (7 Dec: on the IVI the first tap heard nothing).
    fun awaitStopped(timeoutMs: Long = 1500) {
        worker?.join(timeoutMs)
    }

    fun release() {
        stop()
        val w = worker
        worker = null
        Thread({
            w?.join()
            model?.close()
            model = null
        }, "vega-wake-release").start()
    }

    private fun listen(gen: Int) {
        if (gen != generation) return
        val gem = model ?: runCatching { HeyGemModel(context.assets) }
            .onFailure { Log.e(TAG, "Wake word model failed to load", it) }
            .getOrNull()?.also { model = it }
        if (gem == null) {
            _status.value = "Wake word model failed to load"
            if (gen == generation) running = false
            return
        }
        // Head units differ in which mic mode really gives sound, and Android gives a service started in the
        // background (at boot) pure digital silence. So: try the next mode, and keep retrying instead of giving up.
        var tries = 0
        var source = goodSource
        while (gen == generation) {
            when (listenOn(gem, source, gen)) {
                Outcome.HEARD -> {
                    if (gen != generation) return
                    running = false
                    Log.d(TAG, "Wake word: HEY_GEM")
                    main.post { onWake("HEY_GEM") }
                    return
                }
                Outcome.STOPPED -> return
                Outcome.SILENT, Outcome.FAILED -> {
                    tries++
                    source = SOURCES[(SOURCES.indexOf(source) + 1) % SOURCES.size]
                    if (tries % SOURCES.size == 0) { // every mode tried: wait a little, then start again from the best one
                        source = goodSource
                        val until = android.os.SystemClock.elapsedRealtime() + RETRY_MS
                        while (gen == generation && android.os.SystemClock.elapsedRealtime() < until) Thread.sleep(100)
                    }
                }
            }
        }
    }

    private enum class Outcome { HEARD, STOPPED, SILENT, FAILED }

    private fun listenOn(gem: HeyGemModel, source: Int, gen: Int): Outcome {
        val bytes = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), CHUNK * 2 * 4)
        val record = try {
            AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bytes)
        } catch (e: Exception) {
            Log.e(TAG, "Wake word mic mode ${sourceName(source)} refused", e)
            _status.value = "Microphone unavailable (${sourceName(source)})"
            return Outcome.FAILED
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "Microphone unavailable (${sourceName(source)})")
            _status.value = "Microphone unavailable (${sourceName(source)})"
            record.release()
            return Outcome.FAILED
        }

        gem.reset()
        val pcm = ShortArray(CHUNK)
        var outcome = Outcome.STOPPED
        val debug = DebugTap.open(context)
        var peak = 0
        var best = 0f
        var chunks = 0
        var silentChunks = 0
        var heardSound = false
        val recent = ArrayDeque<Boolean>() // the last few 80 ms slices: high score or not
        var music = false
        var musicChecked = 0L
        var wakeScore = 0f
        try {
            record.startRecording()
        } catch (e: Exception) {
            Log.e(TAG, "Wake word mic could not start (${sourceName(source)})", e)
            record.release()
            _status.value = "Microphone busy (${sourceName(source)})"
            return Outcome.FAILED
        }
        Log.d(TAG, "Listening for the wake word (${sourceName(source)})")
        _status.value = "Listening for “Hey Gem”"
        try {
            while (gen == generation) {
                var got = 0 // the model needs exactly 80 ms at a time
                while (got < CHUNK && gen == generation) {
                    val n = record.read(pcm, got, CHUNK - got)
                    if (n < 0) break
                    got += n
                }
                if (got < CHUNK) {
                    if (gen == generation) { outcome = Outcome.FAILED; _status.value = "Microphone stopped (${sourceName(source)})" }
                    break
                }
                // A real mic always has some noise; exact zeros for 2 s means Android (or the car) is muting us.
                if (pcm.all { it.toInt() == 0 }) {
                    if (++silentChunks >= SILENT_CHUNKS) {
                        Log.w(TAG, "Wake word mic is silent (${sourceName(source)}); trying again")
                        _status.value = "Mic is silent (${sourceName(source)}). Open Gem once so Android lets it listen."
                        outcome = Outcome.SILENT
                        break
                    }
                } else {
                    silentChunks = 0
                    if (!heardSound) { heardSound = true; goodSource = source }
                }
                val score = gem.score(pcm)
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - musicChecked > 1000) {
                    musicChecked = now
                    music = musicPlaying()
                }
                // One high slice is not enough: songs and noise give short spikes, a real "Hey Gem" stays high.
                val rule = when {
                    now < strictUntil -> AFTER_FALSE_WAKE
                    music -> WHILE_MUSIC
                    else -> NORMAL
                }
                recent.addLast(score >= rule.threshold)
                while (recent.size > rule.of) recent.removeFirst()
                if (score >= rule.threshold) wakeScore = maxOf(wakeScore, score)
                val heard = recent.count { it } >= rule.need
                if (heard) Log.d(TAG, "Wake word score ${"%.2f".format(wakeScore)} (${rule.name.lowercase()})")
                if (recent.none { it }) wakeScore = 0f
                debug?.write(pcm, CHUNK)
                if (heard) debug?.saveClip(context, wakeScore, music)
                for (i in 0 until CHUNK) peak = maxOf(peak, kotlin.math.abs(pcm[i].toInt()))
                best = maxOf(best, score)
                if (++chunks % 25 == 0) { // every 2 s: is sound reaching us, and how close to "Hey Gem" was it?
                    val level = peak * 100 / 32768
                    Log.d(TAG, "Wake mic peak level $level%, best score ${"%.2f".format(best)}")
                    _status.value = "Listening for “Hey Gem” · mic $level% · best ${"%.2f".format(best)} (${sourceName(source)})"
                    peak = 0
                    best = 0f
                }
                if (heard) { outcome = Outcome.HEARD; break }
            }
        } finally {
            runCatching { record.stop() }
            record.release()
            debug?.close()
        }
        return outcome
    }


    @Volatile private var strictUntil = 0L

    /** It woke and nobody spoke: a false wake. Be stricter for a while, since the same sound is probably still going on. */
    fun falseWake() {
        strictUntil = android.os.SystemClock.elapsedRealtime() + STRICT_FOR_MS
        Log.d(TAG, "False wake: stricter for ${STRICT_FOR_MS / 60_000} min")
    }

    // A song from this phone or the car's media (the driver's own voice is not "music").
    private fun musicPlaying(): Boolean =
        runCatching { context.getSystemService(android.media.AudioManager::class.java).isMusicActive }.getOrDefault(false)

    private companion object {
        const val TAG = "Vega"
        const val RATE = 16000
        const val CHUNK = HeyGemModel.CHUNK // 80 ms
        // Score 0..1 from our model, and how many of the last 80 ms slices must reach it. PC test with model v4
        // (team "Hey Gem" clips; English talk and Western music, so real Indian homes give more false wakes):
        //   0.5, one slice:   Hey Gem 222/227, false wakes per 3 h music 112, 1.5 h talk 6, 0.8 h noise 8 (until 4 Dec)
        //   0.5, 2 of 3:      Hey Gem 215/227, music 34, talk 1, noise 2 (4 Dec)
        //   0.6, 3 of 5:      Hey Gem 197/227, music 4, talk 0, noise 2 (5 Dec: still too many false wakes at home)
        //   0.7, 3 of 5:      Hey Gem 194/227, music 2, talk 0, noise 2
        //   0.8, 3 of 5:      Hey Gem 183/227, music 1, talk 0, noise 1
        // 7 Dec, model v7b (also trained on "Arre Gem", "Ae Gem", "Hi Gem", "Hey James", "Hey Gemma"... as don't-wake).
        // Near misses in computer voices it never heard, 200 each, woke at 0.6 3 of 5 (v4 -> v7b):
        //   Hi Gem 146 -> 0, Arre Gem 47 -> 0, Ae Gem 131 -> 25, Hey Gemma 18 -> 15, Hey James 1 -> 1
        //   0.6, 3 of 5:      Hey Gem 182/227, music 2, talk 0, noise 1
        //   0.7, 3 of 5:      Hey Gem 175/227, music 2, talk 0, noise 1
        //   0.8, 3 of 5:      Hey Gem 161/227, music 0, talk 0, noise 0
        enum class Rule(val threshold: Float, val need: Int, val of: Int) {
            NORMAL(0.6f, 3, 5),
            WHILE_MUSIC(0.7f, 3, 5),
            AFTER_FALSE_WAKE(0.8f, 3, 5),
        }
        val NORMAL = Rule.NORMAL
        val WHILE_MUSIC = Rule.WHILE_MUSIC
        val AFTER_FALSE_WAKE = Rule.AFTER_FALSE_WAKE
        const val STRICT_FOR_MS = 10 * 60_000L

        // Mic modes to try, best first. VOICE_RECOGNITION is the raw mic meant for this; some head units only feed
        // the real mic to another mode.
        val SOURCES = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.UNPROCESSED,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        )
        @Volatile var goodSource = MediaRecorder.AudioSource.VOICE_RECOGNITION // the last mode that gave real sound
        const val SILENT_CHUNKS = 25 // 2 s of exact zeros
        const val RETRY_MS = 3000L

        fun sourceName(source: Int) = when (source) {
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "voice recognition"
            MediaRecorder.AudioSource.MIC -> "mic"
            MediaRecorder.AudioSource.UNPROCESSED -> "unprocessed"
            MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "voice call"
            else -> "source $source"
        }
    }
}

/**
 * Debug builds only: keeps the last minute of wake-word audio as raw 16 kHz PCM for tuning on a PC.
 *   adb pull /sdcard/Android/data/com.vega/files/wake-debug.pcm
 */
private class DebugTap(private val file: java.io.RandomAccessFile) {
    private val ring = ShortArray(SAMPLES) // the last minute, oldest sample at `head` once full
    private var head = 0
    private var filled = 0
    private var sinceSave = 0

    fun write(pcm: ShortArray, n: Int) {
        for (i in 0 until n) {
            ring[head] = pcm[i]
            head = (head + 1) % SAMPLES
        }
        filled = minOf(SAMPLES, filled + n)
        sinceSave += n
        if (sinceSave >= SAVE_EVERY) save()
    }

    // Written oldest to newest, so the file plays back in order.
    private fun save() {
        sinceSave = 0
        val bytes = java.nio.ByteBuffer.allocate(filled * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val start = if (filled == SAMPLES) head else 0
        for (i in 0 until filled) bytes.putShort(ring[(start + i) % SAMPLES])
        file.seek(0)
        file.write(bytes.array())
        file.setLength(filled * 2L)
    }

    fun close() {
        save()
        file.close()
    }

    /**
     * The 3 s before a wake as a .wav, to hear what woke Gem AI (and train on false wakes). Newest 40 kept.
     *   adb pull /sdcard/Android/data/com.vega/files/wakes
     */
    fun saveClip(context: Context, score: Float, music: Boolean) = runCatching {
        val dir = java.io.File(context.getExternalFilesDir(null), "wakes").apply { mkdirs() }
        val n = minOf(filled, CLIP)
        val data = java.nio.ByteBuffer.allocate(44 + n * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(n * 2)
        for (i in 0 until n) data.putShort(ring[(head - n + i + SAMPLES) % SAMPLES])
        val time = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
        java.io.File(dir, "wake-$time-${(score * 100).toInt()}${if (music) "-music" else ""}.wav").writeBytes(data.array())
        dir.listFiles()?.sortedByDescending { it.name }?.drop(40)?.forEach { it.delete() }
    }

    companion object {
        private const val CLIP = 16000 * 3
        private const val SAMPLES = 16000 * 60
        private const val SAVE_EVERY = 16000 * 2

        fun open(context: Context): DebugTap? {
            if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return null
            val dir = context.getExternalFilesDir(null) ?: return null
            return runCatching { DebugTap(java.io.RandomAccessFile(java.io.File(dir, "wake-debug.pcm"), "rw")) }.getOrNull()
        }
    }
}
