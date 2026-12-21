package dev.hermeskotlin.core.replyviews5

import dev.hermeskotlin.core.chat.ToolActivity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A picture a tool call names: a path on the gateway's machine, or a web address. */
data class ToolImageRef5(val source: String, val web: Boolean) {
    /** The file's name, for the viewer's title and a tile's label. */
    val name: String get() = source.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/').ifEmpty { source }
    val host: String get() = if (web) ToolWebPage5.hostOf(source) else ""
}

/**
 * The pictures a tool call is looking at or made, read from its arguments (what `tool.start` carries, so they show
 * while it runs) and its result. Named fields only, as the gateway itself picks a call's picture
 * (agent/terminal_image.py `tool_image_path`): `image_url`, `image_path`, `images[]` (also inside delegate_task's
 * tasks), `reference_image_urls[]`; in a result `image_path`, `screenshot_path`, `image`, and its `meta`. A path counts
 * only when it names a picture file; `data:` addresses are left out (the row's copy is clipped). At most [MAX].
 */
object ToolImages5 {
    const val MAX = 4

    private val ARG_KEYS = listOf("image_url", "image_path", "image", "screenshot_path")
    private val ARG_LISTS = listOf("images", "reference_image_urls", "image_urls")
    private val RESULT_KEYS = listOf("image_path", "screenshot_path", "image", "image_url", "path")
    private val PICTURE = Regex("""\.(png|jpe?g|gif|webp|bmp|heic|heif|avif)$""", RegexOption.IGNORE_CASE)

    /** What [tool]'s arguments name; for a running call, its result's too once it has one. */
    fun of(tool: ToolActivity): List<ToolImageRef5> = runCatching {
        val fromResult = if (tool.failed || tool.generatedImage != null) emptyList() else fromResult(tool.output)
        (fromArgs(tool.name, tool.input) + fromResult).distinctBy { it.source }.take(MAX)
    }.getOrDefault(emptyList())

    /** The pictures [input] (the row's copy of the call's arguments) names. */
    fun fromArgs(name: String, input: String?): List<ToolImageRef5> {
        val text = input?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val args = ToolJson5.parseObject(text)
        if (args == null) {
            // A lone argument kept as itself: vision_analyze's image_url when the question was left out.
            return if (name == "vision_analyze") listOfNotNull(ref(text)) else emptyList()
        }
        val out = ArrayList<ToolImageRef5>()
        fun collect(o: JsonObject) {
            ARG_KEYS.forEach { k -> ref(o[k])?.let(out::add) }
            ARG_LISTS.forEach { k -> (o[k] as? JsonArray)?.forEach { e -> ref(e)?.let(out::add) } }
        }
        collect(args)
        (args["tasks"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::collect) }
        return out.distinctBy { it.source }.take(MAX)
    }

    /** The picture a finished call's result names. */
    fun fromResult(output: String?): List<ToolImageRef5> {
        val root = ToolJson5.parseObject(output) ?: return emptyList()
        val meta = root["meta"] as? JsonObject
        return RESULT_KEYS.flatMap { k -> listOfNotNull(ref(root[k]), meta?.let { ref(it[k]) }) }.distinctBy { it.source }.take(MAX)
    }

    private fun ref(e: JsonElement?): ToolImageRef5? =
        (e as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.let { ref(it) }
            ?: (e as? JsonObject)?.let { o -> ref(o["url"] ?: o["path"]) }

    /** A web address, or an absolute (or `~/`, `file://`) path to a picture file; anything else is no picture. */
    fun ref(raw: String): ToolImageRef5? {
        val s = raw.trim()
        if (s.isEmpty() || s.length > 2048 || s.any { it == '\n' }) return null
        if (s.startsWith("https://") || s.startsWith("http://")) return ToolImageRef5(s, web = true)
        val path = s.removePrefix("file://")
        if (!(path.startsWith("/") || path.startsWith("~/"))) return null
        if (!PICTURE.containsMatchIn(path)) return null
        return ToolImageRef5(path, web = false)
    }
}
