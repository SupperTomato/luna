package dev.hermeskotlin.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.X
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.terminal.HostRun5Command
import dev.hermeskotlin.core.terminal.TerminalGateway
import dev.hermeskotlin.core.terminal.TerminalKind
import dev.hermeskotlin.core.terminal.TerminalProblem
import dev.hermeskotlin.core.terminal.TerminalSession
import dev.hermeskotlin.core.terminal.TerminalSessionState
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The open chat's folder on the gateway, for Run (one line in ChatScreen's providers); null runs in the home folder. */
val LocalHostRun5Folder = compositionLocalOf<String?> { null }

/** Whether [opened] (the folder the gateway started the shell in) is the [asked] one; `~/` and relative paths by their end. */
internal fun hostRun5SameFolder(asked: String?, opened: String?): Boolean {
    val want = asked?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return true
    val got = opened?.trim()?.trimEnd('/') ?: return false
    return when {
        got == want -> true
        // Home is where the gateway starts a shell anyway.
        want == "~" -> true
        want.startsWith("~/") -> got.endsWith(want.removePrefix("~"))
        !want.startsWith("/") -> got.endsWith("/$want")
        else -> false
    }
}

/**
 * The shells Run opened, one per gateway and folder, reused while they last, and the gateways that refused this
 * device a host shell (Run is no longer offered there until Luna starts again). Shells live while the app runs.
 */
internal object HostRun5Shells {
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private val shells = mutableMapOf<Pair<String, String?>, TerminalSession>()

    /** Gateways whose host terminal said no (not offered, off, or this device not allowed). */
    val refused = mutableStateMapOf<String, Boolean>()

    fun shell(terminals: TerminalGateway, gateway: GatewayUrl, folder: String?): TerminalSession {
        val key = gateway.value to folder
        shells[key]?.takeIf { it.state.value.phase != TerminalSessionState.Phase.Ended }?.let { return it }
        val session = TerminalSession(TerminalKind.HostShell, gateway, null, terminals, scope, cols = 80, rows = 20, startCwd = folder)
        shells[key] = session
        session.start()
        return session
    }

    fun noteEnded(gateway: GatewayUrl, problem: TerminalProblem?) {
        if (problem == TerminalProblem.NotSupported || problem == TerminalProblem.Disabled || problem == TerminalProblem.Forbidden) refused[gateway.value] = true
    }
}

/**
 * The reply code block action ([LocalCodeBlockAction]): Run on the gateway's computer for shell blocks, ahead of
 * [next] (another feature's action), which still draws. One line in App.kt.
 */
@Composable
internal fun hostRun5CodeBlockAction(next: (@Composable (String, String?) -> Unit)?): (@Composable (String, String?) -> Unit) =
    remember(next) {
        { code: String, language: String? ->
            HostRun5Button(code, language)
            if (next != null) next(code, language)
        }
    }

/** A tap closer than this to the last one is a double tap, and ignored (jeff's 1.4 s lock). */
internal const val HOST_RUN5_TAP_LOCK_MS = 1_400L

@Composable
private fun HostRun5Button(code: String, language: String?) {
    // Read once per block; an odd block leaves the header as it was.
    val command = remember(code, language) { runCatching { HostRun5Command.of(language, code) }.getOrNull() } ?: return
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val terminals = remember(koin) { runCatching { koin?.getOrNull<TerminalGateway>() }.getOrNull() } ?: return
    val connection = remember(koin) { runCatching { koin?.getOrNull<GatewayConnection>() }.getOrNull() } ?: return
    val gateway = (connection.state.collectAsState().value as? ConnectionState.Connected)?.gateway ?: return
    if (HostRun5Shells.refused[gateway.value] == true) return
    val folder = LocalHostRun5Folder.current
    var asking by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf<TerminalSession?>(null) }
    var lastTap by remember { mutableStateOf(0L) }
    val machine = gateway.host
    val label = stringResource(Res.string.hr5_run_on, machine)
    val tint = Theme[colors][textTertiary]
    Box(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(Theme[radii][radiusSmall])).handCursor()
            .clickable(role = Role.Button, onClickLabel = label) {
                val now = hostRun5Now()
                if (now - lastTap >= HOST_RUN5_TAP_LOCK_MS && !asking) asking = true
                lastTap = now
            }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.background(Theme[colors][surface3], CircleShape).padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(Lucide.Play, contentDescription = null, tint = tint, modifier = Modifier.size(11.dp))
            Text(label, style = Theme[typography][caption], color = tint, maxLines = 1)
        }
    }
    // Composed only once opened: every code block of every reply has this action.
    if (asking) {
        HostRun5Confirm(command, machine, folder, onDismiss = { asking = false }) {
            asking = false
            running = HostRun5Shells.shell(terminals, gateway, folder)
        }
    }
    running?.let { session ->
        HostRun5Sheet(session, command, machine, folder, onEnded = { HostRun5Shells.noteEnded(gateway, it) }, onDismiss = { running = null })
    }
}

/** What runs, on which computer, in which folder, asked before anything goes in. */
@Composable
internal fun HostRun5Confirm(command: String, machine: String, folder: String?, onDismiss: () -> Unit, onRun: () -> Unit) {
    var lastTap by remember { mutableStateOf(0L) }
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.hr5_title),
        message = stringResource(Res.string.hr5_note),
        actions = {
            // Small, as the other confirmations' buttons: the default size overflows a dialog's action row.
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.hr5_run), size = ButtonSize.Small, onClick = {
                val now = hostRun5Now()
                if (now - lastTap >= HOST_RUN5_TAP_LOCK_MS) onRun()
                lastTap = now
            }, leadingIcon = Lucide.Play)
        },
    ) {
        HostRun5Code(command, maxHeight = 220)
        HostRun5Fact(stringResource(Res.string.hr5_machine), machine)
        HostRun5Fact(stringResource(Res.string.hr5_folder), folder ?: stringResource(Res.string.hr5_home))
    }
}

@Composable
private fun HostRun5Fact(name: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        Text(value, style = Theme[typography][code], color = Theme[colors][text])
    }
}

@Composable
private fun HostRun5Code(command: String, maxHeight: Int) {
    // The exact command, whole: scrolled, never cut.
    Box(
        Modifier.fillMaxWidth().heightIn(max = maxHeight.dp).clip(RoundedCornerShape(Theme[radii][radiusSmall]))
            .background(Theme[colors][well]).verticalScroll(rememberScrollState()),
    ) {
        Box(Modifier.horizontalScroll(rememberScrollState()).padding(10.dp)) {
            Text(command, style = Theme[typography][code], color = Theme[colors][text])
        }
    }
}

/** Where a run is, for the sheet's status line. */
internal sealed interface HostRun5Step {
    data object Opening : HostRun5Step
    data object Sent : HostRun5Step
    data class OtherFolder(val opened: String) : HostRun5Step
    data class Ended(val problem: TerminalProblem?) : HostRun5Step
}

/**
 * The run in a half-height sheet: the shell's live screen, Stop (Ctrl-C) and Close (the shell stays for the next Run
 * in that folder). The command goes in once the shell is open in the folder asked for and has drawn its prompt; a
 * shell the gateway opened elsewhere (no such folder) gets nothing unless the user says so.
 */
@Composable
private fun HostRun5Sheet(
    session: TerminalSession,
    command: String,
    machine: String,
    folder: String?,
    onEnded: (TerminalProblem?) -> Unit,
    onDismiss: () -> Unit,
) {
    var visible by remember { mutableStateOf(true) }
    var step by remember(session) { mutableStateOf<HostRun5Step>(HostRun5Step.Opening) }
    var force by remember(session) { mutableStateOf(false) }
    val st by session.state.collectAsState()
    LaunchedEffect(session, force) {
        val open = withTimeoutOrNull(20_000) {
            session.state.first { it.phase == TerminalSessionState.Phase.Ended || (it.phase == TerminalSessionState.Phase.Open && it.cwd != null) }
        }
        if (open == null || open.phase == TerminalSessionState.Phase.Ended) {
            step = HostRun5Step.Ended(open?.problem ?: TerminalProblem.Unreachable)
            onEnded(open?.problem)
            return@LaunchedEffect
        }
        if (!force && !hostRun5SameFolder(folder, open.cwd)) {
            step = HostRun5Step.OtherFolder(open.cwd.orEmpty())
            return@LaunchedEffect
        }
        // After the prompt: wait until the shell has been quiet a moment (at most a few seconds).
        val started = hostRun5Now()
        var seen = session.emulator.version
        var quietSince = hostRun5Now()
        while (hostRun5Now() - started < 4_000) {
            delay(100)
            val now = session.emulator.version
            if (now != seen) {
                seen = now
                quietSince = hostRun5Now()
            } else if (seen > 0 && hostRun5Now() - quietSince >= 400) {
                break
            }
        }
        session.send(HostRun5Command.input(command, session.emulator.bracketedPaste))
        step = HostRun5Step.Sent
    }
    LaunchedEffect(st.phase) {
        if (st.phase == TerminalSessionState.Phase.Ended && step == HostRun5Step.Sent) step = HostRun5Step.Ended(st.problem)
    }
    BottomSheet(visible = visible, onDismiss = { visible = false; onDismiss() }) {
        HostRun5SheetBody(
            session, command, machine, folder, step,
            canStop = st.phase == TerminalSessionState.Phase.Open,
            onStop = { session.send(HostRun5Command.INTERRUPT) },
            onClose = { visible = false; onDismiss() },
            onRunAnyway = { force = true },
        )
    }
}

/** The sheet's content, drawn from a session and a step (also for the snapshots). */
@Composable
internal fun HostRun5SheetBody(
    session: TerminalSession,
    command: String,
    machine: String,
    folder: String?,
    step: HostRun5Step,
    canStop: Boolean,
    onStop: () -> Unit,
    onClose: () -> Unit,
    onRunAnyway: () -> Unit,
) {
    SheetHeader(stringResource(Res.string.hr5_sheet_title, machine), folder ?: stringResource(Res.string.hr5_home))
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HostRun5Code(command, maxHeight = 72)
        HostRun5StepLine(step, folder, onRunAnyway = onRunAnyway)
        val density = LocalDensity.current
        val windowHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
        val view = remember(session) { TerminalViewState() }
        val focus = remember { FocusRequester() }
        // Half the screen's height: the chat stays in sight above it on a phone.
        Box(
            Modifier.fillMaxWidth().height((windowHeight * 0.42f).coerceIn(160.dp, 520.dp))
                .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                .background(Theme[colors][well])
                .border(1.dp, Theme[colors][stroke], RoundedCornerShape(Theme[radii][radiusSmall]))
                .padding(6.dp)
                .clip(RoundedCornerShape(Theme[radii][radiusSmall])),
        ) {
            TerminalView(session, view, focus, Modifier.fillMaxWidth(), fontSize = 12)
        }
        LunaSheetButtons(stop = onStop, close = onClose, canStop = canStop)
    }
}

@Composable
private fun LunaSheetButtons(stop: () -> Unit, close: () -> Unit, canStop: Boolean) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        Button(stringResource(Res.string.hr5_close), onClick = close, variant = ButtonVariant.Ghost, leadingIcon = Lucide.X)
        Button(stringResource(Res.string.hr5_stop), onClick = stop, variant = ButtonVariant.Danger, leadingIcon = Lucide.Square, enabled = canStop)
    }
}

@Composable
internal fun HostRun5StepLine(step: HostRun5Step, folder: String?, onRunAnyway: () -> Unit) {
    val (words, bad) = when (step) {
        HostRun5Step.Opening -> stringResource(Res.string.hr5_opening) to false
        HostRun5Step.Sent -> stringResource(Res.string.hr5_sent) to false
        is HostRun5Step.OtherFolder -> stringResource(Res.string.hr5_other_folder, step.opened, folder.orEmpty()) to true
        is HostRun5Step.Ended -> stringResource(terminalProblemText(step.problem ?: TerminalProblem.Closed)) to (step.problem != TerminalProblem.Exited && step.problem != TerminalProblem.Closed)
    }
    Text(words, style = Theme[typography][bodySmall], color = if (bad) Theme[colors][danger] else Theme[colors][textSecondary])
    if (step is HostRun5Step.OtherFolder) {
        Button(stringResource(Res.string.hr5_run_anyway, step.opened), onClick = onRunAnyway, variant = ButtonVariant.Secondary, size = ButtonSize.Small, leadingIcon = Lucide.Play)
    }
}

private fun hostRun5Now(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
