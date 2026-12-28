package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.rooms.ROOM_MEMBER_RANGE
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.BotFaces
import dev.hermeskotlin.ui.bots.PickBotRow
import dev.hermeskotlin.ui.bots.RadioMark
import dev.hermeskotlin.ui.bots.pickLine
import dev.hermeskotlin.ui.bots.sharedLabels
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource

// What the sheets of a room have in common, over the parts every sheet has (chat/LunaSheetParts.kt).

/** One time something was asked for. */
private class Asking<T : Any>(val what: T)

/**
 * Draws the [sheet] for [what] was asked for. Each asking has a sheet of its own, so that it starts from nothing, and once
 * the asking is over that one is still drawn, no longer open, for as long as it takes to slide away.
 */
@Composable
internal fun <T : Any> Asked(what: T?, sheet: @Composable (what: T, open: Boolean) -> Unit) {
    val asking = remember(what) { what?.let { Asking(it) } }
    var last by remember { mutableStateOf(asking) }
    if (asking != null) last = asking
    last?.let { shown -> key(shown) { sheet(shown.what, what != null) } }
}

/**
 * A sheet whose work goes on without it: put away while [busy], it comes back when that is over, with what came of it,
 * unless it has been closed by then.
 */
@Composable
internal fun WorkingSheet(visible: Boolean, busy: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var aside by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { if (!busy) aside = false }
    LunaChatSheet(visible = visible && !aside, onDismiss = { if (busy) aside = true else onDismiss() }, content = content)
}

/** What to know before choosing in a sheet, whole however long it is: a title's own line under it is cut after three. */
@Composable
internal fun SheetWords(words: String, modifier: Modifier = Modifier) {
    Text(
        words,
        modifier = modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge),
        style = Theme[typography][bodySmall],
        color = Theme[colors][textSecondary],
    )
}

/** The [bots] to pick from, each a tick away until there are the [most] a room seats. [picked] holds their profiles' names. */
@Composable
internal fun BotPicks(bots: List<Bot>, picked: SnapshotStateList<String>, faces: BotFaces, enabled: Boolean = true, most: Int = ROOM_MEMBER_RANGE.last) {
    val shared = remember(bots) { sharedLabels(bots) }
    Column(Modifier.padding(horizontal = PICKS_SIDE), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        bots.forEach { bot ->
            val on = bot.name in picked
            PickBotRow(
                bot,
                faces.picture(bot),
                line = pickLine(bot, shared),
                picked = on,
                enabled = enabled && (on || picked.size < most),
                onToggle = { if (on) picked.remove(bot.name) else picked.add(bot.name) },
            )
        }
    }
}

/** From here the face a bot's row starts with, 8 dp in from its own edge, is on the sheet's margin. */
internal val PICKS_SIDE = LunaSheetEdge - 8.dp

/** How many are picked, over a sheet's key rather than at its list's end: in view wherever that is scrolled to. */
@Composable
internal fun PickedCount(count: Int) {
    Text(
        pluralStringResource(Res.plurals.rooms_picked, count, count),
        modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 10.dp),
        style = Theme[typography][caption],
        color = Theme[colors][textSecondary],
    )
}

/** One of several to choose, as a radio button: [title], what choosing it means ([detail]) and a [face] before them. */
@Composable
internal fun ChoiceRow(title: String, detail: String?, selected: Boolean, face: (@Composable () -> Unit)? = null, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = LunaSheetCardEdge)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(if (selected) Theme[colors][surface2] else Color.Transparent)
            .handCursor()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 54.dp)
            .padding(horizontal = LunaSheetRowEdge, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        face?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Theme[typography][body].copy(fontWeight = FontWeight.Medium), color = Theme[colors][text])
            if (detail != null) Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        RadioMark(selected)
    }
}
