package dev.hermeskotlin.ui.sessions

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import dev.hermeskotlin.core.config.ConfigCatalog
import dev.hermeskotlin.core.config.ConfigControl
import dev.hermeskotlin.core.config.ConfigEntry
import dev.hermeskotlin.core.config.ConfigSchema
import dev.hermeskotlin.core.config.ConfigSummary
import dev.hermeskotlin.core.config.sameConfigValue
import dev.hermeskotlin.core.config.summary
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** Whether a switch is on. One nobody has set is off. */
internal val ConfigEntry.isOn: Boolean get() = (value as? JsonPrimitive)?.booleanOrNull == true

/**
 * Whether the setting reads otherwise than it did as [was]. Nothing, null and no text all read "Not set", and a switch
 * nobody has set reads as one that is off.
 */
internal fun ConfigEntry.readsUnlike(was: ConfigEntry): Boolean = when {
    control == ConfigControl.Toggle -> isOn != was.isOn
    summary() == ConfigSummary.NotSet && was.summary() == ConfigSummary.NotSet -> false
    else -> !sameConfigValue(value, was.value)
}

/**
 * What each setting was before it was first changed on the open page, so the page can say what is changed and put it back.
 * The gateway tells no defaults, and its answer has them filled in already, so this is all there is to compare with: a
 * setting changed elsewhere, or before the page was opened, doesn't count as changed.
 */
@Stable
internal class ConfigChanges {
    /** By key; null for a setting that wasn't in the config at all. */
    private val before = mutableStateMapOf<String, JsonElement?>()

    /** Remembers [entry] as it is, ahead of its first change. */
    fun note(entry: ConfigEntry) {
        if (entry.key !in before) before[entry.key] = entry.value
    }

    /** [entry] as it was, or null while it reads as it did. */
    fun was(entry: ConfigEntry): ConfigEntry? =
        if (entry.key in before) entry.copy(value = before[entry.key]).takeIf(entry::readsUnlike) else null

    /** The keys of the settings that read otherwise in [values] than they did. */
    fun changed(schema: ConfigSchema, values: JsonObject): Set<String> =
        before.keys.filter { key -> ConfigCatalog.entry(key, schema, values)?.let(::was) != null }.toSet()
}

/** How many lines saving [now] over [before] changes. A line that takes another's place is one change, not two. */
internal fun changedLines(before: String, now: String): Int {
    if (before == now) return 0
    val old = before.lines()
    val new = now.lines()
    var oldEnd = old.size
    var newEnd = new.size
    var i = 0
    while (i < oldEnd && i < newEnd && old[i] == new[i]) i++
    var j = i
    while (oldEnd > i && newEnd > j && old[oldEnd - 1] == new[newEnd - 1]) {
        oldEnd--
        newEnd--
    }
    var changed = 0
    while (i < oldEnd && j < newEnd) {
        if (old[i] == new[j]) {
            i++
            j++
            continue
        }
        val (gone, come) = untilAlike(old.subList(i, oldEnd), new.subList(j, newEnd)) ?: break
        changed += maxOf(gone, come)
        i += gone
        j += come
    }
    changed += maxOf(oldEnd - i, newEnd - j)
    // Every line reads the same, and only how they end doesn't.
    return changed.coerceAtLeast(1)
}

/**
 * How many lines of [old] and of [new] to pass over until both go on with the same one: as few as possible, and of as few
 * the most even split, since a line is changed in place more often than one is taken out and another put in further on.
 */
private fun untilAlike(old: List<String>, new: List<String>): Pair<Int, Int>? {
    for (passed in 1..LINES_AHEAD) {
        for (lean in passed % 2..passed step 2) {
            val fewer = (passed - lean) / 2
            val more = passed - fewer
            if (alike(old, fewer, new, more)) return fewer to more
            if (alike(old, more, new, fewer)) return more to fewer
        }
    }
    return null
}

private fun alike(old: List<String>, i: Int, new: List<String>, j: Int): Boolean = i < old.size && j < new.size && old[i] == new[j]

/** How far apart the two texts may run before what is left of them counts as changed. */
private const val LINES_AHEAD = 400
