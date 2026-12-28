package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.rooms.RoomListFallback
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Info
import dev.hermeskotlin.designsystem.icons.Lock
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.bots.PeopleFace
import dev.hermeskotlin.ui.bots.PeopleGutter
import dev.hermeskotlin.ui.bots.PeopleNotice
import dev.hermeskotlin.ui.bots.peopleRow
import dev.hermeskotlin.ui.bots.peopleRowPadding
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.inbox.text
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

/** The rooms of every profile here, in a sheet: separate from those saved on the device, Desktop's and the launch profile's live list. */
@Composable
internal fun RoomBrowserDialog(browser: RoomBrowser, gatewayLabel: String, onOpen: (Room) -> Unit) {
    val snapshot by browser.state.collectAsStateWithLifecycle()
    // Kept while the sheet slides away, so that it doesn't empty first.
    var last by remember { mutableStateOf(snapshot) }
    if (snapshot != null) last = snapshot
    val state = last ?: return
    LunaChatSheet(visible = snapshot != null, onDismiss = browser::dismiss) {
        LunaSheetTitle(stringResource(Res.string.rooms85_hosted), gatewayLabel, trailing = {
            // One target whatever it shows, so the title keeps its width.
            Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) {
                if (state.loading) PhaseMark(0.5f, tone = PhaseTone.Working, contentDescription = stringResource(Res.string.app_loading))
                else IconButton(Glyphs.RefreshCw, stringResource(Res.string.fleet_refresh), onClick = browser::show)
            }
        })
        HostedRoomRows(state, Modifier.weight(1f, fill = false).heightIn(max = 520.dp), onRetry = browser::show) { browser.select(it, onOpen) }
    }
}

/** What the browser found, and what kept it from finding more. */
@Composable
internal fun HostedRoomRows(state: RoomBrowserState, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null, onPick: (Room) -> Unit) {
    val faces = LocalBotFaces.current
    val side = Modifier.padding(horizontal = PeopleGutter)
    FadingColumn(modifier.fillMaxWidth()) {
        val result = state.result
        if (state.loading && result == null) item { LunaSheetSkeleton() }
        state.error?.let { error ->
            item {
                PeopleNotice(
                    Glyphs.CloudOff,
                    error.text(),
                    side,
                    trouble = true,
                    action = if (onRetry != null) stringResource(Res.string.bots_try_again) else null,
                    onAction = { onRetry?.invoke() },
                )
            }
        }
        if (result == null) return@FadingColumn
        result.fallback?.let { reason ->
            item {
                when (reason) {
                    RoomListFallback.Unsupported -> PeopleNotice(Glyphs.Info, stringResource(Res.string.rooms85_unsupported), side)
                    RoomListFallback.Restricted -> PeopleNotice(Glyphs.Lock, stringResource(Res.string.rooms85_restricted), side, trouble = true)
                }
            }
        }
        if (result.unreadProfiles.isNotEmpty()) item {
            PeopleNotice(Glyphs.TriangleAlert, stringResource(Res.string.rooms85_partial, result.unreadProfiles.joinToString()), side, trouble = true)
        } else if (result.rooms.isEmpty()) item {
            PeopleNotice(Glyphs.MessagesSquare, stringResource(Res.string.rooms85_empty), side)
        }
        items(result.rooms, key = { it.localKey }) { room -> HostedRoomRow(room, faces, enabled = !state.loading, side, onClick = { onPick(room) }) }
    }
}

/** A hosted room to open: its members' worlds, its name, whose it is and who's in it. */
@Composable
private fun HostedRoomRow(room: Room, faces: BotFaces, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .peopleRow()
            .handCursor(enabled)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .peopleRowPadding(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoomConjunction(room.members, faces, PeopleFace)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(room.name.ifBlank { room.roomId }, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Whole, whatever its length: it's what tells two rooms of one name apart.
            Text(room.ownerLabel(), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            if (room.members.isNotEmpty()) {
                Text(room.members.joinToString { it.label }, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun Room.ownerLabel(): String = route?.profile?.let { stringResource(Res.string.bots_profile_named, it) }
    ?: stringResource(Res.string.rooms85_launch)
