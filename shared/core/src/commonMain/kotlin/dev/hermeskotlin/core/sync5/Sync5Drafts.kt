package dev.hermeskotlin.core.sync5

import dev.hermeskotlin.core.chat.AttachmentUploadException
import dev.hermeskotlin.core.chat.AttachmentUploads
import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.network.apiCall
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.core.sync.GatewayFilesSyncRemote
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/*
 * Composer drafts that follow the user across devices (sync5, B2-3). The idea and its rules follow hermes-conduit's
 * shared chat sync (MIT, kaishi00/hermes-conduit @7290a0a38, 5639f47df: AppState+SharedChatSync.swift,
 * ComposerDraftStore.swift): one record per chat, the newer edit wins per record, a sent draft is cleared everywhere,
 * and deletes travel as tombstones. Pinned chats need nothing: Luna pins with the gateway's own `pinned` flag, which
 * every client already shares.
 */

/** One chat's draft on the gateway's drafts file. The file is the gateway's own, so the record names no gateway. */
@Serializable
data class Sync5DraftRecord(
    val profile: String? = null,
    val session: String,
    val text: String = "",
    /** How many files were staged with it on the device that typed it: they stay there. */
    val files: Int = 0,
    @SerialName("updated_at") val updatedAt: Long,
    /** The install that made this edit. */
    val device: String,
    /** A tombstone: the draft was sent or emptied. */
    val deleted: Boolean = false,
) {
    val key: String get() = key(profile, session)

    companion object {
        fun key(profile: String?, session: String) = profile.orEmpty() + "\u0001" + session
    }
}

@Serializable
data class Sync5DraftsDoc(
    val format: String = SYNC5_DRAFTS_FORMAT,
    val records: List<Sync5DraftRecord> = emptyList(),
)

const val SYNC5_DRAFTS_FORMAT = "luna-drafts-sync"

/** The merge rules, pure for the tests. */
object Sync5DraftMerge {
    const val MAX_RECORDS = 300
    const val TOMBSTONE_MILLIS = 30L * 24 * 3600 * 1000
    const val MAX_TEXT = 20_000

    /** The newer of two records of one chat; on a tie the tombstone, then the larger device id (so every device agrees). */
    fun newer(a: Sync5DraftRecord, b: Sync5DraftRecord): Sync5DraftRecord = when {
        a.updatedAt != b.updatedAt -> if (a.updatedAt > b.updatedAt) a else b
        a.deleted != b.deleted -> if (a.deleted) a else b
        else -> if (a.device >= b.device) a else b
    }

    /** Both sides' records, one per chat, the newer winning; old tombstones dropped, the newest [MAX_RECORDS] kept. */
    fun merge(local: List<Sync5DraftRecord>, remote: List<Sync5DraftRecord>, now: Long): List<Sync5DraftRecord> {
        val out = LinkedHashMap<String, Sync5DraftRecord>()
        for (record in remote + local) {
            if (record.text.length > MAX_TEXT || record.session.isBlank()) continue
            out[record.key] = out[record.key]?.let { newer(it, record) } ?: record
        }
        return out.values
            .filterNot { it.deleted && now - it.updatedAt > TOMBSTONE_MILLIS }
            .sortedByDescending { it.updatedAt }
            .take(MAX_RECORDS)
    }
}

/** The gateway's drafts file (an empty one when there's none yet). */
interface Sync5DraftsRemote {
    suspend fun read(gateway: GatewayUrl): Sync5DraftsDoc?
    suspend fun write(gateway: GatewayUrl, doc: Sync5DraftsDoc): Boolean
}

/** The chat open in a composer now, so a draft that arrives for it is offered rather than written over what's typed. */
class Sync5OpenChat(
    val gateway: GatewayUrl,
    val profile: String?,
    val session: String,
    val typed: () -> String,
    val files: () -> Int,
    val put: (String) -> Unit,
) {
    val key: String get() = Sync5DraftRecord.key(profile, session)
}

/** A draft from another device for the open chat: offered beside what is typed ([text] null: only the files note). */
data class Sync5DraftOffer(val key: String, val text: String?, val files: Int, val atMillis: Long)

/**
 * Drafts shared through a file on the gateway while [enabled] (Settings › Sync, off by default: draft text leaves the
 * device for the gateway's computer). Each change to a chat's draft is written a moment later; the file is read on
 * connecting, when a chat opens and every [pollMillis]. Files staged with a draft stay on their device; a draft that
 * comes without them says so. Only edits made while it's on go out; what's in the file comes in.
 */
class Sync5DraftSync(
    private val drafts: DraftStore,
    private val remote: Sync5DraftsRemote,
    private val store: KeyValueStore,
    private val installId: suspend () -> String,
    private val enabled: () -> Boolean,
    private val enabledFlow: Flow<Boolean>,
    private val connectedGateway: Flow<GatewayUrl?>,
    private val clock: () -> Long = { getTimeMillis() },
    private val debounceMillis: Long = 2_000,
    private val pollMillis: Long = 2 * 60_000,
) {
    private val lock = Mutex()
    private val applied = HashMap<String, String>()
    private var gateway: GatewayUrl? = null
    private var pushJob: Job? = null
    private var scope: CoroutineScope? = null

    var open: Sync5OpenChat? = null

    private val _offer = MutableStateFlow<Sync5DraftOffer?>(null)
    val offer: StateFlow<Sync5DraftOffer?> = _offer.asStateFlow()

    fun start(scope: CoroutineScope) {
        if (this.scope != null) return
        this.scope = scope
        drafts.sync5Listener = { url, profile, chat, text -> onLocalChange(url, profile, chat, text) }
        scope.launch {
            combine(enabledFlow.distinctUntilChanged(), connectedGateway.distinctUntilChanged(), ::Pair).collectLatest { (on, url) ->
                gateway = url
                if (!on || url == null) return@collectLatest
                if (pollMillis <= 0) return@collectLatest syncNow(url)
                while (true) {
                    syncNow(url)
                    delay(pollMillis)
                }
            }
        }
    }

    /** A chat opened (or Luna came back with one open): its draft is looked for now. */
    fun syncSoon() {
        val url = gateway ?: return
        if (!enabled()) return
        scope?.launch { syncNow(url) }
    }

    /** [DraftStore]'s hook: a chat's draft changed here. A new chat's (no stored session yet) isn't shared. */
    fun onLocalChange(url: GatewayUrl, profile: String?, chat: String?, text: String) {
        if (!enabled() || chat.isNullOrEmpty()) return
        val key = Sync5DraftRecord.key(profile, chat)
        val files = open?.takeIf { it.key == key }?.files?.invoke() ?: 0
        scope?.launch {
            lock.withLock {
                // The echo of a draft that just came in isn't an edit.
                if (applied[key] == text) return@withLock
                applied.remove(key)
                val local = loadLocal()
                val record = Sync5DraftRecord(profile, chat, text, files, clock(), installId(), deleted = text.isBlank())
                saveLocal(Sync5DraftMerge.merge(local.filterNot { it.key == key } + record, emptyList(), clock()))
                dirty = true
            }
            schedulePush(url)
        }
    }

    private var dirty = false

    private fun schedulePush(url: GatewayUrl) {
        pushJob?.cancel()
        pushJob = scope?.launch {
            delay(debounceMillis)
            if (gateway == url) syncNow(url)
        }
    }

    /** One exchange with [url]'s file: what's newer there comes in, what's newer here goes out. */
    suspend fun syncNow(url: GatewayUrl) = lock.withLock {
        if (!enabled()) return@withLock
        val read: Sync5DraftsDoc? = try {
            remote.read(url)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val doc = read ?: return@withLock
        if (doc.format != SYNC5_DRAFTS_FORMAT) return@withLock
        val me = installId()
        val local = loadLocal()
        val merged = Sync5DraftMerge.merge(local, doc.records, clock())
        val before = local.associateBy { it.key }
        known.clear()
        before.keys.forEach { known[it] = true }
        for (record in merged) {
            val had = before[record.key]
            if (had == record || record.device == me && had != null) continue
            if (had != null && had.text == record.text && had.deleted == record.deleted) continue
            apply(url, record)
        }
        saveLocal(merged)
        if (dirty || merged.toSet() != doc.records.toSet()) {
            val ok = try {
                remote.write(url, Sync5DraftsDoc(records = merged))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (ok) dirty = false
        }
    }

    /** A record from another device: into the chat's draft, unless that chat is open with other words typed. */
    private suspend fun apply(url: GatewayUrl, record: Sync5DraftRecord) {
        val text = if (record.deleted) "" else record.text
        val chat = open?.takeIf { it.key == record.key && it.gateway == url }
        if (chat != null) {
            val typed = chat.typed()
            when {
                typed == text -> Unit
                typed.isBlank() -> {
                    applied[record.key] = text
                    chat.put(text)
                }
                // A draft cleared elsewhere (sent there) never takes away what's typed here.
                record.deleted -> Unit
                else -> _offer.value = Sync5DraftOffer(record.key, text, record.files, clock())
            }
            if (!record.deleted && record.files > 0 && (typed.isBlank() || typed == text)) {
                _offer.value = Sync5DraftOffer(record.key, null, record.files, clock())
            }
            return
        }
        val here = drafts.get(url, record.session, record.profile).orEmpty()
        if (here == text) return
        // A draft typed here before sharing was on, never shared, isn't written over: it goes out with its next edit.
        if (known[record.key] != true && here.isNotBlank()) return
        applied[record.key] = text
        drafts.set(url, record.session, text, record.profile)
    }

    /** Chats this device has a record of: their draft here is one the file knew. */
    private val known = HashMap<String, Boolean>()

    /** The offered draft goes into the composer, in place of what was typed. */
    fun accept(offer: Sync5DraftOffer) {
        val chat = open?.takeIf { it.key == offer.key }
        if (chat != null && offer.text != null) chat.put(offer.text)
        _offer.value = if (offer.files > 0 && offer.text != null) offer.copy(text = null) else null
    }

    fun dismiss(offer: Sync5DraftOffer) {
        if (_offer.value == offer) _offer.value = null
    }

    private suspend fun loadLocal(): List<Sync5DraftRecord> = store.get(LOCAL_KEY)?.let {
        runCatching { HermesJson.decodeFromString(Sync5DraftsDoc.serializer(), it).records }.getOrNull()
    }.orEmpty()

    private suspend fun saveLocal(records: List<Sync5DraftRecord>) {
        store.put(LOCAL_KEY, HermesJson.encodeToString(Sync5DraftsDoc.serializer(), Sync5DraftsDoc(records = records)))
    }

    private companion object {
        const val LOCAL_KEY = "sync5.drafts.v1"
    }
}

/**
 * The drafts file on a gateway: `drafts.json` in the folder settings sync uses, under its managed files' default
 * folder, read by `GET /api/files/download` and written whole by `POST /api/files/upload-stream`, as settings sync does.
 */
class GatewayFilesDraftsRemote(private val client: HttpClient, private val uploads: AttachmentUploads) : Sync5DraftsRemote {

    override suspend fun read(gateway: GatewayUrl): Sync5DraftsDoc? {
        val path = path(gateway) ?: return null
        return when (val result = apiCall { client.get(gateway.resolve("api/files/download")) { parameter("path", path) } }) {
            is ApiResult.Success -> {
                val json = runCatching { HermesJson.parseToJsonElement(result.value.bodyAsText()).jsonObject }.getOrNull() ?: return null
                // A file there that isn't a drafts file is left alone.
                if ((json["format"] as? JsonPrimitive)?.content != SYNC5_DRAFTS_FORMAT) return null
                runCatching { HermesJson.decodeFromJsonElement(Sync5DraftsDoc.serializer(), json) }.getOrNull()
            }
            is ApiResult.Failed -> if (result.status == 404) Sync5DraftsDoc() else null
            else -> null
        }
    }

    override suspend fun write(gateway: GatewayUrl, doc: Sync5DraftsDoc): Boolean {
        val path = path(gateway) ?: return false
        val bytes = HermesJson.encodeToString(Sync5DraftsDoc.serializer(), doc).encodeToByteArray()
        val form = MultiPartFormDataContent(formData {
            append("path", path)
            append("overwrite", "true")
            append("file", bytes, Headers.build {
                append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                append(HttpHeaders.ContentDisposition, "filename=\"$FILE\"")
            })
        })
        return when (val result = apiCall { client.post(gateway.resolve("api/files/upload-stream")) { setBody(form) } }) {
            is ApiResult.Success -> runCatching { HermesJson.parseToJsonElement(result.value.bodyAsText()) is JsonObject }.getOrDefault(false)
            else -> false
        }
    }

    private suspend fun path(gateway: GatewayUrl): String? {
        val home = try {
            uploads.home(gateway)
        } catch (e: CancellationException) {
            throw e
        } catch (_: AttachmentUploadException) {
            return null
        } catch (_: Exception) {
            return null
        }
        val separator = if ('/' !in home && '\\' in home) "\\" else "/"
        return home.trimEnd('/', '\\') + separator + GatewayFilesSyncRemote.FOLDER + separator + FILE
    }

    companion object {
        const val FILE = "drafts.json"
    }
}
