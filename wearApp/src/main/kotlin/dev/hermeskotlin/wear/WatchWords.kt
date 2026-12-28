package dev.hermeskotlin.wear

/**
 * The end of what is being said, [most] characters of it at most: a voice's words run on, and only the newest are looked
 * at. It starts with a sentence where one begins early enough, so that the lines don't break anew with every word that
 * comes, else with a whole word.
 */
internal fun lastWords(said: String, most: Int): String {
    val words = said.trim()
    if (words.length <= most) return words
    val end = words.takeLast(most)
    val sentence = SentenceEnd.find(end)?.let { it.range.last + 1 }
    if (sentence != null && sentence <= most * 2 / 3) return end.substring(sentence)
    val space = end.indexOf(' ')
    val from = when {
        space in 0..most / 3 -> space + 1
        // A script without spaces is cut where it must be, but never through a character.
        end.first().isLowSurrogate() -> 1
        else -> 0
    }
    return "…" + end.substring(from)
}

private val SentenceEnd = Regex("""[.!?…][)"'”»]*\s+|[。！？]""")

/**
 * A reply as it is read on the watch: its words and paragraphs, without the marks that would style them on a larger
 * screen. Code keeps its own characters, whatever they look like.
 */
internal fun readText(markdown: String): String = Marks.replace(markdown) { mark ->
    val (block, code, link, strong) = mark.destructured
    // Only one of them matched; the others are empty. All four are for a heading's marks, which just go.
    if (strong.isNotEmpty()) readText(strong) else block + code + link
}

private val Marks = Regex(
    listOf(
        // A block of code, and a word of it.
        """```[^\n]*\n([\s\S]*?)```""", """`([^`\n]+)`""",
        // A link's words, and strong ones.
        """\[([^\]\n]+)\]\([^)\s]+\)""", """\*\*(\S(?:[^\n]*?\S)?)\*\*""",
        // A heading's marks, and the one fence left of a block whose other end is in another piece of the reply.
        """(?m:^ {0,3}#{1,6} +)""", """(?m:^ {0,3}```[^\n]*\n?)""",
    ).joinToString("|"),
)
