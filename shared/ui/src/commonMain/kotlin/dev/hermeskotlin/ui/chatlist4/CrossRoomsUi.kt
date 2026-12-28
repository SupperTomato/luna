package dev.hermeskotlin.ui.chatlist4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.chatlist4.CrossRoom
import dev.hermeskotlin.core.chatlist4.CrossRoomEntry
import dev.hermeskotlin.core.chatlist4.CrossRoomMember
import dev.hermeskotlin.core.chatlist4.CrossRoomProgress
import dev.hermeskotlin.core.chatlist4.CrossRoomSender
import dev.hermeskotlin.core.chatlist4.CrossRoomStore
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.bots.BotAvatar
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.bots.PeopleFace
import dev.hermeskotlin.ui.bots.PeopleHeader
import dev.hermeskotlin.ui.chat.BarButton
import dev.hermeskotlin.ui.chat.BarStatus
import dev.hermeskotlin.ui.chat.ComposerKey
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.READING_WIDTH
import dev.hermeskotlin.ui.chat.SendButton
import dev.hermeskotlin.ui.chat.SendIcon
import dev.hermeskotlin.ui.chat.StatusTone
import dev.hermeskotlin.ui.chat.TopBar
import dev.hermeskotlin.ui.chat.composerKey
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.rooms.MemberLine
import dev.hermeskotlin.ui.rooms.RoomMemberFace
import dev.hermeskotlin.ui.rooms.UserLine
import dev.hermeskotlin.ui.rooms.roomBot
import dev.hermeskotlin.ui.rooms.roomLineAir
import dev.hermeskotlin.ui.rooms.roomLineFollows
import dev.hermeskotlin.ui.sessions.ListWords
import dev.hermeskotlin.ui.sessions.NameHead
import dev.hermeskotlin.ui.sessions.PlaceRow
import dev.hermeskotlin.ui.sessions.SheetKeys
import dev.hermeskotlin.ui.sessions.SheetNote
import dev.hermeskotlin.ui.sessions.shortAge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * The rooms made on this device with bots on several gateways (chatlist4): which one is open, and which members each
 * is waiting on. A send runs in the app's scope, so leaving the room doesn't drop a reply on its way.
 */
object CrossRooms {
    private val _open = MutableStateFlow<String?>(null)

    /** The room on screen in the chat's place; null for none. */
    val open: StateFlow<String?> = _open.asStateFlow()

    private val _waiting = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    /** By room id, the members whose reply is on its way. */
    val waiting: StateFlow<Map<String, Set<String>>> = _waiting.asStateFlow()

    fun open(id: String) {
        _open.value = id
    }

    fun close() {
        _open.value = null
    }

    internal fun send(roomId: String, text: String) {
        val sender = koinOrNull<CrossRoomSender>() ?: return
        val scope = koinOrNull<CoroutineScope>() ?: return
        scope.launch {
            sender.send(roomId, text) { progress ->
                _waiting.update { all ->
                    val now = all[roomId].orEmpty()
                    val next = when (progress) {
                        is CrossRoomProgress.Waiting -> now + progress.memberKey
                        is CrossRoomProgress.Done -> now - progress.memberKey
                    }
                    if (next.isEmpty()) all - roomId else all + (roomId to next)
                }
            }
        }
    }
}

private inline fun <reified T : Any> koinOrNull(): T? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<T>() }.getOrNull()

internal fun crossRoomStoreOrNull(): CrossRoomStore? = koinOrNull()

/** The rooms made on this device, read once; empty without the store (previews, tests). */
@Composable
internal fun rememberCrossRooms(): List<CrossRoom> {
    val store = remember { crossRoomStoreOrNull() } ?: return emptyList()
    LaunchedEffect(store) { store.load() }
    val rooms by store.rooms.collectAsState()
    return rooms
}

/** "Scribe (Mac), Ops (Box)": who is in the room and where. */
internal fun crossRoomSubtitle(room: CrossRoom): String = room.members.joinToString(", ") { "${it.label} (${it.gatewayLabel})" }

/** Whose reply [room] is waiting for, by name. */
private fun awaited(room: CrossRoom, waiting: Set<String>): String = room.members.filter { it.key in waiting }.joinToString(", ") { it.label }

/**
 * The roster's "Rooms across gateways" section: the rooms made here, and + to make one. Shown once there is one,
 * or once another gateway is signed in ([canMake]).
 */
internal fun LazyListScope.crossRoomSection(rooms: List<CrossRoom>, canMake: Boolean, onOpen: (CrossRoom) -> Unit, onNew: () -> Unit, onDelete: (CrossRoom) -> Unit) {
    if (rooms.isEmpty() && !canMake) return
    item(key = "chatlist4-crossrooms") {
        PeopleHeader(stringResource(Res.string.port4_chatlist4_rooms_section), count = rooms.size, top = 12.dp) {
            if (canMake) IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.port4_chatlist4_rooms_new), onClick = onNew, tint = Theme[colors][textSecondary])
        }
    }
    if (rooms.isEmpty()) item(key = "chatlist4-crossrooms-empty") { ListWords(stringResource(Res.string.port4_chatlist4_rooms_none)) }
    items(rooms, key = { "chatlist4-crossroom:${it.id}" }) { room -> CrossRoomRow(room, { onOpen(room) }, { onDelete(room) }) }
}

/** A room in the roster: its world, its name, who is in it, or whom it waits for. A long press or a right click asks to delete it. */
@Composable
private fun CrossRoomRow(room: CrossRoom, onClick: () -> Unit, onDelete: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val all by CrossRooms.waiting.collectAsState()
    val waiting = all[room.id].orEmpty()
    AcrossRow(
        name = room.name,
        line = if (waiting.isEmpty()) crossRoomSubtitle(room) else stringResource(Res.string.port4_chatlist4_rooms_waiting, awaited(room, waiting)),
        age = if (room.updatedAt > 0) shortAge(room.updatedAt / 1000.0) else "",
        onClick = onClick,
        onClickLabel = stringResource(Res.string.port4_chatlist4_rooms_open, room.name),
        onLongClick = { asking = true },
        onLongClickLabel = stringResource(Res.string.port4_chatlist4_rooms_delete),
    ) {
        World(room.name, size = PeopleFace, mark = if (waiting.isEmpty()) null else WorldMark(0.5f, PhaseTone.Working))
    }
    Dialog(
        visible = asking,
        onDismissRequest = { asking = false },
        title = stringResource(Res.string.port4_chatlist4_rooms_delete_title, room.name),
        message = stringResource(Res.string.port4_chatlist4_rooms_delete_detail),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { asking = false }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.port4_chatlist4_rooms_delete), onClick = { asking = false; onDelete() }, variant = ButtonVariant.Danger)
        },
    )
}

/**
 * Makes a room: its name first, large, beside the world it gives it, then the bots of every signed-in gateway to pick from,
 * two at least. A room left without a name goes by those in it, so they stand where it would be typed.
 */
@Composable
internal fun CreateCrossRoomDialog(
    visible: Boolean,
    candidates: List<CrossRoomMember>,
    onDismiss: () -> Unit,
    onCreate: (String, List<CrossRoomMember>) -> Unit,
    /** The bots picked when it opens (snapshots); none in the app. */
    initialPicked: Set<String> = emptySet(),
) {
    val name = rememberTextFieldState()
    var picked by remember { mutableStateOf(initialPicked) }
    LaunchedEffect(visible) {
        if (visible) {
            picked = initialPicked
            name.clearText()
        }
    }
    val chosen = candidates.filter { it.key in picked }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
            NameHead(
                stringResource(Res.string.port4_chatlist4_rooms_new), name,
                label = stringResource(Res.string.port4_chatlist4_rooms_name),
                hint = chosen.joinToString(", ") { it.label }.ifEmpty { stringResource(Res.string.port4_chatlist4_rooms_name_hint) },
                autofocus = true,
            )
            LunaSheetLabel(stringResource(Res.string.port4_chatnav4_room_pick), count = chosen.size.takeIf { it > 0 })
            for ((gateway, members) in candidates.groupBy { it.gatewayLabel }) {
                GatewayName(gateway)
                members.forEach { member ->
                    val on = member.key in picked
                    PlaceRow(member.label, path = null, onClick = { picked = if (on) picked - member.key else picked + member.key }, picked = on) {
                        BotAvatar(remember(member) { Bot(name = member.profile, displayName = member.label) }, picture = null, size = 36.dp)
                    }
                }
            }
            SheetNote(stringResource(Res.string.port4_chatnav4_room_detail))
        }
        SheetKeys {
            Button(
                stringResource(Res.string.port4_chatlist4_rooms_create),
                onClick = { onCreate(name.text.toString(), chosen) },
                size = ButtonSize.Large,
                enabled = chosen.size >= 2,
            )
        }
    }
}

/** Over the bots of one gateway: "On Box", with the gateway's own world. */
@Composable
private fun GatewayName(label: String) = Row(
    Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 14.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() },
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    World(label, size = 18.dp)
    Text(
        stringResource(Res.string.port4_chatlist4_away_section, label),
        style = Theme[typography][dev.hermeskotlin.designsystem.label],
        color = Theme[colors][textSecondary],
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * A room made here, in the chat's place: its transcript (each bot under its name and gateway) and a composer whose
 * message goes to the room's members only, each on its own gateway.
 */
@Composable
fun CrossRoomScreen(roomId: String, onOpenSidebar: () -> Unit, onBack: () -> Unit) {
    val rooms = rememberCrossRooms()
    val room = rooms.firstOrNull { it.id == roomId }
    PlatformBackHandler(enabled = true, onBack = onBack)
    if (room == null) {
        // Deleted meanwhile (or not loaded yet): nothing to show.
        Box(Modifier.fillMaxSize())
        return
    }
    val waitingAll by CrossRooms.waiting.collectAsState()
    CrossRoomView(room, waitingAll[room.id].orEmpty(), onOpenSidebar, onBack, onSend = { CrossRooms.send(room.id, it) })
}

/** The room as drawn, from plain data (snapshots draw this). */
@Composable
internal fun CrossRoomView(room: CrossRoom, waiting: Set<String>, onOpenSidebar: () -> Unit, onBack: () -> Unit, onSend: (String) -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = READING_WIDTH).fillMaxSize()) {
            TopBar(
                title = room.name,
                titleFace = { World(room.name, size = 32.dp) },
                status = BarStatus(room.members.joinToString(", ") { it.label }, if (waiting.isEmpty()) StatusTone.Neutral else StatusTone.Busy),
                onOpenSidebar = onOpenSidebar,
                onNewChat = null,
                onOpenMenu = null,
                trailing = { BarButton(Glyphs.X, stringResource(Res.string.rooms_close), onClick = onBack) },
            )
            CrossRoomLines(room, waiting, Modifier.weight(1f).fillMaxWidth())
            CrossRoomComposer(ready = waiting.isEmpty(), onSend = onSend)
        }
    }
}

/** The transcript: who is in the room, what was said, and whose reply is still to come, where it will stand. */
@Composable
private fun CrossRoomLines(room: CrossRoom, waiting: Set<String>, modifier: Modifier) {
    val faces = LocalBotFaces.current
    val lines = remember(room.entries) { room.entries.mapIndexed { index, entry -> entry.toRoomLine(index) } }
    // The room's people are the first item, so its newest line has the index of how many there are. It opens there.
    val list = rememberLazyListState(initialFirstVisibleItemIndex = lines.size)
    val moves = lunaMotionAllowed()
    LaunchedEffect(lines.size) { if (moves) list.animateScrollToItem(lines.size) else list.scrollToItem(lines.size) }
    ScrollbarBox(list, modifier) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = PageGutter, vertical = 16.dp),
        ) {
            item(key = "members") { RoomPeople(room, faces) }
            itemsIndexed(room.entries, key = { _, entry -> entry.id }) { index, entry ->
                val line = lines[index]
                // What went wrong is a notice, not a member's words: it stands apart, and nothing goes on from it.
                val apart = entry.failed || room.entries.getOrNull(index - 1)?.failed == true
                val before = lines.getOrNull(index - 1)
                val follows = !apart && roomLineFollows(before, line)
                Box(Modifier.padding(top = if (before == null || apart) NOTICE_AIR else roomLineAir(before, line))) {
                    when {
                        entry.fromUser -> UserLine(line)
                        entry.failed -> StatusDot(Status.Error, stringResource(Res.string.port4_chatlist4_rooms_member_failed, line.speaker ?: entry.name, entry.text))
                        else -> MemberLine(line, continued = follows, faces = faces)
                    }
                }
            }
            if (waiting.isNotEmpty()) item(key = "waiting") {
                StatusDot(
                    Status.Working,
                    stringResource(Res.string.port4_chatlist4_rooms_waiting, awaited(room, waiting)),
                    Modifier.padding(top = NOTICE_AIR).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

/** The air over a notice, over what comes after one, and over the first line, under the room's people. */
private val NOTICE_AIR = 14.dp

/** A transcript line as the hosted room draws it: the bot named with its gateway, its face by its profile. */
private fun CrossRoomEntry.toRoomLine(index: Int) = RoomLine.Message(
    seq = index,
    fromUser = fromUser,
    speaker = if (fromUser) null else "$name ($gatewayLabel)",
    text = text,
    eventId = id,
    profile = memberKey?.substringAfterLast('|').takeUnless { fromUser },
    createdAt = at / 1000.0,
)

/** Who is in the room and where, as a play lists its people before the first line, and what a message to them costs. */
@Composable
private fun RoomPeople(room: CrossRoom, faces: BotFaces) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            room.members.forEach { member ->
                Column(Modifier.widthIn(max = 120.dp).semantics(mergeDescendants = true) {}) {
                    RoomMemberFace(faces.roomBot(member.profile), faces, size = PeopleFace, modifier = Modifier.padding(bottom = 8.dp))
                    Text(member.label, style = Theme[typography][label], color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(member.gatewayLabel, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (room.entries.isEmpty()) {
            Text(stringResource(Res.string.port4_chatlist4_rooms_empty), style = Theme[typography][section], color = Theme[colors][text])
        }
        Text(stringResource(Res.string.port4_chatlist4_rooms_cost, room.members.size), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/** One pane to write on, its lit key at the end of the last line. Nothing goes out while the room waits for the last message's replies. */
@Composable
private fun CrossRoomComposer(ready: Boolean, onSend: (String) -> Unit) {
    val prompt = rememberTextFieldState()
    val hint = stringResource(Res.string.port4_chatlist4_rooms_hint)
    val canSend = ready && prompt.text.isNotBlank()
    val send = {
        if (canSend) {
            onSend(prompt.text.toString())
            prompt.clearText()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = PageCardSide, end = PageCardSide, top = 8.dp, bottom = 12.dp)
            .glass(RoundedCornerShape(Theme[radii][radiusXLarge]))
            .padding(start = PageGutter - PageCardSide, end = 6.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        UnstyledTextField(
            state = prompt,
            accessibilityLabel = hint,
            textStyle = Theme[typography][body],
            textColor = Theme[colors][text],
            cursorBrush = SolidColor(Theme[colors][accent]),
            // Left unspecified, the selection and its handles wouldn't show.
            selectionColors = LocalTextSelectionColors.current,
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            // Enter sends and Shift+Enter starts a line on the desktop, as in the chat's composer.
            modifier = Modifier.weight(1f).then(
                if (isDesktop) Modifier.onPreviewKeyEvent { event -> (composerKey(event) == ComposerKey.Send).also { if (it) send() } } else Modifier,
            ),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
                TextInput(
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(hint, style = Theme[typography][body], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
        SendButton(SendIcon.Send, onClick = send, enabled = canSend)
    }
}
