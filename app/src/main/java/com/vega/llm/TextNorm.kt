package com.vega.llm

object TextNorm {
    private val WAKE = Regex("""^(?:hey|hi|ok|okay)\s+vega\b[,\s]*""", RegexOption.IGNORE_CASE)
    private val NOT_WORD = Regex("""[^a-z0-9 ]""")
    private val SPACES = Regex("""\s+""")

    // Politeness and filler around the actual command. People phrase the same request many ways:
    // "hey, can you please play …", "Vega play …", "I want to listen to … for me".
    private val LEAD = Regex(
        """^(?:""" +
            // "okay no, navigate to X" is a fresh request; a bare "no driver" stays an answer.
            """(?:ok|okay|acha|accha)[,\s]+(?:no|nahi)\b[,\s]*""" +
            """|(?:hey|hi|hai|hello|ok|okay|yes|yeah|yep|haan|han|yo|oye|arre|so|well|um+|uh+|acha|accha|achha|great|"""
            + """theek\s+hai|thik\s+hai|chalo|chaliye|to|toh)[,\s]+(?:vega\b[,\s]*)?""" +
            """|vega\b[,\s]*""" +
            // "okay okay so before that I want to call Yash" → "call Yash".
            """|(?:so|also|and|then|and then|before that|after that|first|now)\b[,\s]+""" +
            """|(?:i\s+(?:want|need|would\s+like|wanna|have)\s+to|i'?d\s+like\s+to|let\s+me|let'?s)\b[,\s]*""" +
            """|(?:please|pls|plz|kindly|just|quickly|now|also)\b[,\s]*""" +
            """|(?:can|could|would|will)\s+(?:you|u)\b[,\s]*""" +
            """|(?:are\s+you|would\s+you\s+be)\s+able\s+to\b\s*""" +
            """|i\s+(?:want|need|would\s+like|'?d\s+like)\s+(?:you\s+)?to\b\s*""" +
            """|i'?d\s+like\s+(?:you\s+)?to\b\s*""" +
            """|i\s+wanna\b\s*""" +
            """|let'?s\b\s*""" +
            """|do\s+me\s+a\s+favou?r(?:\s+and)?[,\s]*""" +
            """|go\s+ahead\s+and\b\s*""" +
            """|help\s+me\b\s*""" +
            """|try\s+(?:to|and)\b\s*""" +
            """)""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAIL = Regex(
        """(?:[,\s]+(?:please|pls|plz|for\s+me|right\s+now|now|quickly|thanks|thank\s+you|vega|yaar|na|if\s+you\s+can|if\s+possible|will\s+you|can\s+you))+$""",
        RegexOption.IGNORE_CASE,
    )

    /** Keeps the user's casing; drops the wake phrase and trailing punctuation. */
    fun clean(text: String): String =
        text.trim().replace(WAKE, "").trim().trimEnd('.', '!', '?', ',').trim()

    /** [clean], then without the polite filler: "hey can you please play X for me?" → "play X". */
    fun strip(text: String): String {
        var s = clean(text)
        while (true) {
            val next = s.replace(LEAD, "").trimStart(',', ' ')
            if (next == s) break
            s = next
        }
        return s.replace(TRAIL, "").trimEnd('.', '!', '?', ',', ' ')
    }

    /** Lowercase key for fixed-phrase lookup: "Don't send it!" → "dont send it". */
    fun key(text: String): String = clean(text).lowercase()
        .replace(NOT_WORD, "")
        .replace(SPACES, " ")
        .trim()
        .removePrefix("please ")
        .removeSuffix(" please")
}
