package dev.hermeskotlin.ui

import dev.hermeskotlin.designsystem.icons.Bird
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Archive
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.House
import dev.hermeskotlin.designsystem.icons.LayoutGrid
import dev.hermeskotlin.designsystem.icons.ListOrdered
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.Blocks
import dev.hermeskotlin.designsystem.icons.Bot
import dev.hermeskotlin.designsystem.icons.CalendarClock
import dev.hermeskotlin.designsystem.icons.ChartColumn
import dev.hermeskotlin.designsystem.icons.ChartPie
import dev.hermeskotlin.designsystem.icons.Ellipsis
import dev.hermeskotlin.designsystem.icons.Gauge
import dev.hermeskotlin.designsystem.icons.Globe
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.Inbox
import dev.hermeskotlin.designsystem.icons.Keyboard
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageSquare
import dev.hermeskotlin.designsystem.icons.MessagesSquare
import dev.hermeskotlin.designsystem.icons.Moon
import dev.hermeskotlin.designsystem.icons.Pin
import dev.hermeskotlin.designsystem.icons.Puzzle
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Settings
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.designsystem.icons.Sparkles
import dev.hermeskotlin.designsystem.icons.SquarePen
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.icons.Sun
import dev.hermeskotlin.designsystem.icons.SunMoon
import dev.hermeskotlin.designsystem.icons.TextSearch
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.DialogPanel
import com.composeunstyled.Scrim
import com.composeunstyled.Text
import com.composeunstyled.UnstyledDialog
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.settings.ThemeMode
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.OpenModals
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.panelFill
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusXLarge
import dev.hermeskotlin.designsystem.scrim
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.PaletteItem
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.navPages
import org.jetbrains.compose.resources.stringResource
import dev.hermeskotlin.ui.settings.LunaSettingsLinks
import dev.hermeskotlin.ui.settings.LunaSettingsPage
import dev.hermeskotlin.ui.settings.icon
import dev.hermeskotlin.ui.settings.lunaSettingsPageShown
import dev.hermeskotlin.ui.settings.titleRes
import org.koin.compose.koinInject

/** What the command palette can reach from the signed-in home. A null action leaves its row out. */
internal class HomeCommands(
    val newChat: () -> Unit,
    val settings: () -> Unit,
    val gateways: () -> Unit,
    val openChat: (SessionSummary) -> Unit,
    val openBot: (Bot) -> Unit,
    val chatMenu: (() -> Unit)?,
    val usage: (() -> Unit)?,
    val processes: (() -> Unit)?,
    val checkpoints: (() -> Unit)?,
    val theme: (ThemeMode) -> Unit,
    /** Hands a shortcut's action on, as its keys would. */
    val fire: (Shortcut) -> Unit,
    /** Talk: a voice chat, as the dock's moon starts one; null leaves it out. */
    val talk: (() -> Unit)? = null,
)

/**
 * The palette's rows: chats and bots to open, the pages, what the open chat offers, the look, and help. The
 * keywords stay English: they're never shown, and only widen what a search finds beside the labels.
 */
@Composable
internal fun paletteItems(
    chats: List<SessionSummary>,
    bots: List<Bot>,
    commands: HomeCommands,
    /** The sidebar has its Chats / Bots switch; without it, it shows only the view picked in Settings. */
    modeSwitch: Boolean = true,
    pushAvailable: Boolean = koinInject<PushSetup>().available,
    chatAvailable: Boolean = true,
): List<PaletteItem> {
    val go = stringResource(Res.string.app_palette_go_to)
    val chat = stringResource(Res.string.app_palette_this_chat)
    val pinnedGroup = stringResource(Res.string.app_palette_pinned)
    val chatsGroup = stringResource(Res.string.app_page_chats)
    val botsGroup = stringResource(Res.string.app_page_bots)
    val look = stringResource(Res.string.settings_section_appearance)
    val help = stringResource(Res.string.app_palette_help)
    val newChat = stringResource(Res.string.app_new_chat)
    val searchChats = stringResource(Res.string.app_search_chats)
    val pages = PAGE_ICONS.map { (page, icon) -> Triple(page, icon, stringResource(page.label)) }
    val settings = stringResource(Res.string.common_settings)
    // Use the same translated titles and eligibility as Settings. Never index an overlay without its owner.
    val settingsPages = LunaSettingsPage.categories.filter(::lunaSettingsPageShown).flatMap { category ->
        val parentTitle = stringResource(category.titleRes)
        val children = LunaSettingsPage.drawn.filter { it.parent == category && lunaSettingsPageShown(it) }
        listOf(Triple(category, parentTitle, null)) + children.map { child ->
            Triple(child, stringResource(child.titleRes), parentTitle)
        }
    }
    val gateways = stringResource(Res.string.gateways_title)
    val pickModel = stringResource(Res.string.app_pick_model)
    val findInChat = stringResource(Res.string.app_find_in_chat)
    val newWindow = stringResource(Res.string.app_new_window)
    val chatOptions = stringResource(Res.string.app_chat_options)
    val usage = stringResource(Res.string.app_usage)
    val processes = stringResource(Res.string.app_processes)
    val checkpoints = stringResource(Res.string.app_checkpoints)
    val light = stringResource(Res.string.app_theme_light)
    val dark = stringResource(Res.string.app_theme_dark)
    val system = stringResource(Res.string.app_theme_system)
    val shortcuts = stringResource(Res.string.app_keyboard_shortcuts)
    val inboxAvailable = SidebarPage.Inbox in navPages(isDesktop, pushAvailable)
    // Luna's names for the pages its menu renamed; the old names still find them (ui/shell/LunaDestinations.kt).
    val lunaNames = mapOf(
        SidebarPage.Capabilities to stringResource(Res.string.luna_shell_dest_skills_tools),
        SidebarPage.Insights to stringResource(Res.string.luna_shell_dest_insights_usage),
        SidebarPage.Bots to stringResource(Res.string.luna_shell_dest_bots_rooms),
    )
    val home = stringResource(Res.string.luna_shell_palette_home)
    val talk = stringResource(Res.string.luna_shell_palette_talk)
    val menu = stringResource(Res.string.luna_shell_palette_menu)
    val editMenu = stringResource(Res.string.luna_shell_palette_edit_menu)
    // Only a desktop takes these keys, so a phone's rows name none.
    fun keys(combo: String): String? = if (isDesktop) keysLabel(combo) else null
    return buildList {
        add(PaletteItem(go, newChat, Glyphs.SquarePen, keys("Ctrl+N"), "start", commands.newChat))
        add(PaletteItem(go, searchChats, Glyphs.Search, keys("Ctrl+Shift+F"), "find history") { commands.fire(Shortcut.SearchChats) })
        commands.talk?.let { add(PaletteItem(go, talk, Glyphs.AudioLines, keywords = "voice call speak moon", run = it)) }
        add(PaletteItem(go, home, Glyphs.House, keywords = "chats list start") { commands.fire(Shortcut.Go(SidebarPage.Chats)) })
        add(PaletteItem(go, menu, Glyphs.LayoutGrid, keywords = "pages navigation") { commands.fire(Shortcut.LunaMenu) })
        add(PaletteItem(go, editMenu, Glyphs.ListOrdered, keywords = "reorder hide pages sidebar") { commands.fire(Shortcut.LunaEditMenu) })
        for ((page, icon, label) in pages) {
            if (page == SidebarPage.Inbox && !inboxAvailable) continue
            // Without the switch the sidebar stays on the view picked in Settings, so neither side is a place to go.
            if (!modeSwitch && (page == SidebarPage.Chats || page == SidebarPage.Bots)) continue
            add(PaletteItem(go, lunaNames[page] ?: label, icon, keywords = "sidebar page $label") { commands.fire(Shortcut.Go(page)) })
        }
        add(PaletteItem(go, settings, Glyphs.Settings, keys("Ctrl+,"), "preferences options", commands.settings))
        add(PaletteItem(go, gateways, Glyphs.Globe, keywords = "connection server switch", run = commands.gateways))

        if (chatAvailable) {
            add(PaletteItem(chat, pickModel, Glyphs.Sparkles, keys("Ctrl+Shift+M"), "model reasoning effort") { commands.fire(Shortcut.ModelPicker) })
            // A new chat has nothing to find and nothing to pop out yet.
            if (commands.chatMenu != null) {
                add(PaletteItem(chat, findInChat, Glyphs.TextSearch, keys("Ctrl+F"), "search messages") { commands.fire(Shortcut.FindInChat) })
                // A phone has no second window to put it in.
                if (isDesktop) add(PaletteItem(chat, newWindow, Glyphs.AppWindow, keysLabel("Ctrl+Shift+N"), "pop out") { commands.fire(Shortcut.NewWindow) })
            }
            commands.chatMenu?.let { add(PaletteItem(chat, chatOptions, Glyphs.Ellipsis, keywords = "rename delete export share menu", run = it)) }
            commands.usage?.let { add(PaletteItem(chat, usage, Glyphs.Gauge, keywords = "tokens cost context", run = it)) }
            commands.processes?.let { add(PaletteItem(chat, processes, Glyphs.SquareTerminal, keywords = "background jobs", run = it)) }
            commands.checkpoints?.let { add(PaletteItem(chat, checkpoints, Glyphs.History, keywords = "rollback restore files", run = it)) }
        }

        for ((page, label, parentTitle) in settingsPages) {
            val trail = parentTitle?.let { "$settings › $it" }
            val aliases = when (page) {
                LunaSettingsPage.Appearance -> "theme display amoled oled black dark light colors colours font tint"
                LunaSettingsPage.ChatsModels -> "models tokens cost usage spend budget"
                LunaSettingsPage.ChatsComposer -> "input keyboard send"
                LunaSettingsPage.VoiceDictation -> "microphone speech to text stt"
                LunaSettingsPage.VoiceReadAloud -> "speaker text to speech tts"
                LunaSettingsPage.VoiceWake -> "wake word hands free"
                else -> ""
            }
            add(PaletteItem(settings, "${trail ?: settings} › $label", page.icon, null, "settings preferences $aliases", trail) {
                LunaSettingsLinks.open(page)
                commands.settings()
            })
        }

        val pinned = chats.filter { it.pinned }
        pinned.forEach { add(PaletteItem(pinnedGroup, it.displayTitle, Glyphs.Pin, keywords = "chat") { commands.openChat(it) }) }
        chats.filterNot { it.pinned }.forEach { add(PaletteItem(chatsGroup, it.displayTitle, Glyphs.MessageSquare, keywords = "chat") { commands.openChat(it) }) }
        bots.filterNot { it.meta.hidden }.forEach { add(PaletteItem(botsGroup, it.label, Glyphs.Bot, keywords = "bot ${it.name}") { commands.openBot(it) }) }

        add(PaletteItem(look, light, Glyphs.Sun, keywords = "mode") { commands.theme(ThemeMode.Light) })
        add(PaletteItem(look, dark, Glyphs.Moon, keywords = "mode") { commands.theme(ThemeMode.Dark) })
        add(PaletteItem(look, system, Glyphs.SunMoon, keywords = "mode auto") { commands.theme(ThemeMode.System) })

        if (isDesktop) add(PaletteItem(help, shortcuts, Glyphs.Keyboard, keysLabel("Ctrl+/"), "keys hotkeys") { commands.fire(Shortcut.ShortcutsHelp) })
    }
}

private val PAGE_ICONS = listOf(
    SidebarPage.Chats to Glyphs.MessagesSquare,
    SidebarPage.Bots to Glyphs.Bot,
    SidebarPage.Inbox to Glyphs.Inbox,
    SidebarPage.Scheduled to Glyphs.CalendarClock,
    SidebarPage.Archived to Glyphs.Archive,
    SidebarPage.Capabilities to Glyphs.Wrench,
    SidebarPage.Config to Glyphs.SlidersHorizontal,
    SidebarPage.Plugins to Glyphs.Puzzle,
    SidebarPage.Insights to Glyphs.ChartColumn,
    SidebarPage.SubscriptionUsage to Glyphs.ChartPie,
    SidebarPage.Magpie to Glyphs.Bird,
    SidebarPage.Today to Glyphs.Sun,
)

internal fun quickEntryKeys(keys: String, enabled: Boolean, mac: Boolean, taken: Boolean, status: QuickEntryHotkey.Status?): String? =
    when {
        !enabled || mac || taken -> null
        status == null -> keys
        status.state == QuickEntryHotkey.State.Bound -> status.trigger ?: keys
        else -> null
    }

/**
 * A line of the shortcuts overview: [what] it does and the [keys] that do it, or, when [said], words for them ("chosen by
 * your desktop").
 */
@Immutable
internal data class ShortcutLine(val what: String, val keys: String, val said: Boolean = false)

/** The lines of the overview that are for one thing, under its [name]. */
@Immutable
internal data class ShortcutPart(val name: String, val lines: List<ShortcutLine>)

/**
 * What of [parts] holds every word [typed], in what a line does, in its keys or in its part's name; a part left without
 * a line goes too. Keys are found as they are written and as they are said: "Ctrl+K" and "ctrl k" are the same. A letter
 * that is on a key means that key, or "ctrl n" would find every line with an n in it.
 */
internal fun shortcutsFound(typed: String, parts: List<ShortcutPart>): List<ShortcutPart> {
    val words = typed.lowercase().split(' ', '+').filter { it.isNotBlank() }
    if (words.isEmpty()) return parts
    fun keysOf(line: ShortcutLine) = keyCombinations(line.keys.lowercase()).flatten()
    val letters = parts.flatMap { it.lines }.flatMap(::keysOf).filter { it.length == 1 }.toSet()
    return parts.mapNotNull { part ->
        val lines = part.lines.filter { line ->
            val text = "${part.name} ${line.what} ${line.keys}".lowercase()
            val keys = keysOf(line)
            words.all { word -> if (word in letters) word in keys else word in text }
        }
        if (lines.isEmpty()) null else part.copy(lines = lines)
    }
}

/** [parts] over [count] columns that end about level: each goes, whole and in its turn, to the one that is shortest so far. */
internal fun shortcutColumns(parts: List<ShortcutPart>, count: Int): List<List<ShortcutPart>> {
    val columns = List(count) { mutableListOf<ShortcutPart>() }
    // A part's name takes about the room of two lines.
    for (part in parts) columns.minBy { column -> column.sumOf { it.lines.size + 2 } }.add(part)
    return columns
}

/** [SHORTCUT_GROUPS] in the app's language, as this computer writes the keys, without what doesn't work on it. */
@Composable
private fun shortcutParts(quickEntry: Boolean): List<ShortcutPart> {
    val byDesktop = stringResource(Res.string.settings_quick_entry_desktop_choice)
    return SHORTCUT_GROUPS.map { (group, keys) ->
        val name = stringResource(group)
        val lines = mutableListOf<ShortcutLine>()
        for ((what, combo) in keys) {
            // A Mac keeps ⌥↑ / ⌥↓ for the caret, so the chats don't take them there.
            if (macKeys && combo.startsWith("Alt+Up")) continue
            val label = if (what == Res.string.app_keys_quick_entry) {
                val status = QuickEntryHotkey.status
                quickEntryKeys(if (status == null) combo else byDesktop, quickEntry, macKeys, QuickEntryHotkey.taken, status) ?: continue
            } else {
                keysLabel(combo)
            }
            lines += ShortcutLine(stringResource(what), label, said = label == byDesktop)
        }
        ShortcutPart(name, lines)
    }
}

/**
 * Ctrl+/: every shortcut, by what it's for, with a field that finds one. The panel hangs from the window's top rather than
 * standing in its middle, so the field stays where it is while the lines under it get fewer.
 */
@Composable
internal fun ShortcutsDialog(visible: Boolean, quickEntry: Boolean, onDismiss: () -> Unit) {
    OpenModals.Count(visible)
    UnstyledDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        overlay = { Scrim(scrimColor = Theme[colors][scrim], enter = fadeIn(), exit = fadeOut()) },
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp), contentAlignment = Alignment.TopCenter) {
            DialogPanel(
                paneTitle = stringResource(Res.string.app_keyboard_shortcuts),
                enter = fadeIn() + scaleIn(initialScale = 0.97f),
                exit = fadeOut() + scaleOut(targetScale = 0.97f),
                modifier = Modifier
                    .widthIn(max = SHORTCUTS_WIDTH)
                    .fillMaxWidth()
                    .onKeyEvent { event ->
                        val escape = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                        if (escape) onDismiss()
                        escape
                    },
            ) {
                Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(Theme[radii][radiusXLarge]), panelFill(), floating = true)) {
                    ShortcutsOverview(shortcutParts(quickEntry), onClose = onDismiss)
                }
            }
        }
    }
}

/**
 * What the shortcuts overview holds: its title, the field, and the [parts] under their names, in two columns where the
 * window has the width.
 */
@Composable
internal fun ShortcutsOverview(parts: List<ShortcutPart>, onClose: () -> Unit) {
    val find = remember { TextFieldState() }
    val typed = find.text.toString()
    val found = remember(typed, parts) { shortcutsFound(typed, parts) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= TWO_COLUMNS_FROM * LocalDensity.current.fontScale.coerceAtLeast(1f)) 2 else 1
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageCardSide, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.app_keyboard_shortcuts),
                    style = Theme[typography][title],
                    color = Theme[colors][textColor],
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_close), onClick = onClose)
            }
            TextField(
                find,
                Modifier.fillMaxWidth().padding(start = PageCardSide, end = PageCardSide, top = 12.dp, bottom = 4.dp),
                placeholder = stringResource(Res.string.moon_desktop_keys_find),
                leadingIcon = Glyphs.Search,
                clearable = true,
                autofocus = true,
            )
            if (found.isEmpty()) {
                LunaSheetEmpty(Glyphs.Keyboard, stringResource(Res.string.app_palette_nothing), stringResource(Res.string.moon_desktop_keys_none))
            } else {
                Row(
                    Modifier.weight(1f, fill = false).verticalScrollWithBar().padding(start = PageGutter, end = PageGutter, bottom = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                ) {
                    for (column in shortcutColumns(found, columns)) {
                        Column(Modifier.weight(1f)) {
                            for (part in column) {
                                SectionLabel(part.name, Modifier.padding(top = 18.dp, bottom = 4.dp))
                                for (line in part.lines) ShortcutRow(line)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** What a shortcut does, and at the line's end its keys; under it where both don't fit on one line. */
@Composable
private fun ShortcutRow(line: ShortcutLine) {
    Beside(
        start = { Text(line.what, style = Theme[typography][bodySmall], color = Theme[colors][textColor], modifier = Modifier.padding(vertical = 2.dp)) },
        end = {
            if (line.said) Text(line.keys, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) else KeyCaps(line.keys)
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp).semantics(mergeDescendants = true) { }.padding(vertical = 4.dp),
        onBaseline = false,
    )
}

/** The widest the shortcuts overview gets, and how wide it is before its parts stand in two columns, at the usual text size. */
private val SHORTCUTS_WIDTH = 880.dp
private val TWO_COLUMNS_FROM = 660.dp
