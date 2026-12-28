package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.rooms.DesktopLine
import dev.hermeskotlin.core.rooms.DesktopRoom
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Monitor
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.bots.PeopleGutter
import dev.hermeskotlin.ui.bots.PeopleNotice
import dev.hermeskotlin.ui.chat.BarStatus
import dev.hermeskotlin.ui.chat.StatusTone
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * One Desktop room, open, on the page every room has. Desktop runs the room — its rounds, its log, its
 * watermarks — so this shows the mirror's newest lines; where this app can't take part, the foot says where
 * to continue in the composer's place.
 */
@Composable
fun DesktopRoomScreen(room: DesktopRoom, onOpenSidebar: () -> Unit, onBack: () -> Unit, onOpenFile: (String?, GatewayFile) -> Unit = { _, _ -> }) {
    val faces = LocalBotFaces.current
    // Taking part from here (rooms-bots, DesktopRoomTakePart.kt): what this app wrote shows until a sync brings it.
    val takePart = rememberDesktopRoomTakePart(room)
    val shown = takePart?.room(room) ?: room
    val members = remember(shown.key, shown.members) { shown.roomMembers() }
    val lines = remember(shown.lines) { shown.roomLines() }
    val where = stringResource(Res.string.rooms_desktop_status)
    RoomPage(
        head = {
            RoomHead(
                shown.name,
                members,
                faces,
                // Who's in it, each by its bot's name as over its lines: the mirror names them by profile.
                status = BarStatus(if (members.isEmpty()) where else members.joinToString(", ") { faces.roomBot(it.profile).label }, StatusTone.Neutral),
                onOpenSidebar = onOpenSidebar,
            ) {
                MenuAction(stringResource(Res.string.rooms_close), Glyphs.X, onBack)
            }
            if (members.isNotEmpty()) RoomHeadNote(where)
        },
        foot = {
            if (takePart != null) {
                DesktopRoomComposer(takePart, shown, faces.bots)
            } else {
                // Why there is no composer: the room keeps running on Desktop; this is its newest lines.
                RoomFoot(
                    over = { PeopleNotice(Glyphs.Monitor, stringResource(Res.string.rooms_desktop_detail), Modifier.padding(horizontal = PeopleGutter)) },
                    composer = {},
                )
            }
        },
    ) {
        if (lines.isEmpty()) QuietRoom(members, faces, stringResource(Res.string.rooms_desktop_empty)) else Transcript(shown, lines, faces, onOpenFile)
    }
}

/** The mirror's newest lines, drawn as the hosted room draws them; there is nothing older to read. */
@Composable
private fun Transcript(room: DesktopRoom, lines: List<RoomLine.Message>, faces: BotFaces, onOpenFile: (String?, GatewayFile) -> Unit) {
    val listState = rememberLazyListState()
    val omittedRow = if (room.omitted > 0) 1 else 0
    // The newest line is what an open room is read for: opening lands there, and a line synced in since
    // brings the end into view, as the hosted room does.
    val newest = lines.lastOrNull()?.eventId
    var atEndOnce by remember(room.key) { mutableStateOf(false) }
    LaunchedEffect(room.key, newest) {
        if (newest == null) return@LaunchedEffect
        val end = lines.size - 1 + omittedRow
        if (atEndOnce) listState.animateScrollToItem(end) else listState.scrollToItem(end)
        atEndOnce = true
    }
    // Keyed by message id: the copy is a sliding window, so a line's place in it moves as new ones come.
    RoomLineList(lines, listState, faces, onOpenFile, lineKey = { (it as RoomLine.Message).eventId }, omitted = room.omitted)
}

/**
 * The copy's lines as the transcript draws them, each with a key of its own: the message id, or its place
 * when a legacy entry has none (or repeats one).
 */
internal fun DesktopRoom.roomLines(): List<RoomLine.Message> {
    val seen = mutableSetOf<String>()
    return lines.mapIndexed { index, line -> line.toRoomLine(index, line.id?.takeIf { seen.add(it) } ?: "desktop:$index") }
}

/**
 * The line as the transcript draws it; the mirror's times are epoch millis, the lines read seconds. The
 * mirror names a member by its profile ("default"), so the name shown is the bot's own label.
 */
private fun DesktopLine.toRoomLine(index: Int, key: String): RoomLine.Message = RoomLine.Message(
    seq = index,
    fromUser = fromUser,
    speaker = null,
    text = text,
    eventId = key,
    profile = speaker.takeUnless { fromUser },
    createdAt = at?.div(1000.0),
)

/**
 * The profile a Desktop room's file is read through: a member whose name is one of this gateway's [bots].
 * The mirror doesn't say which gateway a member ran on, so a name the roster doesn't know reads nothing.
 * A name is all there is to go on: a member that ran elsewhere under a name this gateway also has (such as
 * "default") still reads this gateway's file at that path.
 */
internal fun desktopFileOwner(speaker: String?, bots: List<Bot>): String? = speaker?.takeIf { name -> bots.any { it.name == name } }
