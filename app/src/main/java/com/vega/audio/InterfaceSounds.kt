package com.vega.audio

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import com.vega.brain.VegaState

/** Tiny local feedback cues; no bundled audio and no retained audio resources. */
internal object InterfaceSounds {
    fun play(state: VegaState) {
        val tone = when (state) {
            VegaState.LISTENING -> ToneGenerator.TONE_PROP_BEEP
            VegaState.DONE -> ToneGenerator.TONE_PROP_ACK
            VegaState.ERROR -> ToneGenerator.TONE_PROP_NACK
            else -> return
        }
        val generator = try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 35) } catch (_: RuntimeException) { return }
        generator.startTone(tone, 65)
        Handler(Looper.getMainLooper()).postDelayed({ generator.release() }, 160)
    }
}
