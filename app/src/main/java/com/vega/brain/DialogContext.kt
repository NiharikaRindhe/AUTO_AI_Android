package com.vega.brain

import java.time.LocalTime
import com.vega.llm.VegaLine

enum class PrivacyMode(val key: String) { ON("on"), OFF("off"), ASK("ask") }

enum class ChoiceKind { MEDIA, NAV, CONTACT }

data class Contact(val name: String, val number: String)

data class MessageDraft(
    val channel: String, // "sms", "whatsapp", "telegram", "instagram", or "" until the driver picks one
    val contactName: String,
    val number: String,
    val body: String,
    val lastAdded: String? = null,
)

/** Two contacts matched; the original call or message waits for "number two" or a name. */
data class PendingContact(val kind: Kind, val options: List<Contact>, val body: String = "", val channel: String = "") {
    enum class Kind { CALL, MESSAGE }
}

/** A successful window request, or a request awaiting its target. Never persisted across app restarts. */
data class WindowTurn(
    val request: VegaLine.Tool,
    val before: Map<String, Int>,
    val affected: Set<String>,
    val awaitingTarget: Boolean = false,
    val atMs: Long = nowMs(),
) {
    fun isFresh(now: Long = nowMs()) = now - atMs in 0..120_000L

    companion object {
        fun nowMs() = System.nanoTime() / 1_000_000
    }
}

/** What the brain knows about the conversation so far. Touched only from the main thread. */
class DialogContext {
    var driverName = "Niharika"
    var privacy = PrivacyMode.ASK
    var speedKmh = 0
    var online = false
    var mediaApp: String? = null
    var draft: MessageDraft? = null
    var choosing: ChoiceKind? = null
        set(value) { field = value; choosingAtMs = WindowTurn.nowMs() }
    private var choosingAtMs = 0L

    /** Gem AI just asked "Which one?" about YouTube results, so a short unknown reply may be another title. */
    fun pickingMedia(now: Long = WindowTurn.nowMs()) = choosing == ChoiceKind.MEDIA && now - choosingAtMs in 0..PICK_MS
    var pendingContact: PendingContact? = null
    var windowTurn: WindowTurn? = null
    /** The driver's last request was in Hindi or Hinglish; replies follow it. */
    var hinglish = false

    /** The `[ctx …]` header from the guide, exactly as the fine-tuned model will see it. */
    fun toCtxLine(now: LocalTime): String =
        "[ctx t=%02d:%02d spd=%d drv=%s priv=%s net=%d media=%s draft=%s lang=%s%s]".format(
            now.hour, now.minute, speedKmh, driverName.substringBefore(' '), privacy.key,
            if (online) 1 else 0, mediaApp ?: "none", if (draft != null) "open" else "none",
            if (hinglish) "hinglish" else "english",
            if (pickingMedia()) " pick=media" else "",
        )

    companion object {
        const val PICK_MS = 30_000L
    }
}
