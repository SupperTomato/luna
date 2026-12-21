package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.projects5.PeerBot5
import dev.hermeskotlin.core.projects5.PeerSeat5
import dev.hermeskotlin.core.projects5.RoomPeers5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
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
    val label = stringResource(Res.string.projects5_peer_add)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(onClickLabel = label) {
                onDismiss()
                RoomPeers5Requests.open.value = roomId
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(Lucide.Globe, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(20.dp))
        Text(label, style = Theme[typography][body], color = Theme[colors][accentText], modifier = Modifier.weight(1f))
    }
}

/** Shows the other gateways' bots to seat when asked; drawn once, by the room. */
@Composable
internal fun RoomPeers5Host(onSeated: () -> Unit) {
    val roomId by RoomPeers5Requests.open.collectAsState()
    val id = roomId ?: return
    val peers = remember { roomPeers5() } ?: return
    RoomPeers5Dialog(id, peers, onDismiss = { RoomPeers5Requests.open.value = null }, onSeated = onSeated)
}

/** Every bot the other signed-in gateways lend; picking one seats it, and says how it went. */
@Composable
internal fun RoomPeers5Dialog(roomId: String, peers: RoomPeers5, onDismiss: () -> Unit, onSeated: () -> Unit) {
    val scope = rememberCoroutineScope()
    var bots by remember(roomId) { mutableStateOf<List<PeerBot5>?>(null) }
    var seating by remember(roomId) { mutableStateOf<PeerBot5?>(null) }
    var problem by remember(roomId) { mutableStateOf<String?>(null) }
    LaunchedEffect(roomId) { bots = peers.lendableBots() }
    val notOffered = stringResource(Res.string.projects5_peer_not_offered)
    Dialog(
        visible = true,
        onDismissRequest = { if (seating == null) onDismiss() },
        title = stringResource(Res.string.projects5_peer_title),
        message = stringResource(Res.string.projects5_peer_detail),
        actions = {
            Button(stringResource(Res.string.projects5_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = seating == null)
        },
    ) {
        val list = bots
        when {
            list == null -> Spinner(Modifier.padding(12.dp).size(20.dp))
            list.isEmpty() -> Text(stringResource(Res.string.projects5_peer_none), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            else -> Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 300.dp).verticalScrollWithBar()) {
                list.forEach { bot ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MinTouchTarget)
                            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                            .clickable(enabled = seating == null) {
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
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(bot.label, style = Theme[typography][body], color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(bot.gatewayLabel, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (seating == bot) {
                            Spinner(Modifier.size(16.dp))
                        } else {
                            UnstyledIcon(Lucide.Plus, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        problem?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
    }
}
