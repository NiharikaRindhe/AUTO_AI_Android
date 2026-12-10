package com.vega.speech

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.res.AssetManager
import java.nio.FloatBuffer

/**
 * Our trained "Hey Gem" model (openWakeWord style), fed 80 ms at a time.
 *
 * Three ONNX models in assets/wake:
 *  - melspectrogram.onnx  1760 samples -> 8 frames x 32 (openWakeWord, Apache-2.0 code)
 *  - embedding_model.onnx last 76 frames -> 96 speech features (Google speech_embedding)
 *  - hey_gem.onnx         last 16 feature rows -> score 0..1 (trained by us, D:/VegaTest/oww)
 * Same steps as openWakeWord's own streaming code; checked on the PC to give identical scores.
 * Not thread-safe: one listening thread at a time.
 */
class HeyGemModel(assets: AssetManager) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) }
    private val mel = env.createSession(assets.open("wake/melspectrogram.onnx").readBytes(), opts)
    private val emb = env.createSession(assets.open("wake/embedding_model.onnx").readBytes(), opts)
    private val clf = env.createSession(assets.open("wake/hey_gem.onnx").readBytes(), opts)

    private val raw = FloatArray(RAW)           // last 1760 samples (int16 values as floats)
    private val melRows = ArrayDeque<FloatArray>() // last 76 mel frames
    private val feats = ArrayDeque<FloatArray>()   // last 16 feature rows

    init { reset() }

    /** Back to silence, e.g. each time listening starts. Scores are 0 for the first ~1.3 s. */
    fun reset() {
        raw.fill(0f)
        melRows.clear()
        repeat(MEL_WINDOW) { melRows.addLast(FloatArray(MEL_BINS) { 1f }) }
        feats.clear()
    }

    /** [chunk] must be exactly 1280 samples (80 ms at 16 kHz). Returns the "Hey Gem" score 0..1. */
    fun score(chunk: ShortArray): Float {
        require(chunk.size == CHUNK)
        System.arraycopy(raw, CHUNK, raw, 0, RAW - CHUNK)
        for (i in 0 until CHUNK) raw[RAW - CHUNK + i] = chunk[i].toFloat()

        // 1) 8 new mel frames, scaled the way openWakeWord does (x / 10 + 2)
        OnnxTensor.createTensor(env, FloatBuffer.wrap(raw), longArrayOf(1, RAW.toLong())).use { input ->
            mel.run(mapOf("input" to input)).use { out ->
                @Suppress("UNCHECKED_CAST")
                val frames = (out[0].value as Array<Array<Array<FloatArray>>>)[0][0]
                for (f in frames) {
                    melRows.addLast(FloatArray(MEL_BINS) { f[it] / 10f + 2f })
                    if (melRows.size > MEL_WINDOW) melRows.removeFirst()
                }
            }
        }
        // 2) one 96-number feature row from the last 76 mel frames
        val melIn = FloatArray(MEL_WINDOW * MEL_BINS)
        melRows.forEachIndexed { r, row -> System.arraycopy(row, 0, melIn, r * MEL_BINS, MEL_BINS) }
        val row = OnnxTensor.createTensor(env, FloatBuffer.wrap(melIn), longArrayOf(1, MEL_WINDOW.toLong(), MEL_BINS.toLong(), 1)).use { input ->
            emb.run(mapOf("input_1" to input)).use { out ->
                @Suppress("UNCHECKED_CAST")
                (out[0].value as Array<Array<Array<FloatArray>>>)[0][0][0].copyOf()
            }
        }
        feats.addLast(row)
        if (feats.size > FEATURES) feats.removeFirst()
        if (feats.size < FEATURES) return 0f

        // 3) our classifier on the last 16 rows (~1.3 s of sound)
        val clfIn = FloatArray(FEATURES * EMB)
        feats.forEachIndexed { r, f -> System.arraycopy(f, 0, clfIn, r * EMB, EMB) }
        return OnnxTensor.createTensor(env, FloatBuffer.wrap(clfIn), longArrayOf(1, FEATURES.toLong(), EMB.toLong())).use { input ->
            clf.run(mapOf("input" to input)).use { out ->
                @Suppress("UNCHECKED_CAST")
                (out[0].value as Array<FloatArray>)[0][0]
            }
        }
    }

    override fun close() {
        mel.close(); emb.close(); clf.close(); opts.close()
    }

    companion object {
        const val CHUNK = 1280          // 80 ms
        private const val RAW = CHUNK + 160 * 3
        private const val MEL_BINS = 32
        private const val MEL_WINDOW = 76
        private const val EMB = 96
        private const val FEATURES = 16
    }
}
