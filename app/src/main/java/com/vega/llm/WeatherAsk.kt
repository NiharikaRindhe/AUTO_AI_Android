package com.vega.llm

/** "weather in Mumbai tomorrow", "kal Pune ka mausam kaisa rahega" → weather.get with day and place. */
object WeatherAsk {
    private val LEADING_DAY = Regex("""^(?:aaj|kal|today|tomorrow|abhi)\s+""", RegexOption.IGNORE_CASE)
    private val TOMORROW =Regex("""\b(tomorrow|kal)\b""", RegexOption.IGNORE_CASE)
    private val ENGLISH_PLACE = Regex("""\b(?:weather|forecast|temperature|raining|rain)\b.*?\b(?:in|at|for|of)\s+([a-z][a-z .'-]*?)(?:\s+(?:today|tomorrow|now|right now|please|this week))?\s*[?.]*$""", RegexOption.IGNORE_CASE)
    private val HINDI_PLACE = Regex("""(?:^|\s)([a-z][a-z]+(?:\s+[a-z]+)?)\s+(?:ka|ki|mein|me|main)\s+(?:aaj\s+|kal\s+)?(?:ka\s+)?(?:mausam|weather|tapmaan|temperature)\b""", RegexOption.IGNORE_CASE)
    // Words that sit before "ka mausam" but are not places.
    private val NOT_PLACE = setOf(
        "aaj", "kal", "aaj ka", "kal ka", "yahan", "yaha", "idhar", "abhi", "mera", "mere", "hamare", "apne", "is", "us",
        "today", "tomorrow", "the", "my", "here", "aaj ka", "mujhe aaj", "mujhe", "batao", "bataiye", "kya",
    )

    fun tool(text: String): String {
        val day = if (TOMORROW.containsMatchIn(text)) "tomorrow" else null
        val place = (ENGLISH_PLACE.find(text) ?: HINDI_PLACE.find(text))?.groupValues?.get(1)?.trim()
            // "kal Mumbai ka mausam": the day word is not part of the place.
            ?.replace(LEADING_DAY, "")?.trim()
            ?.takeIf { it.lowercase() !in NOT_PLACE && it.lowercase().split(' ').none { w -> w in setOf("aaj", "kal", "mujhe", "the", "my") } }
            ?.replaceFirstChar { it.uppercase() }
        return VegaLine.Tool("weather.get", listOfNotNull(day?.let { "day" to it }, place?.let { "place" to it }).toMap()).toDsl()
    }
}
