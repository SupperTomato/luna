package dev.hermeskotlin.core.chat

/** One fenced code block of a reply: its language (null when none was named) and its code. */
data class CodeBlock5(val language: String?, val code: String)

/** The web links of one reply's [text], in order, each once ([linksOf]'s rules). */
fun linksIn5(text: String): List<String> = linksOf(listOf(ChatMessage.Assistant("links5", text)))

/**
 * The fenced code blocks of [text] (``` or ~~~, up to three spaces in), in order. As in CommonMark, a fence closes
 * on a line of the same mark at least as long; one left open runs to the end. Blocks of only whitespace are left out.
 */
fun codeBlocksIn5(text: String): List<CodeBlock5> {
    val blocks = mutableListOf<CodeBlock5>()
    var mark: String? = null
    var language: String? = null
    val body = StringBuilder()
    fun close() {
        val code = body.toString().trimEnd('\n')
        if (code.isNotBlank()) blocks += CodeBlock5(language, code)
        body.clear()
        mark = null
        language = null
    }
    for (line in text.lineSequence()) {
        val open = mark
        if (open == null) {
            val found = FENCE.matchEntire(line) ?: continue
            mark = found.groupValues[1]
            language = found.groupValues[2].trim().substringBefore(' ').takeIf { it.isNotEmpty() }
        } else if (CLOSE.matchEntire(line)?.groupValues?.get(1)?.let { it[0] == open[0] && it.length >= open.length } == true) {
            close()
        } else {
            body.append(line).append('\n')
        }
    }
    if (mark != null) close()
    return blocks
}

/** Every link the chat's replies gave, in order, each once. */
fun chatLinks5(messages: List<ChatMessage>): List<String> = linksOf(messages)

/** Every code block of the chat's replies, in order. */
fun chatCodeBlocks5(messages: List<ChatMessage>): List<CodeBlock5> =
    messages.filterIsInstance<ChatMessage.Assistant>().flatMap { codeBlocksIn5(it.text) }

private val FENCE = Regex("""^ {0,3}(`{3,}|~{3,})([^`]*)$""")
private val CLOSE = Regex("""^ {0,3}(`{3,}|~{3,})\s*$""")
