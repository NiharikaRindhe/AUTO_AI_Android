package com.vega

import com.vega.brain.VegaState
import com.vega.ui.overlay.Mood
import com.vega.ui.overlay.moodFor
import org.junit.Assert.assertEquals
import org.junit.Test

class MoodTest {
    private fun speaking(reply: String, heard: String = "") = moodFor(VegaState.SPEAKING, reply, heard)

    @Test
    fun repliesPickTheFace() {
        assertEquals(Mood.SAD, speaking("I couldn't find Zubairkhan in your contacts."))
        assertEquals(Mood.CONCERNED, speaking("Open: the rear left door."))
        assertEquals(Mood.CONCERNED, speaking("Careful, the rear left door is open."))
        assertEquals(Mood.CURIOUS, speaking("I found Rohan Patil and Rohan Shah. Which one?"))
        assertEquals(Mood.HAPPY, speaking("You're welcome!", "thank you"))
        assertEquals(Mood.TALKING, speaking("Turning the AC on."))
    }

    @Test
    fun statesPickTheFace() {
        assertEquals(Mood.NEUTRAL, moodFor(VegaState.IDLE))
        assertEquals(Mood.LISTENING, moodFor(VegaState.LISTENING))
        assertEquals(Mood.THINKING, moodFor(VegaState.THINKING))
        assertEquals(Mood.SAD, moodFor(VegaState.ERROR))
    }
}
