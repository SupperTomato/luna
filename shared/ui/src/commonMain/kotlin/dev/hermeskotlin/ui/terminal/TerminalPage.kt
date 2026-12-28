package dev.hermeskotlin.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.terminal.TerminalKey
import dev.hermeskotlin.core.terminal.TerminalKeys
import dev.hermeskotlin.core.terminal.TerminalProblem
import dev.hermeskotlin.core.terminal.TerminalSession
import dev.hermeskotlin.core.terminal.TerminalSessionState
import dev.hermeskotlin.core.terminal.TerminalSlashCommands
import dev.hermeskotlin.core.terminal.Tmux
import dev.hermeskotlin.core.terminal.TmuxFailure
import dev.hermeskotlin.core.terminal.TmuxSession
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowLeft
import dev.hermeskotlin.designsystem.icons.ArrowRight
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.ClipboardPaste
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Keyboard
import dev.hermeskotlin.designsystem.icons.Layers
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.SendHorizontal
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.icons.Slash
import dev.hermeskotlin.designsystem.icons.SquareStack
import dev.hermeskotlin.designsystem.icons.SquareTerminal
import dev.hermeskotlin.designsystem.icons.TextSelect
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.rememberChangingConfigurations
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The app's terminal tabs, when the app is running with its graph (never in a test that renders screens without it). */
internal fun terminalWorkspace(): TerminalWorkspace? =
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<TerminalWorkspace>() }.getOrNull()

/**
 * The terminal into the gateway: Hermes' terminal UI (`/api/pty`), shells on the gateway computer (`/api/host-terminal`,
 * only once this device allows it) and tmux sessions, over the gateway's own signed-in sockets. One shows at a time, from
 * edge to edge on the page's own ground; the others are in a sheet. [resume] opens (or shows) the TUI on that chat.
 */
@Composable
fun TerminalPage(gateway: GatewayUrl, profile: String?, onBack: () -> Unit, resume: String? = null) {
    val workspace = remember { terminalWorkspace() } ?: return
    val store = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<SettingsStore>() }.getOrNull() }
    val appSettings by (store?.settings ?: remember { MutableStateFlow(null) }).collectAsStateWithLifecycle()
    val hostAllowed = appSettings?.terminalHostShell == true
    val setHost: (Boolean) -> Unit = { on -> store?.update { it.copy(terminalHostShell = on) } }
    LaunchedEffect(gateway, profile, resume) {
        workspace.bind(gateway, profile)
        if (resume != null) workspace.openTui(resume)
    }
    // Turning the switch off ends this device's shells on the gateway at once.
    LaunchedEffect(hostAllowed, appSettings != null) {
        if (appSettings != null && !hostAllowed) workspace.tabs.filter { it.kind != TerminalTabKind.Tui }.forEach(workspace::close)
    }
    var newOpen by remember { mutableStateOf(false) }
    var listOpen by remember { mutableStateOf(false) }
    var tmuxOpen by remember { mutableStateOf(false) }
    var commandsOpen by remember { mutableStateOf(false) }
    val views = remember { mutableStateMapOf<Int, TerminalViewState>() }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val active = workspace.active
    val openTmux: (String) -> Unit = { name ->
        tmuxOpen = false
        newOpen = false
        workspace.openTmux(name)
    }
    val starts = TerminalStarts(
        hostAllowed = hostAllowed,
        onHostAllowed = setHost,
        onTui = { newOpen = false; workspace.openTui(null) },
        onShell = { newOpen = false; workspace.openShell() },
        onTmux = { newOpen = false; tmuxOpen = true },
    )

    // One flat ground from edge to edge: the terminal's own cells are drawn on the same.
    Box(Modifier.fillMaxSize().background(Theme[colors][background]).windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize()) {
            if (active == null) {
                LunaPageHead(stringResource(Res.string.port3term_title), onBack, subtitle = profile)
                TerminalStartPage(starts)
                return@Column
            }
            LunaPageHead(terminalTabName(active), onBack, over = profile, large = false, maxLines = 1) {
                IconButton(Glyphs.SquareStack, contentDescription = stringResource(Res.string.moon_workspace_open_terminals), onClick = { listOpen = true })
                IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.port3term_new), onClick = { newOpen = true })
            }
            val view = views.getOrPut(active.id) { TerminalViewState() }
            val st by active.session.state.collectAsStateWithLifecycle()
            TerminalStatusLine(st, onReopen = { workspace.reopen(active) })
            TerminalView(active.session, view, focus, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp))
            view.selection?.let {
                TerminalSelectionBar(
                    onCopy = {
                        val copied = it.text(active.session.emulator)
                        scope.launch { clipboard.setClipEntry(plainTextClipEntry(copied)) }
                        view.selection = null
                    },
                    onSendToChat = {
                        if (workspace.sendToChat(it.text(active.session.emulator))) view.selection = null
                    },
                    onSelectAll = {
                        val emu = active.session.emulator
                        view.selection = TerminalSelection(0, 0, emu.lineCount - 1, emu.cols - 1)
                    },
                    onClear = { view.selection = null },
                )
            }
            if (!isDesktop) {
                TerminalKeyRow(
                    view = view,
                    session = active.session,
                    tui = active.kind == TerminalTabKind.Tui,
                    onCommands = { commandsOpen = true },
                    onPaste = {
                        scope.launch {
                            terminalClipText(clipboard.getClipEntry())?.takeIf { it.isNotEmpty() }?.let { pasted ->
                                active.session.send(TerminalKeys.paste(pasted, active.session.emulator.bracketedPaste))
                            }
                        }
                    },
                    onKeyboard = {
                        runCatching { focus.requestFocus() }
                        keyboard?.show()
                    },
                )
            }
            // The keyboard goes to the terminal as soon as a tab shows.
            LaunchedEffect(active.id) { runCatching { focus.requestFocus() } }
        }
    }

    TerminalListSheet(listOpen, workspace, onDismiss = { listOpen = false }, onNew = { listOpen = false; newOpen = true })
    LunaChatSheet(visible = newOpen, onDismiss = { newOpen = false }) {
        LunaSheetTitle(stringResource(Res.string.port3term_new))
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) { LunaSheetCard { TerminalStartRows(starts) } }
    }
    TmuxSheet(visible = tmuxOpen, workspace = workspace, onDismiss = { tmuxOpen = false }, onOpen = openTmux)
    LunaChatSheet(visible = commandsOpen, onDismiss = { commandsOpen = false }) {
        LunaSheetTitle(stringResource(Res.string.port3term_commands))
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            LunaSheetCard {
                TerminalSlashCommands.all.forEach { command ->
                    LunaSheetRow(
                        command.command,
                        subtitle = command.description,
                        icon = Glyphs.Slash,
                        subtitleMaxLines = 2,
                        onClick = {
                            commandsOpen = false
                            active?.session?.send(TerminalSlashCommands.typed(command))
                            runCatching { focus.requestFocus() }
                        },
                    )
                }
            }
        }
    }
}

/** None open yet: what the terminal is, then the ways to open one, on the page itself. */
@Composable
internal fun TerminalStartPage(starts: TerminalStarts) {
    Column(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScrollWithBar().padding(start = PageCardSide, end = PageCardSide, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            stringResource(Res.string.port3term_intro),
            style = Theme[typography][body],
            color = Theme[colors][textSecondary],
            modifier = Modifier.padding(horizontal = PageGutter - PageCardSide),
        )
        TerminalStartRows(starts)
    }
}

/** What the new-terminal choices do, and the host switch they depend on. */
internal class TerminalStarts(
    val hostAllowed: Boolean,
    val onHostAllowed: (Boolean) -> Unit,
    val onTui: () -> Unit,
    val onShell: () -> Unit,
    val onTmux: () -> Unit,
)

/** The choices for a new terminal: the TUI always; a shell and tmux once this device allows a shell on the gateway, which is what the switch under them is for. */
@Composable
internal fun TerminalStartRows(starts: TerminalStarts) {
    Column(Modifier.fillMaxWidth()) {
        LunaLinkRow(stringResource(Res.string.port3term_new_tui), stringResource(Res.string.port3term_new_tui_detail), Glyphs.SquareTerminal, onClick = starts.onTui, lead = true)
        if (starts.hostAllowed) {
            LunaLinkRow(stringResource(Res.string.port3term_new_shell), stringResource(Res.string.port3term_new_shell_detail), Glyphs.Server, onClick = starts.onShell)
            LunaLinkRow(stringResource(Res.string.port3term_new_tmux), stringResource(Res.string.port3term_new_tmux_detail), Glyphs.Layers, onClick = starts.onTmux)
        }
        SwitchRow(
            stringResource(Res.string.port3term_host_switch),
            stringResource(Res.string.port3term_host_switch_detail),
            checked = starts.hostAllowed,
            onCheckedChange = starts.onHostAllowed,
        )
    }
}

/** The open terminals, the one shown on a pane of its own: what each is and how it stands, a tap to show it and a key to end it. */
@Composable
private fun TerminalListSheet(visible: Boolean, workspace: TerminalWorkspace, onDismiss: () -> Unit, onNew: () -> Unit) {
    LunaChatSheet(visible = visible, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.moon_workspace_open_terminals))
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            LunaSheetCard {
                workspace.tabs.forEach { tab ->
                    val here = tab.id == workspace.active?.id
                    val st by tab.session.state.collectAsStateWithLifecycle()
                    val name = terminalTabName(tab)
                    LunaSheetRow(
                        name,
                        Modifier.semantics { selected = here },
                        subtitle = listOfNotNull(
                            stringResource(terminalPhaseText(st)),
                            tab.session.resume?.let { stringResource(Res.string.moon_workspace_terminal_chat, it.takeLast(6)) },
                        ).joinToString("\n"),
                        icon = when (tab.kind) {
                            TerminalTabKind.Tui -> Glyphs.SquareTerminal
                            TerminalTabKind.Shell -> Glyphs.Server
                            TerminalTabKind.Tmux -> Glyphs.Layers
                        },
                        selected = here,
                        subtitleMaxLines = 3,
                        onClick = {
                            workspace.activeId = tab.id
                            onDismiss()
                        },
                        trailing = {
                            IconButton(
                                Glyphs.X, contentDescription = stringResource(Res.string.moon_workspace_close_terminal, name),
                                onClick = {
                                    workspace.close(tab)
                                    if (workspace.tabs.isEmpty()) onDismiss()
                                },
                                iconSize = 18.dp,
                            )
                        },
                    )
                }
            }
        }
        Button(
            stringResource(Res.string.port3term_new), onNew, Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 14.dp),
            size = ButtonSize.Large, leadingIcon = Glyphs.Plus,
        )
    }
}

/** What a terminal is called: its tmux session, what its shell calls the window, or Hermes. */
@Composable
private fun terminalTabName(tab: TerminalTab): String {
    val st by tab.session.state.collectAsStateWithLifecycle()
    return when (tab.kind) {
        TerminalTabKind.Tmux -> tab.tmux ?: stringResource(Res.string.port3term_new_tmux)
        TerminalTabKind.Shell -> st.title?.takeIf { it.isNotBlank() } ?: st.shell ?: stringResource(Res.string.port3term_tab_shell)
        TerminalTabKind.Tui -> stringResource(Res.string.port3term_tab_tui)
    }
}

/** How a terminal stands, in a word or two for its row, or why it ended. */
private fun terminalPhaseText(st: TerminalSessionState): StringResource = when (st.phase) {
    TerminalSessionState.Phase.Idle, TerminalSessionState.Phase.Connecting -> Res.string.port3term_connecting
    TerminalSessionState.Phase.Open -> Res.string.moon_workspace_terminal_open
    TerminalSessionState.Phase.Reconnecting -> Res.string.port3term_reconnecting
    TerminalSessionState.Phase.Ended -> terminalProblemText(st.problem ?: TerminalProblem.Closed)
}

/** Connecting, reconnecting, or why it ended, with Open again as the page's lit key. Nothing while it's open. */
@Composable
private fun TerminalStatusLine(st: TerminalSessionState, onReopen: () -> Unit) {
    if (st.phase == TerminalSessionState.Phase.Idle || st.phase == TerminalSessionState.Phase.Open) return
    val ended = st.phase == TerminalSessionState.Phase.Ended
    val broken = ended && st.problem != TerminalProblem.Exited && st.problem != TerminalProblem.Closed
    Row(
        Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhaseMark(if (broken) 1f else if (ended) 0f else 0.5f, tone = if (broken) PhaseTone.NeedsYou else if (ended) PhaseTone.Quiet else PhaseTone.Working)
        Text(stringResource(terminalPhaseText(st)), style = Theme[typography][bodySmall], color = Theme[colors][if (broken) text else textSecondary], modifier = Modifier.weight(1f))
        if (ended) Button(stringResource(Res.string.port3term_reconnect), onClick = onReopen, size = ButtonSize.Small)
    }
}

internal fun terminalProblemText(problem: TerminalProblem): StringResource = when (problem) {
    TerminalProblem.NotSupported -> Res.string.port3term_problem_not_supported
    TerminalProblem.SignIn -> Res.string.port3term_problem_sign_in
    TerminalProblem.Forbidden -> Res.string.port3term_problem_forbidden
    TerminalProblem.Unreachable -> Res.string.port3term_problem_unreachable
    TerminalProblem.Disabled -> Res.string.port3term_problem_disabled
    TerminalProblem.Exited -> Res.string.port3term_problem_exited
    TerminalProblem.Expired -> Res.string.port3term_problem_expired
    TerminalProblem.Capacity -> Res.string.port3term_problem_capacity
    TerminalProblem.Failed -> Res.string.port3term_problem_failed
    TerminalProblem.TakenOver -> Res.string.port3term_problem_taken_over
    TerminalProblem.Closed -> Res.string.port3term_problem_closed
}

/** Send to chat (a code block in a chat's composer), Copy, Select all, and clearing the selection. */
@Composable
internal fun TerminalSelectionBar(onCopy: () -> Unit, onSendToChat: () -> Unit, onSelectAll: () -> Unit, onClear: () -> Unit) {
    // Not in a horizontal scroll: a Button's label takes the width left to it, which a scroll leaves unbounded.
    Row(
        Modifier.fillMaxWidth().padding(start = PageCardSide, end = 4.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(stringResource(Res.string.port3term_send_to_chat), onClick = onSendToChat, size = ButtonSize.Small, leadingIcon = Glyphs.SendHorizontal, modifier = Modifier.weight(1f, fill = false))
        Button(stringResource(Res.string.port3term_copy), onClick = onCopy, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Glyphs.Copy, modifier = Modifier.weight(1f, fill = false))
        IconButton(Glyphs.TextSelect, contentDescription = stringResource(Res.string.port3term_select_all), onClick = onSelectAll)
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.port3term_clear_selection), onClick = onClear)
    }
}

/**
 * The phone's touch keys (hermes-agent-mobile's extra-keys row, MIT) in one quiet row over the keyboard: Esc, Tab, sticky
 * Ctrl and Alt that light up and change the next key, the arrows, and the characters a phone keyboard hides; Paste; the
 * TUI's slash commands; the keyboard. Tapping them never takes the keyboard's focus.
 */
@Composable
internal fun TerminalKeyRow(
    view: TerminalViewState,
    session: TerminalSession,
    tui: Boolean,
    onCommands: () -> Unit,
    onPaste: () -> Unit,
    onKeyboard: () -> Unit,
) {
    fun sendKey(key: TerminalKey) {
        session.send(TerminalKeys.sequence(key, view.modifiers, session.emulator.appCursorKeys))
        view.clearSticky()
        view.scrollBack = 0
    }
    fun sendChar(c: String) {
        session.send(TerminalKeys.applyModifiers(c, view.modifiers))
        view.clearSticky()
        view.scrollBack = 0
    }
    Row(
        Modifier.fillMaxWidth().sidewaysScroll().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TouchKey(stringResource(Res.string.port3term_key_esc)) { sendKey(TerminalKey.Escape) }
        TouchKey(stringResource(Res.string.port3term_key_tab)) { sendKey(TerminalKey.Tab) }
        TouchKey(stringResource(Res.string.port3term_key_ctrl), on = view.ctrl) { view.ctrl = !view.ctrl }
        TouchKey(stringResource(Res.string.port3term_key_alt), on = view.alt) { view.alt = !view.alt }
        TouchKey(icon = Glyphs.ArrowLeft, description = "←") { sendKey(TerminalKey.Left) }
        TouchKey(icon = Glyphs.ArrowUp, description = "↑") { sendKey(TerminalKey.Up) }
        TouchKey(icon = Glyphs.ArrowDown, description = "↓") { sendKey(TerminalKey.Down) }
        TouchKey(icon = Glyphs.ArrowRight, description = "→") { sendKey(TerminalKey.Right) }
        listOf("/", "-", "|", "~", "_").forEach { c -> TouchKey(c) { sendChar(c) } }
        TouchKey("Home") { sendKey(TerminalKey.Home) }
        TouchKey("End") { sendKey(TerminalKey.End) }
        TouchKey("PgUp") { sendKey(TerminalKey.PageUp) }
        TouchKey("PgDn") { sendKey(TerminalKey.PageDown) }
        TouchKey(icon = Glyphs.ClipboardPaste, description = stringResource(Res.string.port3term_paste), onTap = onPaste)
        if (tui) TouchKey(icon = Glyphs.Slash, description = stringResource(Res.string.port3term_commands), onTap = onCommands)
        TouchKey(icon = Glyphs.Keyboard, description = stringResource(Res.string.port3term_keyboard), onTap = onKeyboard)
    }
}

/** One key of the row: its letters or its arrow on the page's own ground. A sticky one ([on] or off, null for the others) is lit while it holds. */
@Composable
private fun TouchKey(
    keyText: String? = null,
    icon: ImageVector? = null,
    description: String? = null,
    on: Boolean? = null,
    onTap: () -> Unit,
) {
    val ink = Theme[colors][if (on == true) onAccent else textSecondary]
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 44.dp)
            .semantics {
                role = Role.Button
                if (on != null) toggleableState = ToggleableState(on)
                (description ?: keyText)?.let { contentDescription = it }
                onClick { onTap(); true }
            }
            .pointerInput(onTap) { detectTapGestures { onTap() } }
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .background(if (on == true) Theme[colors][accent] else Color.Transparent)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) UnstyledIcon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(19.dp))
        else Text(keyText.orEmpty(), style = Theme[typography][code], color = ink, singleLine = true)
    }
}

/**
 * The gateway's tmux sessions: open one as a tab (made if new), rename it, or end it (asked first). Read through a
 * throwaway host shell each time the sheet opens.
 */
@Composable
private fun TmuxSheet(visible: Boolean, workspace: TerminalWorkspace, onDismiss: () -> Unit, onOpen: (String) -> Unit) {
    var loading by remember { mutableStateOf(false) }
    var sessions by remember { mutableStateOf<List<TmuxSession>?>(null) }
    var failure by remember { mutableStateOf<Throwable?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var ending by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun load() {
        loading = true
        failure = null
        scope.launch {
            workspace.listTmux().onSuccess { sessions = it }.onFailure { failure = it }
            loading = false
        }
    }
    LaunchedEffect(visible) { if (visible) load() }
    LunaChatSheet(visible = visible, onDismiss = onDismiss) {
        LunaSheetTitle(
            stringResource(Res.string.port3term_new_tmux), stringResource(Res.string.port3term_new_tmux_detail),
            trailing = { IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.port3term_refresh), onClick = { load() }, enabled = !loading) },
        )
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            failure?.let { TmuxFailureLine(it) }
            when {
                loading && sessions == null -> LunaSheetSkeleton(rows = 3)
                sessions?.isEmpty() == true -> LunaSheetEmpty(Glyphs.Layers, stringResource(Res.string.port3term_tmux_empty))
            }
            LunaSheetCard {
                sessions.orEmpty().forEach { s ->
                    LunaSheetRow(
                        s.name,
                        subtitle = listOfNotNull(
                            pluralStringResource(Res.plurals.moon_workspace_tmux_windows, s.windows, s.windows),
                            s.attached.takeIf { it > 0 }?.let { stringResource(Res.string.moon_workspace_tmux_attached, it) },
                        ).joinToString(", "),
                        icon = Glyphs.Layers,
                        onClick = { onOpen(s.name) },
                        trailing = {
                            IconButton(Glyphs.Pencil, contentDescription = stringResource(Res.string.port3term_tmux_rename), onClick = { renaming = s.name }, enabled = !busy)
                            IconButton(Glyphs.Trash2, contentDescription = stringResource(Res.string.port3term_tmux_end), onClick = { ending = s.name }, enabled = !busy)
                        },
                    )
                }
            }
        }
        Button(
            stringResource(Res.string.port3term_tmux_new),
            onClick = { onOpen(workspace.newTmuxName(sessions.orEmpty().map { it.name })) },
            modifier = Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 14.dp), size = ButtonSize.Large, leadingIcon = Glyphs.Plus,
        )
    }
    // Renaming: the new name must be one tmux keeps as typed.
    val nameField = rememberTextFieldState()
    LaunchedEffect(renaming) { renaming?.let { nameField.setTextAndPlaceCursorAtEnd(it) } }
    val typed = nameField.text.toString()
    val clean = Tmux.cleanName(typed)
    Dialog(
        visible = renaming != null,
        onDismissRequest = { renaming = null },
        title = stringResource(Res.string.port3term_tmux_rename),
        actions = {
            Button(stringResource(Res.string.port3term_cancel), onClick = { renaming = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(
                stringResource(Res.string.port3term_tmux_rename),
                enabled = clean != null && clean != renaming && !busy,
                onClick = {
                    val from = renaming ?: return@Button
                    val to = clean ?: return@Button
                    busy = true
                    scope.launch {
                        workspace.renameTmux(from, to).onFailure { failure = it }
                        busy = false
                        renaming = null
                        load()
                    }
                },
                size = ButtonSize.Small,
            )
        },
    ) {
        TextField(
            nameField,
            label = stringResource(Res.string.port3term_tmux_name),
            supportingText = stringResource(Res.string.port3term_tmux_name_rule),
            error = if (typed.isNotEmpty() && clean == null) stringResource(Res.string.port3term_tmux_name_rule) else null,
            autofocus = true,
        )
    }
    // Ending a session stops what runs in it: asked first.
    Dialog(
        visible = ending != null,
        onDismissRequest = { ending = null },
        title = stringResource(Res.string.port3term_tmux_end_title, ending.orEmpty()),
        message = stringResource(Res.string.port3term_tmux_end_message),
        actions = {
            Button(stringResource(Res.string.port3term_cancel), onClick = { ending = null }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(
                stringResource(Res.string.port3term_tmux_end),
                enabled = !busy,
                onClick = {
                    val name = ending ?: return@Button
                    busy = true
                    scope.launch {
                        workspace.killTmux(name).onFailure { failure = it }
                        busy = false
                        ending = null
                        load()
                    }
                },
                variant = ButtonVariant.Danger,
                size = ButtonSize.Small,
            )
        },
    )
}

@Composable
private fun TmuxFailureLine(failure: Throwable) {
    val problem = (failure as? TmuxFailure)?.problem
    val detail = (failure as? TmuxFailure)?.detail
    val words = when {
        problem != null -> stringResource(terminalProblemText(problem))
        detail != null -> stringResource(Res.string.port3term_tmux_failed, detail)
        else -> stringResource(Res.string.port3term_tmux_timeout)
    }
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite })
}

/** Whether the chat's terminal page is open over the chat, and on which chat. */
class TerminalPanel {
    var open by mutableStateOf(false)
    var resume by mutableStateOf<String?>(null)
}

@Composable
fun rememberTerminalPanel(): TerminalPanel = remember { TerminalPanel() }

/** The chat menu's row: Open in terminal, the Hermes TUI on this chat. [dismiss] closes the menu first. */
@Composable
fun ChatTerminalMenuAction(panel: TerminalPanel, sessionId: String?, dismiss: () -> Unit) {
    if (terminalWorkspace() == null) return
    SheetAction(stringResource(Res.string.port3term_menu), Glyphs.SquareTerminal, {
        dismiss()
        panel.resume = sessionId
        panel.open = true
    })
}

/**
 * The terminal over the chat (from the chat menu), and what the app does for the terminal wherever it shows: a
 * selection sent to a chat closes the pages over the chat ([onSentToChat]) so the share picker and the chat show, and
 * leaving the signed-in screens (sign-out, another gateway or profile) ends every tab.
 */
@Composable
fun TerminalOverlay(panel: TerminalPanel, gateway: GatewayUrl, profile: String?, onSentToChat: () -> Unit) {
    val workspace = remember { terminalWorkspace() } ?: return
    val changing = rememberChangingConfigurations()
    DisposableEffect(workspace, gateway, profile) {
        onDispose { if (!changing()) workspace.closeAll() }
    }
    LaunchedEffect(workspace) {
        workspace.sentToChat.collect {
            panel.open = false
            onSentToChat()
        }
    }
    if (panel.open) {
        PlatformBackHandler(enabled = true) { panel.open = false }
        TerminalPage(gateway, profile, onBack = { panel.open = false }, resume = panel.resume)
    }
}
