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
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/**
 * "Hello Vega" with the sherpa-onnx keyword spotter: a 3.3M-parameter Zipformer, no training needed.
 * Phrases live in assets/kws/keywords.txt as BPE tokens (made with the model's bpe.model).
 *
 * Listens on its own thread while started. On a hit it releases the mic first, then calls [onWake]
 * on the main thread, so speech-to-text gets the mic to itself. Main thread only for start/stop.
 */
class WakeWord(private val context: Context, private val onWake: (keyword: String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var running = false
    @Volatile private var generation = 0 // each loop runs only while its generation is current
    private var worker: Thread? = null
    private var spotter: KeywordSpotter? = null // touched only by the worker thread, one at a time

    val isRunning: Boolean get() = running

    fun start() {
        if (running) return
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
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
    fun awaitStopped(timeoutMs: Long = 700) {
        worker?.join(timeoutMs)
    }

    fun release() {
        stop()
        val w = worker
        worker = null
        Thread({
            w?.join()
            spotter?.release()
            spotter = null
        }, "vega-wake-release").start()
    }

    private fun listen(gen: Int) {
        if (gen != generation) return
        val kws = spotter ?: runCatching { create() }
            .onFailure { Log.e(TAG, "Wake word model failed to load", it) }
            .getOrNull()?.also { spotter = it }
        if (kws == null) {
            if (gen == generation) running = false
            return
        }

        val bytes = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), CHUNK * 2 * 4)
        val record = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bytes)
        } catch (e: SecurityException) {
            Log.e(TAG, "No microphone permission", e)
            if (gen == generation) running = false
            return
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "Microphone unavailable")
            record.release()
            if (gen == generation) running = false
            return
        }

        val stream = kws.createStream()
        val pcm = ShortArray(CHUNK)
        var heard: String? = null
        val debug = DebugTap.open(context)
        var peak = 0
        var chunks = 0
        record.startRecording()
        Log.d(TAG, "Listening for the wake word")
        try {
            while (gen == generation && heard == null) {
                val n = record.read(pcm, 0, pcm.size)
                if (n <= 0) continue
                stream.acceptWaveform(FloatArray(n) { pcm[it] / 32768f }, RATE)
                if (debug != null) {
                    debug.write(pcm, n)
                    for (i in 0 until n) peak = maxOf(peak, kotlin.math.abs(pcm[i].toInt()))
                    if (++chunks % 20 == 0) { // every 2 s: is any sound reaching us at all?
                        Log.d(TAG, "Wake mic peak level ${peak * 100 / 32768}%")
                        peak = 0
                    }
                }
                while (kws.isReady(stream)) {
                    kws.decode(stream)
                    val keyword = kws.getResult(stream).keyword
                    if (keyword.isNotBlank()) {
                        kws.reset(stream)
                        heard = keyword
                        break
                    }
                }
            }
        } finally {
            record.stop()
            record.release()
            stream.release()
            debug?.close()
        }
        heard?.let { keyword ->
            if (gen != generation) return
            running = false
            Log.d(TAG, "Wake word: $keyword")
            main.post { onWake(keyword) }
        }
    }

    private fun create() = KeywordSpotter(
        context.assets,
        KeywordSpotterConfig(
            featConfig = FeatureConfig(sampleRate = RATE, featureDim = 80, dither = 0f),
            modelConfig = OnlineModelConfig().apply {
                transducer = OnlineTransducerModelConfig().apply {
                    encoder = "kws/encoder.int8.onnx"
                    decoder = "kws/decoder.onnx"
                    joiner = "kws/joiner.int8.onnx"
                }
                tokens = "kws/tokens.txt"
                numThreads = 1
                provider = "cpu"
            },
            maxActivePaths = 4,
            keywordsFile = "kws/keywords.txt",
            keywordsScore = 1.5f,
            // "Hello Vega" (plus the "we-ga" / "vay-ga" sounds in keywords.txt), tested on synthetic voices:
            // 10/10 caught at 0.1–0.25, no false wakes on "hello everyone", "Hello Las Vegas",
            // "hello, we got the tickets". "Hey Vega" was dropped: a real voice came through as "hey, we go".
            // Lower = wakes more easily.
            keywordsThreshold = 0.2f,
            numTrailingBlanks = 1,
        ),
    )

    private companion object {
        const val TAG = "Vega"
        const val RATE = 16000
        const val CHUNK = RATE / 10 // 100 ms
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

    companion object {
        private const val SAMPLES = 16000 * 60
        private const val SAVE_EVERY = 16000 * 2

        fun open(context: Context): DebugTap? {
            if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return null
            val dir = context.getExternalFilesDir(null) ?: return null
            return runCatching { DebugTap(java.io.RandomAccessFile(java.io.File(dir, "wake-debug.pcm"), "rw")) }.getOrNull()
        }
    }
}
