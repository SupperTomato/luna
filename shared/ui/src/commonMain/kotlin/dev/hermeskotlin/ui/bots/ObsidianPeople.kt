package dev.hermeskotlin.ui.bots

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.DropdownMenuPanelScope
import com.composeunstyled.MenuItem
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.home.LunaGutter
import dev.hermeskotlin.ui.home.LunaListSide
import dev.hermeskotlin.ui.sessions.RowMenuItem

// What the bots, rooms and their dialogs share, so a person looks the same and sits in the same place in each.

/** Between the window's edge and where a row of the bots' and rooms' pages lights up: with [RowInset] its words' margin. */
internal val PeopleGutter = LunaListSide

/** A row's own edge to its face, which stands on the page's margin. */
private val RowInset = LunaGutter

/** A face to its words. */
private val FaceGap = 14.dp

/** The square a row gives a bot's face, a room's faces or an icon in their place. */
internal val PeopleFace = 46.dp

/** A pick's tick or dot. */
private val MarkSize = 22.dp

/** A long-press menu's [groups] as it draws them: without the actions this row doesn't offer, or a group left empty. */
internal fun <T : Any> menuGroups(vararg groups: List<T?>): List<List<T>> = groups.map { it.filterNotNull() }.filter { it.isNotEmpty() }

/** The names, in lower case, that more than one of [bots] goes by: those need their @handle to be told apart. */
internal fun sharedLabels(bots: List<Bot>): Set<String> = bots.groupBy { it.label.lowercase() }.filterValues { it.size > 1 }.keys

/** Under a bot's name in a pick list: its @handle when it shares its name ([shared]), and what it's for; null for neither. */
internal fun pickLine(bot: Bot, shared: Set<String>): String? {
    val role = bot.description?.replace(Spaces, " ")?.trim()?.takeIf { it.isNotEmpty() && !it.equals(bot.label, ignoreCase = true) }
    return listOfNotNull("@${bot.name}".takeIf { bot.label.lowercase() in shared }, role).joinToString(" \u00B7 ").ifEmpty { null }
}

private val Spaces = Regex("\\s+")

/** A section's name and how many it lists, in the page's serif where its rows' faces start, with its [actions] at the other end. */
@Composable
internal fun PeopleHeader(title: String, count: Int = 0, top: Dp = 0.dp, actions: @Composable RowScope.() -> Unit = {}) {
    val named = Theme[typography][section]
    val style = if (LocalDesktopLayout.current) named.copy(fontSize = 17.sp, lineHeight = 22.sp) else named
    Row(
        Modifier.fillMaxWidth().padding(top = top).heightIn(min = MinTouchTarget).padding(start = RowInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = style, color = Theme[colors][textSecondary], modifier = Modifier.weight(1f, fill = false).alignByBaseline())
            if (count > 0) Text(count.toString(), style = Theme[typography][caption], color = Theme[colors][textMuted], maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        actions()
    }
}

/**
 * In a list's place when it has nothing to show, or can't: an [icon] where a row has its face, why in [text], and
 * [action] under it when there's a way on.
 */
@Composable
internal fun PeopleNotice(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    /** Something went wrong, rather than there being nothing yet. */
    trouble: Boolean = false,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = RowInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(FaceGap),
        verticalAlignment = if (action == null) Alignment.CenterVertically else Alignment.Top,
    ) {
        FaceIcon(icon, tint = Theme[colors][if (trouble) eclipse else textTertiary])
        Column(Modifier.weight(1f).heightIn(min = PeopleFace), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            CopyableOnDesktop { Text(text, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
            if (action != null) Button(action, onClick = onAction, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
        }
    }
}

/** An [icon] in the round place of a face, for a row that isn't anyone's. */
@Composable
internal fun FaceIcon(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Theme[colors][textSecondary], size: Dp = PeopleFace) {
    Box(modifier.size(size).background(Theme[colors][surface2], CircleShape), contentAlignment = Alignment.Center) {
        UnstyledIcon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.45f))
    }
}

/** What a bot's face is marked with; one that's neither has no mark, so those that do stand out down the list. */
internal enum class FaceMark { Attention, Active }

/**
 * A [face] with its bot's state as a small moon at the lower end corner, ringed in [ground], the colour under the face:
 * copper while it's held up, half lit while it works. [description] is what a screen reader hears for it.
 */
@Composable
internal fun MarkedFace(
    mark: FaceMark?,
    ground: Color,
    modifier: Modifier = Modifier,
    description: String? = null,
    face: @Composable () -> Unit,
) {
    Box(modifier) {
        face()
        if (mark != null) Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(18.dp).background(ground, CircleShape), contentAlignment = Alignment.Center) {
            PhaseMark(
                if (mark == FaceMark.Attention) 1f else 0.5f, size = 12.dp,
                tone = if (mark == FaceMark.Attention) PhaseTone.NeedsYou else PhaseTone.Working, contentDescription = description,
            )
        }
    }
}

/** What a row's face stands on, opaque, for the ring round its mark: the page, or the pane of the row that is open. */
@Composable
internal fun rowGround(selected: Boolean = false): Color {
    val page = Theme[colors][background]
    return if (selected) Theme[colors][surface2].compositeOver(page) else page
}

/** A row of the bots' and rooms' lists: no panel and no lines, only the shape it lights up in. */
@Composable
internal fun Modifier.peopleRow(): Modifier = clip(RoundedCornerShape(Theme[radii][radiusMedium]))

/** The room a row keeps round its face and words, and the height it never goes under. */
internal fun Modifier.peopleRowPadding(): Modifier = heightIn(min = 68.dp).padding(horizontal = RowInset, vertical = 10.dp)

/** A short bar at a row's leading edge for the one that's open, clear of the list's rounded corners. */
internal fun Modifier.leadingMark(color: Color): Modifier = drawBehind {
    val width = 3.dp.toPx()
    val height = minOf(24.dp.toPx(), size.height / 2)
    val inset = 4.dp.toPx()
    val x = if (layoutDirection == LayoutDirection.Ltr) inset else size.width - inset - width
    drawRoundRect(color, Offset(x, (size.height - height) / 2), Size(width, height), CornerRadius(width / 2))
}

/** News the user hasn't seen, a small full moon at the end of a row's second line; [description] is what a screen reader hears. */
@Composable
internal fun UnreadDot(description: String?) = PhaseMark(1f, size = 10.dp, contentDescription = description)

/** "There's more past this": a chevron towards the row's end, whichever side that is. */
@Composable
internal fun ForwardChevron(modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    UnstyledIcon(if (rtl) Glyphs.ChevronLeft else Glyphs.ChevronRight, contentDescription = null, tint = Theme[colors][textTertiary], modifier = modifier.size(16.dp))
}

/** One of several to pick: a tick when it is, an empty ring when not. Silent, as its row says so as a checkbox. */
@Composable
internal fun PickMark(picked: Boolean) {
    if (picked) {
        Box(Modifier.size(MarkSize).background(Theme[colors][accent], CircleShape), contentAlignment = Alignment.Center) {
            UnstyledIcon(Glyphs.Check, contentDescription = null, tint = Theme[colors][onAccent], modifier = Modifier.size(14.dp))
        }
    } else {
        Box(Modifier.size(MarkSize).border(1.5.dp, Theme[colors][textTertiary], CircleShape))
    }
}

/** The one of several that's chosen: a dot in its ring. Silent, as its row says so as a radio button. */
@Composable
internal fun RadioMark(selected: Boolean) {
    val ring = Theme[colors][if (selected) accent else textTertiary]
    Box(Modifier.size(MarkSize).border(if (selected) 2.dp else 1.5.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
        if (selected) Box(Modifier.size(10.dp).background(ring, CircleShape))
    }
}

/** A bot to tick among others: its face, its name and [line], what tells it from the rest ([pickLine]). */
@Composable
internal fun PickBotRow(bot: Bot, picture: ByteArray?, line: String?, picked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(if (picked) Theme[colors][accentSoft] else Color.Transparent)
            .handCursor(enabled)
            .toggleable(value = picked, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .heightIn(min = MinTouchTarget)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(RowInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BotAvatar(bot, picture, size = 36.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                bot.label,
                style = Theme[typography][body].copy(fontWeight = FontWeight.Medium),
                color = Theme[colors][if (enabled || picked) text else textTertiary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (line != null) Text(line, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        PickMark(picked)
    }
}

/**
 * A dialog's form, which scrolls inside it in a short window or over the keyboard, so the buttons under it stay in
 * reach.
 */
@Composable
internal fun ColumnScope.DialogBody(spacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar(),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** A heading over one part of a dialog's form, which wraps where it's too long for the dialog instead of being cut. */
@Composable
internal fun FormHeading(text: String) {
    Text(
        text,
        style = Theme[typography][label],
        color = Theme[colors][textSecondary],
        modifier = Modifier.padding(top = 4.dp).semantics { heading() },
    )
}

/** A row's long-press menu: [groups] of what it can do with a rule between them. Picking one closes it ([onPicked]). */
@Composable
internal fun DropdownMenuPanelScope.GroupedMenu(groups: List<List<RowMenuItem>>, onPicked: () -> Unit) {
    groups.forEachIndexed { index, group ->
        if (index > 0) MenuSeparator()
        group.forEach { item ->
            val pick = { onPicked(); item.run() }
            if (item.destructive) DangerMenuAction(item.label, item.icon, pick) else MenuAction(item.label, item.icon, pick)
        }
    }
}

/** [MenuAction] for what can't be undone: the same row in the danger colour. */
@Composable
internal fun DropdownMenuPanelScope.DangerMenuAction(text: String, icon: ImageVector, onClick: () -> Unit) {
    val desktop = LocalDesktopLayout.current
    val ink = Theme[colors][danger]
    MenuItem(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = if (desktop) 32.dp else 48.dp),
        indication = rememberHoverIndication(ink),
    ) {
        Row(
            Modifier.padding(horizontal = if (desktop) 12.dp else 16.dp, vertical = if (desktop) 6.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(if (desktop) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(if (desktop) 16.dp else 18.dp))
            Text(text, style = Theme[typography][if (desktop) bodySmall else body], color = ink)
        }
    }
}
