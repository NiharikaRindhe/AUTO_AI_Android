package com.vega.llm

/**
 * The last few exchanges of this drive, whatever answered them: the cloud model, the car manual or the app's own
 * command rules. 8 Dec: "understand the context of the conversation so the talk connects". Before this only
 * cloud turns were remembered, so "who is he?" right after "play Arijit Singh" had no idea who "he" was.
 *
 * Calls and messages are never kept: contact names and message text must not reach the cloud with a later question.
 * Forgotten after [ttlMs] of quiet (a new conversation).
 */
class ConversationMemory(
    private val maxTurns: Int = 6,
    private val ttlMs: Long = 10 * 60_000L,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Turn(val driver: String, val gem: String)

    private val turns = ArrayDeque<Turn>()
    private var lastAt = 0L

    @Synchronized
    fun add(driver: String, gem: String) {
        if (driver.isBlank()) return
        expire()
        turns.addLast(Turn(driver.trim().take(MAX_CHARS), gem.trim().take(MAX_CHARS)))
        while (turns.size > maxTurns) turns.removeFirst()
        lastAt = nowMs()
    }

    /** Oldest first, as chat roles: ("user", …), ("assistant", …). */
    @Synchronized
    fun messages(): List<Pair<String, String>> {
        expire()
        return turns.flatMap { t -> listOfNotNull("user" to t.driver, t.gem.takeIf { it.isNotEmpty() }?.let { "assistant" to it }) }
    }

    @Synchronized
    fun lastDriver(): String { expire(); return turns.lastOrNull()?.driver.orEmpty() }

    @Synchronized
    fun clear() = turns.clear()

    /**
     * The driver is continuing what was just said ("where can I fill air?" after tyre pressure, "ab kya karun?"),
     * within [FOLLOW_UP_MS] of the last turn: short, or pointing back ("he", "that", "and…", "aur…").
     */
    @Synchronized
    fun isFollowUp(text: String): Boolean {
        expire()
        if (turns.isEmpty() || nowMs() - lastAt > FOLLOW_UP_MS) return false
        return text.trim().split(Regex("""\s+""")).size <= 6 || REFERS_BACK.containsMatchIn(text)
    }

    private val FOLLOW_UP_MS = 3 * 60_000L

    private fun expire() { if (turns.isNotEmpty() && nowMs() - lastAt > ttlMs) turns.clear() }

    companion object {
        private const val MAX_CHARS = 400
        private val PRIVATE = Regex("""^(call|msg|contact)\.""")
        /** Words that point back at the last topic: "he", "his", "that", "unka", "wahan", "and…". */
        val REFERS_BACK = Regex(
            """\b(he|she|him|his|her|they|them|their|it|its|that|there|those|then|why|unka|unke|unki|uska|uske|uski|""" +
                """iska|iske|inka|inke|wo|woh|vo|wahan|waha|yahan|phir|kyun)\b|^(and|aur|but|so|what about|how about|toh|par)\b""",
            RegexOption.IGNORE_CASE,
        )

        /** A turn that placed or answered a call, or wrote, read or sent a message: never remembered. */
        fun isPrivate(lines: List<VegaLine>) = lines.any { it is VegaLine.Tool && PRIVATE.containsMatchIn(it.name) }
    }
}
