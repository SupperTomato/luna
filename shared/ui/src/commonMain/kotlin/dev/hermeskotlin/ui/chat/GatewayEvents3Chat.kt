package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.HardDrive
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.KeyRound
import dev.hermeskotlin.designsystem.icons.Layers
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.GevHostApi
import dev.hermeskotlin.core.admin.GevHostPressure
import dev.hermeskotlin.core.admin.GevPressureTrigger
import dev.hermeskotlin.core.chat.*
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.settings.GatewayEventsSettings
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.admin.ProvidersPage
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.magpie.liveClockTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaMirrored
import dev.hermeskotlin.ui.terminal.TerminalWorkspace
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform
import kotlin.time.Clock

/**
 * Gateway and turn status in the open chat (round 3, gateway-events), above the composer: the stalled-turn notice with
 * its Stop, a turn a restart or a drop stopped partway, a broken provider key, the gateway's computer short of memory or
 * disk, a reclaimed session, the agent's background processes as they print, its terminal read and a usage limit to ask
 * again after. Quiet: shown here only, never as a notification. Nothing without the app's chat host (a preview).
 *
 * However many there are, they stand on one pane, what waits for the user first: in a short window the pane scrolls
 * rather than press the composer out of it.
 *
 * [onStop] is this chat's own Stop (the reply only, as the task card's), not an app-wide stop.
 */
@Composable
internal fun GevChatBanners(onStop: () -> Unit, connected: Boolean) {
    val sources = remember {
        runCatching {
            val koin = KoinPlatform.getKoinOrNull()
            GevSources(koin?.getOrNull<ChatHost>(), koin?.getOrNull<SettingsStore>(), koin?.getOrNull<GevHostApi>(), koin?.getOrNull<TerminalWorkspace>())
        }.getOrNull()
    }
    val host = sources?.host ?: return
    val session by host.session.collectAsState()
    val chat = session ?: return
    val state by chat.state.collectAsState()
    val stored = sources.settings?.settings?.collectAsState()?.value
    val settings = stored?.gatewayEvents ?: GatewayEventsSettings()
    DockPane(Modifier.goneWhileEmpty()) {
        Column(Modifier.fillMaxWidth().heightIn(max = noticesHeight()).verticalScrollWithBar()) {
            state.gev.terminalReads.firstOrNull()?.let { read -> key(read.id) { GevTerminalReadCard(chat, read, connected, sources.terminals) } }
            GevInterruptedCard(chat, state, connected)
            GevStallNotice(state, settings.stallSeconds, connected, onStop)
            GevLimitCard(chat, state, settings.askAgainOnLimit)
            GevCredentialBanner(chat, state)
            GevResumeLine(chat, state)
            if (settings.hostPressureBanner) sources.hostApi?.let { GevPressureBanner(chat, it) }
            GevMoaReferences(state)
            if (settings.processOutputCards) GevProcessCards(chat, state)
        }
    }
}

private class GevSources(val host: ChatHost?, val settings: SettingsStore?, val hostApi: GevHostApi?, val terminals: TerminalWorkspace?)

/**
 * Neither drawn nor given room while the pane holds nothing. Each notice decides for itself whether it stands, so only
 * the pane's height tells: empty, it is no more than its own margin.
 */
private fun Modifier.goneWhileEmpty(): Modifier = layout { measurable, constraints ->
    val pane = measurable.measure(constraints)
    if (pane.height <= DockGap.roundToPx()) layout(0, 0) {} else layout(pane.width, pane.height) { pane.place(0, 0) }
}

/** How tall the notices may stand together: two fifths of the window, which leaves the chat and the composer the rest. */
@Composable
private fun noticesHeight(): Dp {
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    // 0 is a window that hasn't been measured.
    return if (window <= 0.dp) MOST_NOTICES else (window * 0.4f).coerceAtMost(MOST_NOTICES)
}

private val MOST_NOTICES = 360.dp

/** Dismissals that hold app-wide until the gateway reports something else. */
internal object GevDismissed {
    val credential = MutableStateFlow<String?>(null)
    val pressure = MutableStateFlow<String?>(null)
}

private fun gevNow(): Long = Clock.System.now().toEpochMilliseconds()

/** The mixture-of-agents call in the working line: "Reference models 2 of 3", then "Aggregating · model". */
internal fun gevMoaStep(state: ChatState): LiveStep? {
    if (!state.running) return null
    val moa = state.gev.moa ?: return null
    if (moa.aggregating) {
        return LiveStep(Words.Of(Res.string.gev_moa_aggregating), moa.aggregator?.takeIf { it.isNotBlank() })
    }
    val done = moa.refsDone ?: return LiveStep(Words.Of(Res.string.gev_moa_started), moa.label?.takeIf { it.isNotBlank() })
    val total = moa.refsTotal ?: done
    return LiveStep(Words.Of(Res.string.gev_moa_refs, listOf(done, total)), moa.label?.takeIf { it.isNotBlank() })
}

/** A notice on a pane of its own, for one that stands apart from [GevChatBanners]: an [icon] in [tint], words, then [actions] or a ×. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GevBanner(
    message: String,
    icon: ImageVector,
    tint: Color,
    detail: String? = null,
    onDismiss: (() -> Unit)? = null,
    live: Boolean = false,
    actions: (@Composable FlowRowScope.() -> Unit)? = null,
) {
    DockPane { GevNotice({ NoticeGlyph(icon, tint) }, message, detail, onDismiss = onDismiss, live = live, actions = actions) }
}

/**
 * One notice: what happened, a quiet [detail] and what went wrong with it since ([problem]), then what stands [below]
 * and its keys, all on one edge after the [mark]. The mark is a copper moon where the user is waited for, a half one for
 * what is under way, and a glyph for what is only so. [live] has a screen reader say it as it changes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GevNotice(
    mark: @Composable () -> Unit,
    message: String,
    detail: String? = null,
    problem: String? = null,
    onDismiss: (() -> Unit)? = null,
    live: Boolean = false,
    below: (@Composable ColumnScope.() -> Unit)? = null,
    actions: (@Composable FlowRowScope.() -> Unit)? = null,
) {
    Column(if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier) {
        NoticeHead(mark, onDismiss) {
            NoticeTitle(message)
            detail?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
            problem?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
        }
        if (below != null || actions != null) NoticeBody {
            below?.invoke(this)
            if (actions != null) {
                // Wraps rather than scrolls: a design-system Button in a scrolling row shrinks to one letter.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = actions,
                )
            }
        }
    }
}

/** A notice whose words open and fold what it holds. Folded, a [glimpse] of what was printed last stands under them. */
@Composable
private fun FoldedNotice(
    mark: @Composable () -> Unit,
    message: String,
    glimpse: String? = null,
    onDismiss: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val said = stringResource(if (open) Res.string.chat_expanded else Res.string.chat_collapsed)
    val fold = Modifier
        .handCursor()
        .clickable(onClickLabel = stringResource(if (open) Res.string.gev_hide else Res.string.gev_show), role = Role.Button) { open = !open }
        .semantics { stateDescription = said }
    Column {
        NoticeHead(mark, onDismiss, fold) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                NoticeTitle(message, Modifier.weight(1f, fill = false))
                UnstyledIcon(
                    if (open) Glyphs.ChevronDown else Glyphs.ChevronRight,
                    contentDescription = null,
                    tint = Theme[colors][textTertiary],
                    modifier = Modifier.size(12.dp).lunaMirrored(),
                )
            }
            if (!open && glimpse != null) {
                Text(glimpse, style = Theme[typography][code], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (open) NoticeBody(content)
    }
}

/** The [mark] level with the first line of the [words], and the × at the end if the notice can be put away. [modifier] is the words'. */
@Composable
private fun NoticeHead(
    mark: @Composable () -> Unit,
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    words: @Composable ColumnScope.() -> Unit,
) {
    val line = Theme[typography][bodySmall].lineHeightDp()
    // The first line stands in the middle of a key's height, level with the ×.
    val above = ((MinTouchTarget - line) / 2).coerceAtLeast(6.dp)
    Row(Modifier.fillMaxWidth()) {
        Row(
            modifier.weight(1f).heightIn(min = MinTouchTarget)
                .padding(start = PageCardSide, end = if (onDismiss == null) PageCardSide else 0.dp),
        ) {
            Box(Modifier.padding(top = above).width(WorkMark).heightIn(min = line), contentAlignment = Alignment.Center) { mark() }
            Column(
                Modifier.weight(1f).padding(start = WorkGap, top = above, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = words,
            )
        }
        if (onDismiss != null) IconButton(Glyphs.X, contentDescription = stringResource(Res.string.gev_dismiss), onClick = onDismiss)
    }
}

@Composable
private fun NoticeTitle(words: String, modifier: Modifier = Modifier) {
    Text(words, modifier = modifier, style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium), color = Theme[colors][textColor])
}

/** What stands under a notice's words, on their edge: a choice, what was printed, the keys. */
@Composable
private fun NoticeBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = PageCardSide + WorkMark + WorkGap, end = PageCardSide * 2, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun NoticeGlyph(icon: ImageVector, tint: Color = Theme[colors][textTertiary]) {
    TintedIcon(icon, tint, Modifier.size(WorkMark), TintedIconSize.Small)
}

/** Text as it was printed, its lines on the notice's own edge. With [follow] it keeps to its end as more is printed. */
@Composable
private fun NoticeWell(printed: AnnotatedString, follow: Boolean = false) {
    Text(
        printed,
        modifier = Modifier
            .workWell()
            .heightIn(max = 200.dp)
            .verticalScroll(rememberScrollState(), reverseScrolling = follow)
            .padding(horizontal = PageCardSide, vertical = 10.dp),
        style = Theme[typography][code],
        color = Theme[colors][textColor],
    )
}

/** A deferred resume loading the history on the gateway, or a reclaimed session being opened again. */
@Composable
private fun GevResumeLine(chat: ChatSession, state: ChatState) {
    val reclaim = state.gev.reclaim
    when {
        reclaim?.failed == true -> GevNotice(
            { NoticeGlyph(Glyphs.CircleAlert, Theme[colors][danger]) },
            stringResource(Res.string.gev_reclaim_failed),
            detail = gevReclaimWhy(reclaim.reason),
            onDismiss = chat::gevDismissReclaim,
        ) {
            Button(stringResource(Res.string.gev_reconnect), onClick = { chat.gevDismissReclaim(); chat.retry() }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
        }
        reclaim != null -> GevNotice({ WorkMoon(WorkState.UnderWay) }, stringResource(Res.string.gev_reclaim_resuming), detail = gevReclaimWhy(reclaim.reason), live = true)
        else -> state.gev.resumeProgress?.let { progress ->
            if (progress.failed) {
                GevNotice(
                    { NoticeGlyph(Glyphs.CircleAlert, Theme[colors][danger]) },
                    stringResource(Res.string.gev_resume_failed),
                    detail = progress.message,
                    onDismiss = chat::gevDismissResumeProgress,
                )
            } else {
                GevNotice({ WorkMoon(WorkState.UnderWay) }, stringResource(Res.string.gev_resume_loading), live = true)
            }
        }
    }
}

@Composable
private fun gevReclaimWhy(reason: String): String? = when (reason) {
    "idle_timeout" -> stringResource(Res.string.gev_reclaim_idle)
    "lru_evict" -> stringResource(Res.string.gev_reclaim_evicted)
    "ws_orphan_reap" -> stringResource(Res.string.gev_reclaim_orphan)
    else -> null
}

/** The profile's provider key failed its probe: say so before a prompt or a call is spent on it; Fix opens Providers. */
@Composable
private fun GevCredentialBanner(chat: ChatSession, state: ChatState) {
    val problem = state.gev.credentialWarning ?: return
    val dismissed by GevDismissed.credential.collectAsState()
    var fixing by remember { mutableStateOf(false) }
    if (dismissed != problem) {
        GevNotice(
            { NoticeGlyph(Glyphs.KeyRound, Theme[colors][danger]) },
            stringResource(Res.string.gev_credential_title),
            detail = problem,
            onDismiss = { GevDismissed.credential.value = problem },
        ) {
            Button(stringResource(Res.string.gev_credential_fix), onClick = { fixing = true }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
        }
    }
    BottomSheet(visible = fixing, onDismiss = { fixing = false }) {
        Box(Modifier.fillMaxWidth().heightIn(max = 720.dp)) {
            if (fixing) ProvidersPage(chat.gateway, chat.profile, onBack = { fixing = false }, onSessionExpired = { fixing = false })
        }
    }
}

/**
 * The gateway's computer short of memory or disk, or restarted out of memory (`/api/status`), read while the chat is in
 * sight: once on opening, then every few minutes. An unknown reading neither raises nor clears it.
 */
@Composable
private fun GevPressureBanner(chat: ChatSession, api: GevHostApi) {
    var pressure by remember(chat.gateway) { mutableStateOf(GevHostPressure()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(chat.gateway, chat.profile) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val read = api.status(chat.gateway, chat.profile)
                if (read is ApiResult.Success) pressure = GevHostPressure.reconcile(pressure, read.value)
                delay(GEV_PRESSURE_READ_MS)
            }
        }
    }
    val trigger = pressure.trigger ?: return
    val dismissed by GevDismissed.pressure.collectAsState()
    if (dismissed == pressure.dismissKey) return
    val critical = trigger == GevPressureTrigger.DiskCritical || trigger == GevPressureTrigger.MemoryCritical
    val message = stringResource(
        when (trigger) {
            GevPressureTrigger.DiskCritical -> Res.string.gev_pressure_disk_critical
            GevPressureTrigger.MemoryCritical -> Res.string.gev_pressure_memory_critical
            GevPressureTrigger.OomRestart -> Res.string.gev_pressure_oom
            GevPressureTrigger.DiskElevated -> Res.string.gev_pressure_disk_elevated
            GevPressureTrigger.MemoryElevated -> Res.string.gev_pressure_memory_elevated
        },
    )
    val detail = when (trigger) {
        GevPressureTrigger.DiskCritical, GevPressureTrigger.DiskElevated ->
            pressure.diskFreeMb?.let { stringResource(Res.string.gev_pressure_disk_free, gevMegabytes(it)) }
        GevPressureTrigger.MemoryCritical, GevPressureTrigger.MemoryElevated ->
            pressure.memoryAvailableMb?.let { stringResource(Res.string.gev_pressure_memory_free, gevMegabytes(it)) }
        GevPressureTrigger.OomRestart -> stringResource(Res.string.gev_pressure_oom_detail)
    }
    val icon = if (trigger == GevPressureTrigger.DiskCritical || trigger == GevPressureTrigger.DiskElevated) Glyphs.HardDrive else Glyphs.TriangleAlert
    GevNotice(
        { NoticeGlyph(icon, if (critical) Theme[colors][danger] else Theme[colors][warning]) },
        message,
        detail = detail,
        onDismiss = { GevDismissed.pressure.value = pressure.dismissKey },
    )
}

/** Megabytes as "820 MB" or "3.4 GB". */
internal fun gevMegabytes(mb: Double): String =
    if (mb < 1024) "${mb.toLong()} MB" else "${(mb / 1024 * 10).toLong() / 10.0} GB"

private const val GEV_PRESSURE_READ_MS = 5 * 60_000L

/**
 * The running turn has sent nothing for [thresholdSeconds] while no tool works and nothing waits on the person: the
 * model call may hang (the socket's heartbeat can't tell). Any event clears it; Stop ends the reply.
 */
@Composable
private fun GevStallNotice(state: ChatState, thresholdSeconds: Int, connected: Boolean, onStop: () -> Unit) {
    if (thresholdSeconds <= 0 || !state.running || !connected) return
    var now by remember { mutableLongStateOf(gevNow()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = gevNow()
            delay(1_000)
        }
    }
    val silence = state.gevSilenceMillis(now) ?: return
    if (silence < thresholdSeconds * 1_000L) return
    GevNotice(
        { NoticeGlyph(Glyphs.Hourglass, Theme[colors][warning]) },
        stringResource(Res.string.gev_stall_title, runningTime(silence / 1_000)),
        detail = stringResource(Res.string.gev_stall_detail),
        live = true,
    ) {
        Button(stringResource(Res.string.gev_stall_stop), onClick = onStop, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
    }
}

/** Each reference model's answer of the running mixture-of-agents call, folded under one line. */
@Composable
private fun GevMoaReferences(state: ChatState) {
    val refs = state.gev.moa?.references?.takeIf { state.running && it.isNotEmpty() } ?: return
    FoldedNotice({ NoticeGlyph(Glyphs.Layers) }, stringResource(Res.string.gev_moa_references, refs.size)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            refs.forEach { ref ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(ref.label, style = Theme[typography][label], color = Theme[colors][textSecondary])
                    Text(ref.text, style = Theme[typography][bodySmall], color = Theme[colors][textColor])
                }
            }
        }
    }
}

/** What the agent's background processes print, live: the last line folded, the bounded tail open. */
@Composable
private fun GevProcessCards(chat: ChatSession, state: ChatState) {
    state.gev.processes.forEach { process -> key(process.processId) { GevProcessCard(chat, process) } }
}

@Composable
private fun GevProcessCard(chat: ChatSession, process: GevProcessOutput) {
    // Closed says that it ended, not how: its moon is full, but in the quiet tone.
    val mark: @Composable () -> Unit = { WorkMoon(if (process.closed) WorkState.Unknown else WorkState.UnderWay, breathes = false) }
    val message = stringResource(if (process.closed) Res.string.gev_process_closed else Res.string.gev_process_running, process.processId.removePrefix("proc_").take(12))
    val onDismiss: () -> Unit = { chat.gevDismissProcess(process.processId) }
    if (process.tail.isBlank()) {
        GevNotice(mark, message, onDismiss = onDismiss)
    } else {
        FoldedNotice(mark, message, glimpse = process.lastLine?.let { stripAnsi(it).take(160) }, onDismiss = onDismiss) {
            NoticeWell(rememberAnsiText(process.tail.trimEnd()), follow = true)
        }
    }
}

/**
 * The agent asks for the terminal's text (`terminal.read`). The card says what it will get, exactly, before anything
 * goes: this device's open terminal screen, pasted text, or nothing. It goes away when the agent's wait is over.
 */
@Composable
private fun GevTerminalReadCard(chat: ChatSession, read: GevTerminalRead, connected: Boolean, terminals: TerminalWorkspace?) {
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(gevNow()) }
    val received = remember(read.id) { read.receivedAtMillis ?: gevNow() }
    LaunchedEffect(read.id) {
        while (true) {
            now = gevNow()
            if (now - received >= GEV_TERMINAL_READ_SECONDS * 1_000L) {
                chat.gevExpireTerminalRead(read)
                break
            }
            delay(1_000)
        }
    }
    val left = (GEV_TERMINAL_READ_SECONDS - (now - received) / 1_000).coerceAtLeast(0)
    // What goes when Send is tapped: null until a choice is made; "" is nothing. Pasting derives it from the field.
    var picked by remember(read.id) { mutableStateOf<String?>(null) }
    var pasting by remember(read.id) { mutableStateOf(false) }
    var failure by remember(read.id) { mutableStateOf<String?>(null) }
    val pasted = rememberTextFieldState()
    val screen = terminals?.active?.session?.emulator
    val value = if (pasting) gevTerminalReadPasted(pasted.text.toString()) else picked
    GevNotice(
        { WorkMoon(WorkState.NeedsYou) },
        stringResource(Res.string.gev_terminal_read_title),
        detail = stringResource(Res.string.gev_terminal_read_detail, left.toInt()),
        problem = failure,
        live = true,
        below = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (screen != null) {
                    Chip(stringResource(Res.string.gev_terminal_read_screen), selected = !pasting && !picked.isNullOrEmpty(), neutral = true, onClick = {
                        pasting = false
                        picked = gevTerminalReadValue(screen.screenText(), read.start, read.count, screen.rows)
                    })
                }
                Chip(stringResource(Res.string.gev_terminal_read_paste), selected = pasting, neutral = true, onClick = { pasting = true })
                Chip(stringResource(Res.string.gev_terminal_read_nothing), selected = !pasting && picked == "", neutral = true, onClick = {
                    pasting = false
                    picked = ""
                })
            }
            if (pasting) {
                TextField(state = pasted, placeholder = stringResource(Res.string.gev_terminal_read_paste_hint), singleLine = false, maxLines = 6, modifier = Modifier.fillMaxWidth())
            }
            value?.let { shown ->
                Text(
                    if (shown.isEmpty()) stringResource(Res.string.gev_terminal_read_gets_nothing) else stringResource(Res.string.gev_terminal_read_gets),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                )
                if (shown.isNotEmpty()) NoticeWell(AnnotatedString(shown))
            }
        },
    ) {
        Button(
            stringResource(Res.string.gev_terminal_read_send),
            onClick = { if (value != null) scope.launch { failure = chat.gevAnswerTerminalRead(read, value) } },
            enabled = connected && value != null,
            size = ButtonSize.Small,
        )
    }
}

/**
 * A turn that a gateway restart lost, or one that stopped while the link was down and whose reply looks unfinished:
 * says what finished last and offers to carry on (a fixed prompt, sent on the tap). Prompts held after a Stop can go.
 */
@Composable
private fun GevInterruptedCard(chat: ChatSession, state: ChatState, connected: Boolean) {
    val scope = rememberCoroutineScope()
    var failure by remember { mutableStateOf<String?>(null) }
    // One lit key on the pane: the agent's own question goes before what can be carried on with.
    val first = if (state.gev.terminalReads.isEmpty()) ButtonVariant.Primary else ButtonVariant.Secondary
    val card = state.gev.interrupted?.takeIf { state.gevShowsInterrupted() }
    if (card != null) {
        val lost = state.gev.lostTurns.size
        val step = card.lastStep?.let { stringResource(Res.string.gev_interrupted_last_step, toolStepTitle(it)) }
            ?: card.lastTodo?.let { stringResource(Res.string.gev_interrupted_last_todo, it) }
        val detail = listOfNotNull(step, if (lost > 0) stringResource(Res.string.gev_interrupted_lost, lost) else null).joinToString("\n").ifBlank { null }
        GevNotice(
            { WorkMoon(WorkState.NeedsYou) },
            stringResource(if (card.restart) Res.string.gev_interrupted_restart else Res.string.gev_interrupted_title),
            detail = detail,
            problem = failure,
            onDismiss = if (lost > 0) null else chat::gevDismissInterrupted,
        ) {
            Button(stringResource(Res.string.gev_interrupted_continue), onClick = {
                scope.launch { if (chat.gevContinue() == SendOutcome.NotSent) failure = chat.state.value.error }
            }, variant = first, size = ButtonSize.Small, enabled = connected)
            if (lost > 0) {
                Button(stringResource(Res.string.gev_interrupted_discard), onClick = {
                    scope.launch { failure = chat.gevDiscardLostTurns() }
                }, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = connected)
            }
        }
    }
    if (state.gev.queueHeld && !state.running) {
        GevNotice(
            { WorkMoon(WorkState.NeedsYou) },
            stringResource(Res.string.gev_queue_held, state.gev.heldCount),
            problem = failure.takeIf { card == null },
        ) {
            Button(stringResource(Res.string.gev_queue_send_now), onClick = {
                scope.launch { failure = chat.gevResumeQueue() }
            }, variant = if (card == null) first else ButtonVariant.Secondary, size = ButtonSize.Small, enabled = connected)
        }
    }
}

/**
 * The reply stopped on a usage limit that says when it lifts. Asking again is a paid turn nobody sent: it's scheduled
 * only by a tap here or by the setting, and the card then says what goes and when, with Cancel.
 */
@Composable
private fun GevLimitCard(chat: ChatSession, state: ChatState, auto: Boolean) {
    val hit = state.gev.limitHit ?: return
    LaunchedEffect(hit.resetsAtMillis, auto) {
        if (auto && !hit.armed && !hit.cancelled && hit.promptText != null) chat.gevArmAskAgain()
    }
    val lifts = liveClockTime(hit.resetsAtMillis)
    if (hit.armed) {
        GevNotice(
            { NoticeGlyph(Glyphs.Hourglass) },
            stringResource(Res.string.gev_limit_armed, liveClockTime(hit.askAgainAtMillis())),
            detail = stringResource(Res.string.gev_limit_armed_detail, hit.promptText.orEmpty().take(200)),
        ) {
            Button(stringResource(Res.string.gev_limit_cancel), onClick = chat::gevCancelAskAgain, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
        }
    } else {
        GevNotice(
            { NoticeGlyph(Glyphs.Hourglass) },
            stringResource(Res.string.gev_limit_title, lifts),
            detail = hit.message?.takeIf { it.isNotBlank() },
            onDismiss = chat::gevDismissLimit,
            actions = if (hit.promptText == null) null else ({
                Button(stringResource(Res.string.gev_limit_ask_again), onClick = { chat.gevArmAskAgain() }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            }),
        )
    }
}
