package dev.hermeskotlin.ui.botscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.botscreen.BOT_SCREEN_CTRL_ALT_DEL
import dev.hermeskotlin.core.botscreen.BotScreenKey
import dev.hermeskotlin.core.botscreen.BotScreenKeyEvent
import dev.hermeskotlin.core.botscreen.BotScreenModifier
import dev.hermeskotlin.core.botscreen.BotScreenProblem
import dev.hermeskotlin.core.botscreen.botScreenChord
import dev.hermeskotlin.core.botscreen.botScreenTyping
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ClipboardCopy
import dev.hermeskotlin.designsystem.icons.ClipboardPaste
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Monitor
import dev.hermeskotlin.designsystem.icons.MonitorOff
import dev.hermeskotlin.designsystem.icons.MonitorPlay
import dev.hermeskotlin.designsystem.icons.MonitorX
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.ZoomIn
import dev.hermeskotlin.designsystem.icons.ZoomOut
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.KeepScreenOn
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * A bot's screen over the app: the live picture of the bot's own desktop, who holds it, and the user's hand on it
 * (Giton22 PR #319 and PR #321, MIT). Opening it is the tap that starts watching; Take over is a second tap,
 * after which the line under the picture says you're in control, beside Hand back, until you do. Leaving hands the screen
 * back. Nothing of the screen is recorded or kept.
 */
@Composable
fun BotScreenPane(target: BotScreenTarget, onClose: () -> Unit, modifier: Modifier = Modifier, viewModel: BotScreenViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, target) { viewModel.bind(target) }
    DisposableEffect(viewModel) { onDispose { viewModel.leave() } }
    // The tap that opened the pane is the tap to watch: a running screen opens at once, a stopped one waits for Start.
    val stage = botScreenPaneStage(state)
    var watchedOnce by remember(target) { mutableStateOf(false) }
    LaunchedEffect(stage, watchedOnce) {
        if (stage == BotScreenPaneStage.Ready && !watchedOnce) {
            watchedOnce = true
            viewModel.watch()
        }
    }
    KeepScreenOn(stage == BotScreenPaneStage.Watching)
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val clipboardOn = LocalAppSettings.current.botScreen.clipboard
    BotScreenView(
        state = state,
        botName = target.label,
        onBack = onClose,
        onStart = viewModel::start,
        onWatch = viewModel::watch,
        onRefresh = viewModel::refresh,
        onTakeOver = viewModel::takeOver,
        onHandBack = viewModel::handBack,
        onViewerEvent = viewModel::viewerEvent,
        onZoom = viewModel::setZoom,
        clipboard = clipboardOn,
        onCopy = {
            viewModel.copySelection { copied -> scope.launch { clipboard.setClipEntry(plainTextClipEntry(copied)) } }
        },
        onPaste = { handle ->
            scope.launch {
                val pasted = dev.hermeskotlin.ui.terminal.terminalClipText(clipboard.getClipEntry())?.takeIf { it.isNotEmpty() }
                if (pasted != null) handle?.paste(pasted.take(BOT_SCREEN_PASTE_LIMIT))
                viewModel.pasted(pasted != null)
            }
        },
        onNoteShown = viewModel::noteShown,
        modifier = modifier,
    )
}

/** The most a Paste sends to the bot's screen (the gateway's Xvnc takes 256 KB of clipboard; PR #321 sent 64 KB). */
internal const val BOT_SCREEN_PASTE_LIMIT = 65_536

/**
 * The bot's screen as a pure view, for the app and the snapshots. The picture is the page: from side to side in its own
 * shape, with a lit edge while you hold it, and under it who is in control and the one lit key that changes it, then how
 * close you look and, in your hands, the keys and the clipboard. Without a picture, why there is none and what to do.
 * [screen] draws the picture: the app's viewer, or a made-up desktop in previews.
 */
@Composable
internal fun BotScreenView(
    state: BotScreenUiState,
    botName: String,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onWatch: () -> Unit,
    onRefresh: () -> Unit = {},
    onTakeOver: () -> Unit,
    onHandBack: () -> Unit,
    onViewerEvent: (BotScreenViewerEvent) -> Unit = {},
    onZoom: (Float) -> Unit = {},
    clipboard: Boolean = false,
    onCopy: () -> Unit = {},
    onPaste: (BotScreenViewerHandle?) -> Unit = {},
    onNoteShown: () -> Unit = {},
    modifier: Modifier = Modifier,
    screen: @Composable (onHandle: (BotScreenViewerHandle) -> Unit, area: Modifier) -> Unit = { onHandle, area ->
        BotScreenViewer(state.streamUrl.orEmpty(), viewOnly = !state.holding, onHandle = onHandle, onEvent = onViewerEvent, modifier = area)
    },
) {
    val stage = botScreenPaneStage(state)
    var handle by remember { mutableStateOf<BotScreenViewerHandle?>(null) }
    // The page carries out the zoom and the lease; it is told again once the screen shows, in case it wasn't up yet.
    LaunchedEffect(handle, state.zoom) { handle?.setZoom(state.zoom) }
    LaunchedEffect(handle, state.holding, state.stage) { handle?.viewOnly(!state.holding) }
    val held = remember { mutableStateListOf<BotScreenModifier>() }
    LaunchedEffect(state.holding) { if (!state.holding) held.clear() }
    fun send(events: List<BotScreenKeyEvent>) {
        val h = handle ?: return
        if (!state.holding) return
        events.forEach { h.key(it.keysym, it.down) }
    }
    fun press(keysym: Int) {
        send(botScreenChord(keysym, held.toList()))
        held.clear()
    }
    BoxWithConstraints(modifier.fillMaxSize().skyBackground().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val compact = maxHeight < 420.dp || maxWidth < 360.dp
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .padding(bottom = 12.dp)
                // On a keyboard, the keys with no character go to the bot's screen while the user holds it.
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || !state.holding) return@onPreviewKeyEvent false
                    val key = botScreenKeyFor(event.key) ?: return@onPreviewKeyEvent false
                    val mods = buildList {
                        if (event.isCtrlPressed) add(BotScreenModifier.Ctrl)
                        if (event.isAltPressed) add(BotScreenModifier.Alt)
                    }
                    send(botScreenChord(key.keysym, mods))
                    true
                },
        ) {
            LunaPageHead(stringResource(Res.string.botscreen_title, botName), onBack, subtitle = if (compact) null else botScreenPlace(state), large = false) {
                IconButton(Glyphs.RefreshCw, stringResource(Res.string.botscreen_check_again), onClick = onRefresh)
            }
            val aspect = state.status?.geometry?.let(::botScreenAspect)?.takeIf { state.streamUrl != null }
            // The page takes the screen's own shape, with what goes with it right under it, so a portrait phone shows no
            // tall box around a short picture; any spare room is at the foot.
            Box(Modifier.weight(1f, fill = aspect == null).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                if (state.streamUrl == null) {
                    BotScreenStageContent(stage, state, botName, onStart, onWatch, onRefresh)
                } else Box(
                    (if (aspect != null) Modifier.aspectRatio(aspect) else Modifier.fillMaxSize())
                        // The edge is always kept: in your hands it lights up, and the picture doesn't move.
                        .background(if (state.holding) Theme[colors][accent] else Color.Transparent)
                        .padding(2.dp)
                        // The viewer page is transparent: around the picture, and before it paints, the theme's own ground.
                        .background(Theme[colors][well]),
                ) {
                    screen({ handle = it }, Modifier.fillMaxSize())
                    when (stage) {
                        BotScreenPaneStage.Watching -> Unit
                        BotScreenPaneStage.Looking, BotScreenPaneStage.Opening -> Skeleton(Modifier.matchParentSize(), RectangleShape)
                        else -> Box(Modifier.matchParentSize().background(Theme[colors][background])) { BotScreenStageContent(stage, state, botName, onStart, onWatch, onRefresh) }
                    }
                }
            }
            state.problem?.takeIf { stage == BotScreenPaneStage.Watching || stage == BotScreenPaneStage.Ready }?.let {
                BotScreenLine(botScreenProblemText(it), wrong = true)
            }
            // A dropped link leaves the screen in your hands: then it can still be handed back.
            if (stage == BotScreenPaneStage.Watching || stage == BotScreenPaneStage.Opening || state.holding) {
                BotScreenControl(state, compact, onTakeOver, onHandBack, watching = stage == BotScreenPaneStage.Watching)
            }
            if (stage == BotScreenPaneStage.Watching) {
                if (state.holding) {
                    BotScreenKeyBar(
                        held = held,
                        compact = compact,
                        onKey = { press(it) },
                        onToggle = { mod -> if (mod in held) held.remove(mod) else held.add(mod) },
                        onCtrlAltDel = { send(BOT_SCREEN_CTRL_ALT_DEL); held.clear() },
                    )
                    if (!compact) BotScreenTypeField { typed -> send(botScreenTyping(typed, held.toList())); held.clear() }
                    if (clipboard) BotScreenClipRow(state, onCopy = onCopy, onPaste = { onPaste(handle) })
                }
                // On the cover screen the picture needs the room; a pinch still zooms it there.
                if (!compact) BotScreenZoomRow(state.zoom, onZoom)
            }
            state.note?.let { note ->
                BotScreenLine(botScreenNoteText(note), wrong = false)
                LaunchedEffect(note) {
                    delay(BOT_SCREEN_NOTE_MS)
                    onNoteShown()
                }
            }
        }
    }
}

private const val BOT_SCREEN_NOTE_MS = 3_000L

/** Where the screen runs and how large it is, under the title. */
@Composable
private fun botScreenPlace(state: BotScreenUiState): String? {
    val status = state.status ?: return null
    if (!status.running || status.geometry.isBlank()) return null
    return stringResource(if (status.inSandbox) Res.string.moon_workspace_screen_in_sandbox else Res.string.moon_workspace_screen_on_gateway, status.geometry)
}

/** Who holds the screen and what your taps do to it, beside the key that changes it: Take over (a second tap) or Hand back. */
@Composable
private fun BotScreenControl(state: BotScreenUiState, compact: Boolean, onTakeOver: () -> Unit, onHandBack: () -> Unit, watching: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = PageGutter, end = PageGutter, top = 10.dp, bottom = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(botScreenHolder(state), style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!compact) {
                Text(
                    stringResource(if (state.holding) Res.string.botscreen_in_control_detail else Res.string.botscreen_watching_detail),
                    style = Theme[typography][bodySmall], color = Theme[colors][textTertiary],
                )
            }
        }
        Button(
            stringResource(if (state.holding) Res.string.botscreen_hand_back else Res.string.botscreen_take_over),
            onClick = if (state.holding) onHandBack else onTakeOver,
            // Where the picture is gone, opening it again is the page's lit key.
            variant = if (watching) ButtonVariant.Primary else ButtonVariant.Secondary,
            size = if (compact) ButtonSize.Small else ButtonSize.Medium,
            enabled = watching || state.holding, loading = state.busy,
        )
    }
}

@Composable
private fun botScreenHolder(state: BotScreenUiState): String = when {
    state.holding -> stringResource(Res.string.botscreen_you_in_control)
    state.lease?.heldByHuman == true -> stringResource(Res.string.botscreen_someone_in_control)
    else -> stringResource(Res.string.botscreen_bot_in_control, state.target?.label ?: "Hermes")
}

/** A sentence under the picture, read aloud when it comes: what went [wrong], or a Copy or Paste that just finished. */
@Composable
private fun BotScreenLine(words: String, wrong: Boolean) {
    CopyableOnDesktop {
        Text(
            words,
            style = Theme[typography][bodySmall],
            color = Theme[colors][if (wrong) danger else textSecondary],
            modifier = Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun botScreenNoteText(note: BotScreenClipNote): String = stringResource(
    when (note) {
        BotScreenClipNote.Copied -> Res.string.botscreen_note_copied
        BotScreenClipNote.Pasted -> Res.string.botscreen_note_pasted
        BotScreenClipNote.NothingSelected -> Res.string.botscreen_note_nothing_selected
        BotScreenClipNote.CopyFailed -> Res.string.botscreen_note_copy_failed
        BotScreenClipNote.ClipboardEmpty -> Res.string.botscreen_note_clipboard_empty
    },
)

/** The words for a problem: the app's own, or the gateway's when it gave any. */
@Composable
internal fun botScreenProblemText(problem: BotScreenProblem): String = when (problem.kind) {
    BotScreenProblem.Kind.Unreachable -> stringResource(Res.string.botscreen_problem_unreachable)
    BotScreenProblem.Kind.Gateway -> problem.detail?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.botscreen_problem_gateway)
    BotScreenProblem.Kind.NoScreen -> stringResource(Res.string.botscreen_unsupported_title)
    BotScreenProblem.Kind.ViewerFailed -> stringResource(
        when (problem.detail) {
            "too-old" -> Res.string.botscreen_viewer_too_old
            "refused" -> Res.string.botscreen_viewer_refused
            "closed" -> Res.string.botscreen_viewer_dropped
            "no-browser", "no-page" -> Res.string.botscreen_viewer_no_browser
            else -> Res.string.botscreen_viewer_failed
        },
    )
    BotScreenProblem.Kind.Closed -> stringResource(Res.string.botscreen_viewer_closed)
    BotScreenProblem.Kind.NotOpen -> stringResource(Res.string.botscreen_problem_not_open)
    BotScreenProblem.Kind.Refused -> stringResource(Res.string.botscreen_problem_refused)
}

/** The page where there's no picture yet: its shape on the way, or why not and what to do. */
@Composable
private fun BotScreenStageContent(stage: BotScreenPaneStage, state: BotScreenUiState, botName: String, onStart: () -> Unit, onWatch: () -> Unit, onRefresh: () -> Unit) {
    when (stage) {
        BotScreenPaneStage.Watching -> Unit
        BotScreenPaneStage.Looking, BotScreenPaneStage.Opening -> Skeleton(Modifier.aspectRatio(BOT_SCREEN_USUAL_SHAPE), RectangleShape)
        BotScreenPaneStage.Unsupported -> EmptyState(
            Glyphs.MonitorX,
            stringResource(Res.string.botscreen_unsupported_title),
            stringResource(Res.string.botscreen_unsupported_body),
        )
        BotScreenPaneStage.HostUnsupported -> EmptyState(
            Glyphs.MonitorX,
            stringResource(Res.string.botscreen_host_title),
            stringResource(Res.string.botscreen_host_body),
        )
        BotScreenPaneStage.NotInstalled -> BotScreenNotInstalled(state, onRefresh)
        BotScreenPaneStage.Blocked -> EmptyState(
            Glyphs.TriangleAlert,
            stringResource(Res.string.botscreen_blocked_title),
            state.status?.blocker ?: "",
            error = true,
            action = { Button(stringResource(Res.string.botscreen_check_again), onClick = onRefresh, leadingIcon = Glyphs.RefreshCw) },
        )
        BotScreenPaneStage.Stopped -> EmptyState(
            Glyphs.MonitorOff,
            stringResource(Res.string.botscreen_stopped_title),
            stringResource(Res.string.botscreen_stopped_body, botName),
            action = { Button(stringResource(Res.string.botscreen_start), onClick = onStart, leadingIcon = Glyphs.MonitorPlay) },
        )
        BotScreenPaneStage.Ready -> EmptyState(
            Glyphs.Monitor,
            stringResource(Res.string.botscreen_ready_title, botName),
            stringResource(Res.string.botscreen_ready_body),
            action = { Button(stringResource(Res.string.botscreen_watch), onClick = onWatch, leadingIcon = Glyphs.Eye) },
        )
        BotScreenPaneStage.Failed -> EmptyState(
            Glyphs.MonitorOff,
            stringResource(Res.string.botscreen_failed_title),
            state.problem?.let { botScreenProblemText(it) } ?: stringResource(Res.string.botscreen_viewer_failed),
            error = true,
            action = { Button(stringResource(Res.string.botscreen_open_again), onClick = onWatch, leadingIcon = Glyphs.MonitorPlay) },
        )
    }
}

/** The shape a bot's screen has unless the gateway says otherwise. */
private const val BOT_SCREEN_USUAL_SHAPE = 1.6f

/** Not installed on the gateway host: the exact command to run there. Copying it is what comes first, then checking again. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotScreenNotInstalled(state: BotScreenUiState, onRefresh: () -> Unit) {
    val status = state.status
    val command = status?.installCommand
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    EmptyState(
        Glyphs.Monitor,
        stringResource(Res.string.botscreen_not_installed_title),
        if (status?.inSandbox == true) stringResource(Res.string.botscreen_not_installed_sandbox) else stringResource(Res.string.botscreen_not_installed_body),
        action = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (command != null) {
                    CopyableOnDesktop {
                        Text(
                            command,
                            style = Theme[typography][code],
                            color = Theme[colors][text],
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well]).padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                } else if (status != null && status.missing.isNotEmpty()) {
                    Text(stringResource(Res.string.botscreen_missing, status.missing.joinToString(", ")), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (command != null) {
                        Button(
                            stringResource(if (copied) Res.string.botscreen_copied else Res.string.botscreen_copy_command),
                            onClick = { scope.launch { clipboard.setClipEntry(plainTextClipEntry(command)); copied = true } },
                            variant = if (copied) ButtonVariant.Secondary else ButtonVariant.Primary,
                        )
                    }
                    Button(
                        stringResource(Res.string.botscreen_check_again), onClick = onRefresh, leadingIcon = Glyphs.RefreshCw,
                        variant = if (command != null && !copied) ButtonVariant.Secondary else ButtonVariant.Primary,
                    )
                }
            }
        },
    )
}

/** How close the screen is looked at, and the keys that change it (a desktop has no pinch). */
@Composable
private fun BotScreenZoomRow(zoom: Float, onZoom: (Float) -> Unit) {
    // A key's glyph, inside its larger target, stands on the page's margin.
    Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter - 13.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Glyphs.ZoomOut, stringResource(Res.string.botscreen_zoom_out), onClick = { onZoom(botScreenZoomOut(zoom)) }, enabled = zoom > 1f)
        Text(
            "${(zoom * 100).roundToInt()}%", style = Theme[typography][caption], color = Theme[colors][textSecondary],
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 44.dp),
        )
        IconButton(Glyphs.ZoomIn, stringResource(Res.string.botscreen_zoom_in), onClick = { onZoom(botScreenZoomIn(zoom)) }, enabled = zoom < BOT_SCREEN_ZOOM_STEPS.last())
    }
}

/** A field whose typing goes to the bot's screen as keys: a key, not a message, so it empties as it sends. */
@Composable
private fun BotScreenTypeField(onTyped: (String) -> Unit) {
    val field = remember { TextFieldState() }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { typed ->
            if (typed.isNotEmpty()) {
                onTyped(typed)
                field.clearText()
            }
        }
    }
    TextField(
        state = field,
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 6.dp),
        placeholder = stringResource(Res.string.botscreen_type_here),
        autofocus = false,
    )
}

/** Copy and Paste with this device's clipboard, when Settings allows it (off by default). */
@Composable
private fun BotScreenClipRow(state: BotScreenUiState, onCopy: () -> Unit, onPaste: () -> Unit) {
    // Two halves of the row, so it reads as a pair; without Copy, the half says what it needs.
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(stringResource(Res.string.botscreen_paste), onClick = onPaste, modifier = Modifier.weight(1f), variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Glyphs.ClipboardPaste)
        when (state.copy) {
            BotScreenCopySupport.Available ->
                Button(stringResource(Res.string.botscreen_copy), onClick = onCopy, modifier = Modifier.weight(1f), variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Glyphs.ClipboardCopy)
            BotScreenCopySupport.MissingPlugin ->
                Text(stringResource(Res.string.botscreen_copy_needs_plugin), style = Theme[typography][caption], color = Theme[colors][textTertiary], modifier = Modifier.weight(1f))
            BotScreenCopySupport.Checking -> Box(Modifier.weight(1f))
        }
    }
}

/** The named key a keyboard key means, or null for a key that is only a character (the field types those). */
internal fun botScreenKeyFor(key: Key): BotScreenKey? = when (key) {
    Key.Escape -> BotScreenKey.Escape
    Key.Enter, Key.NumPadEnter -> BotScreenKey.Enter
    Key.Backspace -> BotScreenKey.Backspace
    Key.Tab -> BotScreenKey.Tab
    Key.DirectionLeft -> BotScreenKey.Left
    Key.DirectionRight -> BotScreenKey.Right
    Key.DirectionUp -> BotScreenKey.Up
    Key.DirectionDown -> BotScreenKey.Down
    Key.MoveHome -> BotScreenKey.Home
    Key.MoveEnd -> BotScreenKey.End
    Key.PageUp -> BotScreenKey.PageUp
    Key.PageDown -> BotScreenKey.PageDown
    Key.Delete -> BotScreenKey.Delete
    Key.Insert -> BotScreenKey.Insert
    Key.F1 -> BotScreenKey.F1
    Key.F2 -> BotScreenKey.F2
    Key.F3 -> BotScreenKey.F3
    Key.F4 -> BotScreenKey.F4
    Key.F5 -> BotScreenKey.F5
    Key.F6 -> BotScreenKey.F6
    Key.F7 -> BotScreenKey.F7
    Key.F8 -> BotScreenKey.F8
    Key.F9 -> BotScreenKey.F9
    Key.F10 -> BotScreenKey.F10
    Key.F11 -> BotScreenKey.F11
    Key.F12 -> BotScreenKey.F12
    else -> null
}

/** The width over the height of a screen of [geometry] (`1440x900`), or null when it doesn't say. */
internal fun botScreenAspect(geometry: String): Float? {
    val parts = geometry.trim().lowercase().split('x')
    if (parts.size != 2) return null
    val w = parts[0].toIntOrNull() ?: return null
    val h = parts[1].toIntOrNull() ?: return null
    if (w <= 0 || h <= 0) return null
    return (w.toFloat() / h).takeIf { it in 0.25f..4f }
}
