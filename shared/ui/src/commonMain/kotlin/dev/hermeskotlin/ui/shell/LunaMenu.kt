package dev.hermeskotlin.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.components.Badge
import dev.hermeskotlin.designsystem.components.BarPlace
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.ControlKeyShape
import dev.hermeskotlin.designsystem.components.HorizonBar
import dev.hermeskotlin.designsystem.components.HorizonBarHeight
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.faint
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.navPressTint
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Inbox
import dev.hermeskotlin.designsystem.icons.PencilLine
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.wordmark
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.LunaHermesDivider
import dev.hermeskotlin.ui.home.LunaWhere
import dev.hermeskotlin.ui.home.LunaWhereabouts
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The places on the phone's bar beside Talk and Menu. */
enum class LunaDockPlace { Chats, Inbox, Today, Bots }

/**
 * The foot of the phone's main pages (designsystem [HorizonBar]), wired: a line that asks Hermes or finds anything, Talk
 * at its end, and under it Chats (Home), Inbox with how much waits there, Today, Bots and Menu. [place] is the one
 * showing; null marks none. A window with little height keeps the places and Talk alone.
 */
@Composable
fun LunaHomeDock(
    place: LunaDockPlace?,
    inboxUnread: Int,
    onPlace: (LunaDockPlace) -> Unit,
    onAsk: () -> Unit,
    onTalk: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val barWords = stringResource(Res.string.luna_shell_dock)
    val inbox = stringResource(Res.string.obsidian_nav_dock_inbox)
    val inboxWords = if (inboxUnread > 0) "$inbox, ${pluralStringResource(Res.plurals.sessions_unread_count, inboxUnread, inboxUnread)}" else inbox
    HorizonBar(
        places = listOf(
            BarPlace(stringResource(Res.string.luna_shell_dock_chats), place == LunaDockPlace.Chats, { onPlace(LunaDockPlace.Chats) }),
            BarPlace(inbox, place == LunaDockPlace.Inbox, { onPlace(LunaDockPlace.Inbox) }, count = inboxUnread, spoken = inboxWords),
            BarPlace(stringResource(Res.string.luna_shell_dock_today), place == LunaDockPlace.Today, { onPlace(LunaDockPlace.Today) }),
            BarPlace(stringResource(Res.string.moon_shell_dock_bots), place == LunaDockPlace.Bots, { onPlace(LunaDockPlace.Bots) }),
            BarPlace(stringResource(Res.string.luna_shell_dock_menu), false, onMenu),
        ),
        askLabel = stringResource(Res.string.moon_home_ask),
        onAsk = onAsk,
        onTalk = onTalk,
        talkLabel = stringResource(Res.string.luna_shell_dock_talk),
        modifier = modifier.semantics { contentDescription = barWords },
        compact = !roomyWindow(),
    )
}

/** The room a page keeps at its end, over the system's own bar, for its last rows to scroll out from under the bar. */
val LunaDockReserve: Dp = HorizonBarHeight

/** The window has the height for a page's art beside its words: not a phone on its side, nor a flip phone's cover. */
@Composable
internal fun roomyWindow(least: Dp = 560.dp): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }.let { it == 0.dp || it >= least }

/** What waits or comes next on a page, beside its name on the menu; [urgent], in the copper of what needs the user. */
@Immutable
class LunaMenuNote(val words: String, val urgent: Boolean = false)

/**
 * The menu: the Moon coming up behind the horizon, and on it the everyday pages in the page's large serif, each with what
 * waits there ([notes]) and a small full moon at the one showing ([here]); then the ones to manage Hermes and Edit this
 * menu. At the foot, where the thumb is, stay the gateway and profile in use ([where], [connected]), a tap from the account
 * sheet, Settings, a search over everything, and the way out, in the place Menu was pressed.
 */
@Composable
fun LunaMenuSheet(
    visible: Boolean,
    tiles: List<LunaDestination>,
    where: String,
    connected: Boolean?,
    inboxUnread: Int,
    onPick: (LunaDestination) -> Unit,
    onAccount: () -> Unit,
    onSearch: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    notes: Map<LunaDestination, LunaMenuNote> = emptyMap(),
    here: LunaDestination? = null,
) {
    val roomy = roomyWindow(640.dp)
    BottomSheet(
        visible = visible, onDismiss = onDismiss, fromBottom = true,
        rising = if (roomy) ({ RealMoon(MENU_MOON, Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true), phase = MENU_PHASE) }) else null,
        risingHeight = MENU_MOON_SHOWN,
    ) {
        LunaMenuContent(
            tiles, where, connected, inboxUnread,
            onPick = { onDismiss(); onPick(it) }, onAccount = { onDismiss(); onAccount() }, onSearch = { onDismiss(); onSearch() }, onEdit = { onDismiss(); onEdit() },
            notes = notes, here = here, onClose = onDismiss,
        )
    }
}

/** The menu's inside, apart from the sheet, for previews. */
@Composable
fun LunaMenuContent(
    tiles: List<LunaDestination>,
    where: String,
    connected: Boolean?,
    inboxUnread: Int,
    onPick: (LunaDestination) -> Unit,
    onAccount: () -> Unit,
    onSearch: () -> Unit,
    onEdit: () -> Unit,
    notes: Map<LunaDestination, LunaMenuNote> = emptyMap(),
    here: LunaDestination? = null,
    onClose: (() -> Unit)? = null,
) {
    val small = lunaPlaceStyle()
    val editWords = stringResource(Res.string.luna_shell_edit_menu)
    val main = tiles.filter { it.group == LunaMenuGroup.Main }
    val manage = tiles.filter { it.group == LunaMenuGroup.Hermes }
    val names = manage.map { stringResource(it.label) } + editWords
    val glyph = LunaRowInset * 2 + LunaGlyphSize + LunaGlyphGap
    val longest = glyph + lunaTextWidth(names, small)
    val longestWord = glyph + lunaTextWidth(names.flatMap { it.split(' ') }, small)
    // Where Hermes is, and Settings. A low window has no room to keep it at the foot: there it leads the pages.
    val low = !roomyWindow(480.dp)
    val hermes: @Composable (Modifier) -> Unit = { place ->
        Beside(
            start = { LunaWhere(LunaWhereabouts(where, connected), onAccount) },
            end = {
                if (LunaDestination.Settings in tiles) Button(
                    stringResource(LunaDestination.Settings.label), onClick = { onPick(LunaDestination.Settings) }, variant = ButtonVariant.Secondary,
                    size = ButtonSize.Small, leadingIcon = LunaDestination.Settings.icon,
                )
            },
            modifier = place.fillMaxWidth(),
            onBaseline = false,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // As many columns as hold every name on one line; two of them even so while no word has to break.
        val room = maxWidth - LunaMenuInset * 2
        val columns = maxOf(lunaMenuColumns(room, longest), minOf(lunaMenuColumns(room, longestWord), 2))
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(horizontal = LunaMenuInset)) {
                if (low) hermes(Modifier.padding(horizontal = LunaRowInset).padding(bottom = 6.dp))
                for (place in main) {
                    val note = notes[place] ?: inboxUnread.takeIf { place == LunaDestination.Inbox && it > 0 }
                        ?.let { LunaMenuNote(pluralStringResource(Res.plurals.sessions_unread_count, it, it), urgent = true) }
                    LunaMainPlace(place, note, showing = place == here) { onPick(place) }
                }
                if (manage.isNotEmpty()) SectionLabel(stringResource(Res.string.obsidian_nav_group_manage), Modifier.padding(start = LunaRowInset, end = LunaRowInset, top = 18.dp, bottom = 4.dp))
                // Editing the menu is one of the things on it: the last, wherever that falls.
                val cells = manage.map { place -> LunaCell(place.icon, stringResource(place.label)) { onPick(place) } } + LunaCell(Glyphs.PencilLine, editWords, onEdit)
                for (row in cells.chunked(columns)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LunaColumnGap), verticalAlignment = Alignment.CenterVertically) {
                        for (cell in row) LunaSmallPlace(cell, small, Modifier.weight(1f))
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (!low) hermes(Modifier.padding(start = LunaMenuInset + LunaRowInset, end = LunaMenuInset, top = 10.dp))
            Row(
                Modifier.fillMaxWidth().padding(start = LunaMenuInset, end = LunaMenuInset, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                // The way out keeps its place under the thumb, however many lines the search's words take.
                verticalAlignment = Alignment.Bottom,
            ) {
                LunaMenuSearch(onSearch, Modifier.weight(1f))
                if (onClose != null) LunaMenuClose(onClose)
            }
        }
    }
}

/** An everyday page on the menu: its name in the page's serif, a small full moon by the one [showing], and at the line's end what waits there. */
@Composable
private fun LunaMainPlace(place: LunaDestination, note: LunaMenuNote?, showing: Boolean, onClick: () -> Unit) {
    Beside(
        start = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(place.label), style = lunaLargeStyle(32.sp), color = Theme[colors][text], modifier = Modifier.weight(1f, fill = false))
                if (showing) PhaseMark(1f, size = 9.dp)
            }
        },
        end = {
            if (note != null) Text(note.words, style = Theme[typography][bodySmall], color = if (note.urgent) Theme[colors][eclipse] else Theme[colors][textTertiary])
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .menuTap(RoundedCornerShape(Theme[radii][radiusMedium]), onClick = onClick)
            .semantics(mergeDescendants = true) { if (showing) selected = true }
            .padding(horizontal = LunaRowInset, vertical = 7.dp),
    )
}

/** One of the menu's smaller pages. */
private class LunaCell(val icon: ImageVector, val words: String, val onClick: () -> Unit)

@Composable
private fun LunaSmallPlace(cell: LunaCell, style: TextStyle, modifier: Modifier = Modifier) {
    Row(
        modifier
            .heightIn(min = 48.dp)
            .menuTap(RoundedCornerShape(Theme[radii][radiusMedium]), onClick = cell.onClick)
            .padding(horizontal = LunaRowInset, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaGlyphGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LunaGlyph(cell.icon)
        Text(cell.words, style = style, color = Theme[colors][text], modifier = Modifier.weight(1f))
    }
}

/** The search over chats, pages and settings, at the menu's foot. */
@Composable
private fun LunaMenuSearch(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = LunaMenuKey)
            .menuTap(ControlKeyShape(Theme[radii][radiusLarge]), rest = Theme[colors][surface2], onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(Glyphs.Search, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(21.dp))
        Text(stringResource(Res.string.luna_shell_menu_search), style = Theme[typography][body], color = Theme[colors][textSecondary])
    }
}

/** The way out of the menu, as large as the search beside it and where the bar has Menu, so one thumb opens and closes it. */
@Composable
private fun LunaMenuClose(onClick: () -> Unit) {
    val words = stringResource(Res.string.moon_shell_menu_close)
    Box(
        Modifier
            .size(LunaMenuKey)
            .menuTap(CircleShape, rest = Theme[colors][surface2], onClick = onClick)
            .semantics { contentDescription = words },
        contentAlignment = Alignment.Center,
    ) {
        UnstyledIcon(Glyphs.X, contentDescription = null, tint = Theme[colors][text], modifier = Modifier.size(21.dp))
    }
}

/** The height of the menu's search and of the key that closes it. */
private val LunaMenuKey = 54.dp

/** A page's icon, in two tones, with no box round it. */
@Composable
private fun LunaGlyph(icon: ImageVector) {
    UnstyledIcon(icon.duotone(), contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(LunaGlyphSize))
}

/** The Moon that comes up behind the menu, always near full: how large it is, and how much of it clears the horizon. */
private val MENU_MOON = 240.dp
private val MENU_MOON_SHOWN = 92.dp
private val MENU_PHASE = MoonPhase.ofAge(11.4)

/**
 * Edit this menu: the pages on the menu in their order, each moved up or down within its group or hidden, then the
 * hidden ones to show again; Reset puts it back as it came. Every change is saved at once ([onUpdate]).
 */
@Composable
fun LunaMenuEditSheet(visible: Boolean, settings: AppSettings?, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onDismiss: () -> Unit) {
    BottomSheet(visible = visible, onDismiss = onDismiss, fromBottom = true) {
        LunaMenuEditContent(settings, onUpdate, onDone = onDismiss)
    }
}

/** Edit this menu's inside, apart from the sheet, for previews. */
@Composable
fun LunaMenuEditContent(settings: AppSettings?, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onDone: () -> Unit) {
    val order = lunaMenuOrder(settings?.lunaMenuOrder.orEmpty())
    val hidden = settings?.let { s -> order.filter { lunaMenuHides(it, s.lunaMenuHidden, s.sidebarNavHidden) } }.orEmpty()
    val shown = order - hidden.toSet()
    val style = lunaPlaceStyle()
    val word = lunaTextWidth(order.flatMap { stringResource(it.label).split(' ') }, style)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fit = lunaEditFit(maxWidth - LunaEditStart - LunaEditEnd, word, buttons = MinTouchTarget * 3)
        Column(Modifier.fillMaxWidth().verticalScrollWithBar()) {
            SheetHeader(stringResource(Res.string.luna_shell_edit_menu))
            // Not as the header's own second line, which stops after three: large text needs more.
            Text(
                stringResource(Res.string.luna_shell_edit_note),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                modifier = Modifier.padding(horizontal = LunaEditStart),
            )
            LunaEditHeading(stringResource(Res.string.luna_shell_edit_shown))
            for ((group, places) in shown.groupBy { it.group }) {
                val words = group.words
                if (words != null) {
                    Text(
                        stringResource(words), style = Theme[typography][label], color = Theme[colors][textTertiary],
                        modifier = Modifier.padding(start = LunaEditStart, end = LunaEditStart, top = 10.dp, bottom = 2.dp),
                    )
                } else {
                    Box(Modifier.padding(vertical = 6.dp)) { LunaHermesDivider(LunaEditStart) }
                }
                for (dest in places) {
                    key(dest) {
                        LunaEditRow(
                            dest, style, fit,
                            onUp = { onUpdate { it.copy(lunaMenuOrder = lunaMenuMoved(it.lunaMenuOrder, dest, up = true)) } }.takeIf { places.first() != dest },
                            onDown = { onUpdate { it.copy(lunaMenuOrder = lunaMenuMoved(it.lunaMenuOrder, dest, up = false)) } }.takeIf { places.last() != dest },
                            onToggle = { onUpdate { it.withLunaMenuShown(dest, shown = false) } }.takeIf { dest.hideable },
                            hiddenNow = false,
                        )
                    }
                }
            }
            LunaEditHeading(stringResource(Res.string.luna_shell_edit_hidden))
            if (hidden.isEmpty()) {
                Text(
                    stringResource(Res.string.luna_shell_edit_none_hidden),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                    modifier = Modifier.padding(horizontal = LunaEditStart, vertical = 4.dp),
                )
            }
            for (dest in hidden) {
                key(dest) {
                    LunaEditRow(dest, style, fit, onUp = null, onDown = null, onToggle = { onUpdate { it.withLunaMenuShown(dest, shown = true) } }, hiddenNow = true)
                }
            }
            LunaHermesActions(Modifier.padding(start = LunaEditStart, end = LunaEditStart, top = 16.dp), alignment = Alignment.End) {
                Button(stringResource(Res.string.luna_shell_edit_reset), onClick = { onUpdate { it.withLunaMenuReset() } }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.luna_shell_edit_done), onClick = onDone)
            }
        }
    }
}

/** "On the menu" and "Hidden", over the editor's two lists. */
@Composable
private fun LunaEditHeading(words: String) =
    SectionLabel(words, Modifier.padding(start = LunaEditStart, end = LunaEditStart, top = 20.dp, bottom = 2.dp), color = Theme[colors][text])

/**
 * A page in the editor with its buttons: up and down, each off without somewhere to go ([onUp], [onDown]), and hide or
 * show. Settings, which stays ([onToggle] null), has none and says so.
 */
@Composable
private fun LunaEditRow(
    dest: LunaDestination,
    style: TextStyle,
    fit: LunaEditFit,
    onUp: (() -> Unit)?,
    onDown: (() -> Unit)?,
    onToggle: (() -> Unit)?,
    hiddenNow: Boolean,
) {
    val name = stringResource(dest.label)
    val title: @Composable (Modifier) -> Unit = { place ->
        Column(place) {
            Text(name, style = style, color = Theme[colors][if (hiddenNow) textTertiary else text])
            if (onToggle == null) {
                Text(stringResource(Res.string.luna_shell_edit_keeps_one), style = Theme[typography][caption], color = Theme[colors][textTertiary])
            }
        }
    }
    val buttons: @Composable RowScope.() -> Unit = {
        if (onToggle != null) {
            if (!hiddenNow) {
                IconButton(Glyphs.ArrowUp, stringResource(Res.string.luna_shell_edit_up, name), onClick = onUp ?: {}, enabled = onUp != null)
                IconButton(Glyphs.ArrowDown, stringResource(Res.string.luna_shell_edit_down, name), onClick = onDown ?: {}, enabled = onDown != null)
            }
            IconButton(
                if (hiddenNow) Glyphs.Eye else Glyphs.EyeOff,
                stringResource(if (hiddenNow) Res.string.luna_shell_edit_show else Res.string.luna_shell_edit_hide, name),
                onClick = onToggle,
            )
        }
    }
    val edges = Modifier.fillMaxWidth().padding(start = LunaEditStart, end = LunaEditEnd, top = 2.dp, bottom = 2.dp)
    if (fit == LunaEditFit.Stacked) {
        Column(edges) {
            title(Modifier.padding(top = 6.dp))
            Row(Modifier.align(Alignment.End), content = buttons)
        }
    } else {
        Row(edges.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(LunaGlyphGap), verticalAlignment = Alignment.CenterVertically) {
            if (fit == LunaEditFit.Icon) LunaGlyph(dest.icon)
            title(Modifier.weight(1f))
            Row(content = buttons)
        }
    }
}

/**
 * The head of the wide sidebar: the Moon half out of its corner, the app's name, and under it where Hermes is, a tap from
 * the account.
 */
@Composable
internal fun LunaNavTop(where: LunaWhereabouts, moon: MoonPhase?, onWhere: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        if (roomyWindow()) Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopEnd, unbounded = true)) {
            RealMoon(NAV_MOON, Modifier.offset(x = 34.dp, y = (-30).dp).faint(0.86f), phase = moon ?: MoonPhase.CalmCrescent)
        }
        Column(Modifier.fillMaxWidth().padding(start = LunaNavEdge, end = LunaNavEdge, top = 16.dp, bottom = 6.dp)) {
            Text(stringResource(Res.string.luna_shell_wordmark), style = Theme[typography][wordmark], color = Theme[colors][text], singleLine = true, modifier = Modifier.semantics { heading() })
            LunaWhere(where, onWhere)
        }
    }
}

/**
 * The pages in the wide screens' docked sidebar: the everyday ones in the serif, the one showing brought out with a full
 * moon at its line's end; the ones to manage Hermes under a heading that unfolds them. Settings stands at the
 * sidebar's foot, beside the account.
 */
@Composable
fun LunaNavRows(
    destinations: List<LunaDestination>,
    selected: LunaDestination?,
    inboxUnread: Int,
    onPick: (LunaDestination) -> Unit,
    modifier: Modifier = Modifier,
    rowHeight: Dp = 38.dp,
) {
    val main = destinations.filter { it.group == LunaMenuGroup.Main }
    val manage = destinations.filter { it.group == LunaMenuGroup.Hermes }
    var folded by rememberSaveable { mutableStateOf(true) }
    // At most some of a short window: the chats keep the rest; the pages scroll within it.
    val most = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } * 0.42f
    Column(modifier.fillMaxWidth().heightIn(max = if (most > 0.dp) most else Dp.Infinity).verticalScrollWithBar().padding(horizontal = LunaNavEdge - LunaRowInset)) {
        for (place in main) LunaNavPlace(place, place == selected, waiting = if (place == LunaDestination.Inbox) inboxUnread else 0, rowHeight) { onPick(place) }
        if (manage.isNotEmpty()) {
            // The page showing is never one folded away.
            val open = !folded || selected in manage
            LunaNavFold(stringResource(Res.string.obsidian_nav_group_manage), !open, rowHeight) { folded = open }
            if (open) for (place in manage) LunaNavRow(place, place == selected, rowHeight) { onPick(place) }
        }
    }
}

/** An everyday page in the wide sidebar. */
@Composable
private fun LunaNavPlace(place: LunaDestination, selected: Boolean, waiting: Int, height: Dp, onClick: () -> Unit) {
    val unread = if (waiting > 0) pluralStringResource(Res.plurals.sessions_unread_count, waiting, waiting) else null
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .menuTap(RoundedCornerShape(Theme[radii][radiusSmall]), role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(horizontal = LunaRowInset, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(place.label), style = lunaLargeStyle(23.sp), color = Theme[colors][if (selected) text else textTertiary], modifier = Modifier.weight(1f))
        if (unread != null) Badge(waiting, Modifier.clearAndSetSemantics { contentDescription = unread })
        if (selected) PhaseMark(1f, size = 9.dp)
    }
}

/** The heading in the wide sidebar that unfolds the pages under it, or folds them away. */
@Composable
private fun LunaNavFold(words: String, folded: Boolean, height: Dp, onClick: () -> Unit) {
    val state = stringResource(if (folded) Res.string.sessions_collapsed else Res.string.sessions_expanded)
    // Folded, the arrow points the way the words run.
    val aside = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 90f else -90f
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .menuTap(RoundedCornerShape(Theme[radii][radiusSmall]), onClick = onClick)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = state
            }
            .padding(horizontal = LunaRowInset),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(words, style = Theme[typography][label], color = Theme[colors][textTertiary])
        UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp).rotate(if (folded) aside else 0f))
    }
}

@Composable
private fun LunaNavRow(dest: LunaDestination, selected: Boolean, height: Dp, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .menuTap(RoundedCornerShape(Theme[radii][radiusSmall]), rest = if (selected) Theme[colors][surface2] else Color.Transparent, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = LunaRowInset, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UnstyledIcon(dest.icon.duotone(), contentDescription = null, tint = Theme[colors][if (selected) accentText else textSecondary], modifier = Modifier.size(20.dp))
        Text(stringResource(dest.label), style = lunaPlaceStyle().copy(fontSize = 14.5.sp), color = Theme[colors][if (selected) text else textSecondary], modifier = Modifier.weight(1f))
    }
}

/**
 * Under the wide sidebar's pages: what finds a chat, and a new chat. On a desktop its [keys] show when the mouse rests on it,
 * and in the field itself where they don't cut its words short.
 */
@Composable
internal fun LunaNavFind(onSearch: () -> Unit, onNewChat: () -> Unit, modifier: Modifier = Modifier, keys: String? = null, newChatKeys: String? = null) {
    val compact = LocalDesktopLayout.current
    val newChat = stringResource(Res.string.luna_shell_new_chat)
    val find = stringResource(Res.string.sessions_search_chats)
    Row(modifier.fillMaxWidth().padding(horizontal = LunaNavEdge), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val field = @Composable {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (compact) 38.dp else MinTouchTarget)
                    .menuTap(ControlKeyShape(Theme[radii][radiusMedium]), rest = Theme[colors][surface2], onClick = onSearch)
                    .padding(horizontal = 13.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(LunaFindGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UnstyledIcon(Glyphs.Search, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(17.dp))
                BoxWithConstraints(Modifier.weight(1f)) {
                    val words = Theme[typography][label]
                    val small = Theme[typography][caption]
                    val shown = keys?.takeIf { lunaTextWidth(listOf(find), words) + LunaFindGap + lunaTextWidth(listOf(it), small) <= maxWidth }
                    Row(horizontalArrangement = Arrangement.spacedBy(LunaFindGap), verticalAlignment = Alignment.CenterVertically) {
                        Text(find, style = words, color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (shown != null) Text(shown, style = small, color = Theme[colors][textMuted], maxLines = 1)
                    }
                }
            }
        }
        if (keys != null) Tooltip("$find ($keys)", Modifier.weight(1f)) { field() } else Box(Modifier.weight(1f)) { field() }
        IconButton(
            Glyphs.SquarePen, contentDescription = if (newChatKeys != null) "$newChat ($newChatKeys)" else newChat, onClick = onNewChat,
            tint = Theme[colors][onAccent], containerColor = Theme[colors][accent],
        )
    }
}

/** A page's name, wherever the menu's pages are listed. */
@Composable
private fun lunaPlaceStyle(): TextStyle = Theme[typography][body].copy(lineHeight = 21.sp, fontWeight = FontWeight.Medium)

/** The serif an everyday page is named in, [size] large, and no larger than its line can hold. */
@Composable
private fun lunaLargeStyle(size: TextUnit): TextStyle = Theme[typography][display].copy(fontSize = size, lineHeight = size * 1.28f).atMost((size.value * 1.5f).dp)

/** The click on the menu's and the sidebar's rows: [rest] fills the [shape], and a light tint a finger or the mouse on it. */
@Composable
private fun Modifier.menuTap(shape: Shape, rest: Color = Color.Transparent, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val ink = Theme[colors][text]
    val interaction = remember { MutableInteractionSource() }
    return clip(shape)
        .background(rest)
        .navPressTint(interaction, ink)
        .handCursor()
        .clickable(interaction, rememberHoverIndication(ink, shape), role = role, onClick = onClick)
}

/** How wide the widest of [words] is on one line in [style], with two pixels over for what a layout rounds away. */
@Composable
private fun lunaTextWidth(words: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val widest = remember(measurer, words, style) {
        words.maxOfOrNull { measurer.measure(it, style = style, maxLines = 1, softWrap = false).size.width } ?: 0
    }
    return with(LocalDensity.current) { (widest + 2).toDp() }
}

/** How many columns of pages fit in [width] when each has the [need] of its longest word: one to three. */
internal fun lunaMenuColumns(width: Dp, need: Dp): Int = ((width + LunaColumnGap) / (need + LunaColumnGap)).toInt().coerceIn(1, 3)

/** What shares a line in Edit this menu: icon, name and buttons; name and buttons; or the buttons go under the name. */
internal enum class LunaEditFit { Icon, Plain, Stacked }

/** The most of it that fits in [width] beside the [buttons] without breaking [word], the longest of any name. */
internal fun lunaEditFit(width: Dp, word: Dp, buttons: Dp): LunaEditFit {
    val plain = word + LunaGlyphGap + buttons
    return when {
        plain + LunaGlyphSize + LunaGlyphGap <= width -> LunaEditFit.Icon
        plain <= width -> LunaEditFit.Plain
        else -> LunaEditFit.Stacked
    }
}

/** Between the parts of the field that finds a chat. */
private val LunaFindGap = 10.dp

/** From the sheet's edge to where a row lights up, and from there to its words: together the sheet's gutter. */
private val LunaMenuInset = 14.dp
private val LunaRowInset = 10.dp

/** Between two columns of pages; a page's icon, and the air after it. */
private val LunaColumnGap = 4.dp
private val LunaGlyphSize = 23.dp
private val LunaGlyphGap = 12.dp

/** The editor's sides: its words level with the sheet's title, and its last buttons' glyphs, 14dp inside them, with those. */
private val LunaEditStart = SheetGutter
private val LunaEditEnd = 10.dp

/** The wide sidebar's margin, and the Moon in its corner. */
private val LunaNavEdge = 24.dp
private val NAV_MOON = 148.dp
