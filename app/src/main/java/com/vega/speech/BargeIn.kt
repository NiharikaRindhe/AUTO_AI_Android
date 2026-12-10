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
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/**
 * Lets the driver talk over Gem AI. While Gem AI speaks, Silero VAD (sherpa-onnx) watches the mic; once it
 * hears [MIN_SPEECH_MS] of continuous speech it releases the mic and calls [onInterrupt] on the main thread.
 * VOICE_COMMUNICATION is used so the phone's echo canceller can remove Gem AI's own voice.
 * Main thread only for start/stop, like [WakeWord].
 */
class BargeIn(private val context: Context, private val onInterrupt: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var generation = 0
    private var worker: Thread? = null

    fun start() {
        if (running) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        running = true
        val gen = ++generation
        val previous = worker
        worker = Thread({
            previous?.join()
            listen(gen)
        }, "vega-barge").apply { start() }
    }

    fun stop() {
        running = false
        generation++
    }

    /** Blocks (off the main thread) until the loop has closed its AudioRecord. */
    fun awaitStopped(timeoutMs: Long = 700) {
        worker?.join(timeoutMs)
    }

    fun release() = stop()

    private fun listen(gen: Int) {
        if (gen != generation) return
        val vad = runCatching {
            Vad(
                context.assets,
                VadModelConfig(
                    sileroVadModelConfig = SileroVadModelConfig(
                        model = "vad/silero_vad.onnx",
                        threshold = THRESHOLD,
                        minSilenceDuration = 0.4f,
                        minSpeechDuration = 0.1f,
                        windowSize = WINDOW,
                    ),
                    sampleRate = RATE,
                    numThreads = 1,
                ),
            )
        }.onFailure { Log.e(TAG, "Voice detection model failed to load", it) }.getOrNull()
        if (vad == null) {
            if (gen == generation) running = false
            return
        }

        val bytes = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), WINDOW * 2 * 8)
        val record = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bytes)
        } catch (e: SecurityException) {
            vad.release()
            if (gen == generation) running = false
            return
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "Microphone unavailable for interrupting")
            record.release()
            vad.release()
            if (gen == generation) running = false
            return
        }

        val pcm = ShortArray(WINDOW)
        val startedAt = System.nanoTime()
        var speechMs = 0
        var interrupted = false
        var echo = 0f
        record.startRecording()
        Log.d(TAG, "Listening for the driver to interrupt")
        try {
            while (gen == generation && !interrupted) {
                var got = 0
                while (got < WINDOW && gen == generation) {
                    val n = record.read(pcm, got, WINDOW - got)
                    if (n <= 0) break
                    got += n
                }
                if (got < WINDOW) continue
                vad.acceptWaveform(FloatArray(WINDOW) { pcm[it] / 32768f })
                var sum = 0.0
                for (i in 0 until WINDOW) sum += pcm[i].toDouble() * pcm[i]
                val rms = kotlin.math.sqrt(sum / WINDOW).toFloat() / 32768f
                // Gem AI's own voice leaks into the mic, and the VAD hears it as speech. The driver has to be clearly
                // louder than that echo, which is tracked as a slow average of the level.
                val gate = maxOf(MIN_LEVEL, ECHO_MARGIN * echo)
                echo = if (echo == 0f) rms else echo + 0.02f * (rms - echo)
                // Skip Gem AI's first word, which the echo canceller hasn't settled on yet.
                val settled = (System.nanoTime() - startedAt) / 1_000_000 >= SETTLE_MS
                speechMs = if (settled && rms >= gate && vad.isSpeechDetected()) speechMs + WINDOW * 1000 / RATE else 0
                if (speechMs >= MIN_SPEECH_MS) interrupted = true
            }
        } finally {
            record.stop()
            record.release()
            vad.release()
        }
        if (interrupted && gen == generation) {
            running = false
            Log.d(TAG, "Driver interrupted Gem AI")
            main.post { onInterrupt() }
        }
    }

    private companion object {
        const val TAG = "Vega"
        const val RATE = 16_000
        const val WINDOW = 512 // Silero's frame: 32 ms
        const val THRESHOLD = 0.6f
        const val MIN_SPEECH_MS = 350
        const val SETTLE_MS = 500
        const val MIN_LEVEL = 0.04f // RMS, 0..1: a driver's voice at the mic is well above this, Gem AI's echo is not
        const val ECHO_MARGIN = 4f
    }
}
