package dev.hermeskotlin.designsystem.components

/*
 * Hermes ends a voice chat with `::hangup` alone on its goodbye's last line (core handsfree5/Hangup5.kt): the chat
 * never shows it. Code keeps it as written. After getumbrel/murmur @6b747c3c (MIT), shared/message.ts withoutHangup.
 */

private val REPLY_HANGUP5 = Regex("""[^\S\n]*::hangup(?:\{\})?[^\S\n]*$""", RegexOption.MULTILINE)

/** The start of the marker arriving on a line of its own at the end of a reply still being written. */
private val REPLY_HANGUP5_PARTIAL = Regex("""(^|\n)[^\S\n]*::h?a?n?g?u?p?$""")

/** [markdown] without the goodbye marker, outside fenced code. Cheap when there's none: every reply comes here. */
internal fun replyWithoutHangup5(markdown: String): String {
    if (!markdown.contains("::")) return markdown
    return mapProseBlocks(markdown) { block ->
        if (!block.contains("::")) block else block.replace(REPLY_HANGUP5, "").replace(REPLY_HANGUP5_PARTIAL, "$1")
    }
}
