package com.vega

import com.vega.brain.Hinglish
import com.vega.brain.Replies
import org.junit.Assert.assertEquals
import org.junit.Test

/** 8 Dec IVI/A31 test: offline replies came out half English, half Hinglish. */
class HinglishRepliesTest {
    @Test
    fun offlineRepliesAreFullyHinglish() {
        assertEquals("Iske liye internet chahiye, aur abhi main offline hoon. Car, music, navigation, call aur message sab chalega.",
            Hinglish.translate(Replies.NO_INTERNET))
        assertEquals("Maaf kijiye, mujhe sunai nahi diya. Phir se boliye.", Hinglish.translate(Replies.SPEECH_STUCK))
    }
}
