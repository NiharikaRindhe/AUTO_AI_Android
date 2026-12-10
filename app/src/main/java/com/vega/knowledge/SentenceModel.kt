package com.vega.knowledge

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.LongBuffer
import kotlin.math.sqrt

/**
 * bge-small-en-v1.5 (MIT licence, int8, 33 MB): one 384-number vector per sentence, so questions that mean the
 * same thing land close together. Runs on the head unit's CPU in a few tens of milliseconds, no internet.
 */
class SentenceModel(model: ByteArray, private val tokenizer: WordPiece) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session = env.createSession(model, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })

    @Synchronized
    fun embed(text: String): FloatArray {
        val ids = tokenizer.encode(text)
        val shape = longArrayOf(1, ids.size.toLong())
        val mask = LongArray(ids.size) { 1 }
        val types = LongArray(ids.size)
        OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { idT ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(mask), shape).use { maskT ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(types), shape).use { typeT ->
                    session.run(mapOf("input_ids" to idT, "attention_mask" to maskT, "token_type_ids" to typeT)).use { out ->
                        @Suppress("UNCHECKED_CAST")
                        val cls = (out[0].value as Array<Array<FloatArray>>)[0][0] // bge reads the [CLS] vector
                        val norm = sqrt(cls.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1e-12f)
                        return FloatArray(cls.size) { cls[it] / norm }
                    }
                }
            }
        }
    }

    override fun close() = session.close()
}
