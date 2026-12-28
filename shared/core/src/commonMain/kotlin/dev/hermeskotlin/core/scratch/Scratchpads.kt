package dev.hermeskotlin.core.scratch

import dev.hermeskotlin.core.auth.AuthUser
import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.auth.VerifiedAccounts
import dev.hermeskotlin.core.auth.sha256
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.storage.KeyValueStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Only a named, verified account and a stored, non-temporary conversation can own a note. */
class ScratchChat private constructor(
    val gateway: GatewayUrl,
    val profile: String,
    val session: String,
    val epoch: Long,
    internal val scope: String,
) {
    // No account name, server address or chat id in unencrypted preference keys.
    internal val key = "scratch86.v1." + digest(gateway.value + "\u0000" + scope)

    companion object {
        fun bind(
            gateway: GatewayUrl, user: AuthUser?, profile: String?, session: String?, epoch: Long, privateChat: Boolean,
        ): ScratchChat? {
            if (privateChat || profile.isNullOrBlank() || session.isNullOrBlank() || user == null || user.provider == "loopback") return null
            val owner = VerifiedAccounts.key(user) ?: return null
            if (epoch != SignInGate.epochs.value || gateway.withoutUserInfo() != gateway ||
                listOf(user.provider, user.userId, user.issuer, user.orgId, profile, session).any { '\u0000' in it.orEmpty() }
            ) return null
            if (session.trim() != session || profile.trim() != profile || session.encodeToByteArray().size > 512 ||
                profile.encodeToByteArray().size > 128
            ) return null
            val scope = digest("$owner\u0000${user.issuer.orEmpty()}\u0000${user.orgId.orEmpty()}\u0000$profile\u0000$session")
            return ScratchChat(gateway, profile, session, epoch, scope)
        }

        private fun digest(value: String) = sha256(value.encodeToByteArray()).toHexString()
    }
}

/** The only durable copy on this device. Not an AppSettings field, composer draft, message or cache entry. */
@Serializable
data class ScratchDraft(val text: String = "", val synced: Boolean = false) {
    override fun toString() = "ScratchDraft(redacted)"
}

const val SCRATCH_BYTES = 16 * 1024

fun scratchTextFits(text: String): Boolean = text.length <= SCRATCH_BYTES && '\u0000' !in text &&
    runCatching { text.encodeToByteArray(throwOnInvalidSequence = true).size <= SCRATCH_BYTES }.getOrDefault(false)

sealed interface ScratchReply
class ScratchCopy(val text: String?, val revision: String, val conflict: Boolean = false) : ScratchReply
enum class ScratchIssue : ScratchReply { Access, Unsupported, Offline, Invalid }

interface ScratchStorage {
    /** Null means unavailable; never interpret an unreadable record as an empty pad. */
    suspend fun local(chat: ScratchChat): ScratchDraft?
    suspend fun write(chat: ScratchChat, before: ScratchDraft, after: ScratchDraft): Boolean
    suspend fun check(chat: ScratchChat): ScratchReply
    suspend fun save(chat: ScratchChat, text: String, revision: String): ScratchReply
    suspend fun delete(chat: ScratchChat, revision: String): ScratchReply
}

/** Shared between windows. A stale editor can neither overwrite a newer local draft nor issue a blind server write. */
class Scratchpads(
    private val store: KeyValueStore,
    client: HttpClient,
    private val allowed: (ScratchChat) -> Boolean = { true },
) : ScratchStorage {
    private val api = ScratchApi(client)
    private val lock = Mutex()

    private fun current(chat: ScratchChat) = chat.epoch == SignInGate.epochs.value && allowed(chat)

    private suspend fun read(chat: ScratchChat): ScratchDraft? {
        if (!current(chat)) return null
        val data = store.get(chat.key) ?: return ScratchDraft()
        return Json.decodeFromString<ScratchDraft>(data).takeIf { scratchTextFits(it.text) }
    }

    override suspend fun local(chat: ScratchChat): ScratchDraft? = lock.withLock {
        try {
            read(chat)?.takeIf { current(chat) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun write(chat: ScratchChat, before: ScratchDraft, after: ScratchDraft): Boolean = lock.withLock {
        try {
            if (!scratchTextFits(after.text) || read(chat) != before || !current(chat)) return@withLock false
            if (after.text.isEmpty()) store.remove(chat.key) else store.put(chat.key, Json.encodeToString(after))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun check(chat: ScratchChat) = exchange(chat, "read")
    override suspend fun save(chat: ScratchChat, text: String, revision: String) = exchange(chat, "save", revision, text)
    override suspend fun delete(chat: ScratchChat, revision: String) = exchange(chat, "delete", revision)

    private suspend fun exchange(chat: ScratchChat, action: String, revision: String? = null, text: String? = null): ScratchReply =
        SignInGate.holding {
            if (!current(chat) || chat.gateway.isExposed) return@holding ScratchIssue.Access
            val answer = api.exchange(chat, action, revision, text)
            if (current(chat)) answer else ScratchIssue.Access
        }
}
