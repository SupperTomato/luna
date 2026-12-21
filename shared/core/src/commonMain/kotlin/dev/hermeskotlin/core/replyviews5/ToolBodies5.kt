package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.languageOfPath
import dev.hermeskotlin.core.replyviews5.ToolJson5.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A web page a tool found or read: its address, title and a few words from it. Nothing is fetched to make one. */
data class ToolWebPage5(val url: String, val title: String, val excerpt: String = "", val error: String = "") {
    /** The site, as a card names it: `fixture.example` for `https://www.fixture.example/a`. */
    val host: String get() = hostOf(url)

    companion object {
        fun hostOf(url: String): String =
            url.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#')
                .substringAfterLast('@').substringBefore(':').removePrefix("www.").lowercase()
    }
}

/**
 * A tool call's result drawn as what it is, in its expanded row above the raw output (which stays a tap away). Built
 * only from the call's own input and output, as the gateway's tools write them (tools/web_tools.py,
 * tools/builtin/files): no page is fetched for a card.
 */
sealed interface ToolBody5 {
    /** web_search: the results it found, in order. */
    data class Sources(val query: String, val results: List<ToolWebPage5>) : ToolBody5

    /** web_extract and other page readers: the pages it opened. */
    data class Pages(val pages: List<ToolWebPage5>) : ToolBody5

    /**
     * read_file's lines with their numbers, or what write_file wrote (numbered from 1). [more] is how many lines the
     * file has past those shown, when the tool said.
     */
    data class Code(
        val path: String,
        val language: String?,
        val lines: List<Pair<Int, String>>,
        val written: Boolean,
        val more: Int = 0,
    ) : ToolBody5

    /** A list of flat objects (or an object holding one) as a table. */
    data class Rows(val headers: List<String>, val rows: List<List<String>>, val clipped: Boolean) : ToolBody5
}

object ToolBodies5 {
    const val MAX_SOURCES = 12
    const val MAX_PAGES = 8
    const val MAX_CODE_LINES = 400
    const val MAX_ROWS = 100
    const val MAX_COLUMNS = 8
    private const val MAX_EXCERPT = 280

    /** Read tools whose output is `N|line` rows (tools/builtin/files/operations.py `_add_line_numbers`). */
    private val READ_TOOLS = setOf("read_file", "file_read")
    private val WRITE_TOOLS = setOf("write_file", "create_file")
    private val NUMBERED = Regex("""^\s*(\d{1,7})\|(.*)$""")

    /** The body for [tool], or null to show its output as text. Runs while a chat draws: never throws. */
    fun of(tool: ToolActivity): ToolBody5? = runCatching { parse(tool.name, tool.input, tool.output, tool.failed) }.getOrNull()

    fun parse(name: String, input: String?, output: String?, failed: Boolean = false): ToolBody5? {
        if (failed) return null
        val tool = name.lowercase()
        return when {
            tool == "web_search" || tool.endsWith("_web_search") || tool == "search_web" -> sources(input, output)
            tool == "web_extract" || tool.endsWith("_web_extract") || tool == "fetch" -> pages(output)
            tool in READ_TOOLS -> readFile(input, output)
            tool in WRITE_TOOLS -> writeFile(input)
            else -> pages(output)?.takeIf { tool.startsWith("browser") } ?: rows(output)
        }
    }

    /** The pages a reply's finished web searches found, each address once, in the order found: its sources row. */
    fun turnSources(tools: List<ToolActivity>, max: Int = MAX_SOURCES): List<ToolWebPage5> =
        tools.asSequence().filter { !it.running && !it.failed }
            .mapNotNull { (of(it) as? ToolBody5.Sources)?.results }
            .flatten().distinctBy { it.url }.take(max).toList()

    /** The call's arguments as an object, when the row kept them as JSON. */
    private fun args(input: String?): JsonObject? = ToolJson5.parseObject(input)

    private fun sources(input: String?, output: String?): ToolBody5? {
        val root = ToolJson5.parse(output) ?: return null
        val list = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["data"] as? JsonObject)?.get("web") as? JsonArray
                ?: root["data"] as? JsonArray
                ?: root["results"] as? JsonArray
                ?: root["web"] as? JsonArray
            else -> null
        } ?: return null
        val results = webPages(list, MAX_SOURCES) { it.text("description", "snippet", "content") }
        if (results.isEmpty()) return null
        val query = args(input)?.text("query", "q") ?: input?.trim()?.takeUnless { it.startsWith("{") }.orEmpty()
        return ToolBody5.Sources(query.take(200), results)
    }

    private fun pages(output: String?): ToolBody5? {
        val root = ToolJson5.parse(output) ?: return null
        val list = when (root) {
            is JsonArray -> root
            is JsonObject -> root["results"] as? JsonArray ?: (root["data"] as? JsonArray) ?: JsonArray(listOf(root))
            else -> null
        } ?: return null
        val pages = webPages(list, MAX_PAGES) { it.text("content", "raw_content", "text", "description", "snapshot") }
        return pages.takeIf { it.isNotEmpty() }?.let { ToolBody5.Pages(it) }
    }

    private fun webPages(list: JsonArray, max: Int, body: (JsonObject) -> String): List<ToolWebPage5> {
        val seen = HashSet<String>()
        return list.asSequence().mapNotNull { it as? JsonObject }.mapNotNull { o ->
            val url = o.text("url", "link", "href")
            if (!isWebUrl(url) || !seen.add(url)) return@mapNotNull null
            ToolWebPage5(url, o.text("title", "name").take(200), excerpt(body(o)), o.text("error").take(200))
        }.take(max).toList()
    }

    /** A page's first words, without Markdown's heading marks, image stand-ins and runs of blank space. */
    internal fun excerpt(text: String): String {
        if (text.isEmpty()) return ""
        return text.take(MAX_EXCERPT * 4)
            .replace(Regex("""\[IMAGE:[^\]]*]"""), " ")
            // A heading runs on into its text with a dot between, not glued to the next sentence.
            .replace(Regex("""(?m)^\s{0,3}#{1,6}\s+(.*\S)[ \t]*$"""), "$1 ·")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .let { if (it.length > MAX_EXCERPT) it.take(MAX_EXCERPT).trimEnd() + "…" else it }
    }

    private fun isWebUrl(url: String) = url.startsWith("https://") || url.startsWith("http://")

    /** The path a file call names: `path`/`file_path` of its JSON arguments, or the lone argument itself. */
    fun pathOf(input: String?): String? {
        val text = input?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (text.startsWith("{")) return args(text)?.text("path", "file_path", "filename")?.takeIf { it.isNotEmpty() }
        return text.lineSequence().first().trim().takeIf { it.isNotEmpty() && '\n' !in it && it.length < 1024 }
    }

    private fun readFile(input: String?, output: String?): ToolBody5? {
        val text = output?.takeIf { it.isNotBlank() } ?: return null
        val rows = ArrayList<Pair<Int, String>>()
        var unnumbered = 0
        var more = 0
        for (line in text.lineSequence()) {
            val m = NUMBERED.matchEntire(line)
            if (m != null) {
                if (rows.size < MAX_CODE_LINES) rows += m.groupValues[1].toInt() to m.groupValues[2] else more++
            } else if (line.isNotBlank()) {
                // The app's clip note, or a read's trailer: a few are fine; a page of them is not a numbered read.
                if (++unnumbered > 3) return null
            }
        }
        if (rows.isEmpty()) return null
        val path = pathOf(input).orEmpty()
        return ToolBody5.Code(path, languageOfPath(path), rows, written = false, more = more)
    }

    private fun writeFile(input: String?): ToolBody5? {
        val a = args(input) ?: return null
        val path = a.text("path", "file_path")
        val content = (a["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        if (path.isEmpty()) return null
        val all = content.lines()
        val rows = all.take(MAX_CODE_LINES).mapIndexed { i, line -> (i + 1) to line }
        return ToolBody5.Code(path, languageOfPath(path), rows, written = true, more = (all.size - rows.size).coerceAtLeast(0))
    }

    /**
     * A JSON list of flat objects (each value a string, number, boolean or null, nesting kept as compact text), or an
     * object whose one list is such: a table with the union of their keys, first seen first.
     */
    fun rows(output: String?): ToolBody5.Rows? {
        val root = ToolJson5.parse(output) ?: return null
        val list = when (root) {
            is JsonArray -> root
            is JsonObject -> root.values.filterIsInstance<JsonArray>().singleOrNull { it.isNotEmpty() && it.all { e -> e is JsonObject } }
            else -> null
        } ?: return null
        val objects = list.map { it as? JsonObject ?: return null }
        if (objects.size < 2) return null
        // Flat: most values are primitives. A list of nested records reads better as the raw JSON.
        val values = objects.flatMap { it.values }
        if (values.isEmpty() || values.count { it is JsonPrimitive } * 4 < values.size * 3) return null
        val headers = LinkedHashSet<String>()
        objects.forEach { o -> headers.addAll(o.keys) }
        if (headers.size < 2) return null
        val shown = headers.take(MAX_COLUMNS)
        val rows = objects.take(MAX_ROWS).map { o -> shown.map { h -> ToolJson5.cell(o[h] as JsonElement?) } }
        return ToolBody5.Rows(shown, rows, clipped = objects.size > MAX_ROWS || headers.size > MAX_COLUMNS)
    }
}
