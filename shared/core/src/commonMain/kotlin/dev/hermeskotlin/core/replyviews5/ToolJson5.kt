package dev.hermeskotlin.core.replyviews5

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * JSON as a tool row holds it: the gateway's output clipped by the app at 8,000 characters (ToolDetails), so a long
 * web_extract or web_search answer often ends mid-string. [parse] reads it whole when it can, else the longest prefix
 * that ends on a closed object, with the brackets still open closed after it: what came through stays readable and
 * nothing is invented.
 */
object ToolJson5 {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    /** The most text read: a row's output is clipped well below this. */
    private const val MAX_TEXT = 200_000

    /** How many cut points are tried, newest first, before giving up. */
    private const val MAX_TRIES = 24

    /** The app's own clip note (ToolDetails.clip), which is not part of the JSON. */
    private val CLIP_NOTE = Regex("""\n… \(\d+ more characters\)\s*$""")

    fun parse(text: String?): JsonElement? {
        val trimmed = text?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_TEXT } ?: return null
        val body = CLIP_NOTE.replace(trimmed, "").trim()
        if (body.first() != '{' && body.first() != '[') return null
        runCatching { json.parseToJsonElement(body) }.getOrNull()?.let { return it }
        return repaired(body)
    }

    fun parseObject(text: String?): JsonObject? = parse(text) as? JsonObject

    /** The longest prefix ending on a `}` that parses once the brackets open before it are closed. */
    private fun repaired(body: String): JsonElement? {
        // One pass records, at each `}` outside a string, which brackets are still open after it.
        val stack = StringBuilder()
        val cuts = ArrayList<Pair<Int, String>>()
        var inString = false
        var escaped = false
        for (i in body.indices) {
            val c = body[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{', '[' -> stack.append(c)
                '}', ']' -> {
                    if (stack.isEmpty()) return null
                    stack.setLength(stack.length - 1)
                    if (c == '}' && stack.isNotEmpty()) {
                        cuts += i to stack.reversed().map { if (it == '{') '}' else ']' }.joinToString("")
                    }
                }
            }
        }
        for ((end, closers) in cuts.asReversed().take(MAX_TRIES)) {
            val candidate = body.substring(0, end + 1) + closers
            runCatching { json.parseToJsonElement(candidate) }.getOrNull()?.let { return it }
        }
        return null
    }

    /** A field as plain text: a string's content, a number or boolean as written, else empty. */
    fun JsonObject.text(vararg keys: String): String =
        keys.firstNotNullOfOrNull { key ->
            (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }.orEmpty()

    /** A cell's text: primitives as written, anything else as compact JSON, capped. */
    fun cell(e: JsonElement?, max: Int = 200): String = when (e) {
        null, is JsonNull -> ""
        is JsonPrimitive -> e.contentOrNull.orEmpty()
        is JsonArray -> if (e.all { it is JsonPrimitive }) e.joinToString(", ") { cell(it) } else e.toString()
        else -> e.toString()
    }.take(max)
}
