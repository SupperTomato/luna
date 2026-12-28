package dev.hermeskotlin.core.memorybots

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.storage.KeyValueStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlin.time.Clock

/** Which agent document a version belongs to: SOUL.md, a skill's SKILL.md, a memory entry. */
enum class DocKind { Soul, Skill, Memory }

/**
 * One document on one gateway and profile, as versions are kept by: [path] names it within the profile
 * (`SOUL.md`, a skill's node id, a memory entry's id).
 */
data class DocRef(val gateway: String, val profile: String?, val kind: DocKind, val path: String, val label: String = path) {
    val key: String get() = listOf(gateway, profile.orEmpty(), kind.name, path).joinToString("\u0001")
}

/** An earlier text of a document, kept on this device when it was replaced from here. */
@Serializable
data class DocVersion(
    val text: String,
    val savedAt: Long,
    val note: String? = null,
    // Older versions were clipped without a flag. At the old limit, don't offer a potentially lossy restore.
    val truncated: Boolean = text.length >= DocumentVersions.MAX_CHARS,
)

/** Where a document's versions live: the key it's stored under, and when it was last written (to drop the oldest). */
@Serializable
private data class DocIndexEntry(
    val key: String,
    val storeKey: String,
    val label: String,
    val touched: Long,
    val successor: String? = null,
)

/**
 * Earlier versions of agent documents edited from this app, kept on this device only (never sent anywhere): when a
 * save replaces SOUL.md, a skill or a memory entry, the text it replaces is captured here. Up to [MAX_VERSIONS] per
 * document and [MAX_DOCS] documents, each text cut at [MAX_CHARS]; the least recently changed document goes first.
 * Reimplemented after clawket's document-versions (AGPL; no code copied).
 */
class DocumentVersions(private val store: KeyValueStore, private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() }) {
    private val mutex = Mutex()

    /** Keeps the replaced [text]. A successful memory edit can give the same entry a different node id. */
    suspend fun capture(doc: DocRef, text: String, note: String? = null, replacement: String? = null) = mutex.withLock {
        if (text.isBlank()) return@withLock
        val truncated = text.length > MAX_CHARS
        val kept = if (truncated) text.take(MAX_CHARS).trimEnd { it.isHighSurrogate() } else text
        val index = index().toMutableList()
        val entry = index.findVersion(doc, text)
        val storeKey = entry?.storeKey ?: run {
            val base = PREFIX + fnv(doc.key)
            // A prior history may still occupy this storage key after following a changed fingerprint.
            var candidate = base
            var suffix = 0
            while (index.any { it.storeKey == candidate }) candidate = "$base.${++suffix}"
            candidate
        }
        val versions = if (entry == null) emptyList() else read(storeKey)
        val next = doc.memoryLink(replacement)
        val same = versions.firstOrNull()?.let { it.text == kept && it.truncated == truncated } == true
        if (!same) {
            val updated = (listOf(DocVersion(kept, now(), note, truncated)) + versions).take(MAX_VERSIONS)
            store.put(storeKey, HermesJson.encodeToString(VERSIONS, updated))
        } else if (entry?.successor == next) return@withLock
        if (entry != null) index.remove(entry)
        index.add(0, DocIndexEntry(doc.key, storeKey, doc.label, now(), next))
        while (index.size > MAX_DOCS) store.remove(index.removeAt(index.lastIndex).storeKey)
        writeIndex(index)
    }

    /** [doc]'s earlier versions, newest first. */
    suspend fun list(doc: DocRef, current: String? = null): List<DocVersion> = mutex.withLock {
        index().findVersion(doc, current)?.let { read(it.storeKey) }.orEmpty()
    }

    /** Forgets [doc]'s versions. */
    suspend fun clear(doc: DocRef, current: String? = null) = mutex.withLock {
        val index = index().toMutableList()
        val entry = index.findVersion(doc, current) ?: return@withLock
        store.remove(entry.storeKey)
        index.remove(entry)
        writeIndex(index)
    }

    // The graph's fingerprint changes with the text. Never guess a gateway fingerprint or follow a slot alone:
    // link only this gateway/profile/source/index and the text Luna actually saved. Not used for wire mutations.
    private fun DocRef.memoryLink(text: String?): String? {
        if (kind != DocKind.Memory || text == null) return null
        val slot = MEMORY_ID.matchEntire(path)?.groupValues?.get(1) ?: return null
        return copy(path = slot).key + "\u0001" + fnv(text.replace("\r\n", "\n"))
    }

    private fun List<DocIndexEntry>.findVersion(doc: DocRef, text: String?): DocIndexEntry? {
        val link = doc.memoryLink(text)
        if (link != null) firstOrNull { it.successor == link }?.let { return it }
        return firstOrNull { it.key == doc.key && (link == null || it.successor == null) }
    }

    private suspend fun read(storeKey: String): List<DocVersion> =
        store.get(storeKey)?.let { runCatching { HermesJson.decodeFromString(VERSIONS, it) }.getOrNull() }.orEmpty()

    private suspend fun index(): List<DocIndexEntry> =
        store.get(INDEX_KEY)?.let { runCatching { HermesJson.decodeFromString(INDEX, it) }.getOrNull() }.orEmpty()

    private suspend fun writeIndex(index: List<DocIndexEntry>) {
        if (index.isEmpty()) store.remove(INDEX_KEY) else store.put(INDEX_KEY, HermesJson.encodeToString(INDEX, index))
    }

    companion object {
        const val MAX_VERSIONS = 12
        const val MAX_DOCS = 40
        const val MAX_CHARS = 50_000
        private const val INDEX_KEY = "memorybots.versions.index"
        private const val PREFIX = "memorybots.versions."
        private val MEMORY_ID = Regex("""(memory:[^:]+:[0-9]+)(?::[^:]+)?""")
        private val VERSIONS = ListSerializer(DocVersion.serializer())
        private val INDEX = ListSerializer(DocIndexEntry.serializer())

        /** FNV-1a, 64 bit, as hex: a short stable store key for a document. */
        internal fun fnv(text: String): String {
            var hash = -0x340d631b7bdddcdbL
            for (byte in text.encodeToByteArray()) {
                hash = hash xor (byte.toLong() and 0xff)
                hash *= 0x100000001b3L
            }
            return hash.toULong().toString(16)
        }
    }
}
