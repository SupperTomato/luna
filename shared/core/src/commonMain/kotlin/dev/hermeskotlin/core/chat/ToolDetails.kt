package dev.hermeskotlin.core.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** What a tool call was given and what it gave back, readable on a phone. */
internal object ToolDetails {

    private val pretty = Json { prettyPrint = true }

    /** The call's arguments: a lone text argument (a command, a query, a path) as itself, else indented JSON. */
    fun input(args: JsonElement?, argsText: String? = null): String? {
        argsText?.trim()?.takeIf { it.isNotEmpty() }?.let { return clip(it) }
        val obj = args as? JsonObject ?: return (args as? JsonPrimitive)?.contentOrNull?.let { fromJsonText(it, ::clip) { parsed -> input(parsed) } }
        if (obj.isEmpty()) return null
        val single = obj.values.singleOrNull() as? JsonPrimitive
        if (single != null && single.isString) return clip(single.content)
        return clip(pretty.encodeToString(JsonElement.serializer(), obj))
    }

    /**
     * The result: the terminal's output or a result's main text when there is one, else indented JSON.
     * A stored tool row is JSON text, so text is parsed first.
     */
    fun output(result: JsonElement?, resultText: String? = null): String? = formattedOutput(result, resultText)?.preview

    class Output(private val text: String, val exit: Int? = null) {
        val clipped get() = text.length > MAX_CHARS
        val preview get() = clipOutput(text, exit)
        val full get() = text + exitSuffix(text, exit)
    }

    fun formattedOutput(result: JsonElement?, resultText: String? = null): Output? {
        val exit = ((result as? JsonObject)?.get("exit_code") as? JsonPrimitive)?.intOrNull
        resultText?.trim()?.takeIf { it.isNotEmpty() }?.let { return Output(unwrapUntrusted(it), exit) }
        return when (result) {
            null, JsonNull -> null
            is JsonPrimitive -> result.contentOrNull?.let { fromJsonText(unwrapUntrusted(it), { text -> Output(text) }) { parsed -> formattedOutput(parsed) } }
            is JsonObject -> MAIN_TEXT
                .firstNotNullOfOrNull { key -> (result[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() } }
                ?.let { text -> Output(text, exit) }
                ?: Output(pretty.encodeToString(JsonElement.serializer(), result), exit)
            else -> Output(pretty.encodeToString(JsonElement.serializer(), result))
        }
    }

    /** A result that reports a failure: an error, `success: false` or a non-zero exit code. */
    fun failed(result: JsonElement?): Boolean {
        val obj = when (result) {
            is JsonObject -> result
            is JsonPrimitive -> result.contentOrNull?.let { runCatching { Json.parseToJsonElement(unwrapUntrusted(it)) }.getOrNull() } as? JsonObject
            else -> null
        } ?: return false
        val error = obj["error"]
        if (error != null && error != JsonNull && (error as? JsonPrimitive)?.contentOrNull?.isNotBlank() != false) return true
        if ((obj["success"] as? JsonPrimitive)?.booleanOrNull == false) return true
        return ((obj["exit_code"] as? JsonPrimitive)?.intOrNull ?: 0) != 0
    }

    /** JSON text through [format]; anything else as it is. */
    private fun <T> fromJsonText(text: String, plain: (String) -> T, format: (JsonElement) -> T?): T? {
        val trimmed = text.trim().takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.first() == '{' || trimmed.first() == '[') {
            runCatching { Json.parseToJsonElement(trimmed) }.getOrNull()?.let { parsed ->
                if (parsed !is JsonPrimitive) return format(parsed)
            }
        }
        return plain(trimmed)
    }

    /**
     * agent/tool_dispatch_helpers.py fences what web, browser and MCP tools bring back (flagged or not)
     * with a note telling the model it's data. The note is for the model; the result is what's inside.
     */
    fun unwrapUntrusted(text: String): String = UNTRUSTED_FRAME.find(text.trim())?.groupValues?.get(1) ?: text

    private val UNTRUSTED_FRAME = Regex("""^<untrusted_tool_result source="[^"]*">\n[^\n]*\n\n([\s\S]*)\n</untrusted_tool_result>$""")

    private fun exitSuffix(text: String, exit: Int?) =
        if (exit == null || exit == 0 || text.endsWith("\nExit code $exit")) "" else "\n\nExit code $exit"

    /** Command results need both ends: the command context, then the diagnostic and its exit code. */
    private fun clipOutput(text: String, exit: Int?): String {
        if (exit == null) return clip(text)
        val suffix = exitSuffix(text, exit)
        if (text.length <= MAX_CHARS) return text + suffix
        val head = text.safeCut(MAX_CHARS / 2)
        val tail = text.safeCut(text.length - MAX_CHARS / 2)
        return text.take(head) + "\n… (${tail - head} characters omitted) …\n" + text.substring(tail) + suffix
    }

    private fun String.safeCut(index: Int) = if (this[index - 1].isHighSurrogate()) index - 1 else index

    /** Keep the prefix format for structured output and arguments. */
    private fun clip(text: String): String {
        if (text.length <= MAX_CHARS) return text
        val end = text.safeCut(MAX_CHARS)
        return text.take(end).trimEnd() + "\n… (${text.length - end} more characters)"
    }

    private val MAIN_TEXT = listOf("output", "content", "result", "text", "stdout", "message", "error")

    private const val MAX_CHARS = 8_000
}
