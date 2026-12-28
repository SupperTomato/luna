package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.projects5.PeerBot5
import dev.hermeskotlin.core.projects5.PeerSeat5
import dev.hermeskotlin.core.projects5.RoomPeers5
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.BotFace
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.bots.PeopleGutter
import dev.hermeskotlin.ui.bots.PeopleNotice
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

private fun roomPeers5(): RoomPeers5? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<RoomPeers5>() }.getOrNull()

/** The room whose "Add a bot from another gateway" was asked for; shown by [RoomPeers5Host]. */
internal object RoomPeers5Requests {
    val open = MutableStateFlow<String?>(null)
}

/**
 * In the room's member editor: "Add a bot from another gateway", only when this gateway can bind one
 * (`groups.peer.register`) and the user is signed in to another gateway.
 */
@Composable
internal fun RoomPeers5AddRow(roomId: String, onDismiss: () -> Unit) {
    val peers = remember { roomPeers5() } ?: return
    val offered by produceState(false, roomId) { value = peers.offered() }
    if (!offered) return
    Row(
        // Laid out as the bots to pick above it are (PickBotRow), so its icon and words line up with theirs.
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PICKS_SIDE)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button) {
                onDismiss()
                RoomPeers5Requests.open.value = roomId
            }
            .heightIn(min = MinTouchTarget)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { TintedIcon(Glyphs.Globe, Theme[colors][accentText]) }
        Text(
            stringResource(Res.string.projects5_peer_add),
            modifier = Modifier.weight(1f),
            style = Theme[typography][body].copy(fontWeight = FontWeight.Medium),
            color = Theme[colors][text],
        )
    }
}

/** Shows the other gateways' bots to seat when asked; drawn once, by the room. */
@Composable
internal fun RoomPeers5Host(onSeated: () -> Unit) {
    val asked by RoomPeers5Requests.open.collectAsState()
    Asked(asked) { roomId, open ->
        remember { roomPeers5() }?.let { peers ->
            RoomPeers5Dialog(roomId, peers, onDismiss = { RoomPeers5Requests.open.value = null }, onSeated = onSeated, visible = open)
        }
    }
}

/** The sheet of every bot the other signed-in gateways lend; picking one seats it, and says how it went. */
@Composable
internal fun RoomPeers5Dialog(roomId: String, peers: RoomPeers5, onDismiss: () -> Unit, onSeated: () -> Unit, visible: Boolean = true) {
    val scope = rememberCoroutineScope()
    var bots by remember(roomId) { mutableStateOf<List<PeerBot5>?>(null) }
    var seating by remember(roomId) { mutableStateOf<PeerBot5?>(null) }
    var problem by remember(roomId) { mutableStateOf<String?>(null) }
    LaunchedEffect(roomId) { bots = peers.lendableBots() }
    val notOffered = stringResource(Res.string.projects5_peer_not_offered)
    fun seat(bot: PeerBot5) {
        seating = bot
        problem = null
        scope.launch {
            when (val result = peers.seat(roomId, bot)) {
                PeerSeat5.Seated -> {
                    onDismiss()
                    onSeated()
                }
                is PeerSeat5.NotOffered -> problem = notOffered + (result.reason?.let { " ($it)" } ?: "")
                is PeerSeat5.Failed -> problem = "${result.step}: ${result.message}"
            }
            seating = null
        }
    }
    WorkingSheet(visible, busy = seating != null, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.projects5_peer_title))
        DialogBody(spacing = 10.dp) {
            SheetWords(stringResource(Res.string.projects5_peer_detail))
            val list = bots
            when {
                list == null -> LunaSheetSkeleton(rows = 3)
                list.isEmpty() -> PeopleNotice(Glyphs.Globe, stringResource(Res.string.projects5_peer_none), Modifier.padding(horizontal = PeopleGutter))
                else -> LunaSheetCard {
                    list.forEach { bot -> PeerRow(bot, seating, onPick = { seat(bot) }) }
                }
            }
        }
        problem?.let {
            Text(it, modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 10.dp), style = Theme[typography][bodySmall], color = Theme[colors][danger])
        }
    }
}

/** A bot another gateway lends, under the world its name has there too, and whose it is. While one is [seating] the rest wait. */
@Composable
private fun PeerRow(bot: PeerBot5, seating: PeerBot5?, onPick: () -> Unit) {
    val coming = seating == bot
    val waits = seating != null && !coming
    LunaSheetRow(
        bot.label,
        modifier = (if (waits) Modifier.alpha(0.5f) else Modifier).semantics { if (seating != null) disabled() },
        subtitle = bot.gatewayLabel,
        onClick = onPick.takeIf { seating == null },
        leading = { BotFace(remember(bot) { Bot(name = bot.profile, displayName = bot.label) }, picture = null, 40.dp) },
        trailing = if (coming) ({ PhaseMark(0.5f, tone = PhaseTone.Working, contentDescription = stringResource(Res.string.app_loading)) }) else null,
    )
}
