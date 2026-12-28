package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.rooms.DESKTOP_MAX_MESSAGES
import dev.hermeskotlin.core.rooms.DESKTOP_MAX_ROUNDS
import dev.hermeskotlin.core.rooms.DESKTOP_ROOMS_KEY
import dev.hermeskotlin.core.rooms.DesktopDriveExit
import dev.hermeskotlin.core.rooms.DesktopDriveListener
import dev.hermeskotlin.core.rooms.DesktopEngineMember
import dev.hermeskotlin.core.rooms.DesktopNoCas
import dev.hermeskotlin.core.rooms.DesktopRoom
import dev.hermeskotlin.core.rooms.DesktopRoomNotice
import dev.hermeskotlin.core.rooms.DesktopRoomPort
import dev.hermeskotlin.core.rooms.DesktopRoomRunner
import dev.hermeskotlin.core.rooms.desktopEntries
import dev.hermeskotlin.core.rooms.normalizeDesktopEnvelope
import dev.hermeskotlin.core.rooms.parseDesktopRooms
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.commitComposingOnEnter
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Lock
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.ui.LocalWindowFit
import dev.hermeskotlin.ui.WindowFit
import dev.hermeskotlin.ui.bots.PeopleGutter
import dev.hermeskotlin.ui.bots.PeopleNotice
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The runner's calls over the open gateway connection. */
class GatewayDesktopRoomPort(private val connection: GatewayConnection) : DesktopRoomPort {
    override suspend fun call(method: String, params: JsonObject, timeoutMs: Long) =
        ((connection.state.value as? ConnectionState.Connected)?.client ?: throw RpcException(0, "Not connected to the gateway."))
            .request(method, params, timeoutMs)
}

/** This gateway's bots as room members: Bot Mode title and display name, so names read as Desktop shows them. */
internal fun desktopRoster(bots: List<Bot>): List<DesktopEngineMember> = bots.map { bot ->
    DesktopEngineMember(
        name = bot.name,
        title = (bot.metaBlock["title"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() },
        displayName = bot.displayName?.takeIf { it.isNotBlank() },
    )
}

/**
 * Taking part in one Desktop room from here (rooms-bots): the user's message goes into the mirror and this app runs
 * the members' rounds with Desktop's prompt ([DesktopRoomRunner]). [room] is what shows: the newest mirror this app
 * wrote, until a roster read brings one at least as new.
 */
class DesktopRoomTakePart internal constructor(private val runner: DesktopRoomRunner, private val scope: CoroutineScope, private val key: String) {
    private var written by mutableStateOf<DesktopRoom?>(null)
    var progress by mutableStateOf<Pair<String, Int>?>(null)
        private set
    var job by mutableStateOf<Job?>(null)
        private set
    val notices = mutableStateListOf<DesktopRoomNotice>()
    var ended by mutableStateOf<DesktopDriveExit?>(null)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    var noCas by mutableStateOf(false)
        private set

    val running: Boolean get() = job?.isActive == true

    /** [synced] (from the roster) or what this app wrote last, whichever is newer. */
    fun room(synced: DesktopRoom): DesktopRoom = written?.takeIf { it.revision >= synced.revision } ?: synced

    fun send(room: DesktopRoom, text: String, roster: List<DesktopEngineMember>) {
        if (running) return
        val roomId = room.roomId ?: room.key.substringAfter(':')
        notices.clear()
        ended = null
        problem = null
        job = scope.launch {
            try {
                // Carry on the newest thread, so each member's room session keeps its context.
                val thread = runCatching { runner.readMirror() }.getOrNull()?.envelope?.let { env ->
                    env.rooms[room.key]?.let { desktopEntries(it).lastOrNull()?.thread?.takeIf { t -> t != "legacy" } }
                }
                val result = runner.drive(roomId, thread, text, roster, object : DesktopDriveListener {
                    override fun progress(member: String?, round: Int) { progress = member?.let { it to round } }
                    override fun written(mirror: JsonObject) {
                        written = parseDesktopRooms(JsonObject(mapOf(DESKTOP_ROOMS_KEY to normalizeDesktopEnvelope(mirror).toJson()))).firstOrNull { it.key == key }
                    }
                    override fun notice(notice: DesktopRoomNotice) { notices += notice }
                })
                ended = result.exit
            } catch (e: CancellationException) {
                throw e
            } catch (e: DesktopNoCas) {
                noCas = true
            } catch (e: Exception) {
                problem = e.message ?: ""
            } finally {
                progress = null
            }
        }
    }

    fun stop() {
        scope.launch { runner.stop() }
    }

    /** The room closed mid-drive: its scope goes, so the member at work is interrupted on a scope of its own. */
    internal fun abandon() {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { runner.stop() }
    }
}

/** The room's take-part state, or null where there is no gateway connection to run it over. */
@Composable
internal fun rememberDesktopRoomTakePart(room: DesktopRoom): DesktopRoomTakePart? {
    val connection = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<GatewayConnection>() }.getOrNull() } ?: return null
    val scope = rememberCoroutineScope()
    val takePart = remember(room.key) { DesktopRoomTakePart(DesktopRoomRunner(GatewayDesktopRoomPort(connection)), scope, room.key) }
    // Leaving the room stops its drive: the members' turns run only while it is open.
    DisposableEffect(takePart) { onDispose { if (takePart.running) takePart.abandon() } }
    return takePart
}

/**
 * The foot of a Desktop room one can take part in: what kept a member from answering and how the last message went, who is
 * answering, what a message costs, then the words to send, whose key is Stop while the members answer.
 */
@Composable
internal fun DesktopRoomComposer(takePart: DesktopRoomTakePart, room: DesktopRoom, bots: List<Bot>) {
    val prompt = rememberTextFieldState()
    val roster = remember(bots) { desktopRoster(bots) }
    // All read here rather than in the foot's parts: that the job is over shows only in what it leaves behind.
    val running = takePart.running
    val progress = takePart.progress
    val ended = takePart.ended
    val problem = takePart.problem
    val noCas = takePart.noCas
    val aside = Modifier.padding(horizontal = PeopleGutter)
    RoomFoot(
        over = {
            // Scrolls by itself where there is little height, so the composer under it keeps its place.
            Column(Modifier.weight(1f, fill = false).heightIn(max = 320.dp).verticalScrollWithBar()) {
                if (takePart.notices.isNotEmpty()) {
                    // Each member can leave one every round: they scroll among themselves, so what follows stays in view.
                    Column(Modifier.fillMaxWidth().heightIn(max = 96.dp).verticalScrollWithBar()) {
                        takePart.notices.forEach { AsideLine(desktopNoticeText(it)) }
                    }
                }
                when {
                    noCas -> PeopleNotice(Glyphs.Lock, stringResource(Res.string.desktoprooms_no_cas), aside, trouble = true)
                    problem != null -> PeopleNotice(Glyphs.TriangleAlert, "${stringResource(Res.string.desktoprooms_failed)} $problem".trim(), aside, trouble = true)
                    ended == DesktopDriveExit.Capped -> AsideLine(stringResource(Res.string.desktoprooms_capped))
                    ended == DesktopDriveExit.Stopped -> AsideLine(stringResource(Res.string.desktoprooms_stopped))
                }
                progress?.let { (member, round) -> WorkingLine(stringResource(Res.string.desktoprooms_answering, member, round, DESKTOP_MAX_ROUNDS)) }
                // Before the field, so that it is read before anything is written in it.
                if (!noCas) AsideLine(stringResource(Res.string.desktoprooms_cost, room.members.size, DESKTOP_MAX_ROUNDS, DESKTOP_MAX_MESSAGES))
            }
        },
        composer = {
            if (!noCas) Row(
                Modifier.fillMaxWidth().padding(end = KEY_END, bottom = if (LocalWindowFit.current == WindowFit.Cover) 2.dp else 10.dp),
                // The key stays beside the last line as the message grows.
                verticalAlignment = Alignment.Bottom,
            ) {
                RoomField(
                    prompt,
                    stringResource(Res.string.desktoprooms_hint),
                    Modifier.weight(1f).padding(start = PageGutter, end = 8.dp, top = FIELD_AIR, bottom = FIELD_AIR).commitComposingOnEnter(prompt),
                    enabled = !running,
                    lines = 5,
                )
                // Not the chat's own key: that one says Enter sends, which here starts a line.
                IconButton(
                    if (running) Glyphs.Square else Glyphs.ArrowUp,
                    stringResource(if (running) Res.string.desktoprooms_stop else Res.string.desktoprooms_send),
                    onClick = {
                        if (running) {
                            takePart.stop()
                        } else {
                            takePart.send(room, prompt.text.toString(), roster)
                            prompt.clearText()
                        }
                    },
                    enabled = running || prompt.text.isNotBlank(),
                    tint = Theme[colors][onAccent],
                    containerColor = Theme[colors][accent],
                    iconSize = if (running) 15.dp else 19.dp,
                )
            }
        },
    )
}

/** With this much over and under it, a single line of the field stands level with the key's glyph. */
private val FIELD_AIR = if (isDesktop) 6.dp else 12.dp

/** The key's disc, which a phone draws a little inside its target, ends where the page's words do. */
private val KEY_END = if (isDesktop) PageGutter else 21.dp

@Composable
private fun desktopNoticeText(notice: DesktopRoomNotice): String = when (notice) {
    is DesktopRoomNotice.NotHere -> stringResource(Res.string.desktoprooms_not_here, notice.member)
    is DesktopRoomNotice.Busy -> stringResource(Res.string.desktoprooms_busy, notice.member)
    is DesktopRoomNotice.Failed -> stringResource(Res.string.desktoprooms_member_failed, notice.member, notice.error)
    is DesktopRoomNotice.Slow -> stringResource(Res.string.desktoprooms_slow, notice.member)
}
