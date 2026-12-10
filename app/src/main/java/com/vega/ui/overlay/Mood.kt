package com.vega.ui.overlay

import com.vega.brain.VegaState

/** The face Gem AI's orb shows. Chosen from what Gem AI is doing and what the last reply says. */
enum class Mood { NEUTRAL, LISTENING, THINKING, TALKING, HAPPY, CURIOUS, SAD, CONCERNED, SLEEPY }

private val SORRY = Regex("""\b(sorry|couldn't|can't|cannot|unable|not available|didn't catch|no internet|offline|failed)\b""", RegexOption.IGNORE_CASE)
private val WARN = Regex("""\b(careful|warning|low|doors? (?:is|are) open|take a break|overheat\w*)\b|\bopen:""", RegexOption.IGNORE_CASE)
private val CHEER = Regex("""\b(hello|hi|good (morning|afternoon|evening|night)|welcome|great|enjoy|done|have a)\b|!""", RegexOption.IGNORE_CASE)
private val THANKS = Regex("""\b(thank|thanks|awesome|great|love|nice|perfect)\b""", RegexOption.IGNORE_CASE)

fun moodFor(state: VegaState, reply: String = "", heard: String = ""): Mood = when (state) {
    VegaState.LISTENING -> Mood.LISTENING
    VegaState.THINKING -> Mood.THINKING
    VegaState.CONFIRMING, VegaState.CHOOSING -> Mood.CURIOUS
    VegaState.ERROR -> Mood.SAD
    VegaState.DONE, VegaState.IN_CALL -> Mood.HAPPY
    VegaState.MUTED -> Mood.SLEEPY
    VegaState.SPEAKING -> when {
        SORRY.containsMatchIn(reply) -> Mood.SAD
        WARN.containsMatchIn(reply) -> Mood.CONCERNED
        reply.trimEnd().endsWith("?") -> Mood.CURIOUS
        THANKS.containsMatchIn(heard) || CHEER.containsMatchIn(reply) -> Mood.HAPPY
        else -> Mood.TALKING
    }
    VegaState.IDLE -> Mood.NEUTRAL
}
