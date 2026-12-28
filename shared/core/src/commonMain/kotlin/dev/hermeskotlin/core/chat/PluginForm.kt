package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.bots.composeNfc
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** No hidden fields, default answers, dynamic handlers or executable content. */
sealed interface PluginField {
    val id: String
    val label: String

    data class Option(val id: String, val label: String)
    data class Choice(override val id: String, override val label: String, val options: List<Option>) : PluginField
    data class Toggle(override val id: String, override val label: String) : PluginField
    data class Text(override val id: String, override val label: String) : PluginField
}

data class PluginForm(val owner: String, val id: String, val revision: Long, val fields: List<PluginField>) {
    fun accepts(values: Map<String, JsonPrimitive>): Boolean = values.size == fields.size && fields.all { field ->
        val value = values[field.id] ?: return@all false
        when (field) {
            is PluginField.Choice -> value.isString && field.options.any { it.id == value.content }
            is PluginField.Toggle -> value == JsonPrimitive(true) || value == JsonPrimitive(false)
            is PluginField.Text -> value.isString && value.content.length <= MAX_INPUT && value.content.plainLine()
        }
    }

    companion object {
        const val MAX_INPUT = 160
    }
}

private val fieldId = Regex("[a-z][a-z0-9_]{0,31}")
private val revisionNumber = Regex("[1-9][0-9]{0,18}")

private fun String.plainLine(): Boolean = isNotBlank() && indices.none { i ->
    val c = this[i]
    c.isISOControl() || c in '\u2028'..'\u202e' || c in '\u2066'..'\u2069' ||
        (c.isHighSurrogate() && getOrNull(i + 1)?.isLowSurrogate() != true) ||
        (c.isLowSurrogate() && getOrNull(i - 1)?.isHighSurrogate() != true)
}

private fun JsonArray.text(index: Int) = (getOrNull(index) as? JsonPrimitive)?.takeIf { it.isString }?.content

// Compare what the user can see, without changing the displayed label or the signed-off directive.
// Format controls, variation selectors, joiners and blank fillers need no glyph of their own.
private val invisibleLabelChars = Regex(
    """[\p{Cf}\u034F\u115F\u1160\u17B4\u17B5\u180B-\u180F\u2065\u2800\u3164\uFE00-\uFE0F\uFFA0\uFFF0-\uFFF8\x{E0000}-\x{E0FFF}]""",
)
private val labelSpaces = Regex("""\p{Zs}+""")
private val labelGlyph = Regex("""[\p{L}\p{N}\p{P}\p{S}]""")
private fun String.visibleLabel() = composeNfc(replace(invisibleLabelChars, "").trim().replace(labelSpaces, " "))
private fun JsonArray.label(index: Int) = text(index)?.takeIf {
    it.length <= 96 && it.plainLine() && it.visibleLabel().contains(labelGlyph)
}

/**
 * `post_card` permits string attrs only. `fields` is a bounded JSON table of [type, id, label]
 * rows; a choice adds a fourth column of [id, label] pairs. Reject the entire form on any extra
 * column or invalid row, so that what is shown is exactly what the plugin expects back.
 */
internal fun pluginForm(raw: JsonElement?, owner: String?, id: String?): PluginForm? {
    if (owner == null || !pluginName.matches(owner) || id == null || !handle.matches(id)) return null
    val directive = raw as? JsonObject ?: return null
    if (directive.size != 2 || directive.string("name") != "luna-form-v1") return null
    val attrs = directive["attrs"] as? JsonObject ?: return null
    if (attrs.size != 2) return null
    val revision = attrs.string("revision")?.takeIf(revisionNumber::matches)?.toLongOrNull() ?: return null
    val body = attrs.string("fields") ?: return null
    // gateway/plugin_cards.py: 2048 including JSON escaping and separators. Bound nesting before parsing.
    if (body.length > 2048 || attrs.toString().length + 3 > 2048 || !body.shallowTable()) return null
    val rows = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonArray ?: return null
    if (rows.size !in 1..8) return null
    val fields = rows.map { element ->
        val row = element as? JsonArray ?: return null
        val key = row.text(1)?.takeIf(fieldId::matches) ?: return null
        val label = row.label(2) ?: return null
        when {
            row.size == 3 && row.text(0) == "text" -> PluginField.Text(key, label)
            row.size == 3 && row.text(0) == "toggle" -> PluginField.Toggle(key, label)
            row.size == 4 && row.text(0) == "choice" -> {
                val pairs = row[3] as? JsonArray ?: return null
                if (pairs.size !in 2..6) return null
                val options = pairs.map { item ->
                    val pair = item as? JsonArray ?: return null
                    if (pair.size != 2) return null
                    PluginField.Option(pair.text(0)?.takeIf(fieldId::matches) ?: return null, pair.label(1) ?: return null)
                }
                if (options.distinctBy { it.id }.size != options.size ||
                    options.distinctBy { it.label.visibleLabel() }.size != options.size
                ) return null
                PluginField.Choice(key, label, options)
            }
            else -> return null
        }
    }
    if (fields.distinctBy { it.id }.size != fields.size) return null
    return PluginForm(owner, id, revision, fields)
}

private fun String.shallowTable(): Boolean {
    var depth = 0
    var quoted = false
    var escaped = false
    for (c in this) {
        when {
            escaped -> escaped = false
            quoted && c == '\\' -> escaped = true
            c == '"' -> quoted = !quoted
            quoted -> continue
            c == '{' || c == '}' -> return false
            c == '[' -> if (++depth > 4) return false
            c == ']' -> if (--depth < 0) return false
        }
    }
    return depth == 0 && !quoted
}
