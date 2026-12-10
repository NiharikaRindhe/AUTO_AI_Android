package com.vega.actions

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import com.vega.brain.ChoiceKind
import com.vega.brain.Contact
import com.vega.brain.ContactMatch
import com.vega.brain.ContactResolver
import com.vega.brain.DialogContext
import com.vega.brain.MessageDraft
import com.vega.brain.NameMatcher
import com.vega.brain.PendingContact
import com.vega.brain.PrivacyMode
import com.vega.brain.Replies
import com.vega.data.VegaSettings
import com.vega.llm.VegaLine

/** Draft → review → edit → send. Nothing is sent until the user says "send" (safety rule). */
class MessageActions(
    private val context: Context,
    private val settings: VegaSettings,
    private val contacts: ContactResolver,
) {

    suspend fun handle(tool: VegaLine.Tool, ctx: DialogContext): ActionResult = when (tool.name) {
        "msg.draft" -> draft(tool, ctx)
        "msg.edit" -> edit(tool, ctx)
        "msg.channel" -> channel(tool, ctx)
        "msg.send" -> send(ctx)
        "msg.cancel" -> {
            ctx.draft = null
            ActionResult(true, Replies.DRAFT_CANCELLED)
        }
        "msg.read" -> read(tool, ctx)
        "privacy.set" -> privacy(tool, ctx)
        else -> ActionResult(false, Replies.CANT_YET)
    }

    private suspend fun draft(tool: VegaLine.Tool, ctx: DialogContext): ActionResult {
        val (to, spokenBody) = splitName(
            tool.arg("to") ?: return ActionResult(false, Replies.ASK_RECIPIENT),
            tool.arg("body").orEmpty(),
        )
        // "… I am coming late today on whatsapp": the app said at the end is the channel, not part of the message.
        val (body, appAtEnd) = appAtEnd(spokenBody)
        // Never picked by Gem AI: no app named means Gem AI asks (startDraft).
        val channel = (tool.arg("app")?.takeIf { it in CHANNELS } ?: appAtEnd).orEmpty()
        // Say so now, not after the driver has dictated and confirmed the whole message.
        if (channel.isNotEmpty() && channel != "sms" && installedPackage(channel) == null) {
            return ActionResult(false, Replies.appMissing(label(channel)))
        }
        return when (val match = contacts.resolve(to)) {
            is ContactMatch.One -> startDraft(match.contact, body, channel, ctx)
            is ContactMatch.Many -> {
                ctx.pendingContact = PendingContact(PendingContact.Kind.MESSAGE, match.options, body, channel)
                ctx.choosing = ChoiceKind.CONTACT
                ActionResult(true, Replies.whichContact(match.options.map { it.name }), followUp = true)
            }
            // Telegram and Instagram chats are picked in the app, so the person needn't be a phone contact.
            ContactMatch.None, ContactMatch.NoPermission -> when {
                channel in PICK_IN_APP -> startDraft(Contact(to.replaceFirstChar { it.uppercase() }, ""), body, channel, ctx)
                match == ContactMatch.None -> ActionResult(false, Replies.contactNotFound(to))
                else -> ActionResult(false, Replies.MISSING_PERMISSION)
            }
        }
    }

    /**
     * "message rohan patil I'm late" arrives as to="rohan", body="patil I'm late": grammar alone can't tell
     * where the name ends. The first one or two body words join the name only if they are part of a contact's name.
     */
    private suspend fun splitName(to: String, body: String): Pair<String, String> {
        val words = body.split(' ').filter { it.isNotBlank() }
        for (k in minOf(2, words.size) downTo 1) {
            val extra = words.take(k)
            val contact = (contacts.resolve("$to ${extra.joinToString(" ")}") as? ContactMatch.One)?.contact ?: continue
            val nameParts = contact.name.lowercase().split(' ')
            if (extra.all { w -> nameParts.any { NameMatcher.closeness(w.lowercase(), it) >= 0.85 } }) {
                return "$to ${extra.joinToString(" ")}" to words.drop(k).joinToString(" ")
            }
        }
        return to to body
    }

    fun startDraft(contact: Contact, body: String, channel: String, ctx: DialogContext): ActionResult {
        val draft = MessageDraft(channel, contact.name, contact.number, tidy(body))
        ctx.draft = draft
        return ActionResult(true, nextQuestion(draft), followUp = true)
    }

    /** App first, then the words, then "Should I send it?". */
    private fun nextQuestion(draft: MessageDraft) = when {
        draft.channel.isEmpty() -> Replies.askChannel(draft.contactName)
        draft.body.isEmpty() -> Replies.askBody(draft.contactName)
        else -> Replies.draftReady(draft.contactName, draft.body, label(draft.channel).takeIf { draft.channel != "sms" })
    }

    private fun channel(tool: VegaLine.Tool, ctx: DialogContext): ActionResult {
        val draft = ctx.draft ?: return ActionResult(false, Replies.NO_DRAFT)
        val channel = tool.arg("app")?.takeIf { it in CHANNELS }
            ?: return ActionResult(true, Replies.askChannel(draft.contactName), followUp = true)
        if (channel != "sms" && installedPackage(channel) == null) {
            return ActionResult(true, Replies.appMissing(label(channel)) + " " + Replies.askChannel(draft.contactName), followUp = true)
        }
        val updated = draft.copy(channel = channel)
        ctx.draft = updated
        return ActionResult(true, nextQuestion(updated), followUp = true)
    }

    private fun edit(tool: VegaLine.Tool, ctx: DialogContext): ActionResult {
        val draft = ctx.draft ?: return ActionResult(false, Replies.NO_DRAFT)
        val text = tool.arg("text")?.let { tidy(it) } ?: return ActionResult(true, Replies.ASK_EDIT, followUp = true)
        val body = if (tool.arg("op") == "replace" || draft.body.isEmpty()) text else join(draft.body, text)
        ctx.draft = draft.copy(body = body, lastAdded = text)
        return ActionResult(true, Replies.draftUpdated(body), followUp = true)
    }

    @SuppressLint("MissingPermission")
    private fun send(ctx: DialogContext): ActionResult {
        val draft = ctx.draft ?: return ActionResult(false, Replies.NO_DRAFT)
        if (draft.channel.isEmpty() || draft.body.isBlank()) return ActionResult(true, nextQuestion(draft), followUp = true)

        if (draft.channel != "sms") {
            val pkg = installedPackage(draft.channel) ?: return ActionResult(false, Replies.appMissing(label(draft.channel)))
            ctx.draft = null
            if (draft.channel == "whatsapp") {
                // Plan B from the risk table: pre-fill the chat, the user taps send.
                val uri = Uri.parse("https://wa.me/${whatsappNumber(draft.number)}?text=" + Uri.encode(draft.body))
                context.launch(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
                return ActionResult(true, Replies.whatsappReady(draft.contactName))
            }
            // Telegram and Instagram take shared text and let the user pick the chat. CLEAR_TOP: if the app is
            // already open from an earlier share, Android would just bring it forward and drop this message.
            context.launch(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, draft.body).setPackage(pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
            return ActionResult(true, Replies.shareReady(label(draft.channel), draft.contactName))
        }

        if (!context.has(Manifest.permission.SEND_SMS)) return ActionResult(false, Replies.MISSING_PERMISSION)
        val sms = context.getSystemService(SmsManager::class.java)
        sms.sendMultipartTextMessage(draft.number, null, sms.divideMessage(draft.body), null, null)
        ctx.draft = null
        return ActionResult(true, Replies.sending(draft.contactName))
    }

    private fun read(tool: VegaLine.Tool, ctx: DialogContext): ActionResult {
        val draft = ctx.draft
        if (tool.arg("target") == "draft" && draft != null) {
            return ActionResult(true, Replies.readDraft(draft.contactName, draft.body), followUp = true)
        }
        // Reading incoming messages needs the NotificationListenerService.
        return ActionResult(false, Replies.READ_MESSAGES_LATER)
    }

    private fun privacy(tool: VegaLine.Tool, ctx: DialogContext): ActionResult {
        val mode = PrivacyMode.entries.firstOrNull { it.key == tool.arg("mode") } ?: PrivacyMode.ASK
        settings.privacy = mode
        ctx.privacy = mode
        return ActionResult(true, Replies.privacy(mode))
    }

    private fun installedPackage(channel: String): String? = when (channel) {
        "whatsapp" -> listOf(Packages.WHATSAPP, Packages.WHATSAPP_BUSINESS)
        "telegram" -> listOf(Packages.TELEGRAM, "org.thunderdog.challegram")
        "instagram" -> listOf(Packages.INSTAGRAM)
        else -> emptyList()
    }.firstOrNull { context.isInstalled(it) }

    internal companion object {
        val CHANNELS = setOf("sms", "whatsapp", "telegram", "instagram")

        // 3 Dec phone test: "send message to yash I am coming late today on whatsapp" sent "… today on whatsapp".
        // English "on/via/using WhatsApp" or Hindi "WhatsApp pe/par/se (bhejo)" at the very end of the message.
        private const val APP_WORD = """(whatsapp|whats\s*app|telegram|instagram|insta|sms|text\s+message)"""
        private val APP_AT_END = Regex(
            // "on what's up": how speech-to-text sometimes writes "on WhatsApp".
            """[\s,.]+(?:on|via|in|using|through|over|by)\s+(?:$APP_WORD|(what'?s\s*(?:app|up)))(?:\s+please)?[\s.!]*$|""" +
                """[\s,.]+$APP_WORD\s+(?:pe|par|mein|se)(?:\s+(?:bhejo|bhej\s+do|bhejiye|bhej\s+dijiye|karo|kar\s+do|kariye))?[\s.!]*$""",
            RegexOption.IGNORE_CASE,
        )
        // Part of the message itself: "call me on WhatsApp", "ping you on Insta".
        private val REACH_ME = Regex("""\b(?:me|you|us|him|her|them)\s*$""", RegexOption.IGNORE_CASE)

        /** The message without a trailing "on WhatsApp", and that app; the message unchanged if there is none. */
        fun appAtEnd(body: String): Pair<String, String?> {
            val m = APP_AT_END.find(body) ?: return body to null
            val rest = body.substring(0, m.range.first).trim()
            if (rest.isEmpty() || REACH_ME.containsMatchIn(rest)) return body to null
            val word = m.groupValues.drop(1).first { it.isNotEmpty() }.lowercase()
            val app = when {
                word.startsWith("what") -> "whatsapp"
                word == "telegram" -> "telegram"
                word.startsWith("insta") -> "instagram"
                else -> "sms"
            }
            return rest to app
        }
        val PICK_IN_APP = setOf("telegram", "instagram")

        fun label(channel: String) = when (channel) {
            "whatsapp" -> "WhatsApp"
            "telegram" -> "Telegram"
            "instagram" -> "Instagram"
            else -> "SMS"
        }

        val LONE_I = Regex("""\bi\b""")

        /** "i'm coming late" → "I'm coming late" (speech-to-text often returns lowercase). */
        fun tidy(text: String): String =
            text.trim().replace(LONE_I, "I").replaceFirstChar { it.uppercase() }

        fun join(body: String, addition: String): String {
            val base = body.trimEnd()
            val separator = if (base.lastOrNull() in listOf('.', '!', '?')) " " else ". "
            return base + separator + addition
        }

        /** wa.me needs the number with country code and digits only. */
        fun whatsappNumber(number: String): String {
            // "09812345678" and "0091 98123 45678" are saved too; leading zeros are trunk or international prefixes.
            val digits = number.filter { it.isDigit() }.trimStart('0')
            return if (digits.length == 10) "91$digits" else digits
        }
    }
}
