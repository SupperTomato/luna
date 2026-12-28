package dev.hermeskotlin.core.chat

import dev.hermeskotlin.core.auth.sha256
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.effectiveSpendKeys
import dev.hermeskotlin.core.rpc.spendAccount
import dev.hermeskotlin.core.rpc.spendLaunchProfile
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.spendKey
import dev.hermeskotlin.core.storage.KeyValueStore
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.builtins.ListSerializer
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** A prompt written while the gateway couldn't be reached, waiting to go to chat [storedSessionId] (null: a new one). */
@Serializable
data class OutboxEntry(
    val id: String,
    val gateway: String,
    val profile: String? = null,
    val storedSessionId: String? = null,
    val text: String,
    val createdAtMillis: Long,
    // Written before submit. A restart with no answer must never automatically replay this prompt.
    val reviewOnly: Boolean = false,
    // A deliberate hold, unlike an interrupted submit whose delivery is in doubt.
    val pausedForTransfer: Boolean = false,
    @Transient internal val origin: String? = null,
    // A protected offline prompt must not auto-send through another sign-in on reconnect.
    val spendAccount: String? = null,
    // Offline we don't know which name aliases the launch profile. Null marks an ambiguous login.
    val spendAliases: Map<String, String?> = emptyMap(),
)

/**
 * The offline outbox: a prompt sent while the gateway can't be reached waits here (kept across restarts) instead of
 * failing, and goes once the link is back, in the order written, through the chat's own send. Only a prompt that never
 * left the phone is queued, so a later send can't make a second copy: one whose delivery is in doubt stays with its
 * chat's delivery check, which never sends by itself.
 *
 * It goes when its chat is the one open (an open chat is where a send has its bubble and its checks): mostly the chat
 * it was written in, still open when the link returns. One left behind waits until its chat is opened again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OfflineOutbox(
    private val store: KeyValueStore,
    private val connection: GatewayConnection,
    private val host: ChatHost,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { getTimeMillis() },
) {
    private val lock = Mutex()
    private val _entries = MutableStateFlow<List<OutboxEntry>>(emptyList())
    // A submit can wait on the gateway. Reserve just that prompt, leaving later ones available for Edit.
    private val sending = MutableStateFlow<OutboxEntry?>(null)
    private val windows = MutableStateFlow(setOf(host))

    /** The app host lives for the process; extra hosts live only as long as their window's view model. */
    fun follow(window: ChatHost, lifetime: CoroutineScope) {
        if (window === host) return
        windows.update { it + window }
        lifetime.coroutineContext.job.invokeOnCompletion { windows.update { it - window } }
    }

    private fun ChatHost.openChat(): Flow<ChatSession?> =
        combine(session, ownerVersion) { chat, owner -> chat?.takeIf { it.ownerVersion == owner } }
            .flatMapLatest { chat ->
                chat?.state?.map { it.storedSessionId }?.distinctUntilChanged()?.map { chat } ?: flowOf(null)
            }

    private val openChats = windows.flatMapLatest { active ->
        combine(active.map { it.openChat() }) { chats -> chats.filterNotNull() }
    }

    private var loaded = false

    /** The persisted queue, oldest first, including a submit still awaiting its answer. */
    val entries: StateFlow<List<OutboxEntry>> = _entries.asStateFlow()

    /** Whether [offer] takes prompts now: the setting is on and the link isn't up. */
    fun accepting(): Boolean =
        settings.settings.value?.offlineOutbox != false && connection.state.value !is ConnectionState.Connected

    /** What waits for [chat], oldest first. A lost blank chat can only be recovered by explicit Edit. */
    fun waitingFor(chat: ChatSession): List<OutboxEntry> {
        if (!current(chat)) return emptyList()
        return _entries.value.mapNotNull { entry ->
            when {
                entry.id == sending.value?.id -> null
                entry.belongsTo(chat) && entry.forWindow(chat) -> entry
                entry.recoverableIn(chat) -> entry.copy(reviewOnly = true)
                else -> null
            }
        }
    }

    /** Only prompts that can still be taken back into this chat's composer. */
    fun editable(chat: ChatSession): Flow<List<OutboxEntry>> =
        combine(_entries, sending, openChats) { _, _, _ -> waitingFor(chat) }.distinctUntilChanged()

    /**
     * Keeps [text] for [chat] when [accepting]; true when it was kept, so the caller doesn't send it. Attachments
     * aren't kept (they'd have to be uploaded first): a prompt with files is sent, or fails, as before.
     */
    suspend fun offer(chat: ChatSession, text: String): Boolean {
        if (text.isBlank() || !accepting() || !current(chat)) return false
        edit { all ->
            val limits = settings.settings.value?.ops4Device?.spendLimits
            val key = spendKey(chat.gateway, chat.profile)
            val accounts = limits?.get(key).orEmpty()
            val aliases = effectiveSpendKeys(chat.gateway, chat.profile, null, limits.orEmpty().keys) - key
            all + OutboxEntry(
                id = newId(),
                gateway = chat.gateway.value,
                profile = chat.profile,
                storedSessionId = chat.durableStoredId,
                origin = chat.outboxKey,
                spendAccount = accounts.keys.singleOrNull(),
                spendAliases = limits.orEmpty().filterKeys { it in aliases }.mapValues { it.value.keys.singleOrNull() },
                reviewOnly = limits == null || accounts.size > 1,
                text = text,
                createdAtMillis = clock(),
            )
        }
        return true
    }

    /** Takes [id] back if the chat is still open and its prompt hasn't started sending. */
    suspend fun withdraw(id: String): String? = host.session.value?.let { withdraw(it, setOf(id)).singleOrNull() }

    /** Pulls the selected prompts out in queue order, in one edit even when taking them all back. */
    suspend fun withdraw(chat: ChatSession, ids: Set<String>): List<String> {
        var taken = emptyList<OutboxEntry>()
        edit { all ->
            val available = waitingFor(chat).mapTo(HashSet()) { it.id }
            val (selected, kept) = all.partition { it.id in ids && it.id in available }
            // Edit is not a transfer, even if a prior take was interrupted just before removing the row.
            for (row in selected) if (row.pausedForTransfer) clearTransferProof86(store, row.id)
            taken = selected
            kept
        }
        return taken.map { it.text }
    }

    /** Only the originating chat can prove its account and that this queue item never left the device. */
    fun transferable(chat: ChatSession, entry: OutboxEntry): Boolean =
        entry.origin == chat.outboxKey && entry.belongsTo(chat) && entry.reviewOnly == entry.pausedForTransfer

    /** Reserve only a never-sent row in its original window, under the same lock as delivery. */
    suspend fun pauseForTransfer(chat: ChatSession, entry: OutboxEntry): Boolean =
        changeTransfer(chat, entry, take = false)

    /** A prepared upload isn't visible until its exact paused row has durably left this queue. */
    suspend fun takeForTransfer(chat: ChatSession, entry: OutboxEntry): Boolean =
        changeTransfer(chat, entry, take = true)

    private suspend fun changeTransfer(chat: ChatSession, entry: OutboxEntry, take: Boolean): Boolean {
        var changed = false
        edit { all ->
            if (!transferable(chat, entry) || entry.pausedForTransfer != take ||
                entry !in waitingFor(chat) || entry !in all
            ) return@edit all
            changed = true
            if (take) {
                // Under the delivery/edit lock. The proof alone is insufficient until the row is also gone.
                store.put(transferProofKey86(entry.id), transferProof86(entry))
                all - entry
            } else all.map { if (it == entry) it.copy(reviewOnly = true, pausedForTransfer = true) else it }
        }
        return changed
    }

    fun start() {
        scope.launch {
            lock.withLock { load() }
            // One collector for all windows. A refusal blocks just its head on this socket, including
            // when another pane is on the same saved chat. Never cancel a submit on a window change.
            var socket: ConnectionState.Connected? = null
            val refused = mutableSetOf<String>()
            combine(connection.state, openChats, _entries) { link, chats, _ -> link to chats }
                .collect { (link, chats) ->
                    if (link !is ConnectionState.Connected) return@collect
                    if (socket?.client !== link.client) {
                        socket = link
                        refused.clear()
                    }
                    for (chat in chats) {
                        if (chat.connectedClient() !== link.client) continue
                        val head = _entries.value.firstOrNull { it.belongsTo(chat) } ?: continue
                        if (head.reviewOnly || head.id in refused) continue
                        // Prefer the originating window when the same saved chat is open twice.
                        if (!head.forWindow(chat)) continue
                        deliver(chat, head, link, refused)
                    }
                }
        }
    }

    private fun current(chat: ChatSession): Boolean = windows.value.any {
        it.session.value === chat && it.ownerVersion.value == chat.ownerVersion
    }

    /** Only the reconnect identifies the real alias. A later settings edit can't reassign a queued prompt. */
    private fun OutboxEntry.matchesLogin(link: ConnectionState.Connected): Boolean {
        val limits = settings.settings.value?.ops4Device?.spendLimits ?: return false
        val launch = link.ready.spendLaunchProfile()
        val keys = effectiveSpendKeys(link.gateway, profile, launch, limits.keys + spendAliases.keys)
        val bound = listOfNotNull(spendAccount) + keys.filter { it in spendAliases }.map { spendAliases[it] }
        if (bound.isEmpty()) return keys.none { it in limits }
        val login = link.ready.spendAccount() ?: return false
        return launch != null && bound.all { it == login } &&
            keys.all { it !in limits || limits.getValue(it).keys.singleOrNull() == login }
    }

    private suspend fun deliver(
        chat: ChatSession, entry: OutboxEntry, link: ConnectionState.Connected, refused: MutableSet<String>,
    ) {
        try {
            // Reserve and persist before crossing the network. Edits of later entries retain this marker.
            edit { all ->
                if (!current(chat) || !entry.forWindow(chat) || chat.connectedClient() !== link.client ||
                    all.firstOrNull { it.belongsTo(chat) } != entry) return@edit all
                sending.value = entry
                all.map { if (it.id == entry.id) it.copy(reviewOnly = true) else it }
            }
            if (sending.value !== entry) return
            if (!entry.matchesLogin(link)) return // Keep for explicit Edit.
            val outcome = try {
                if (!current(chat) || chat.connectedClient() !== link.client) SendOutcome.NotSent
                else chat.submitOutbox(entry.text, link.client)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No definite refusal: retain the reservation for manual review, never retry it.
                return
            }
            if (outcome == SendOutcome.NotSent) refused += entry.id
            // Only a durable row survives a reconnect. Until then the window-local key owns the whole
            // queue, including text written after a refusal and before a legacy session is re-created.
            edit { all ->
                val assigned = chat.durableStoredId
                all.mapNotNull { item ->
                    when {
                        item.id == entry.id && outcome != SendOutcome.NotSent -> null // Accepted or checked by its bubble.
                        !item.belongsTo(chat) -> item
                        else -> item.copy(
                            storedSessionId = assigned,
                            reviewOnly = outcome == SendOutcome.Unsettled || (item.id != entry.id && item.reviewOnly),
                        )
                    }
                }
            }
        } finally {
            sending.value = null
        }
    }

    private suspend fun edit(change: suspend (List<OutboxEntry>) -> List<OutboxEntry>) = lock.withLock {
        load()
        val next = change(_entries.value)
        if (next == _entries.value) return@withLock
        if (next.isEmpty()) store.remove(KEY) else store.put(KEY, HermesJson.encodeToString(SERIALIZER, next))
        _entries.value = next
    }

    private suspend fun load() {
        if (loaded) return
        val saved = store.get(KEY)?.let { runCatching { HermesJson.decodeFromString(SERIALIZER, it) }.getOrNull() }.orEmpty()
        // Older timestamp + length ids could repeat after withdrawing and adding in the same millisecond.
        val seen = HashSet<String>()
        // After a crash, editing the interrupted head must not silently release its follow-ups.
        val interrupted = mutableSetOf<Triple<String, String?, String?>>()
        _entries.value = saved.map { entry ->
            val destination = Triple(entry.gateway, entry.profile, entry.storedSessionId)
            if (entry.reviewOnly) interrupted += destination
            entry.copy(
                id = if (seen.add(entry.id)) entry.id else newId(),
                reviewOnly = entry.storedSessionId == null || destination in interrupted,
            )
        }
        loaded = true
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun newId() = "out-${Uuid.random()}"

    private fun OutboxEntry.belongsTo(chat: ChatSession): Boolean {
        if (gateway != chat.gateway.value || profile != chat.profile) return false
        return if (storedSessionId == null) origin == chat.outboxKey else storedSessionId == chat.durableStoredId
    }

    // Even two panes of the same saved chat have separate composers. A stored row is safe to
    // resume elsewhere only once its original window has moved on.
    private fun OutboxEntry.forWindow(chat: ChatSession): Boolean =
        origin == null || origin == chat.outboxKey || windows.value.none { it.session.value?.outboxKey == origin }

    // There is no trustworthy destination after losing an uncreated session (including a restart).
    // Offer its text as drafts only in the main new-chat composer, never in another window or to delivery.
    private fun OutboxEntry.recoverableIn(chat: ChatSession): Boolean =
        storedSessionId == null && gateway == chat.gateway.value && profile == chat.profile &&
            host.session.value === chat && chat.state.value.storedSessionId == null &&
            (origin == null || sending.value?.origin != origin && forWindow(chat))

    internal companion object {
        private const val KEY = "offline_outbox"
        private val SERIALIZER = ListSerializer(OutboxEntry.serializer())

        private fun transferProofKey86(id: String) = "luna.retired86.$id"

        fun transferProof86(row: OutboxEntry) = sha256(HermesJson.encodeToString(row).encodeToByteArray()).toHexString()

        suspend fun clearTransferProof86(store: KeyValueStore, id: String) = store.remove(transferProofKey86(id))

        /** Inspect the durable queue, not a possibly not-yet-loaded flow. An unreadable queue is not an empty one. */
        suspend fun retiredForTransfer86(store: KeyValueStore, id: String, proof: String): Boolean {
            val saved = store.get(KEY)?.let { HermesJson.decodeFromString(SERIALIZER, it) }.orEmpty()
            return saved.none { it.id == id } && store.get(transferProofKey86(id)) == proof
        }
    }
}
