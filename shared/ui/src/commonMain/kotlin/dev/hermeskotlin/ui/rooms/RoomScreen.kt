package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.core.rooms.RoomPendingAction
import dev.hermeskotlin.core.rooms.RoomRouting
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Lock
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.bots.PeopleGutter
import dev.hermeskotlin.ui.bots.PeopleNotice
import dev.hermeskotlin.ui.chat.BarStatus
import dev.hermeskotlin.ui.chat.FileDownload
import dev.hermeskotlin.ui.chat.FileLoad
import dev.hermeskotlin.ui.chat.ImageViewer
import dev.hermeskotlin.ui.chat.LocalGalleryViewport
import dev.hermeskotlin.ui.chat.LocalMediaLoader
import dev.hermeskotlin.ui.chat.StatusTone
import dev.hermeskotlin.ui.chat.ViewerImage
import dev.hermeskotlin.ui.chat.fileDownload
import dev.hermeskotlin.ui.chat.fileLoad
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.text
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.keysLabel
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * One hosted room, open, laid out as a conversation is: the chat's top bar with the members' worlds, what was said from
 * the gateway's log with each bot under its own world and name, and the composer on the Moon's horizon.
 * The room keeps running on the gateway with nobody watching.
 */
@Composable
fun RoomScreen(
    viewModel: RoomsViewModel = koinViewModel(),
    onOpenSidebar: () -> Unit,
    onBack: () -> Unit,
    onOpenFile: (String?, GatewayFile) -> Unit = { _, _ -> },
    /** `/model @member` was sent: opens the model picker of that member's bot. */
    onPickModel: (RoomMember) -> Unit = {},
    /** Off while a page covers the room (Settings, the bot editor, a plugin), so its keys don't type in it unseen. */
    keysEnabled: Boolean = true,
) {
    val open by viewModel.opened.collectAsStateWithLifecycle()
    val room = open ?: return
    // Also resets dialogs, Find, attachments and the transcript for equal ids in different profiles.
    key(room.draftKey, room.room.localKey) {
        RoomView(room, viewModel, LocalBotFaces.current, onOpenSidebar = onOpenSidebar, onBack = onBack, onOpenFile = onOpenFile,
            onPickModel = onPickModel, keysEnabled = keysEnabled)
    }
}

/** What an open room can ask for; [RoomsViewModel] does it all, previews nothing. */
interface RoomActions {
    /** What the user is typing to the room. */
    val composer: TextFieldState
    fun addAttachments(picked: List<OutgoingAttachment>, draftKey: Int) {}
    fun removeAttachment(id: String) {}
    fun attachmentError(message: Words, draftKey: Int) {}
    fun send()
    fun stop()
    fun loadEarlier()
    fun approve(action: RoomPendingAction, choice: String)
    fun retry(action: RoomPendingAction)
    fun renameRoom(room: Room, name: String)
    fun deleteRoom(room: Room)
    fun dismissRoomNotice()
    /** The model picker `/model` asked for is up: [OpenRoom.pickModelFor] goes back to null. */
    fun modelPickerShown() {}
    fun closeStatus() {}

    /** Read through the bot's [profile]; [eventId] distinguishes pictures delivered at the same path. */
    suspend fun loadMedia(profile: String?, source: String, eventId: String? = null): ByteArray? = null

    /** The mic beside Send ([RoomDictation]); none where the app has no microphone to give it. */
    val dictation: RoomDictation? get() = null

    /** Bot rounds, settings, members, Continue, Discard and file downloads (RoomsBotsRoom.kt); none in previews. */
    val roomsBots: RoomsBotsActions? get() = null
}

/**
 * What a bot's line needs to show the pictures and files it delivered: [load] reads one through the speaking
 * bot's profile, [open] takes the line's loader into the viewer, [notify] says how a Save or Share went.
 */
internal class RoomMedia(
    val load: suspend (profile: String?, source: String, eventId: String?) -> ByteArray?,
    val open: (load: suspend (String) -> ByteArray?, image: ViewerImage) -> Unit,
    val notify: (String) -> Unit,
)

/** The open room's [RoomMedia]; null where lines carry none (a Desktop room's copy). */
internal val LocalRoomMedia = staticCompositionLocalOf<RoomMedia?> { null }

/** An open room's layout, apart from the view model, so previews can draw it from sample data. */
@Composable
internal fun RoomView(
    room: OpenRoom,
    viewModel: RoomActions,
    faces: BotFaces,
    onOpenSidebar: () -> Unit,
    onBack: () -> Unit,
    onOpenFile: (String?, GatewayFile) -> Unit = { _, _ -> },
    onPickModel: (RoomMember) -> Unit = {},
    keysEnabled: Boolean = true,
) {
    var ask by remember { mutableStateOf<RoomAsk?>(null) }
    val pickModel by rememberUpdatedState(onPickModel)
    LaunchedEffect(room.pickModelFor) {
        val member = room.pickModelFor ?: return@LaunchedEffect
        pickModel(member)
        viewModel.modelPickerShown()
    }
    RoomAskDialogs(ask, onDismiss = { ask = null }, onRename = viewModel::renameRoom, onDelete = viewModel::deleteRoom)
    var roomsBotsAsk by remember(room.room.roomId) { mutableStateOf<RoomsBotsAsk?>(null) }
    viewModel.roomsBots?.let { RoomsBotsDialogs(roomsBotsAsk, room, faces, it, onDismiss = { roomsBotsAsk = null }) }
    // A bot from another gateway, seated from the member editor (projects5); the room's read loop shows the new seat.
    if (room.room.route == null) RoomPeers5Host(onSeated = {})
    val lead = room.extras.context?.takeIf { it.routing == RoomRouting.LEAD }?.leadMemberId
    RoomStatusSheet(room.status, faces, lead, onClose = viewModel::closeStatus)
    // Keep the line's profile and event bound for every picture in the open gallery.
    var viewing by remember(viewModel, room.room.roomId, room.draftKey) {
        mutableStateOf<Pair<suspend (String) -> ByteArray?, ViewerImage>?>(null)
    }
    // How a Save or Share of a bot's file went, said as the room's own notices are.
    var said by remember(room.room.roomId) { mutableStateOf<String?>(null) }
    val media = remember(viewModel, room.room.roomId, room.draftKey) {
        RoomMedia(load = viewModel::loadMedia, open = { load, image -> viewing = load to image }, notify = { said = it })
    }
    var transcriptHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    // Find in the room (projects5): its words, speaker and match, this room's own.
    val find = remember(room.room.roomId) { RoomFind5State() }
    val members = room.room.members
    RoomPage(
        head = {
            RoomHead(
                room.room.name,
                members,
                faces,
                // Who's in it, unless the room waits on the user.
                status = when {
                    room.pendingActions.isNotEmpty() -> BarStatus(stringResource(Res.string.rooms_waiting_on_you), StatusTone.Waiting)
                    members.isNotEmpty() -> BarStatus(members.joinToString(", ") { it.label }, StatusTone.Neutral)
                    else -> null
                },
                onOpenSidebar = onOpenSidebar,
            ) {
                MenuAction(findLabel(), Glyphs.Search) { find.openFromButton() }
                if (room.canAct) {
                    RoomMenuActions(onRename = { ask = RoomAsk.Rename(room.room) }, onDelete = { ask = RoomAsk.Delete(room.room) }) {
                        if (viewModel.roomsBots != null) RoomsBotsMenuActions(room.extras) { roomsBotsAsk = it }
                        MenuAction(stringResource(Res.string.rooms_close), Glyphs.X, onBack)
                    }
                } else {
                    MenuAction(stringResource(Res.string.rooms_close), Glyphs.X, onBack)
                }
            }
            if (room.room.route != null) RoomHeadNote(room.room.ownerLabel())
            RoomFind5Panel(find, room.lines, members, room.canLoadEarlier, room.loadingEarlier, room.loading, keysEnabled, viewModel::loadEarlier)
        },
        foot = {
            HostedFoot(room, viewModel, faces, said, onSaid = { said = null }, onAsk = { roomsBotsAsk = it }, keysEnabled)
        },
    ) {
        Box(Modifier.fillMaxSize().onSizeChanged { transcriptHeight = it.height }) {
            // One transcript per room: another room's place and first jump don't carry over to this one.
            key(room.room.roomId) {
                CompositionLocalProvider(
                    LocalRoomMedia provides media,
                    // A bot's pictures fit the transcript, as a chat's do, also in a short landscape window.
                    LocalGalleryViewport provides with(density) { transcriptHeight.toDp() },
                    LocalRoomsBots provides viewModel.roomsBots?.let { RoomsBotsLocal(it, room.extras) },
                ) {
                    Transcript(room, faces, onLoadEarlier = viewModel::loadEarlier, onOpenFile = onOpenFile, foundSeq = find.foundSeq.takeIf { find.open },
                        findWords = find.marks())
                }
            }
        }
    }
    viewing?.let { (load, image) ->
        CompositionLocalProvider(LocalMediaLoader provides load) {
            ImageViewer(image, onDismiss = { viewing = null })
        }
    }
}

/** Find in the room, with its keys where there are keys. */
@Composable
private fun findLabel(): String {
    val words = stringResource(Res.string.projects5_room_find)
    return if (isDesktop) "$words (${keysLabel("Ctrl+F")})" else words
}

/**
 * The foot of a hosted room: how something went, what waits for the user or who replies, then the composer. A room that
 * can only be read says so in its place.
 */
@Composable
private fun HostedFoot(
    room: OpenRoom,
    viewModel: RoomActions,
    faces: BotFaces,
    said: String?,
    onSaid: () -> Unit,
    onAsk: (RoomsBotsAsk) -> Unit,
    keysEnabled: Boolean,
) {
    if (!room.canAct && room.loading && room.error == null && room.notice == null && said == null) {
        // Nothing to say yet, only the system's bar to keep clear of.
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
        return
    }
    val mentions = rememberRoomMentions(room, viewModel, faces)
    val commands = rememberRoomCommands(room, viewModel)
    val aside = Modifier.padding(horizontal = PeopleGutter)
    RoomFoot(
        over = {
            // Scrolls among itself, so the composer under it keeps its place.
            Column(Modifier.weight(1f, fill = false).heightIn(max = 320.dp).verticalScrollWithBar()) {
                room.notice?.let { RoomSaid(it.text(), onDismiss = viewModel::dismissRoomNotice) }
                    ?: said?.let { RoomSaid(it, onDismiss = onSaid) }
                // A failed read in full, above whatever waits on the user; the loop keeps trying.
                room.error?.let { PeopleNotice(Glyphs.CloudOff, it.text(), aside, trouble = true) }
                if (room.canAct) {
                    RoomRoundsBar(room, viewModel.roomsBots)
                    RoomWaiting(room, onApprove = viewModel::approve, onRetry = viewModel::retry, onAsk = onAsk)
                    if (room.working && room.pendingActions.isEmpty()) RoomAtWork(room.waiting)
                } else if (!room.loading && room.error == null) {
                    PeopleNotice(Glyphs.Lock, stringResource(Res.string.rooms85_read_only), aside)
                }
            }
            if (room.canAct) {
                RoomMentions(room, mentions)
                RoomCommands(room, commands)
            }
        },
        composer = { if (room.canAct) RoomComposer(room, viewModel, mentions, commands, keysEnabled) },
    )
}

/**
 * The transcript: messages, system lines, and nothing of the room's machinery. Reaching its top reads
 * the lines before it, while the log goes back further.
 */
@Composable
private fun Transcript(room: OpenRoom, faces: BotFaces, onLoadEarlier: () -> Unit, onOpenFile: (String?, GatewayFile) -> Unit, foundSeq: Int? = null, findWords: RoomFind5Words? = null) {
    val lines = room.lines
    // Opened at the end of the newest line, also when that's a reply taller than the screen. The room is on
    // screen before its log is read, so the list is made again when the first lines come in, and its first
    // frame is already at the end.
    val listState = rememberSaveable(lines.isEmpty(), saver = LazyListState.Saver) {
        LazyListState(lines.lastIndex.coerceAtLeast(0), if (lines.isEmpty()) 0 else LIST_END)
    }
    // A newer line brings the end of the conversation into view; older ones read in above don't move the reader.
    val newest = lines.lastOrNull()?.seq
    // Whether the first jump to the end is done. That one is a snap, not a scroll down through the whole log;
    // only lines that come in later scroll into view.
    var atEndOnce by remember { mutableStateOf(false) }
    LaunchedEffect(newest) {
        if (newest == null) return@LaunchedEffect
        if (atEndOnce) listState.animateScrollToItem(lines.size - 1) else listState.scrollToItem(lines.size - 1, LIST_END)
        atEndOnce = true
    }
    // The line the reader is on when older lines are asked for, and how far down it sits, to put them back there.
    var anchor by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(room.loadingEarlier) {
        if (room.loadingEarlier) {
            anchor = lines.getOrNull(listState.firstVisibleItemIndex)?.let { it.seq to listState.firstVisibleItemScrollOffset }
        }
    }
    val oldest = lines.firstOrNull()?.seq
    LaunchedEffect(oldest) {
        val (seq, offset) = anchor ?: return@LaunchedEffect
        anchor = null
        val index = lines.indexOfFirst { it.seq == seq }
        if (index > 0) listState.scrollToItem(index, offset)
    }
    // At the top (or with nothing to show yet), read further back while there's more. Once older lines are
    // in, the reader is back on their line, off the top, so the next read waits for them to scroll up again.
    val atTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    LaunchedEffect(atTop, atEndOnce, lines.isEmpty(), room.canLoadEarlier, room.loadingEarlier, room.loading) {
        val wanted = lines.isEmpty() || (atTop && atEndOnce)
        if (wanted && room.canLoadEarlier && !room.loadingEarlier && !room.loading) onLoadEarlier()
    }
    when {
        (room.loading || room.loadingEarlier || room.canLoadEarlier) && lines.isEmpty() -> RoomLinesOnTheirWay()
        lines.isEmpty() && !room.canAct -> Unit
        lines.isEmpty() -> QuietRoom(room.room.members, faces, stringResource(Res.string.rooms_quiet))
        else -> Box(Modifier.fillMaxSize()) {
            RoomLineList(lines, listState, faces, onOpenFile, lineKey = { it.seq }, foundSeq = foundSeq, findWords = findWords)
            // Find's match brought on screen (projects5).
            LaunchedEffect(foundSeq) { roomFind5Scroll(listState, lines, foundSeq) }
            // Over the list, not in it: a row on top would hold the scroll there and pull the reader up.
            if (room.loadingEarlier) {
                Spinner(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(18.dp))
            }
        }
    }
}

/** A scroll offset past any line: the list stops it at the end of the last one. */
private const val LIST_END = 1_000_000

/** Opens the gateway file [link] points at as one of [profile]'s; a web link or anything else is left alone. */
internal fun roomFileLink(link: String, profile: String?, open: (String?, GatewayFile) -> Unit) {
    GatewayFile.fromLink(link)?.let { open(profile, it) }
}

/**
 * A room file keeps the gateway, the room and the speaking bot that own it, including for links inside its
 * preview. In a Desktop room [profile] is the member's name, and [shownIn] decides whether it is a bot here.
 */
internal data class RoomFileLink(val gateway: GatewayUrl, val room: String, val profile: String?, val file: GatewayFile) {
    /**
     * The link as the open [openRoom] shows it, or null when another room (or none) is open: a file saved
     * across process death can come back before its room does. A Desktop member's owner is looked up in
     * [bots] each time, so a tap made while the roster was still loading finds it once the roster arrives.
     */
    fun shownIn(openRoom: String?, bots: List<Bot>): RoomFileLink? = when {
        room != openRoom -> null
        room.startsWith(DESKTOP) -> copy(profile = desktopFileOwner(profile, bots))
        else -> this
    }

    suspend fun preview(media: MediaApi, linked: GatewayFile = file): FileLoad =
        if (profile.isNullOrBlank()) FileLoad.Failed(noOwner()) else media.fileLoad(gateway, linked, profile)

    suspend fun download(media: MediaApi, linked: GatewayFile = file): FileDownload =
        if (profile.isNullOrBlank()) FileDownload.Failed(noOwner()) else media.fileDownload(gateway, linked, profile)

    companion object {
        /** No request goes out without an owner: another profile's file at the same path is not this one. */
        private suspend fun noOwner(): String = getString(Res.string.rooms_file_no_owner)

        private const val HOSTED = "hosted:"
        private const val DESKTOP = "desktop:"

        /** The key [room] takes for the open room: a hosted room by its id, a Desktop room by its mirror key. */
        fun roomKey(hostedRoomId: String?, desktopRoomKey: String?): String? =
            hostedRoomId?.let { HOSTED + it } ?: desktopRoomKey?.let { DESKTOP + it }

        /** Kept across rotation and a folding screen, so an open file stays open. */
        val Saver = Saver<RoomFileLink?, List<Any>>(
            save = { link -> link?.let { arrayListOf(it.gateway.value, it.room, it.profile.orEmpty(), it.file.path, it.file.line ?: 0) } },
            restore = { saved ->
                GatewayUrl.parseOrNull(saved[0] as String)?.let { gateway ->
                    val file = GatewayFile(saved[3] as String, (saved[4] as Int).takeIf { it > 0 })
                    RoomFileLink(gateway, saved[1] as String, (saved[2] as String).ifEmpty { null }, file)
                }
            },
        )
    }
}
