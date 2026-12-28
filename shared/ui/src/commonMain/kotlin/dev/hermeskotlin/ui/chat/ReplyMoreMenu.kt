package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.DropdownMenuPanelScope
import com.composeunstyled.MenuItem
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ReplyReaction
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MenuChoiceTiles
import dev.hermeskotlin.designsystem.components.MenuHeading
import dev.hermeskotlin.designsystem.components.MenuSeparator
import dev.hermeskotlin.designsystem.components.MenuTileChoice
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.Bookmark
import dev.hermeskotlin.designsystem.icons.BookmarkMinus
import dev.hermeskotlin.designsystem.icons.Code
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.FileDown
import dev.hermeskotlin.designsystem.icons.FileSpreadsheet
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.Forward
import dev.hermeskotlin.designsystem.icons.GitBranch
import dev.hermeskotlin.designsystem.icons.GitCompare
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ImageDown
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.MessageSquareReply
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.PinOff
import dev.hermeskotlin.designsystem.icons.Presentation
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Repeat
import dev.hermeskotlin.designsystem.icons.SmilePlus
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.icons.Volume2
import dev.hermeskotlin.designsystem.icons.WandSparkles
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The one More (⋯) under a reply: its reactions and its commands. A reply can have some twenty of them, from features all
 * over the app, so past a handful the three most used stand first as tiles ([replyMenuFirst]) and the others are listed by
 * what they're for ([ReplyMenuGroup]), each group under its heading.
 */
@Composable
internal fun ReplyMoreMenu(
    actions: List<RowMenuItem>,
    label: String,
    labelled: Boolean,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onReact: ((ReplyReaction) -> Unit)?,
    selectedReaction: String?,
) {
    val desktop = LocalDesktopLayout.current
    // Above the button, as it's usually low on the screen, or below it when there's more room there, as near the
    // top or in a short landscape window; no taller than that room, scrolling past it, so no row ends up under the
    // status bar, where it would take no taps. Read when it's tapped, not kept as state, so scrolling the
    // transcript doesn't recompose every reply.
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val insets = WindowInsets.safeDrawing
    val button = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var above by remember { mutableStateOf(true) }
    var room by remember { mutableStateOf(Dp.Unspecified) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = onOpenChange,
        above = above,
        maxHeight = room,
        items = { ReplyMenuRows(actions, onReact, selectedReaction) },
        anchor = {
            Box(Modifier.onGloballyPositioned { button[0] = it }) {
                MoreButton(label, labelled, desktop) {
                    val bounds = button[0]?.takeIf { it.isAttached }?.boundsInWindow()
                    if (bounds == null || windowHeight <= 0) {
                        above = true
                        room = Dp.Unspecified
                    } else {
                        val roomAbove = bounds.top - insets.getTop(density)
                        val roomBelow = windowHeight - insets.getBottom(density) - bounds.bottom
                        above = roomAbove >= roomBelow
                        room = with(density) { maxOf(roomAbove, roomBelow).toDp() } - MenuEdgeMargin
                    }
                    onOpenChange(true)
                }
            }
        },
    )
}

/** Kept clear between the menu and the button, and between the menu and the system bars. */
private val MenuEdgeMargin = 16.dp

@Composable
private fun DropdownMenuPanelScope.ReplyMenuRows(
    actions: List<RowMenuItem>,
    onReact: ((ReplyReaction) -> Unit)?,
    selectedReaction: String?,
) {
    val named = actions.size > SHORT_REPLY_MENU
    val first = if (named) replyMenuFirst(actions) else emptyList()
    val tiles = if (first.size > 1 && replyTilesFit(first)) first else emptyList()
    val groups = replyMenuGroups(actions - tiles.toSet())
    if (tiles.isNotEmpty()) {
        val menu = this
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = TILES_EDGE, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
        ) {
            for (item in tiles) menu.ReplyTile(item, Modifier.weight(1f))
        }
    }
    if (onReact != null) {
        if (named) MenuHeading(stringResource(Res.string.obsidian_sheets_reply_react))
        MenuChoiceTiles(
            ReplyReaction.entries.map { reaction ->
                // A line icon like the menu's others; the gateway still stores the reaction's emoji.
                MenuTileChoice(reaction.label(), reaction.icon, reaction.emoji == selectedReaction, onClick = { onReact(reaction) })
            },
        )
        if (!named && groups.isNotEmpty()) MenuSeparator()
    }
    for ((group, items) in groups) {
        // The reactions above have said what this group is.
        if (named && !(group == ReplyMenuGroup.React && onReact != null)) {
            if (group.heading != null) MenuHeading(stringResource(group.heading)) else MenuSeparator()
        }
        for (item in items) MenuAction(item.label, item.icon, item.destructive, item.run)
    }
}

/** Up to this many commands are read at a glance: they get no headings and no tiles. */
private const val SHORT_REPLY_MENU = 5

/** One of the commands the menu is mostly opened for: its icon over its words. */
@Composable
private fun DropdownMenuPanelScope.ReplyTile(item: RowMenuItem, modifier: Modifier) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    MenuItem(
        onClick = item.run,
        // As tall as the tallest beside it, so the three read as one strip.
        modifier = modifier.fillMaxHeight().clip(shape).background(Theme[colors][surface2]).heightIn(min = 72.dp),
        indication = rememberHoverIndication(Theme[colors][textColor], shape),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = TILE_SIDE, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            UnstyledIcon(item.icon, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(22.dp))
            Text(item.label, style = Theme[typography][labelStyle], color = Theme[colors][textColor], textAlign = TextAlign.Center)
        }
    }
}

/**
 * Whether tiles side by side can hold every word of [items] unbroken. In a language with longer words, or at a large text
 * size, they can't, and the commands are rows like the others; on a desktop too, whose menus are compact and walked with
 * the arrow keys.
 */
@Composable
private fun replyTilesFit(items: List<RowMenuItem>): Boolean {
    if (LocalDesktopLayout.current) return false
    val measurer = rememberTextMeasurer()
    val style = Theme[typography][labelStyle]
    val room = with(LocalDensity.current) { ((MENU_WIDTH - TILES_EDGE * 2 - TILE_GAP * (items.size - 1)) / items.size - TILE_SIDE * 2).roundToPx() }
    val words = items.flatMap { it.label.split(' ') }
    return remember(words, style, room, measurer) { words.all { measurer.measure(it, style).size.width <= room } }
}

/** The widest a [DropdownMenu] gets, where its tiles start in from its side, and the space between and inside them. */
private val MENU_WIDTH = 296.dp
private val TILES_EDGE = 8.dp
private val TILE_GAP = 5.dp
private val TILE_SIDE = 4.dp

/** What a reply's commands are for, in the order its More menu lists them. */
internal enum class ReplyMenuGroup(val heading: StringResource?) {
    /** A reaction, which the agent sees. */
    React(Res.string.obsidian_sheets_reply_react),

    /** Answering the reply, or having it written again. */
    Respond(Res.string.obsidian_sheets_reply_respond),

    /** Taking it in: hearing it, holding it against another, opening what's in it. */
    Read(Res.string.obsidian_sheets_reply_read),

    /** Having it again later, or somewhere else. */
    Keep(Res.string.obsidian_sheets_reply_keep),

    /** Making a file, a picture or an app of it. */
    Export(Res.string.obsidian_sheets_reply_export),

    /** Whatever this menu has no group for, and what destroys something: last, under a rule, never left out. */
    Other(null),
}

/**
 * A reply's commands by group, in the menu's order; within a group they stay in the order they came in. One that destroys
 * something is the last of all, whatever it is about.
 */
internal fun replyMenuGroups(actions: List<RowMenuItem>): List<Pair<ReplyMenuGroup, List<RowMenuItem>>> =
    actions.sortedBy { it.destructive }
        .groupBy { if (it.destructive) ReplyMenuGroup.Other else replyMenuGroup(it.icon) }
        .toList().sortedBy { (group, _) -> group.ordinal }

/** What a reply's menu is mostly opened for, of what it offers: answering the reply, having it written again, hearing it. */
internal fun replyMenuFirst(actions: List<RowMenuItem>): List<RowMenuItem> =
    listOf(Glyphs.MessageSquareReply, Glyphs.RefreshCw, Glyphs.Volume2).mapNotNull { icon -> actions.firstOrNull { it.icon == icon && !it.destructive } }

/**
 * The group a command is in, told by its [icon]: the commands come from a dozen features that know nothing of this menu,
 * and the icon is what each has that says what it does in every language.
 */
private fun replyMenuGroup(icon: ImageVector): ReplyMenuGroup = when (icon) {
    Glyphs.SmilePlus -> ReplyMenuGroup.React
    Glyphs.MessageSquareReply, Glyphs.MessageSquare, Glyphs.RefreshCw, Glyphs.Repeat, Glyphs.GitBranch, Glyphs.MessagesSquare,
    -> ReplyMenuGroup.Respond
    Glyphs.Volume2, Glyphs.GitCompare, Glyphs.Link, Glyphs.Code,
    -> ReplyMenuGroup.Read
    Glyphs.Bookmark, Glyphs.BookmarkMinus, Glyphs.Pin, Glyphs.PinOff, Glyphs.Forward, Glyphs.AlarmClock, Glyphs.ListChecks,
    -> ReplyMenuGroup.Keep
    Glyphs.FileDown, Glyphs.FileText, Glyphs.FileSpreadsheet, Glyphs.Presentation, Glyphs.ImageDown, Glyphs.SquarePen,
    Glyphs.WandSparkles, Glyphs.AppWindow, Glyphs.Globe,
    -> ReplyMenuGroup.Export
    else -> ReplyMenuGroup.Other
}

@Composable
private fun MoreButton(label: String, labelled: Boolean, desktop: Boolean, onClick: () -> Unit) {
    if (labelled) {
        Button(
            text = label,
            onClick = onClick,
            modifier = if (desktop) Modifier else Modifier.heightIn(min = MinTouchTarget),
            variant = ButtonVariant.Ghost,
            size = ButtonSize.Small,
            leadingIcon = Glyphs.Ellipsis,
            accessibleLabel = label,
        )
    } else {
        IconButton(
            Glyphs.Ellipsis,
            contentDescription = label,
            onClick = onClick,
            modifier = Modifier.size(if (desktop) 32.dp else MinTouchTarget),
            // As large and as quiet as the keys beside it.
            tint = Theme[colors][textTertiary],
            iconSize = if (desktop) 18.dp else 20.dp,
        )
    }
}
