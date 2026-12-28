package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.rooms.ROOM_MEMBER_RANGE
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.SheetSection
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.bots.LocalBotFaces
import dev.hermeskotlin.ui.bots.PeopleGutter
import dev.hermeskotlin.ui.bots.PeopleNotice
import dev.hermeskotlin.ui.bots.PlainField
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.inbox.Words
import dev.hermeskotlin.ui.inbox.text
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.memorybots.SheetKey
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The sheet that makes a room: its name in the serif, and its bots, 2 to 6, named by their handles so members can cite each
 * other. Everything the room needs is the gateway's; nothing of it lives in the app.
 */
@Composable
fun CreateRoomDialog(
    visible: Boolean,
    bots: List<Bot>,
    busy: Words?,
    /** Why the last try didn't make the room, shown until the next try. */
    error: Words? = null,
    onDismiss: () -> Unit,
    onCreate: (name: String, members: List<Bot>) -> Unit,
) {
    Asked(Unit.takeIf { visible }) { _, open -> NewRoomSheet(open, bots, busy, error, onDismiss, onCreate) }
}

@Composable
private fun NewRoomSheet(open: Boolean, bots: List<Bot>, busy: Words?, error: Words?, onDismiss: () -> Unit, onCreate: (String, List<Bot>) -> Unit) {
    val name = remember { TextFieldState() }
    val picked = remember { mutableStateListOf<String>() }
    val faces = LocalBotFaces.current
    val called = name.text.toString().trim()
    val members = bots.filter { it.name in picked }
    val ready = called.isNotEmpty() && members.size in ROOM_MEMBER_RANGE && busy == null
    val create = { if (ready) onCreate(called, members) }
    WorkingSheet(open, busy = busy != null, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.rooms_new_room))
        DialogBody(spacing = 0.dp) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlainField(
                    name,
                    stringResource(Res.string.rooms_room_name),
                    Modifier.weight(1f),
                    placeholder = stringResource(Res.string.rooms_room_name_example),
                    serif = true,
                    singleLine = true,
                    enabled = busy == null,
                    autofocus = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    // Enter makes the room on a desktop; a phone's Done only closes the keyboard.
                    onKeyboardAction = { closeKeyboard -> if (isDesktop) create() else closeKeyboard() },
                )
                // The worlds the room will be known by, as they are picked.
                if (members.isNotEmpty()) RoomConjunction(members.map { RoomMember(it.name, it.name, it.name, it.label) }, faces, size = 56.dp)
            }
            SheetWords(stringResource(Res.string.rooms_new_room_detail), Modifier.padding(top = 2.dp))
            SheetSection(stringResource(Res.string.moon_people_pick_bots, ROOM_MEMBER_RANGE.first, ROOM_MEMBER_RANGE.last)) {
                // With fewer bots than a room needs, Create could never light up: say why, and where more come from.
                if (bots.size < ROOM_MEMBER_RANGE.first) {
                    PeopleNotice(Glyphs.Bot, stringResource(Res.string.rooms_need_more_bots, ROOM_MEMBER_RANGE.first), Modifier.padding(horizontal = PeopleGutter))
                }
                BotPicks(bots, picked, faces, enabled = busy == null)
            }
        }
        PickedCount(members.size)
        if (error != null && busy == null) {
            val why = error.text()
            CopyableOnDesktop {
                Text(why, modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 6.dp), style = Theme[typography][bodySmall], color = Theme[colors][danger])
            }
        }
        SheetKey(stringResource(Res.string.rooms_create), onClick = create, enabled = ready, loading = busy != null)
    }
}
