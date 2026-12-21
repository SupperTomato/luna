package dev.hermeskotlin.core.handsfree5

/*
 * Hermes ends a voice chat itself (B3-2): in a spoken turn the agent is told that, once the person is clearly wrapping
 * up, it answers with a short goodbye and puts `::hangup` alone on its last line. The marker is never said or shown;
 * once the goodbye has played the voice chat ends, unless the person talks over it or skips it.
 *
 * After getumbrel/murmur @6b747c3c (MIT): shared/voice.ts (HANGUP_NOTE), shared/message.ts (hangsUp, withoutHangup).
 */

/** What a spoken turn tells the agent, for the model only (never the chat's row); in English, as the other notes. */
const val HANGUP5_INSTRUCTION =
    "(This is a spoken voice chat. When the person is clearly ending it (saying goodbye, or that this is all for now), " +
        "answer with a short goodbye in their language and put ::hangup alone on the last line: the voice chat ends once " +
        "your goodbye is said. Use it only then, never to end a chat they want to go on with.)"

/** The marker at the end of a line, or alone on one; `::hangup{}` too (murmur's directive form). */
private val HANGUP = Regex("""[^\S\n]*::hangup(?:\{\})?[^\S\n]*$""", RegexOption.MULTILINE)

/** The start of a marker still arriving, at the very end of a reply being written, on a line of its own or after a space. */
private val PARTIAL = Regex("""(^|\s):(?::h?a?n?g?u?p?)?$""")

/** Whether [reply] ends the voice chat: it carries the marker. */
fun hangup5In(reply: String): Boolean = reply.contains("::hangup") && HANGUP.containsMatchIn(reply)

/**
 * [text] without the marker (its line's break stays, so what was voiced before never shrinks). [streaming]: a reply still being written, whose
 * last characters could be the start of one (`::hang`), holds them back so they never flash or get said.
 */
fun withoutHangup5(text: String, streaming: Boolean = false): String {
    if (!text.contains("::") && !(streaming && text.endsWith(":"))) return text
    var out = text.replace(HANGUP, "")
    if (streaming) out = out.replace(PARTIAL, "$1")
    return out
}

/**
 * The model's text for a spoken turn: the words said ([body]), after any thread [context], with [instruction] after
 * them. Null when there's nothing to add, so the plain text goes as it is.
 */
fun hangup5ApiText(context: String?, body: String, instruction: String?): String? {
    if (context == null && instruction.isNullOrBlank()) return null
    val said = (context ?: "") + body
    return if (instruction.isNullOrBlank()) said else "$said\n\n$instruction"
}

/**
 * One chained voice chat's goodbye, turn by turn: [newTurn] at each listen, [armed] once a spoken turn carried the
 * instruction (from message [sentAt]), [skipped] when the person tapped Skip over its reply. [endsAfter] then says
 * whether the reply that just played was Hermes's goodbye.
 */
class Hangup5Turn {
    private var armedAt: Int? = null
    private var skippedNow = false

    fun newTurn() {
        armedAt = null
        skippedNow = false
    }

    fun armed(sentAt: Int) {
        armedAt = sentAt
        skippedNow = false
    }

    /** A tap over the reply: the goodbye wasn't heard to its end, so the chat stays. */
    fun skipped() {
        skippedNow = true
    }

    /**
     * Whether the turn armed at [armed] ended with a goodbye that played to its end: [replySince] is everything the
     * agent wrote since then, [running] whether its turn still runs (a marker mid-turn doesn't end anything yet).
     */
    fun endsAfter(replySince: (Int) -> String, running: Boolean): Boolean {
        val at = armedAt ?: return false
        if (skippedNow || running) return false
        return runCatching { hangup5In(replySince(at)) }.getOrDefault(false)
    }
}
