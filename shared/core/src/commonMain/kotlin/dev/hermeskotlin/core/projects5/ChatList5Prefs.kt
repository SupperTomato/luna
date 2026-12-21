package dev.hermeskotlin.core.projects5

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.storage.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * The chat list's options this port adds, on this device: [byProject] groups the list under project headings
 * (off: today's list), [readableTitles] shows a readable title for a chat named by a raw link or file name (display
 * only; nothing is renamed on the gateway).
 */
@Serializable
data class ChatList5Prefs(val byProject: Boolean = false, val readableTitles: Boolean = true)

class ChatList5PrefsStore(private val store: KeyValueStore) {
    private val mutex = Mutex()
    private var loaded = false
    private val _prefs = MutableStateFlow(ChatList5Prefs())
    val prefs: StateFlow<ChatList5Prefs> = _prefs.asStateFlow()

    suspend fun load() {
        mutex.withLock { stored() }
    }

    suspend fun update(change: (ChatList5Prefs) -> ChatList5Prefs) = mutex.withLock {
        val next = change(stored())
        store.put(KEY, HermesJson.encodeToString(ChatList5Prefs.serializer(), next))
        _prefs.value = next
    }

    private suspend fun stored(): ChatList5Prefs {
        if (loaded) return _prefs.value
        val read = store.get(KEY)?.let { runCatching { HermesJson.decodeFromString(ChatList5Prefs.serializer(), it) }.getOrNull() }
        loaded = true
        if (read != null) _prefs.value = read
        return _prefs.value
    }

    private companion object {
        const val KEY = "projects5.chat_list"
    }
}
