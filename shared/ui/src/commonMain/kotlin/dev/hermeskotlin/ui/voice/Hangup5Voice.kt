package dev.hermeskotlin.ui.voice

import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.handsfree5.HANGUP5_INSTRUCTION
import dev.hermeskotlin.core.handsfree5.Hangup5Turn
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.getString

/**
 * Hermes ends the chained voice chat (Hands-free, Push to talk, Talk) after the person's goodbye (B3-2, Settings ›
 * Voice chat, off by default): each spoken turn carries [HANGUP5_INSTRUCTION] as model-only text, and once a reply
 * with the marker has played to its end the chat ends. Talking over it (a cut-in) or Skip keeps the chat going. Live
 * calls (GPT-Live, on the phone or the watch) are the voice model's own and keep their own goodbye words.
 *
 * VoiceController calls this with one line at each step; the marker itself is never said nor shown (core Hangup5.kt).
 */
internal class Hangup5Voice {
    private val turn = Hangup5Turn()
    private var armedIn: ChatSession? = null
    private var missingSaid = false
    private var missingNow = false

    /** Whether [ChatSession]'s gateway keeps model-only text out of the row; tests stand in for a gateway's answer. */
    internal var carried: (ChatSession) -> Boolean = { it.spokenInstructionsCarried }

    fun chatStarted() {
        newTurn()
        missingSaid = false
        missingNow = false
    }

    /** A new listen: nothing from the last turn ends this one. */
    fun newTurn() {
        turn.newTurn()
        armedIn = null
    }

    /**
     * Before a spoken turn in [session] goes out from message [sentAt]: with [on], the instruction rides it where the
     * gateway keeps model-only text out of the chat; a gateway that can't is said once per chat, after the turn.
     */
    fun beforeSend(session: ChatSession, sentAt: Int, on: Boolean) {
        if (!on) {
            session.spokenTurnInstruction = null
            return
        }
        if (!carried(session)) {
            session.spokenTurnInstruction = null
            if (!missingSaid) {
                missingSaid = true
                missingNow = true
            }
            return
        }
        session.spokenTurnInstruction = HANGUP5_INSTRUCTION
        armedIn = session
        turn.armed(sentAt)
    }

    /** Skip over a reply: a goodbye cut short doesn't end the chat. */
    fun skipped() = turn.skipped()

    /**
     * A turn finished well: true when it was Hermes's goodbye, played to its end, so the chat ends. [note] shows, once,
     * that this gateway can't take the instruction.
     */
    suspend fun endsChat(note: (String) -> Unit): Boolean {
        if (missingNow) {
            missingNow = false
            note(runCatching { getString(Res.string.hf5_goodbye_missing) }.getOrDefault(MISSING))
        }
        val session = armedIn ?: return false
        val state = session.state.value
        return turn.endsAfter({ from -> replyText(state.messages, from) }, state.running)
    }

    private companion object {
        const val MISSING = "This gateway can’t take Hermes’s goodbye instruction, so say “stop” or “goodbye” to end the voice chat."
    }
}
