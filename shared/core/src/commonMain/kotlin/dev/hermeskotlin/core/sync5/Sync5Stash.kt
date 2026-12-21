package dev.hermeskotlin.core.sync5

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.storage.KeyValueStore
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlin.random.Random

/** A draft put aside: its words, and the chat it was typed in (for its label). */
@Serializable
data class Sync5Stashed(
    val id: String,
    val text: String,
    @SerialName("at") val atMillis: Long,
    val gateway: String? = null,
    val profile: String? = null,
    val session: String? = null,
    val title: String? = null,
)

/**
 * Drafts put aside (sync5, B1-9): "Stash draft" sets the composer's words aside and empties it; "Stashed drafts" lists
 * them from every chat, newest first; picking one puts it back, swapping it with what's in the box. Kept on this device
 * only, never in the shared drafts file. The idea is aetherion's composer stash (MIT, sellomakgatho121/aetherion
 * @c05f57a67: web/src/stash.ts, docs/plans/11-composer-stash.md).
 */
class Sync5Stash(private val store: KeyValueStore, private val clock: () -> Long = { getTimeMillis() }, private val random: Random = Random.Default) {
    private val lock = Mutex()
    private val _items = MutableStateFlow<List<Sync5Stashed>?>(null)

    /** Newest first; null until read. */
    val items: StateFlow<List<Sync5Stashed>?> = _items.asStateFlow()

    suspend fun load(): List<Sync5Stashed> = lock.withLock { loadLocked() }

    /** Sets [text] aside (a blank one is ignored); the oldest go past [MAX]. */
    suspend fun stash(text: String, gateway: String?, profile: String?, session: String?, title: String?): Sync5Stashed? {
        if (text.isBlank()) return null
        val item = Sync5Stashed(newId(), text.take(MAX_CHARS), clock(), gateway, profile, session, title?.take(MAX_TITLE))
        lock.withLock { save(listOf(item) + loadLocked()) }
        return item
    }

    /**
     * Takes [id] out to put it back into the composer, setting [typed] (what's in the box now, unless blank) aside in its
     * place, for the same chat. The words to put in the box; null when it's gone.
     */
    suspend fun swap(id: String, typed: String, gateway: String?, profile: String?, session: String?, title: String?): String? = lock.withLock {
        val now = loadLocked()
        val picked = now.firstOrNull { it.id == id } ?: return@withLock null
        val rest = now.filterNot { it.id == id }
        val back = typed.takeIf { it.isNotBlank() }?.let { Sync5Stashed(newId(), it.take(MAX_CHARS), clock(), gateway, profile, session, title?.take(MAX_TITLE)) }
        save(listOfNotNull(back) + rest)
        picked.text
    }

    suspend fun remove(id: String) = lock.withLock { save(loadLocked().filterNot { it.id == id }) }

    private suspend fun loadLocked(): List<Sync5Stashed> {
        _items.value?.let { return it }
        val stored = store.get(KEY)?.let { runCatching { HermesJson.decodeFromString(SERIALIZER, it) }.getOrNull() }.orEmpty()
        return stored.sortedByDescending { it.atMillis }.also { _items.value = it }
    }

    private suspend fun save(list: List<Sync5Stashed>) {
        val kept = list.sortedByDescending { it.atMillis }.take(MAX)
        if (kept.isEmpty()) store.remove(KEY) else store.put(KEY, HermesJson.encodeToString(SERIALIZER, kept))
        _items.value = kept
    }

    private fun newId(): String = clock().toString(36) + "-" + random.nextInt(0, Int.MAX_VALUE).toString(36)

    companion object {
        const val MAX = 50
        const val MAX_CHARS = 20_000
        const val MAX_TITLE = 120
        private const val KEY = "sync5.stash.v1"
        private val SERIALIZER = ListSerializer(Sync5Stashed.serializer())
    }
}
