package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.replaceOutsideCode
import dev.hermeskotlin.core.replycards.TurnFileChanges

/**
 * File names a reply writes plainly ("I fixed `handler.kt`" without the code marks: "fixed handler.kt") made links to
 * the file, when they name exactly one of the files the reply's own tool calls read or changed. Never inside code
 * (fences, spans), a link or a web address, never a guess: a name two of those files share stays text, and a call's
 * relative path (whose folder the app can't know) links nothing.
 */
object FileMentions5 {
    private val READ_TOOLS = setOf("read_file", "file_read", "view_file", "open_file")
    private const val MAX_PATHS = 300

    /**
     * Group 1: something left as it is (a Markdown link or image, an autolink, a web address). Group 2: a bare name or
     * path with an extension, not part of a longer word, path or address, its sentence punctuation left out.
     */
    private val CANDIDATE = Regex(
        """(!?\[[^\]\n]*]\([^)\n]*\)|<[^<>\s]+>|\b[A-Za-z][A-Za-z0-9+.-]*://[^\s<>]+)|(?<![\w/.~:@\-\\])(~?/?[\w.\-]+(?:/[\w.\-]+)*\.[A-Za-z0-9]{1,10})(?![\w/\-])""",
    )

    /** Absolute (or home-relative) paths [tools] read or changed, each once, newest call last. */
    fun paths(tools: List<ToolActivity>): List<String> {
        val out = LinkedHashSet<String>()
        TurnFileChanges.summarize(tools)?.files?.forEach { out += it.path }
        for (tool in tools) {
            if (tool.failed || tool.running) continue
            val n = tool.name.lowercase()
            if (n in READ_TOOLS || TurnFileChanges.isFileTool(n)) ToolBodies5.pathOf(tool.input)?.let { out += it }
            if (out.size >= MAX_PATHS) break
        }
        return out.map { it.trim() }.filter { openable(it) }
    }

    private fun openable(path: String) =
        (path.startsWith("/") && !path.startsWith("//") || path.startsWith("~/")) && '\n' !in path && path.length < 1024

    /** [markdown] with each bare name that matches exactly one of [paths] linked to it. */
    fun link(markdown: String, paths: List<String>): String {
        if (paths.isEmpty() || markdown.isEmpty()) return markdown
        return runCatching {
            CANDIDATE.replaceOutsideCode(markdown) { groups ->
                if (groups[1].isNotEmpty()) return@replaceOutsideCode groups[0]
                val name = groups[2]
                val target = match(name, paths) ?: return@replaceOutsideCode groups[0]
                "[${escapeLabel(name)}](${destination(target)})"
            }
        }.getOrDefault(markdown)
    }

    /** The one path [name] names: the path itself, or the one path ending in it at a folder boundary. */
    fun match(name: String, paths: List<String>): String? {
        if (name in paths) return name
        // A name the reply wrote with a leading `./` or `/` is still only a tail.
        val tail = name.removePrefix("./").trimStart('/')
        if (tail.isEmpty() || tail.startsWith("~")) return null
        val hits = paths.filter { it.endsWith("/$tail") }.distinct()
        return hits.singleOrNull()
    }

    private fun escapeLabel(s: String) = s.replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]").replace("_", "\\_").replace("*", "\\*")

    /** A link destination GatewayFile.fromLink reads back: `file://` and the path, escaped where Markdown would stop. */
    fun destination(path: String): String {
        val escaped = buildString {
            for (c in path) when (c) {
                ' ' -> append("%20")
                '(' -> append("%28")
                ')' -> append("%29")
                '<' -> append("%3C")
                '>' -> append("%3E")
                '%' -> append("%25")
                '#' -> append("%23")
                '?' -> append("%3F")
                else -> append(c)
            }
        }
        return if (escaped.startsWith("~/")) escaped else "file://$escaped"
    }
}
