package dev.hermeskotlin.core.bots

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.storage.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * How the bots list is sorted on one gateway: by activity (Desktop's order, as before), or [manual], when each group
 * (pinned, the rest, hidden) keeps the [order] the user froze or dragged it into. From hermex's BotInbox (MIT).
 */
@Serializable
data class BotsOrder5(val manual: Boolean = false, val order: List<String> = emptyList())

/** The bots list's sort per gateway, on this device. */
class BotsOrder5Store(private val store: KeyValueStore) {
    private val mutex = Mutex()
    private var loaded = false
    private val _orders = MutableStateFlow<Map<String, BotsOrder5>>(emptyMap())

    /** Every gateway's sort, by its address. */
    val orders: StateFlow<Map<String, BotsOrder5>> = _orders.asStateFlow()

    suspend fun load() {
        mutex.withLock { stored() }
    }

    suspend fun set(gateway: String, order: BotsOrder5) = mutex.withLock {
        val next = stored() + (gateway to order.copy(order = order.order.distinct().take(MAX_NAMES)))
        store.put(KEY, HermesJson.encodeToString(SERIALIZER, next))
        _orders.value = next
    }

    private suspend fun stored(): Map<String, BotsOrder5> {
        if (loaded) return _orders.value
        val all = store.get(KEY)?.let { runCatching { HermesJson.decodeFromString(SERIALIZER, it) }.getOrNull() }.orEmpty()
        loaded = true
        _orders.value = all
        return all
    }

    private companion object {
        const val KEY = "projects5.bots_order"
        const val MAX_NAMES = 500
        val SERIALIZER = MapSerializer(String.serializer(), BotsOrder5.serializer())
    }
}

/**
 * [bots] (pinned first, then the rest, as the roster lists them) in the frozen [order] within each group: pinned stay
 * above the rest, and a bot the order doesn't name yet (new, or just pinned) goes to the end of its group.
 */
fun botsInManualOrder(bots: List<Bot>, order: List<String>): List<Bot> {
    if (order.isEmpty()) return bots
    val at = order.withIndex().associate { it.value to it.index }
    val (pinned, rest) = bots.partition { it.meta.pinned }
    fun List<Bot>.arranged() = withIndex()
        .sortedWith(compareBy<IndexedValue<Bot>> { at[it.value.name] ?: Int.MAX_VALUE }.thenBy { it.index })
        .map { it.value }
    return pinned.arranged() + rest.arranged()
}

/**
 * The order to keep after the list showed [shown] (visible, then hidden): as shown, then the names it kept that aren't
 * listed now (a bot missing from one read keeps its place). [previous] when nothing is listed (still loading).
 */
fun frozenBotsOrder(shown: List<String>, previous: List<String>): List<String> {
    if (shown.isEmpty()) return previous
    return (shown + previous.filterNot { it in shown }).distinct()
}

/** [names] with [name] moved one place up ([up]) or down, within the list; unchanged at an end. */
fun movedBot(names: List<String>, name: String, up: Boolean): List<String> {
    val at = names.indexOf(name)
    val to = if (up) at - 1 else at + 1
    if (at < 0 || to !in names.indices) return names
    return names.toMutableList().apply { add(to, removeAt(at)) }
}
