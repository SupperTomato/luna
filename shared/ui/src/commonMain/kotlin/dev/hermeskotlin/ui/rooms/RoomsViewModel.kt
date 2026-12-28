package dev.hermeskotlin.ui.rooms

import dev.hermeskotlin.ui.media.MediaByteCache
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.rooms.RoomAttachment
import dev.hermeskotlin.core.rooms.messageAttachments
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.rooms.RoomCapabilities
import dev.hermeskotlin.core.rooms.RoomControlsApi
import dev.hermeskotlin.core.rooms.RoomRoute
import dev.hermeskotlin.core.rooms.RoomEvent
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.core.rooms.waitingFor
import dev.hermeskotlin.core.rooms.RoomMemberInput
import dev.hermeskotlin.core.rooms.RoomPendingAction
import dev.hermeskotlin.core.rooms.RoomSeenStore
import dev.hermeskotlin.core.rooms.RoomsApi
import dev.hermeskotlin.core.rooms.RoomCommand
import dev.hermeskotlin.core.rooms.RoomLastTurn
import dev.hermeskotlin.core.rooms.RoomTurn
import dev.hermeskotlin.core.rooms.RoomUsage
import dev.hermeskotlin.core.rooms.lastTurn
import dev.hermeskotlin.core.rooms.roomTurn
import dev.hermeskotlin.core.rooms.rosterOf
import dev.hermeskotlin.core.rooms.estimateContextTokens
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.rooms.isUnread
import dev.hermeskotlin.core.rooms.mergeRoomEvents
import dev.hermeskotlin.core.rooms.messageText
import dev.hermeskotlin.core.rooms.roomLines
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.words
import dev.hermeskotlin.ui.inbox.wordsThen
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.ui.chat.mimeTypeOf
import dev.hermeskotlin.ui.chat.withoutEmptyListItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** The Rooms section of the sidebar. */
data class RoomsUiState(
    val rooms: List<Room> = emptyList(),
    /** Nothing read yet. */
    val loading: Boolean = true,
    /** The list failed to load. */
    val error: String? = null,
    /**
     * The gateway said it hosts rooms (`groups.capabilities` with `driver`). False until it has said so,
     * and with the driver off, so the section never shows on a guess.
     */
    val available: Boolean = false,
    val attachmentsSupported: Boolean = false,
    /** What the last action said: why a room wasn't made. */
    val notice: Words? = null,
    /** A room is being made right now, e.g. "Making the room…". */
    val busy: Words? = null,
    /** Why deleting or renaming a room from the sidebar didn't work. */
    val actionNotice: Words? = null,
    /** The rooms with lines the user hasn't seen, by id. */
    val unread: Set<String> = emptySet(),
    /** Even a stopped driver can advertise the read-only host inventory. */
    val canBrowse: Boolean = false,
)

/** The room open on screen: its transcript as far as it's read, and what it's waiting on. */
data class OpenRoom(
    val room: Room,
    val lines: List<RoomLine> = emptyList(),
    /** The driver is working on a turn right now. */
    val working: Boolean = false,
    /** Approvals and retries the room waits on the user for. */
    val pendingActions: List<RoomPendingAction> = emptyList(),
    /** The first read hasn't come back yet. */
    val loading: Boolean = true,
    /** The last read failed; the loop keeps trying. */
    val error: Words? = null,
    /** What the last action said: why a message wasn't sent. */
    val notice: Words? = null,
    /** A message is on its way out. */
    val sending: Boolean = false,
    val attachments: List<OutgoingAttachment> = emptyList(),
    val attachmentsSupported: Boolean = false,
    /** A picker result belongs to this opening, not a later visit to the same room. */
    val draftKey: Int = 0,
    /** An unknown send outcome must be retried with the original payload. */
    val attachmentRetry: Boolean = false,
    /** The words that retry sends, which the composer may no longer show. */
    val retryText: String = "",
    /** The log goes back further than what's read: scrolling up reads more. */
    val canLoadEarlier: Boolean = false,
    /** Older lines are being read right now. */
    val loadingEarlier: Boolean = false,
    /** The members still to answer the user's newest message, in turn order ([waitingFor]). */
    val waiting: List<RoomMember> = emptyList(),
    /** What `/status` found, over the composer until it's closed. */
    val status: List<RoomMemberStatus>? = null,
    /** `/model` named this member: the screen opens its bot's model picker, then says so with [RoomActions.modelPickerShown]. */
    val pickModelFor: RoomMember? = null,
    /** Bot rounds, settings, Continue and the room controls the gateway has (RoomsBotsRoom.kt). */
    val extras: RoomExtras = RoomExtras(),
    /** A listed profile might not serve a driver. Its own state and log must answer before any action. */
    val driver: Boolean = false,
    /** Only a confirmed alias of a launch room shares its read mark and notifications. */
    val inSidebar: Boolean = room.route == null,
) {
    val canAct: Boolean get() = room.route == null || (driver && !loading && error == null)
}

/** One member's row in `/status`: where it stands, how its last turn went, and what its turns have used. */
data class RoomMemberStatus(
    val member: RoomMember,
    val turn: RoomTurn = RoomTurn.Idle,
    /** Approvals and retries waiting on the user for it. */
    val waitingOnYou: Int = 0,
    val lastTurn: RoomLastTurn? = null,
    /** What its room session has used; null while it's read, when it has none yet, or when the read failed. */
    val usage: RoomUsage? = null,
    /** About how many tokens its room session's messages take in its context now ([estimateContextTokens]); null when unknown. */
    val contextEstimate: Long? = null,
    val usageLoading: Boolean = true,
    /** Why its room session couldn't be read. */
    val usageError: Words? = null,
)

/**
 * Hosted rooms: the gateway's own group chats (`groups.*`). The sidebar lists them while it shows
 * (a slow poll — rooms change on other clients too), and one room at a time is followed live: its log
 * is read from a cursor with [RoomsApi.log] and turned into a transcript, faster while the driver is
 * working or the room waits on the user, slower when it's quiet. A sent message is appended
 * idempotently, so a lost answer retries into the same line instead of a second one.
 */
@OptIn(ExperimentalUuidApi::class, ExperimentalCoroutinesApi::class)
class RoomsViewModel(
    private val api: RoomsApi,
    private val connection: GatewayConnection,
    private val seen: RoomSeenStore,
    private val sessions: SessionsApi,
    private val media: MediaApi,
) : ViewModel(), RoomActions {

    private val _state = MutableStateFlow(RoomsUiState())
    val state: StateFlow<RoomsUiState> = _state.asStateFlow()

    private val _opened = MutableStateFlow<OpenRoom?>(null)

    /** The room open on screen, or null when the chat shows. */
    val opened: StateFlow<OpenRoom?> = _opened.asStateFlow()

    internal val browser = RoomBrowser(viewModelScope, api, connection)

    // The controls and background read belong to one opening. Cancelling the scope also retires late
    // answers when another profile opens a room with the same id.
    private var roomScope = newRoomScope()
    private fun newRoomScope() = CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]))
    private var roomsBotsRoom = controls(null)
    private fun controls(route: RoomRoute?): RoomsBotsRoom {
        val scope = roomScope
        return RoomsBotsRoom(scope, api.forRoute(route), RoomControlsApi(connection, route), _opened,
            gateway = { gateway.value?.value?.let { url -> if (route == null) url else "$url|${route.profile.orEmpty()}" } },
            readSoon = { roomId -> scope.launch { readRoom(roomId) } })
    }

    override val roomsBots: RoomsBotsActions get() = roomsBotsRoom

    /** The open room's composer. */
    override val composer = TextFieldState()

    /** The composer's text as a send posts it: trimmed, without an empty list item Enter left at the end. */
    private fun composerText() = withoutEmptyListItem(composer.text).trim()

    private val gateway = MutableStateFlow<GatewayUrl?>(null)

    /** Capture the room owner, not the foreground chat profile, when recording starts. */
    override val dictation: RoomDictation? = RoomDictation.fromApp(viewModelScope, composer,
        profile = { _opened.value?.room?.route?.profile }) { gateway.value }

    /** Whether the sidebar is on screen; it stays composed while closed. */
    private val visible = MutableStateFlow(false)

    private var roomJob: Job? = null
    private var fileSendJob: Job? = null
    private var statusJob: Job? = null

    /** Serializes reads, so a catch-up right after an action can't race the loop. */
    private val readMutex = Mutex()

    /** The open room's events, by seq; the transcript is drawn from these. */
    private var openEvents: List<RoomEvent> = emptyList()

    /** Where the open room's log has been read to (the page cursor). */
    private var readThrough = 0

    /** Where the open room's read part starts (the `since_seq` of its oldest read); null before the first read. */
    private var loadedFrom: Int? = null

    /** How many events the next [loadEarlier] asks for, smaller after a read that came back short; null for a full page. */
    private var earlierWindow: Int? = null

    /** Counts the room's openings, so a read started before a close never lands in the next opening. */
    private var openGeneration = 0
    private var gatewayGeneration = 0

    /** Counts deletes and renames that landed, so a list read from before one doesn't undo it. */
    private var listEdits = 0
    private var sidebarSocket: ConnectionState.Connected? = null

    // Standalone groups.list_all labels shared rows with the asking profile. Conversely, on a host
    // two stores can have the same id, name and installation. Compare the actual room records on
    // this socket; never use the foreground profile, or turn a routed write into an unscoped one.
    private fun Room.isSidebarRoom(): Boolean {
        val owner = route ?: return true
        if (!owner.matches(connection.state.value)) return false
        if (owner.profile == null) return true // unscoped groups.list fallback
        if (sidebarSocket !== connection.state.value || authorityGatewayId.isNullOrBlank() || createdAt == null) return false
        return _state.value.rooms.any { it.roomId == roomId && it.authorityGatewayId == authorityGatewayId && it.createdAt == createdAt }
    }

    /** The ids of deletes asked without an answer back, by room, so asking again is the same ask. */
    private val disbandIds = mutableMapOf<String, String>()
    private val editing = mutableSetOf<String>()

    /** Events per log page: [PAGE], or less when the gateway's `max_log_limit` says so. */
    private var logLimit = PAGE
    private var launchMethods = emptyList<String>()
    private var ownerCapabilities: RoomCapabilities? = null
    private val openLimit: Int get() = ownerCapabilities?.maxLogLimit?.coerceIn(1, PAGE) ?: logLimit

    /** The last message sent without an answer back, kept so a retry of it can't post twice. */
    private var unansweredSend: UnansweredSend? = null
    /** Unknown file sends keep their identity even while a different room is used. */
    private val unansweredFiles = mutableMapOf<String, UnansweredSend>()

    // Keep only the interrupted editor, not its socket, controls or permission to send.
    private class InterruptedDraft(val key: String, val text: String, val files: List<OutgoingAttachment>)
    private var interruptedDraft: InterruptedDraft? = null

    // A named owner is stable across sockets on this gateway. An implicit fallback is not.
    private fun RoomRoute?.implicitScope() = this?.takeIf { it.profile == null }
    private data class CreateKey(val name: String, val roster: List<RoomMemberInput>, val profile: String?, val implicit: RoomRoute?)
    private var unansweredCreate: Pair<CreateKey, String>? = null

    init {
        // While the sidebar and the connection are live: read the rooms, then slowly besides.
        viewModelScope.launch {
            combine(gateway, visible, connection.state) { url, shown, conn ->
                (conn as? ConnectionState.Connected)?.takeIf { shown && it.gateway == url }
            }.distinctUntilChanged().collectLatest { live ->
                while (live != null) {
                    readRooms()
                    delay(REFRESH_MS)
                }
            }
        }
        // Unread follows both the list and what the user has seen, on this gateway.
        viewModelScope.launch {
            gateway.filterNotNull().flatMapLatest { url -> seen.seen(url) }.collect { read ->
                seenSeqs = read
                _state.update { it.withUnread() }
            }
        }
    }

    /** Each room's seen seq on the bound gateway ([RoomSeenStore]). */
    private var seenSeqs: Map<String, Int> = emptyMap()

    private fun RoomsUiState.withUnread() = copy(unread = rooms.filter { it.isUnread(seenSeqs) }.map { it.roomId }.toSet())

    /**
     * Opens the room [roomId] from outside the screens (a tapped notification): as the list knows it, or
     * by its id and [name] alone, the first read filling in the rest.
     */
    fun openById(roomId: String, name: String?) {
        open(_state.value.rooms.firstOrNull { it.roomId == roomId } ?: Room(roomId = roomId, name = name.orEmpty()))
    }

    fun bind(url: GatewayUrl, profile: String? = null) {
        browser.bind(url, profile)
        val previous = gateway.value
        if (previous == url) return
        // Another gateway's rooms are other rooms, whatever their names.
        gatewayGeneration++
        // The first bind isn't a switch: a room opened from a notification at launch stays open.
        if (previous != null) close()
        _state.value = RoomsUiState()
        seenSeqs = emptyMap()
        sidebarSocket = null
        interruptedDraft = null
        launchMethods = emptyList()
        logLimit = PAGE
        unansweredSend = null
        unansweredFiles.clear()
        unansweredCreate = null
        disbandIds.clear()
        editing.clear()
        quietChecked.clear()
        gateway.value = url
    }

    fun setVisible(shown: Boolean) {
        visible.value = shown
    }

    fun dismissNotice() = _state.update { it.copy(notice = null) }

    override fun dismissRoomNotice() = _opened.update { it?.copy(notice = null) }

    /** A bot can overwrite a gateway picture between events. Inline and web sources still share across events. */
    private val mediaCache = MediaByteCache<Triple<GatewayUrl, String, Pair<String, String?>>> { it.third.first }

    /**
     * A picture or file a bot's line delivered, read through that bot's [profile] on the bound gateway, as
     * its file links are: its path is on that bot's backend. Null when it can't be had, or when the line has
     * no bot to read it through.
     */
    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun loadMedia(profile: String?, source: String, eventId: String?): ByteArray? {
        val url = gateway.value ?: return null
        val owner = profile?.takeIf { it.isNotBlank() } ?: return null
        val opening = openGeneration
        val generation = gatewayGeneration
        val inline = source.startsWith("data:")
        val web = source.startsWith("http://") || source.startsWith("https://")
        val key = Triple(url, owner, source to if (inline || web) null else eventId)
        mediaCache[key]?.let { return it }
        val bytes = when {
            inline -> runCatching { Base64.decode(source.substringAfter("base64,")) }.getOrNull()
            web -> (media.remote(source) as? ApiResult.Success)?.value
            else -> (media.download(url, GatewayFile.mediaPath(source), owner) as? ApiResult.Success)?.value
        } ?: return null
        // A gateway switch while it loaded: the bytes are another gateway's file.
        if (gatewayGeneration != generation || openGeneration != opening) return null
        // A bot can overwrite a report at the same path. Keep the existing cache for inline and web media.
        if (!inline && !web && !mimeTypeOf(source.substringBefore('?')).startsWith("image/")) return bytes
        // The gallery and viewer may have missed together. Keep the first snapshot and evict only once.
        mediaCache[key]?.let { return it }
        mediaCache.put(key, bytes)
        return bytes
    }

    /**
     * Opens [room]'s conversation: reads it from the end of its log and follows it while it's on
     * screen, until [close]. A room already open is left as it is.
     */
    fun open(room: Room) {
        val route = room.route
        if (route != null && (route.gateway != gateway.value || !route.matches(connection.state.value))) return
        browser.dismiss()
        val previous = _opened.value?.room
        if (previous?.roomId == room.roomId && previous.route == route && roomJob?.isActive == true) return
        close()
        roomScope = newRoomScope()
        roomsBotsRoom = controls(route)
        if (route == null) roomsBotsRoom.capabilities(launchMethods)
        // An unscoped fallback on a new socket could mean a different profile, even for the same id.
        if (route != null && route.profile == null) {
            if (unansweredFiles[room.localKey]?.implicitScope != route) unansweredFiles.remove(room.localKey)
            if (unansweredSend?.key == room.localKey && unansweredSend?.implicitScope != route) unansweredSend = null
        }
        // Files left on their way out come back: still a draft before Send, locked to a retry once it went.
        val pending = unansweredFiles[room.localKey]?.takeIf { it.files.isNotEmpty() }
        _opened.value = OpenRoom(room = room, draftKey = openGeneration,
            attachmentsSupported = route == null && _state.value.attachmentsSupported,
            attachments = pending?.files.orEmpty(), attachmentRetry = pending?.submitted == true,
            retryText = pending?.text.orEmpty(), extras = roomsBotsRoom.opening(room.roomId, browsing = route != null))
        pending?.let { composer.setTextAndPlaceCursorAtEnd(it.text) }
        if (route != null) {
            // Re-list after a reconnect: even the same URL may now serve a different launch profile or grant.
            val scope = roomScope
            scope.launch {
                connection.state.first { !route.matches(it) }
                dictation?.cancel()
                statusJob?.cancel()
                scope.cancel()
                _opened.update { it?.copy(driver = false, loading = false, canLoadEarlier = false, loadingEarlier = false,
                    attachmentsSupported = false, error = words(Res.string.rooms85_disconnected)) }
            }
        }
        roomJob = roomScope.launch {
            while (true) {
                val current = _opened.value ?: break
                if (current.room.localKey != room.localKey) break
                if (route == null && _state.value.loading) readRooms()
                readRoom(room.roomId)
                val after = _opened.value ?: break
                delay(if (after.working || after.pendingActions.isNotEmpty()) ACTIVE_POLL_MS else IDLE_POLL_MS)
            }
        }
    }

    /** Leaves the open room; its polling stops. */
    fun close() {
        // The microphone belongs to the room that was open, not to the next one.
        dictation?.cancel()
        // A file send stops with its room, so a late answer can't retire a retry restored in a newer opening.
        // What it carried is kept for that opening, uploads and all: always while it's on its way (Send was
        // tapped, whatever is typed since), otherwise while the composer still holds it.
        _opened.value?.let { open ->
            val key = open.room.localKey
            val pending = unansweredSend?.takeIf { it.key == key } ?: unansweredFiles[key]
            val kept = pending?.takeIf {
                it.files.isNotEmpty() && it.files == open.attachments &&
                    (it.submitted || open.sending || composerText() == it.text)
            }
            val route = open.room.route
            if (route?.profile != null && !route.matches(connection.state.value) &&
                (composer.text.isNotEmpty() || open.attachments.isNotEmpty())) {
                // A submitted selection is restored from its retry receipts, never from the original bytes.
                interruptedDraft = InterruptedDraft(key, composer.text.toString(), if (kept == null) open.attachments else emptyList())
            }
            if (kept != null) {
                kept.markUnknown()
                unansweredFiles[key] = kept
            } else if (unansweredFiles[key]?.submitted != true) {
                unansweredFiles.remove(key)
            }
        }
        fileSendJob?.cancel()
        fileSendJob = null
        statusJob?.cancel()
        statusJob = null
        roomScope.cancel()
        roomJob = null
        ownerCapabilities = null
        _opened.value = null
        openEvents = emptyList()
        readThrough = 0
        loadedFrom = null
        earlierWindow = null
        mediaCache.clear()
        openGeneration++
        composer.clearText()
    }

    /**
     * Reads the stretch of the open room's log just before what's shown, for a reader scrolling up. The
     * gateway only reads forward, so this reads the window that ends where the shown part starts, and
     * adds it only once it's all in: a page cut short never leaves a gap in the transcript.
     */
    override fun loadEarlier() {
        val open = _opened.value ?: return
        if (!open.canLoadEarlier || open.loadingEarlier) return
        val roomId = open.room.roomId
        // Closing the room (even to open it again) ends this read: its window belongs to that opening.
        val generation = openGeneration
        fun stillOpen() = openGeneration == generation && _opened.value?.room?.roomId == roomId
        fun updateOpen(change: (OpenRoom) -> OpenRoom) = _opened.update { current ->
            current?.takeIf { stillOpen() }?.let(change) ?: current
        }
        updateOpen { it.copy(loadingEarlier = true) }
        val owner = api.forRoute(open.room.route)
        roomScope.launch {
            readMutex.withLock {
                try {
                    val end = loadedFrom ?: return@withLock
                    if (!stillOpen() || end <= 0) return@withLock
                    val limit = openLimit
                    val window = minOf(earlierWindow ?: limit, limit)
                    val from = maxOf(0, end - window)
                    val earlier = mutableListOf<RoomEvent>()
                    var since = from
                    var pages = 0
                    while (since < end && pages < MAX_PAGES_PER_READ) {
                        val page = owner.log(roomId, sinceSeq = since, limit = minOf(limit, end - since))
                        if (!stillOpen()) return@withLock
                        earlier += page.events.filter { it.seq <= end }
                        if (page.cursor <= since) break
                        since = page.cursor
                        pages++
                    }
                    // Not all of it came: keep what's shown whole, and try a smaller window after the next poll,
                    // so a stretch of very large events still gets through in the end.
                    if (since < end) {
                        earlierWindow = maxOf(1, window / 2)
                        updateOpen { it.copy(canLoadEarlier = false) }
                        return@withLock
                    }
                    earlierWindow = null
                    openEvents = mergeRoomEvents(openEvents, earlier)
                    loadedFrom = from
                    updateOpen {
                        it.copy(
                            lines = roomLines(openEvents, it.room.members),
                            waiting = waitingFor(openEvents, it.room.members),
                            canLoadEarlier = from > 0,
                        ).withStatus()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Paused until the next poll, so a reader parked at the top doesn't retry in a loop.
                    updateOpen {
                        it.copy(notice = wordsThen(Res.string.rooms_older_failed, e.message), canLoadEarlier = false)
                    }
                } finally {
                    updateOpen { it.copy(loadingEarlier = false) }
                }
            }
        }
    }

    override fun addAttachments(picked: List<OutgoingAttachment>, draftKey: Int) {
        val open = _opened.value ?: return
        if (open.draftKey != draftKey || open.sending || open.attachmentRetry) return
        val files = open.attachments + picked
        // A file whose bytes went after an earlier Send counts by its upload receipt.
        val receipts = (unansweredFiles[open.room.localKey] ?: unansweredSend)?.takeIf { it.key == open.room.localKey }?.uploaded.orEmpty()
        fun size(file: OutgoingAttachment) = if (file.bytes.isEmpty()) receipts[file.id]?.size ?: 0 else file.bytes.size
        val error = when {
            !open.attachmentsSupported -> words(Res.string.rooms_attachments_unsupported)
            files.size > RoomAttachment.MAX_COUNT -> words(Res.string.rooms_attachments_too_many, RoomAttachment.MAX_COUNT)
            picked.any { it.size == 0L || it.size > RoomAttachment.MAX_BYTES } ->
                words(Res.string.rooms_attachment_size, RoomAttachment.MAX_BYTES / 1_000_000)
            files.sumOf { size(it).toLong() } > RoomAttachment.MAX_TOTAL_BYTES ->
                words(Res.string.rooms_attachments_too_big, RoomAttachment.MAX_TOTAL_BYTES / 1_000_000)
            else -> null
        }
        _opened.update { it?.copy(attachments = if (error == null) files else open.attachments, notice = error) }
    }

    override fun removeAttachment(id: String) {
        _opened.update { open -> open?.takeUnless { it.sending || it.attachmentRetry }
            ?.copy(attachments = open.attachments.filterNot { it.id == id }) ?: open }
    }

    override fun attachmentError(message: Words, draftKey: Int) {
        _opened.update { open -> if (open?.draftKey == draftKey) open.copy(notice = message) else open }
    }

    /** Uploads the selected files, then posts one idempotent room event; a room command ([RoomCommand]) is answered here instead. */
    override fun send() {
        val open = _opened.value ?: return
        if (open.sending || !open.canAct || open.room.route?.matches(connection.state.value) == false) return
        val text = composerText()
        if (text.isEmpty() && open.attachments.isEmpty()) return
        if (open.attachments.isEmpty() && !open.attachmentRetry) {
            when (val command = RoomCommand.parse(text, open.room.members)) {
                is RoomCommand.Status -> return showStatus(command.members).also { composer.clearText() }
                is RoomCommand.Model -> {
                    val member = command.member
                    if (member == null) {
                        _opened.update { it?.copy(notice = words(Res.string.rooms_model_name_one)) }
                    } else {
                        composer.clearText()
                        _opened.update { it?.copy(pickModelFor = member, notice = null) }
                    }
                    return
                }
                RoomCommand.New -> return startOver(open.room)
                null -> Unit
            }
        }
        if (open.attachments.isNotEmpty() && !open.attachmentsSupported) return
        // The user's own message: follow-ups may run again after a Stop.
        roomsBotsRoom.userSent()
        val roomId = open.room.roomId
        val key = open.room.localKey
        val owner = api.forRoute(open.room.route)
        val gatewayAtSend = gatewayGeneration
        val url = gateway.value
        val generation = openGeneration
        val socket = connection.state.value
        fun stillOpen() = gateway.value == url && openGeneration == generation &&
            _opened.value?.room?.roomId == roomId
        fun canSend() = stillOpen() && connection.state.value == socket
        val previous = (unansweredFiles[key] ?: unansweredSend)?.takeIf { it.key == key }
        val attempt = previous?.takeIf { (it.files.isNotEmpty() && it.submitted) || (it.text == text && it.files == open.attachments) }
            ?: UnansweredSend(key, text, newId("message"), readThrough, open.attachments, open.room.route.implicitScope()).also { next ->
                // Files an unsent try already uploaded go out with this one rather than up again. The gateway
                // binds an upload to one event once it's sent, so only a try that surely didn't post is free.
                previous?.takeUnless { it.mayHavePosted }?.uploaded
                    ?.filterKeys { id -> next.files.any { it.id == id } }?.let(next.uploaded::putAll)
            }
        // Files whose bytes went after a send that may have posted can't go out in another message.
        val lost = attempt.files.filter { it.bytes.isEmpty() && it.id !in attempt.uploaded }
        if (lost.isNotEmpty()) {
            _opened.update { it?.copy(attachments = it.attachments.filterNot { file -> file in lost },
                notice = words(Res.string.rooms_add_again, lost.joinToString { it.name })) }
            return
        }
        unansweredSend = attempt
        // A newer message in this room replaces an older unsent selection.
        if (unansweredFiles[key] !== attempt) unansweredFiles.remove(key)
        _opened.update { it?.copy(sending = true, notice = null) }
        // The socket changed under the uploads: nothing was posted, so the selection stays to send again.
        fun interrupted() {
            if (stillOpen()) _opened.update { it?.copy(notice = words(Res.string.rooms_connection_changed)) }
        }
        val job = viewModelScope.launch {
            try {
                for (file in attempt.files) {
                    if (!canSend()) return@launch interrupted()
                    if (file.id !in attempt.uploaded) {
                        attempt.uploaded[file.id] = owner.upload(roomId, "${attempt.eventId}-${file.id}", file)
                    }
                }
                if (!canSend()) return@launch interrupted()
                attempt.submitted = true
                val event = owner.send(roomId, attempt.text, MAIN_THREAD, attempt.eventId, attempt.files.map { attempt.uploaded.getValue(it.id) })
                if (unansweredSend === attempt) unansweredSend = null
                if (unansweredFiles[key] === attempt) unansweredFiles.remove(key)
                // The room may have been left and opened again meanwhile: that opening shows the message too.
                if (gatewayAtSend != gatewayGeneration || _opened.value?.room?.localKey != key ||
                    open.room.route?.matches(connection.state.value) == false) return@launch
                if (composerText() == attempt.text) composer.clearText()
                openEvents = mergeRoomEvents(openEvents, listOf(event))
                _opened.update {
                    val left = it?.attachments.orEmpty().filterNot { file -> file in attempt.files }
                    it?.copy(attachments = left, attachmentRetry = it.attachmentRetry && left.isNotEmpty(),
                        lines = roomLines(openEvents, it.room.members), waiting = waitingFor(openEvents, it.room.members))?.withStatus()
                }
                readRoomSoon(open.room)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Polling may already have confirmed this send while its reply was lost.
                if (unansweredSend !== attempt && unansweredFiles[key] !== attempt) return@launch
                // A server refusal is known; a lost answer after Send may already be a posted message, and so
                // may an answer this app couldn't read (code 0). A refused send's uploads stay free for the next.
                if (e is RpcException && e.code != 0) attempt.submitted = false
                if (attempt.files.isNotEmpty()) {
                    attempt.markUnknown()
                    unansweredFiles[key] = attempt
                }
                if (stillOpen()) _opened.update { it?.copy(attachments = attempt.files, attachmentRetry = attempt.files.isNotEmpty() && attempt.submitted,
                    retryText = attempt.text, notice = wordsThen(Res.string.rooms_send_failed, e.message)) }
            } finally {
                if (stillOpen()) _opened.update { it?.copy(sending = false) }
            }
        }
        if (attempt.files.isNotEmpty()) fileSendJob = job
    }

    override fun modelPickerShown() = _opened.update { it?.copy(pickModelFor = null) }

    /** `/model` named [member], whose bot the gateway's roster no longer has. */
    fun noBotFor(member: RoomMember) = _opened.update { it?.copy(notice = words(Res.string.rooms_model_no_bot, member.label)) }

    override fun closeStatus() {
        statusJob?.cancel()
        statusJob = null
        _opened.update { it?.copy(status = null) }
    }

    /**
     * `/status` for [members]: where each stands and how its last turn went, from the room's log and state, and
     * what its turns have used, from its room session under its bot's profile ([RoomsApi.memberSession]).
     */
    private fun showStatus(members: List<RoomMember>) {
        val open = _opened.value ?: return
        val url = gateway.value ?: return
        val roomId = open.room.roomId
        val generation = openGeneration
        fun stillOpen() = gateway.value == url && openGeneration == generation && _opened.value?.room?.roomId == roomId
        statusJob?.cancel()
        _opened.update { it?.copy(status = members.map { member -> RoomMemberStatus(member) }, notice = null)?.withStatus() }
        statusJob = viewModelScope.launch {
            for (member in members) {
                val read = try {
                    Result.success(memberRead(url, roomId, member.profile ?: member.memberId.orEmpty()))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
                if (!stillOpen()) return@launch
                _opened.update { current ->
                    current?.copy(status = current.status?.map { row ->
                        if (row.member.memberId != member.memberId) row
                        else row.copy(usage = read.getOrNull()?.first, contextEstimate = read.getOrNull()?.second, usageLoading = false,
                            usageError = read.exceptionOrNull()?.let { wordsThen(Res.string.rooms_status_usage_failed, it.message) })
                    })
                }
            }
        }
    }

    /**
     * What [profile]'s turns in [roomId] have used, from its room session's stored row, and about how much of its
     * context they fill, from the messages it still holds; null before its first turn there. The context is only
     * an estimate: its live count is in the driver's memory, and attaching to read it could cut a turn short.
     */
    private suspend fun memberRead(url: GatewayUrl, roomId: String, profile: String): Pair<RoomUsage?, Long?>? {
        if (profile.isEmpty()) return null
        val open = _opened.value ?: return null
        val session = api.forRoute(open.room.route).memberSession(roomId, profile) ?: return null
        val usage = RoomUsage.of(sessions.totals(url, session, profile).orThrow())
        // An estimate that can't be read leaves the totals standing.
        val context = try {
            contextEstimate(url, session, profile)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return usage to context
    }

    /** [estimateContextTokens] over the messages [session] still holds (not what a compression archived), newest first. */
    private suspend fun contextEstimate(url: GatewayUrl, session: String, profile: String): Long? {
        val held = mutableListOf<dev.hermeskotlin.core.sessions.SessionMessage>()
        for (page in 0 until CONTEXT_PAGES) {
            val rows = sessions.messages(url, session, limit = CONTEXT_PAGE, profile = profile, offset = held.size,
                inlineImages = false, includeCompacted = false).orThrow().messages
            held += rows
            if (rows.size < CONTEXT_PAGE) return estimateContextTokens(held)
        }
        // Longer than what's read: too long to say.
        return null
    }

    /** The value, or a failure carrying the gateway's own reason when it gave one. */
    private fun <T> ApiResult<T>.orThrow(): T = when (this) {
        is ApiResult.Success -> value
        is ApiResult.Failed -> throw RpcException(status, message)
        else -> throw RpcException(0, "")
    }

    /** [status] brought up to the room as now read: each member's turn, what waits on the user for it, its last turn. */
    private fun OpenRoom.withStatus(): OpenRoom = copy(status = status?.map { row ->
        row.copy(
            turn = roomTurn(row.member, waiting, working),
            waitingOnYou = pendingActions.count { it.memberId == row.member.memberId },
            lastTurn = lastTurn(openEvents, row.member),
        )
    })

    /** Asks the open room to stop what it's doing. */
    override fun stop() {
        val open = _opened.value?.takeIf { it.canAct } ?: return
        // Stop ends a chain of bot rounds too.
        roomsBotsRoom.stopped()
        roomScope.launch {
            try {
                api.forRoute(open.room.route).stop(open.room.roomId, cancelId = newId("stop"))
                readRoomSoon(open.room)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (open.draftKey != openGeneration) return@launch
                _opened.update { it?.copy(notice = wordsThen(Res.string.rooms_stop_failed, e.message)) }
            }
        }
    }

    /** Answers one pending approval: `once` or `deny`, exactly as the room's state carried it. */
    override fun approve(action: RoomPendingAction, choice: String) {
        val open = _opened.value?.takeIf { it.canAct } ?: return
        val memberId = action.memberId
        val taskId = action.taskId
        val generation = action.executionGeneration
        val requestId = action.requestId
        if (memberId == null || taskId == null || generation == null || requestId == null) {
            _opened.update { it?.copy(notice = words(Res.string.rooms_approval_incomplete)) }
            return
        }
        roomScope.launch {
            try {
                api.forRoute(open.room.route).approve(open.room.roomId, memberId, taskId, generation, choice, requestId)
                readRoomSoon(open.room)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (open.draftKey != openGeneration) return@launch
                _opened.update { it?.copy(notice = wordsThen(Res.string.rooms_approval_failed, e.message)) }
            }
        }
    }

    /** Gives one failed turn another go. */
    override fun retry(action: RoomPendingAction) {
        val open = _opened.value?.takeIf { it.canAct } ?: return
        val taskId = action.taskId
        if (taskId == null) {
            _opened.update { it?.copy(notice = words(Res.string.rooms_retry_unknown)) }
            return
        }
        roomScope.launch {
            try {
                api.forRoute(open.room.route).retry(open.room.roomId, taskId, action.memberId, action.executionGeneration)
                readRoomSoon(open.room)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (open.draftKey != openGeneration) return@launch
                _opened.update { it?.copy(notice = wordsThen(Res.string.rooms_retry_failed, e.message)) }
            }
        }
    }

    /**
     * Deletes [room] on the gateway, for every client: its work stops and it leaves the list. A try
     * again after a lost answer is the same ask, so it can't fail on a room already gone.
     */
    override fun deleteRoom(room: Room) {
        if (!mayEdit(room) || !editing.add(room.localKey)) return
        val generation = gatewayGeneration
        val cancelId = disbandIds.getOrPut(room.localKey) { newId("disband") }
        viewModelScope.launch {
            try {
                api.forRoute(room.route).disband(room.roomId, cancelId)
                if (generation != gatewayGeneration || room.route?.matches(connection.state.value) == false) return@launch
                disbandIds.remove(room.localKey)
                if (interruptedDraft?.key == room.localKey) interruptedDraft = null
                unansweredFiles.remove(room.localKey)
                if (unansweredSend?.key == room.localKey) unansweredSend = null
                if (room.isSidebarRoom()) {
                    listEdits++
                    _state.update { state -> state.copy(rooms = state.rooms.filterNot { it.roomId == room.roomId }).withUnread() }
                }
                if (_opened.value?.room?.localKey == room.localKey) close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == gatewayGeneration) say(room.localKey, wordsThen(Res.string.rooms_delete_failed, e.message, room.shownName()))
            } finally {
                if (generation == gatewayGeneration) editing.remove(room.localKey)
            }
        }
    }

    /** Renames [room] to [name] on the gateway; the list and the open room follow. */
    override fun renameRoom(room: Room, name: String) {
        val newName = name.trim()
        if (newName.isEmpty() || newName == room.name || !mayEdit(room) || !editing.add(room.localKey)) return
        val generation = gatewayGeneration
        viewModelScope.launch {
            try {
                val renamed = api.forRoute(room.route).rename(room.roomId, newName, eventId = newId("rename"))
                if (generation != gatewayGeneration || room.route?.matches(connection.state.value) == false) return@launch
                if (room.isSidebarRoom()) {
                    listEdits++
                    // Keep the sidebar's route and cursor. A rename isn't a new bot message.
                    _state.update { state -> state.copy(rooms = state.rooms.map {
                        if (it.roomId == renamed.roomId) it.copy(name = renamed.name) else it
                    }) }
                }
                _opened.update { open -> open?.takeIf { it.room.localKey == renamed.localKey }?.copy(room = renamed) ?: open }
                readRoomSoon(renamed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == gatewayGeneration) say(room.localKey, wordsThen(Res.string.rooms_rename_failed, e.message, room.shownName()))
            } finally {
                if (generation == gatewayGeneration) editing.remove(room.localKey)
            }
        }
    }

    // Launch rooms also have a sidebar menu. A browser row has no write actions until verified on screen.
    private fun mayEdit(room: Room) = room.route == null || _opened.value?.let {
        it.room.localKey == room.localKey && it.room.route == room.route && it.canAct
    } == true

    fun dismissActionNotice() = _state.update { it.copy(actionNotice = null) }

    /** The room's name for a message: "Room" in the app's language while a room opened by id has none yet. */
    private fun Room.shownName(): Any = name.ifBlank { null } ?: words(Res.string.rooms_room)

    /** Tells the user about [key]: on its screen while it's open, else in the sidebar's Rooms. */
    private fun say(key: String, message: Words) {
        if (_opened.value?.room?.localKey == key) {
            _opened.update { it?.copy(notice = message) }
        } else {
            _state.update { it.copy(actionNotice = message) }
        }
    }

    /**
     * Makes a room from [members] (2-6 bots) and hands it to [onCreated]. The room runs on the
     * gateway, so it keeps going whether or not any app is watching.
     */
    fun createRoom(name: String, members: List<Bot>, onCreated: (Room) -> Unit) {
        val roster = members.map { bot ->
            RoomMemberInput(memberId = bot.name, profile = bot.name, handle = bot.name, displayName = bot.label)
        }
        makeRoom(name.trim(), roster, onFailed = { message -> _state.update { it.copy(notice = message) } }, onCreated = onCreated)
    }

    /**
     * `/new` in [room]: every member starts over in a new room with its name and members, which opens in its place.
     * [room] stays as it is, in the list. A failure is said in [room], while it's still the one open.
     */
    private fun startOver(room: Room) {
        val roster = rosterOf(room.members)
        if (roster == null) {
            _opened.update { it?.copy(notice = words(Res.string.rooms_new_no_roster)) }
            return
        }
        // Another room is being made: the command stays in the composer to send again.
        if (_state.value.busy != null) return
        composer.clearText()
        // Said in the room, where the user is: the sidebar's own "Making the room…" may be out of sight.
        _opened.update { it?.copy(notice = words(Res.string.rooms_making)) }
        val opening = openGeneration
        fun stillHere() = openGeneration == opening && _opened.value?.room?.roomId == room.roomId
        makeRoom(room.name, roster, route = room.route, onFailed = { message ->
            say(room.localKey, message)
        }) { made ->
            // Leaving, even if we later reopen this same room, cancels automatic navigation.
            if (stillHere()) open(made)
        }
    }

    /**
     * Asks the gateway for a room named [name] with [roster], once at a time, and hands it to [onCreated]. Trying
     * the same room again after an unanswered try reuses its id, so the gateway makes it once.
     */
    private fun makeRoom(name: String, roster: List<RoomMemberInput>, route: RoomRoute? = null, onFailed: (Words) -> Unit, onCreated: (Room) -> Unit) {
        if (_state.value.busy != null) return
        val generation = gatewayGeneration
        val ask = CreateKey(name, roster, route?.profile, route.implicitScope())
        val roomId = unansweredCreate?.takeIf { it.first == ask }?.second ?: newId("room")
        unansweredCreate = ask to roomId
        _state.update { it.copy(busy = words(Res.string.rooms_making), notice = null) }
        viewModelScope.launch {
            try {
                val room = api.forRoute(route).create(roomId = roomId, name = name, members = roster)
                if (gatewayGeneration != generation || route?.matches(connection.state.value) == false) return@launch
                unansweredCreate = null
                if (route == null) readRooms()
                if (gatewayGeneration == generation) onCreated(room)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gatewayGeneration == generation) onFailed(wordsThen(Res.string.rooms_create_failed, e.message))
            } finally {
                if (gatewayGeneration == generation) _state.update { it.copy(busy = null) }
            }
        }
    }

    private val RoomCapabilities.uploads: Boolean
        get() = driver && "groups.attachment.upload" in methods && "groups.send" in methods

    private suspend fun readRooms() {
        val url = gateway.value ?: return
        val socket = connection.state.value as? ConnectionState.Connected ?: return
        if (socket.gateway != url) return
        val generation = gatewayGeneration
        fun current() = generation == gatewayGeneration && socket === connection.state.value
        try {
            val capabilities = api.capabilities()
            if (!current()) return
            launchMethods = capabilities.methods
            // A sidebar refresh must not change another profile's controls or log window.
            if (_opened.value?.room?.route == null) {
                roomsBotsRoom.capabilities(launchMethods)
                _opened.update { it?.copy(attachmentsSupported = capabilities.uploads) }
            }
            _state.update { it.copy(attachmentsSupported = capabilities.uploads,
                canBrowse = capabilities.driver || "groups.list_all" in capabilities.methods) }
            if (!capabilities.driver) {
                _state.update { it.copy(loading = false, available = false, error = null) }
                return
            }
            logLimit = capabilities.maxLogLimit.coerceIn(1, PAGE)
            val edits = listEdits
            val rooms = api.list()
            if (!current()) return
            // A delete or rename landed while this was read: the list may predate it, so wait for the next.
            if (listEdits != edits) return
            // Rooms first met now count as read so far: only what comes after is new.
            seen.takeStock(url, rooms)
            settleQuietRooms(url, rooms)
            // Stored meanwhile: the same checks again, as a switch or an edit may have landed during it.
            if (!current() || listEdits != edits) return
            sidebarSocket = socket
            _state.update { it.copy(rooms = rooms, loading = false, error = null, available = true).withUnread() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: RpcException) {
            if (!current()) return
            // A gateway that doesn't serve `groups.*`: no section. Any other failure keeps what's known.
            val unsupported = e.code == -32601 || UNKNOWN_METHOD.containsMatchIn(e.message)
            if (unsupported && _opened.value?.room?.route == null) _opened.update { it?.copy(attachmentsSupported = false) }
            _state.update {
                it.copy(loading = false, available = it.available && !unsupported, canBrowse = it.canBrowse && !unsupported,
                    attachmentsSupported = it.attachmentsSupported && !unsupported, error = e.message.takeUnless { unsupported })
            }
        } catch (e: Exception) {
            if (!current()) return
            _state.update { it.copy(loading = false, error = e.message ?: "Couldn't load the rooms.") }
        }
    }

    /**
     * A room's newest seq counts every event, the bookkeeping too (a rename, a turn settling after its
     * reply, a stop): only a bot's line makes a room unread. For a room past its seen mark, reads what's new
     * once per new seq, and when it holds no bot line, moves the mark up to it.
     */
    private suspend fun settleQuietRooms(url: GatewayUrl, rooms: List<Room>) {
        for (room in rooms) {
            val read = seenSeqs[room.roomId] ?: continue
            val latest = room.latestSeq ?: continue
            if (latest <= read || quietChecked[room.roomId] == latest) continue
            quietChecked[room.roomId] = latest
            val page = try {
                api.log(room.roomId, sinceSeq = read, limit = logLimit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                quietChecked.remove(room.roomId)
                continue
            }
            if (page.cursor >= latest && page.events.none { it.kind == "message.member" }) seen.markSeen(url, room.roomId, latest)
        }
    }

    /** The newest seq [settleQuietRooms] read each room up to, so a room waiting to be read isn't read again. */
    private val quietChecked = mutableMapOf<String, Int>()

    /** Reads the open room once, right away, e.g. after an action the driver should notice at once. */
    private fun readRoomSoon(room: Room) {
        if (_opened.value?.room?.localKey != room.localKey) return
        roomScope.launch { readRoom(room.roomId) }
    }

    private suspend fun readRoom(roomId: String): Unit = readMutex.withLock {
        val open = _opened.value?.takeIf { it.room.roomId == roomId } ?: return
        val key = open.room.localKey
        val route = open.room.route
        val owner = api.forRoute(route)
        val socket = connection.state.value
        fun current() = open.draftKey == openGeneration && socket === connection.state.value
        try {
            if (route != null && ownerCapabilities == null) {
                val caps = owner.capabilities()
                if (!current()) return
                ownerCapabilities = caps
                roomsBotsRoom.capabilities(caps.methods)
                _opened.update { it?.copy(attachmentsSupported = caps.uploads, driver = caps.driver) }
            }
            val state = owner.state(roomId)
            if (!current()) return
            // Never ask for more than the gateway serves in one page.
            val limit = openLimit
            // A first read starts a bounded way back from the end: a room's whole history can be long, and
            // scrolling up reads the rest (loadEarlier).
            if (loadedFrom == null) {
                val from = maxOf(0, (state.room.latestSeq ?: 0) - limit)
                loadedFrom = from
                readThrough = from
            }
            // A page that stops short of the end is followed right away, so the newest lines aren't a poll late.
            var pages = 0
            do {
                val page = owner.log(roomId, sinceSeq = readThrough, limit = limit)
                if (!current()) return
                openEvents = mergeRoomEvents(openEvents, page.events)
                val advanced = page.cursor > readThrough
                readThrough = maxOf(readThrough, page.cursor)
                pages++
            } while (page.hasMore && advanced && pages < MAX_PAGES_PER_READ)
            // Only a fresh listing followed by this owner's successful state and log unlocks a draft.
            val draft = interruptedDraft?.takeIf { it.key == key && route?.profile != null && ownerCapabilities?.driver == true }
            if (draft != null) {
                interruptedDraft = null
                composer.setTextAndPlaceCursorAtEnd(draft.text)
                if (draft.files.isNotEmpty()) _opened.update { it?.copy(attachments = draft.files) }
            }
            // An unanswered send that shows up in the log did land: the same words later are a new message.
            // A file send is known by its uploads' ids, which only it can carry; the gateway may keep its text
            // differently (absent when empty).
            val files = unansweredFiles[key]
            listOfNotNull(files, unansweredSend?.takeIf { it !== files }).filter { it.key == key }.forEach { pending ->
                val ids = pending.files.map { pending.uploaded[it.id]?.attachmentId }
                val landed = openEvents.any {
                    it.seq > pending.sentAfter && it.kind == "message.user" &&
                        if (pending.files.isEmpty()) it.messageText?.trim() == pending.text
                        else it.messageAttachments.map { file -> file.attachmentId } == ids
                }
                if (landed) {
                    if (unansweredSend === pending) unansweredSend = null
                    if (unansweredFiles[key] === pending) unansweredFiles.remove(key)
                    if ((pending.files.isNotEmpty() || draft != null) && composerText() == pending.text) composer.clearText()
                    if (pending.files.isNotEmpty()) {
                        fileSendJob?.cancel()
                        fileSendJob = null
                        _opened.update { it?.copy(attachments = it.attachments.filterNot { file -> file in pending.files }, attachmentRetry = false, notice = null) }
                    }
                }
            }
            val inSidebar = state.room.isSidebarRoom()
            _opened.update { open ->
                open?.copy(
                    room = state.room,
                    inSidebar = inSidebar,
                    lines = roomLines(openEvents, state.room.members),
                    waiting = waitingFor(openEvents, state.room.members),
                    working = state.driverStatus?.working == true,
                    pendingActions = state.driverStatus?.pendingActions.orEmpty(),
                    loading = false,
                    error = null,
                    canLoadEarlier = (loadedFrom ?: 0) > 0,
                )?.withStatus()
            }
            roomsBotsRoom.afterRead(roomId, openEvents, state, readThrough)
            // On screen, so read: the sidebar's dot and the next notification start after this.
            if (inSidebar) gateway.value?.let { seen.markSeen(it, roomId, readThrough) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A late failure for a room that's no longer open leaves the one on screen alone.
            if (current()) _opened.update { it?.copy(loading = false,
                error = e.message?.let(Words::Raw) ?: words(Res.string.rooms_read_failed)) }
        }
    }

    private fun newId(what: String): String = "$what-${Uuid.random()}"

    /** A send with no answer back: [sentAfter] is the log seq read through when it went out. */
    private class UnansweredSend(val key: String, val text: String, val eventId: String, val sentAfter: Int,
        var files: List<OutgoingAttachment>, val implicitScope: RoomRoute?,
        val uploaded: MutableMap<String, RoomAttachment> = mutableMapOf(), var submitted: Boolean = false) {

        /** Send went out without a known answer at least once, so it may be in the room; a later refusal doesn't undo that. */
        var mayHavePosted = false
            private set

        /**
         * Records a Send whose answer is unknown. Every file is uploaded by then, and a retry needs only the
         * receipts, so the bytes can go.
         */
        fun markUnknown() {
            if (!submitted) return
            mayHavePosted = true
            if (files.any { it.id !in uploaded }) return
            files = files.map { if (it.bytes.isEmpty()) it else OutgoingAttachment(it.id, it.name, it.mimeType, ByteArray(0), it.thumbnail) }
        }
    }

    private companion object {
        /** The roster's fallback read; rooms change on other clients too, and send no event here. */
        const val REFRESH_MS = 30_000L

        /** How fast an open room is followed while the driver works or something waits on the user. */
        const val ACTIVE_POLL_MS = 2_000L

        /** …and when it's quiet. */
        const val IDLE_POLL_MS = 10_000L

        /** Events per log page, at most; the gateway's own `max_log_limit` can make it smaller. */
        const val PAGE = 200

        /** How many pages one read follows before leaving the rest to the next poll. */
        const val MAX_PAGES_PER_READ = 5

        /** Messages per page, and pages, read for a member's context estimate in `/status`. */
        const val CONTEXT_PAGE = 500
        const val CONTEXT_PAGES = 4

        /** All of an app's messages go on one line of the conversation. */
        const val MAIN_THREAD = "main"

        val UNKNOWN_METHOD = Regex("method not found|unknown method|no handler", RegexOption.IGNORE_CASE)
    }
}
