package dev.hermeskotlin.ui.media

/**
 * In-memory snapshots owned by one chat or room. Bound both the number of entries and the
 * combined payload and source strings (a data URL can be larger than its decoded image).
 * The caller still receives an image too large to keep. Accessed on the view model's thread.
 */
internal class MediaByteCache<K>(
    private val budget: Long = 16L * 1024 * 1024,
    private val keepRevision: (K) -> Boolean = { false },
    private val source: (K) -> String,
) {
    private val entries = LinkedHashMap<K, ByteArray?>()
    val keys: Set<K> get() = entries.keys

    operator fun get(key: K): ByteArray? = entries[key]?.also {
        entries.remove(key)
        entries[key] = it
    }

    fun remove(key: K) { entries.remove(key) }
    fun clear() = entries.clear()

    fun retaining(keep: (K) -> Boolean): MediaByteCache<K> {
        val copy = MediaByteCache(budget, keepRevision, source)
        for ((key, bytes) in entries) if (keep(key)) copy.entries[key] = bytes
        return copy
    }

    private fun keyBytes(key: K) = 2L * source(key).length

    fun put(key: K, bytes: ByteArray) {
        entries.remove(key)
        val cost = keyBytes(key)
        if (cost > budget) return
        if (cost + bytes.size > budget && !keepRevision(key)) return
        entries[key] = bytes.takeIf { cost + it.size <= budget }
        if (entries.size > MAX_CACHED_MEDIA) entries.remove(entries.keys.first())

        // At most 24 entries; computing the total here avoids counters drifting on replacement or rotation.
        var used = entries.entries.sumOf { (id, value) -> keyBytes(id) + (value?.size ?: 0) }
        val oldest = entries.entries.iterator()
        while (used > budget && oldest.hasNext()) {
            val entry = oldest.next()
            used -= entry.value?.size ?: 0
            // A late download of an older version must not supersede an evicted picture.
            if (keepRevision(entry.key)) {
                entry.setValue(null)
            } else {
                used -= keyBytes(entry.key)
                oldest.remove()
            }
        }
        // Extremely long paths alone can overflow the budget. Discard the oldest markers too.
        while (used > budget) {
            val id = entries.keys.first()
            used -= keyBytes(id)
            entries.remove(id)
        }
    }

    private companion object {
        const val MAX_CACHED_MEDIA = 24
    }
}
