package dev.hermeskotlin.android.notify

import dev.hermeskotlin.core.chat.extractReplyMedia
import dev.hermeskotlin.core.chat.replyTextOrNull

/*
 * Result-first reply notifications (upstream #753, MIT). A long agent turn often opens with progress
 * chatter ("Still investigating…") or a code fence; the collapsed notification, the cover screen and the watch
 * show only one line, so that line is the reply's last paragraph of real prose instead.
 */

/** A generated-image cache echo carries no metadata here; drop the whole token before selecting a lead. */
private val GENERATED_IMAGE_ECHO = Regex("""(?m)(?:^|(?<!\h)\h++)\S*/\.hermes/cache/generated/images/\S*""")

private const val COMPACT_LIMIT = 200
private val MARKDOWN_LINK = Regex("!?\\[([^]]*)]\\([^)]*\\)")
private val QUOTE_PREFIX = Regex("""^(?: {0,3}> ?)++""")
private val CODE_INDENT = Regex("""^(?: {4}| {0,3}\t)""")
private val CODE_SPAN = Regex("""(`++)[^\n]*?\1""")
private val POSSIBLE_PATH = Regex("""(?<!\d)/|/(?!\d)|\\""")
private val THEMATIC_BREAK = Regex("""([-*_])(?:[ \t]*\1){2,}+""")
private val SIGN_OFF = Regex("""(?i)(thanks|thank you|cheers|best|regards|best regards)[!.,]?|[—–]\s+.+|sent from .+""")

/**
 * The last prose paragraph of this reply when its [preview] is longer than a collapsed notification shows, or
 * null to keep the preview's own opening (short replies, no prose paragraph, an unfinished fence). Code fences,
 * indented code, quoted fences, markup, sign-offs and generated-image cache paths never lead.
 */
internal fun String.replyLead(preview: String): String? {
    if (preview.length <= COMPACT_LIMIT) return null
    val text = extractReplyMedia(this).first.replace(GENERATED_IMAGE_ECHO, "").trim()
    if (text.length <= COMPACT_LIMIT) return null
    var fence: String? = null
    var atStart = false
    var result: String? = null
    for (raw in text.lineSequence()) {
        // Keep code indentation at every quote depth. Only fence matching ignores it.
        val content = raw.replaceFirst(QUOTE_PREFIX, "")
        val line = content.trim()
        if (fence != null) {
            if (line.startsWith(fence) && line.all { it == line.first() }) fence = null
        } else if (line.startsWith("```") || line.startsWith("~~~")) {
            fence = line.takeWhile { it == line.first() }
            atStart = true
        } else if (line.isNotEmpty() && CODE_INDENT.containsMatchIn(content)) {
            atStart = false
        } else if ("```" in line || "~~~" in line || "<!--" in line || THEMATIC_BREAK.matches(line) ||
            (line.startsWith("[") && "]:" in line)
        ) {
            break
        } else if (line.isEmpty()) {
            atStart = true
        } else if (atStart) {
            atStart = false
            // Require words outside code and file references. A split span has no safe first line.
            val prose = line.replace(CODE_SPAN, " ").replace(MARKDOWN_LINK, " ").trim()
            if ('`' in prose || prose.startsWith('/') || prose.startsWith('\\')) continue
            if (prose.split(' ', '\t').none { word -> word.any { it.isLetterOrDigit() } && !POSSIBLE_PATH.containsMatchIn(word) }) continue
            val words = line.filterNot { it.isISOControl() }.toPlainText().replyTextOrNull() ?: continue
            if (words.any { it.isLetterOrDigit() } && !SIGN_OFF.matches(words)) {
                result = words.take(COMPACT_LIMIT).dropLastWhile { it.isHighSurrogate() }
            }
        }
    }
    return if (fence == null) result else null
}

/**
 * One message that reads result first: [preview] with this reply's lead moved to the top, for styles that show
 * the same text collapsed and expanded (MessagingStyle: bots and the car). Unchanged when there is no lead or the
 * preview already opens with it. The rest stays below the lead, so pairing a push copy on its opening still works.
 */
internal fun String.leadFirst(preview: String, limit: Int): String {
    val lead = replyLead(preview)
    if (lead == null || preview.lineSequence().first() == lead) return preview
    val body = preview.removeSuffix("\n$lead").trimEnd()
    return "$lead\n\n$body".take(limit).dropLastWhile { it.isHighSurrogate() }
}
