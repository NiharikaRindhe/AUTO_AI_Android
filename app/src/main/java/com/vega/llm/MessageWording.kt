package com.vega.llm

/**
 * Other ways of asking for a message, rewritten to the wording the rules know. Speech-to-text and people both vary:
 * on 3 Dec "message Yash I will come late tomorrow on WhatsApp" sometimes came back as "Messages Yash …" or
 * "Message. Yash, …" and got "I can't reach my online brain".
 */
object MessageWording {
    private const val APP = """(whatsapp|whats\s*app|what'?s\s*app|telegram|instagram|insta|sms)"""
    private val RULES = listOf(
        // "Message. Yash, …" (a full stop after the first word), "Messages Yash", "massage Yash" (not the seat massage).
        Regex("""^(?:messages?|massage|msg)[.,]?\s+(?!(?:on|off|seat|chair|mode|karo|kar)\b)""") to "message ",
        // "message for Yash …", "drop / shoot / write a message to Yash …", "write to Yash …"
        Regex("""^(?:(?:drop|shoot|write|send)\s+(?:a\s+|an\s+)?(?:quick\s+)?(?:message|msg|text|note|line)\s+(?:to|for)|message\s+for|write\s+to)\s+""") to "message ",
        // "inform Yash that …"
        Regex("""^inform\s+(?!me\b|us\b)(\w+)\s+(?:that\s+)?""") to "message $1 ",
        // "let Yash know (on WhatsApp) (that) …"; "let me know …" is not a message.
        Regex("""^let\s+(?!me\b|us\b)(\w+)\s+know\s+(?:(on|via)\s+$APP\s+)?(?:that\s+)?(.+)""") to "message $1 $2 $3 $4",
        // "send message on WhatsApp to Yash …" → "on WhatsApp message Yash …"
        Regex("""^(?:send\s+)?(?:an?\s+)?(?:message|msg|text)\s+(?:on|via|in|using|over)\s+$APP\s+(?:to|for)\s+""") to "on $1 message ",
        // Hindi: "WhatsApp pe Yash ko bolo …" → "Yash ko WhatsApp pe bolo …"
        Regex("""^$APP\s+(?:pe|par|mein|se)\s+(\w+(?:\s+\w+)?)\s+ko\s+(.+)""") to "$2 ko $1 pe $3",
        // Hindi: "Yash ko WhatsApp karo ki …" → "Yash ko WhatsApp pe message karo ki …"
        Regex("""^(\w+(?:\s+\w+)?)\s+ko\s+$APP\s+(?:karo|kar\s+do|kariye|kijiye|karein|kar\s+dijiye|bhejo|bhej\s+do)\b\s*(.*)""") to "$1 ko $2 pe message karo $3",
    ).map { (regex, to) -> Regex(regex.pattern, RegexOption.IGNORE_CASE) to to }

    // Spoken spellings of WhatsApp that the rules don't list.
    private val WHATS_APP = Regex("""\bwhat'?s\s*app\b""", RegexOption.IGNORE_CASE)
    private val SPACES = Regex("""\s+""")

    fun rewrite(text: String): String {
        var s = text
        for ((regex, to) in RULES) {
            val m = regex.find(s) ?: continue
            s = s.replaceRange(m.range, m.groupValues.indices.drop(1).fold(to) { acc, i -> acc.replace("$$i", m.groupValues[i]) })
        }
        return s.replace(WHATS_APP, "whatsapp").replace(SPACES, " ").trim()
    }
}
