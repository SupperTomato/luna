package dev.hermeskotlin.core.sync86

import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.chats3.PrivateProfilesGuard
import dev.hermeskotlin.core.chats3.TemporaryChats
import dev.hermeskotlin.core.memorybots.IncognitoChats
import dev.hermeskotlin.core.memorybots.MemoryGuardApi
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.core.sync86.TransferFailure86.Reason
import io.ktor.client.HttpClient
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** No listener or periodic work. A desk is valid for one open window, owner, chat and socket. */
class Transfers86(
    internal val client: HttpClient,
    internal val store: KeyValueStore,
    val temporary: TemporaryChats,
    val incognito: IncognitoChats,
    private val profiles: PrivateProfilesGuard,
    internal val guard: MemoryGuardApi,
    internal val worker: CoroutineDispatcher = Dispatchers.Default,
) {
    internal val publication = Mutex()
    internal val journal = TransferJournal86(store)

    fun blocked(chat: ChatSession, nonce: Long): Boolean {
        val id = chat.state.value.storedSessionId
        return profiles.isPrivate(chat.profile) || temporary.armed.value == nonce || incognito.armed.value == nonce ||
            temporary.isTemporary(chat.gateway.value, id) || incognito.result(chat.gateway, id) != null
    }

    fun open(host: ChatHost, chat: ChatSession, nonce: Long, active: () -> Boolean): TransferDesk86 =
        TransferDesk86(this, host, chat, nonce, active)
}

class TransferList86 internal constructor(val items: List<TransferItem86>, val unfinished: TransferItem86?)

class TransferDesk86 internal constructor(
    private val service: Transfers86,
    private val host: ChatHost,
    private val chat: ChatSession,
    private val nonce: Long,
    private val active: () -> Boolean,
) {
    private val socket = chat.connectedClient()
    private val session = chat.durableStoredId
    private val api = TransferApi86(service.client, chat, session, ::current)
    private var scope: String? = null
    private var shown = emptyList<TransferItem86>()
    private val consumed = mutableSetOf<String>()

    private fun sameOwner() = socket != null && chat.connectedClient() === socket && host.session.value === chat &&
        host.ownerVersion.value == chat.ownerVersion && active() && !service.blocked(chat, nonce)

    private fun current() = sameOwner() && chat.durableStoredId == session &&
        (session != null || chat.state.value.storedSessionId == null && chat.state.value.messages.isEmpty())

    /** Also check a mark made on a different device. The optional guard has no status route on stock Hermes. */
    private suspend fun checkPrivacy() {
        service.temporary.load()
        verify(!service.blocked(chat, nonce), Reason.Private)
        verify(current(), Reason.Changed)
        verify(!chat.gateway.isExposed && chat.gateway.withoutUserInfo() == chat.gateway, Reason.Unsupported)
        if (session != null) {
            val status = withTimeout(15_000) { service.guard.status(chat.gateway, chat.profile) }
            when (status) {
                is ApiResult.Success -> verify(!status.value.isIncognito(session), Reason.Private)
                else -> verify(MemoryGuardApi.missing(status), Reason.Unavailable)
            }
        }
        verify(current(), Reason.Changed)
    }

    private fun account() = scope ?: throw TransferFailure86(Reason.Changed)

    private fun TransferItem86.expired() = expires <= getTimeMillis() / 1000

    private suspend fun receipt(): TransferItem86? {
        verify(current(), Reason.Changed)
        return service.journal.read(account(), chat.gateway, chat.profile, session)
    }

    suspend fun refresh(): TransferList86 {
        checkPrivacy()
        val response = api.request("list")
        verify(scope == null || response.scope == scope, Reason.Changed)
        scope = response.scope
        val items = response.items ?: throw TransferFailure86(Reason.Invalid)
        verify(items.size <= 24 && items.distinctBy { it.id }.size == items.size)
        items.forEach { verify(it.checked().state in listOf("ready", "claimed")) }
        val unfinished = service.publication.withLock {
            val receipt = receipt() ?: return@withLock null
            if (items.any { it.same(receipt) } || receipt.expired()) {
                service.journal.clear(account(), receipt)
                null
            } else receipt
        }
        verify(current(), Reason.Changed)
        shown = items
        return TransferList86(items, unfinished)
    }

    /** The caller retires the EXACT snapshot on the UI thread. A changed draft stays local; the hidden
     * upload expires without becoming claimable. A disconnect after retirement leaves a resumable receipt. */
    suspend fun publish(source: TransferSource86, retire: suspend () -> Boolean): TransferItem86 = service.publication.withLock {
        val owner = account()
        verify(receipt() == null, Reason.Changed)
        source.pending?.let {
            verify(it.spendAccount == null && it.gateway == chat.gateway.value && it.profile == chat.profile &&
                it.storedSessionId == session && it.origin == chat.outboxKey, Reason.Changed)
        }
        checkPrivacy()
        val createdAt = source.pending?.createdAtMillis ?: getTimeMillis()
        val (packed, revision) = withTimeout(20_000) {
            withContext(service.worker) { source.pack(createdAt).let { it to digest(it) } }
        }
        val identifier = source.pending?.id?.removePrefix("out-") ?: transferId()
        val response = api.request("prepare", owner, id = identifier, revision = revision, payload = packed)
        val item = response.itemAt("prepared")
        verify(item.createdAt == createdAt && item.files == source.files.size && item.bytes.toLong() == source.files.sumOf { it.size })
        verify(item.kind == (if (source.pending == null) "draft" else "pending"))
        verify(current(), Reason.Changed)
        withContext(NonCancellable) {
            service.journal.move(owner, item, source) { current() && !item.expired() && retire() }
        }
        activate(item)
    }

    /** Explicit retry after an ambiguous acknowledgement. Never a second id, never a second upload. */
    suspend fun finish(item: TransferItem86): TransferItem86 = service.publication.withLock {
        checkPrivacy()
        verify(item.state == "prepared" && !item.expired() && receipt()?.same(item) == true, Reason.Changed)
        activate(item)
    }

    private suspend fun activate(item: TransferItem86): TransferItem86 {
        val ready = api.request("publish", account(), item).itemAt("ready")
        service.journal.clear(account(), item)
        verify(current(), Reason.Changed)
        shown = shown + ready
        return ready
    }

    suspend fun restore(item: TransferItem86): TransferReview86 {
        verify(item in shown, Reason.Changed)
        checkPrivacy()
        val response = api.request("restore", account(), item)
        response.itemAt(item.state)
        val packed = response.payload ?: throw TransferFailure86(Reason.Invalid)
        val review = withContext(service.worker) { unpack(this@TransferDesk86, item, packed) }
        verify(current() && item in shown, Reason.Changed)
        return review
    }

    suspend fun discard(item: TransferItem86) {
        verify(item in shown, Reason.Changed)
        checkPrivacy()
        api.request("discard", account(), item).itemAt("deleted")
        shown = shown - item
    }

    /** One explicit Send. Claim before session.create, any attachment call or prompt.submit. A lost response,
     * disconnect or uncertain submit burns this attempt: no retry, offline offer, or automatic release. */
    suspend fun send(review: TransferReview86): SendOutcome {
        val item = review.item
        verify(review.desk === this && item in shown && item.state == "ready", Reason.Changed)
        checkPrivacy()
        verify(item in shown && idle() && item.id !in consumed, Reason.Changed)
        if (!chat.preflightTransfer86(review.attachments.isNotEmpty(), ::current)) return SendOutcome.NotSent
        verify(current() && item in shown && idle() && consumed.add(item.id), Reason.Changed)
        api.request("claim", account(), item).itemAt("claimed")
        verify(current() && idle(), Reason.Changed)
        return chat.submitTransfer86(review.text, review.attachments) {
            sameOwner() && (session == null || chat.durableStoredId == session)
        }
    }

    private fun idle() = chat.state.value.let { !it.running && it.inputRequests.isEmpty() && it.connectionRequest == null }
}
