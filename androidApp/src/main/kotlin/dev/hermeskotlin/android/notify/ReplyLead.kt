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
private val LIST_PREFIX = Regex("""^(?:[-*+]|\d{1,9}[.)])(?:[ \t]+|$)""")
private val HEADING_LINE = Regex("""^#{1,6}(?:[ \t]+.*)?$""")
private val CODE_INDENT = Regex("""^(?: {4}| {0,3}\t)""")
private val CODE_SPAN = Regex("""(`++)([^\n]*?)\1""")
private val POSSIBLE_PATH = Regex("""(?<!\d)/|/(?!\d)|\\""")
private val FILE_SUFFIX = Regex("""\.[A-Za-z0-9]{1,12}$""")
private val INTRO_FENCE = Regex("""[:：]\h*(?=```|~~~)""")
private val THEMATIC_BREAK = Regex("""([-*_])(?:[ \t]*\1){2,}+""")
private val SIGN_OFF = Regex("""(?i)(thanks|thank you|cheers|best|regards|best regards)[!.,]?|[—–]\s+.+|sent from .+""")
private val CLOSING_OFFER = Regex(
    """(?i)(?:please\s+)?let\s+me\s+know\s+(?:if|whether|what|how|when)\b.*""" +
        """|feel\s+free\s+to\b.*""" +
        """|(?:i['\u2019]m\s+)?happy\s+to\s+(?!(?:report|confirm|announce|say)\b).*""" +
        """|(?:would\s+you\s+like|do\s+you\s+want|want)\s+me\s+to\b.*""" +
        """|if\s+you(?:\s+would|['\u2019]d)?\s+like\b.*""" +
        """|if\s+you\s+(?:want|need)\b.*""",
)

private fun openingFence(line: String): String? {
    if (!line.startsWith("```") && !line.startsWith("~~~")) return null
    val marks = line.takeWhile { it == line.first() }
    // A backtick fence's info string cannot contain backticks. An inline span can start the line.
    if (marks.first() == '`' && line.indexOf('`', marks.length) >= 0) return null
    return marks
}

private fun hasProseWord(prose: String): Boolean = prose.split(' ', '\t', '\u00A0', '\u3000').any { word ->
    // CJK prose can run straight into a path or contain a slash without spaces.
    val path = POSSIBLE_PATH.containsMatchIn(word)
    if (path && FILE_SUFFIX.containsMatchIn(word)) return@any false
    word.any { it.isLetterOrDigit() && (!path || it.code > 0x7F) }
}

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
    var fenceQuoteDepth = 0
    var atStart = false
    var result: String? = null
    for (raw in text.lineSequence()) {
        // Keep code indentation at every quote depth. Only fence matching ignores it.
        val quote = QUOTE_PREFIX.find(raw)?.value.orEmpty()
        val quoteDepth = quote.count { it == '>' }
        val content = raw.drop(quote.length)
        val line = content.trim()
        if (fence != null) {
            // A quote can end before its closing fence. A deeper quoted example never closes ours.
            if (quoteDepth <= fenceQuoteDepth && line.startsWith(fence) && line.all { it == line.first() }) fence = null
            continue
        }
        val indented = CODE_INDENT.containsMatchIn(content)
        val list = if (indented) "" else LIST_PREFIX.find(line)?.value.orEmpty()
        // Agents also append the opening fence directly to an instruction ("Run: ```bash").
        val opened = openingFence(line.drop(list.length))
            ?: INTRO_FENCE.find(line)?.let { openingFence(line.substring(it.range.last + 1)) }
        if (opened != null) {
            fence = opened
            fenceQuoteDepth = quoteDepth
            atStart = true
        } else if (line.isNotEmpty() && indented) {
            atStart = false
        } else if (THEMATIC_BREAK.matches(line) || (line.startsWith("[") && "]:" in line) ||
            ("<!--" in line && "<!--" in line.replace(CODE_SPAN, " "))
        ) {
            break
        } else if (line.isEmpty() || HEADING_LINE.matches(line)) {
            atStart = true
        } else if (list.isNotEmpty() || line.startsWith('|')) {
            atStart = false
        } else if (atStart) {
            atStart = false
            // Require words outside code and file references. A split span has no safe first line.
            val prose = line.replace(CODE_SPAN, " ").replace(MARKDOWN_LINK, " ").trim()
            if ('`' in prose || prose.startsWith('/') || prose.startsWith('\\')) continue
            if (!hasProseWord(prose)) continue
            // Unwrap spans before toPlainText treats triple backticks as a fence and drops the rest of the line.
            val words = line.replace(CODE_SPAN, "$2").filterNot { it.isISOControl() }.toPlainText().replyTextOrNull() ?: continue
            val plain = words.trim('*', '_', '~', ' ', '\t')
            if (plain.endsWith(':') || plain.endsWith('：')) continue // An introduction to the following list or sample.
            if (plain.any { it.isLetterOrDigit() } && !SIGN_OFF.matches(plain) && !CLOSING_OFFER.matches(plain)) {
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
    val lead = replyLead(preview) ?: return preview
    val lines = preview.splitToSequence('\n').toMutableList()
    if (lines.first().trim() == lead) return preview
    // Details or an offer can follow the result. Move only the last matching line, keeping earlier mentions.
    val at = lines.indexOfLast { it.trim() == lead }
    if (at > 0) {
        lines.removeAt(at)
        if (lines[at - 1].isBlank() && lines.getOrNull(at)?.isBlank() == true) lines.removeAt(at)
    }
    val body = lines.joinToString("\n").trimEnd()
    return "$lead\n\n$body".take(limit).dropLastWhile { it.isHighSurrogate() }
}
