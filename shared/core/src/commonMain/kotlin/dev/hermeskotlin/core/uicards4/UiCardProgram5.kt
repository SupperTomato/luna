package dev.hermeskotlin.core.uicards4

import dev.hermeskotlin.core.storage.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * A live ```ui card: the root carries named `state` (an object of numbers, text, true/false or lists) and may carry
 * `code` (functions `derive(state)` and the handlers its inputs and buttons name with `on`); components `bind`
 * properties to expressions over the state. It runs in a sandboxed worker with no network ([CARD_RUNTIME5_JS]), so an
 * input recomputes the card without a new turn. A card without state or code is drawn as it always was.
 *
 * [card] is the tree as JSON for the runtime, [start] its starting state, [key] names the card within its chat.
 */
class UiCardProgram5 private constructor(val card: JsonObject, val start: JsonObject, val title: String?, val key: String) {

    companion object {
        /** How long one load or event may run before its worker is stopped. */
        const val EVENT_MS = 500L

        /** An answer longer than this is dropped (and its card keeps its last drawing). */
        const val MAX_ANSWER = 150_000

        /** At most this many named values in a card's state. */
        const val MAX_STATE = 40

        /** [root]'s program, or null when it has none (it's a card as before). Never throws. */
        fun of(root: UiCardNode): UiCardProgram5? = runCatching {
            val state = root.props["state"] as? JsonObject
            val code = (root.props["code"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            if (state == null && code == null) return@runCatching null
            val start = JsonObject((state ?: JsonObject(emptyMap())).entries.take(MAX_STATE).associate { it.key to it.value })
            val card = toJson(root)
            UiCardProgram5(card, start, root.string("title"), "c" + stableHash(card.toString()))
        }.getOrNull()

        /** [node] back as the JSON it was written as. */
        fun toJson(node: UiCardNode): JsonObject = JsonObject(buildMap {
            put("type", JsonPrimitive(node.type))
            node.id?.let { put("id", JsonPrimitive(it)) }
            putAll(node.props)
            if (node.children.isNotEmpty()) put("children", JsonArray(node.children.map(::toJson)))
        })

        /**
         * The runtime's answer [text]: its card checked with the same rules as any card the agent writes (null when it
         * fails them, so the last drawing stays), its state and what went wrong. Null for no answer at all.
         */
        fun answer(text: String?): CardAnswer5? = runCatching {
            if (text == null || text.length > MAX_ANSWER) return@runCatching null
            val reply = Json.parseToJsonElement(text) as? JsonObject ?: return@runCatching null
            val errors = (reply["errors"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.take(300) }.take(20)
            if ((reply["timeout"] as? JsonPrimitive)?.booleanOrNull == true) return@runCatching CardAnswer5(null, null, errors, timedOut = true)
            val card = (reply["card"] as? JsonObject)?.let { UiFenceCards.parseOrNull(it.toString()) }
            CardAnswer5(card, reply["state"] as? JsonObject, errors, timedOut = false)
        }.getOrNull()

        /**
         * One short line for the agent naming what the user changed from the card's starting state ("Recipe:
         * servings=6, units=metric"); null when nothing differs.
         */
        fun changes(title: String?, start: JsonObject, now: JsonObject): String? {
            val changed = now.entries.filter { (name, value) -> name in start && start[name] != value }
                .take(8).joinToString(", ") { (name, value) -> "$name=${shown(value)}" }
            if (changed.isEmpty()) return null
            return (title?.take(60)?.let { "$it: " } ?: "") + changed
        }

        private fun shown(value: JsonElement): String = when (value) {
            is JsonPrimitive -> if (value.isString) value.content.replace('\n', ' ').take(60)
            else value.doubleOrNull?.let { d -> if (d == d.toLong().toDouble()) d.toLong().toString() else d.toString() } ?: value.content
            is JsonArray -> value.take(10).joinToString("|", "[", "]") { shown(it) }
            else -> value.toString().take(60)
        }

        /** A hash that is the same on every platform and run (String.hashCode is, but is short): FNV-1a 64. */
        internal fun stableHash(text: String): String {
            var hash = -0x340d631b7bdddcdbL
            for (c in text) {
                hash = hash xor c.code.toLong()
                hash *= 0x100000001b3L
            }
            return hash.toULong().toString(16)
        }
    }
}

/** What the runtime answered: the card to draw ([card] null: keep the last), the [state] to keep, [errors]. */
data class CardAnswer5(val card: UiCardNode?, val state: JsonObject?, val errors: List<String>, val timedOut: Boolean)

/**
 * The values each live card holds, per chat, kept on this device ([store]) so a card opens as the user left it. Saved
 * only for a stored chat ([sessionId] known).
 */
class CardState5Store(private val store: KeyValueStore) {
    suspend fun saved(sessionId: String, cardKey: String): JsonObject? =
        runCatching { store.get(key(sessionId, cardKey))?.let { Json.parseToJsonElement(it) as? JsonObject } }.getOrNull()

    suspend fun save(sessionId: String, cardKey: String, state: JsonObject) {
        val text = state.toString()
        if (text.length <= UiCardProgram5.MAX_ANSWER) store.put(key(sessionId, cardKey), text)
    }

    private fun key(sessionId: String, cardKey: String) = "chat5.card.v1.$sessionId.$cardKey"
}

/**
 * The card values the user changed since the chat's last prompt, told to the agent once with the next prompt in that
 * chat ([cardState5Outgoing]). Kept in memory: after a restart the cards keep their values, but a change not yet told
 * is not told.
 */
object CardState5Notes {
    /** Per chat, per card: the change not yet told (null: back to its start). */
    private val pending = MutableStateFlow(emptyMap<String, Map<String, String?>>())

    /** Card [cardKey] in chat [sessionId] now differs from its start by [line] (null: back to its start). */
    fun changed(sessionId: String, cardKey: String, line: String?) =
        pending.update { all -> all + (sessionId to (all[sessionId].orEmpty() + (cardKey to line))) }

    /** The note for chat [sessionId]'s next prompt, or null. */
    fun note(sessionId: String?): String? {
        val lines = sessionId?.let { pending.value[it] }?.values?.filterNotNull().orEmpty()
        return if (lines.isEmpty()) null else "$CARD_STATE5_TAG ${lines.joinToString("; ").take(600)}"
    }

    /** [note] went with a prompt: those changes are told (one made meanwhile stays). */
    fun told(sessionId: String, note: String) = pending.update { all ->
        val lines = all[sessionId]?.values?.filterNotNull().orEmpty()
        if (lines.isNotEmpty() && "$CARD_STATE5_TAG ${lines.joinToString("; ").take(600)}" == note) all - sessionId else all
    }
}

/** Starts the line that tells the agent the card values the user set. */
const val CARD_STATE5_TAG = "[Card values the user set in Luna]"

/** [text] with [note] after it, as it goes to the agent. */
fun cardState5Outgoing(note: String?, text: String): String = if (note == null || text.isBlank()) text else "$text\n\n$note"

/** [text] without a card-values note at its end: what the bubble shows. Null when it carries none. */
fun cardState5Shown(text: String): String? {
    val at = text.lastIndexOf("\n\n$CARD_STATE5_TAG ")
    return if (at < 0 || text.indexOf('\n', at + 2) >= 0) null else text.substring(0, at)
}
