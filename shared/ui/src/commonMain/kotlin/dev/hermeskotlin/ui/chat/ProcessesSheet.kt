package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.BackgroundProcess
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.SubagentRow
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.sectionInk
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Terminal
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.groupNameStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

data class ProcessesState(
    /** Null until the first answer arrives. */
    val processes: List<BackgroundProcess>? = null,
    val unavailable: Boolean = false,
    /** The processes being stopped right now. */
    val stopping: Set<String> = emptySet(),
    val message: String? = null,
    /** The subagents running now; null until the first answer arrives. */
    val subagents: List<SubagentRow>? = null,
    val subagentsUnavailable: Boolean = false,
) {
    /** A poll's answer. One that didn't come keeps the last list, and only says unavailable when there is none. */
    internal fun withProcesses(answer: List<BackgroundProcess>?): ProcessesState =
        if (answer == null) copy(unavailable = processes == null) else copy(processes = answer, unavailable = false)

    internal fun withSubagents(answer: List<SubagentRow>?): ProcessesState =
        if (answer == null) copy(subagentsUnavailable = subagents == null) else copy(subagents = answer, subagentsUnavailable = false)
}

/**
 * The open chat's background processes, polled while the sheet is open, as Desktop's status stack
 * does; `process.list` is cheap and the output tail moves faster than any change event.
 */
class ProcessesController(private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(ProcessesState())
    val state: StateFlow<ProcessesState> = _state.asStateFlow()

    private var polling: Job? = null
    private var shownChat: ChatSession? = null

    fun start(chats: StateFlow<ChatSession?>) {
        stop()
        _state.value = ProcessesState()
        polling = scope.launch {
            chats.collectLatest { chat ->
                shownChat = chat
                _state.value = ProcessesState()
                coroutineScope {
                    launch {
                        while (isActive) {
                            val processes = chat?.processes()
                            if (chats.value === chat) _state.update { it.withProcesses(processes) }
                            delay(POLL_MILLIS)
                        }
                    }
                    while (isActive) {
                        val subagents = chat?.activeSubagents()
                        if (chats.value === chat) _state.update { it.withSubagents(subagents) }
                        delay(POLL_MILLIS)
                    }
                }
            }
        }
    }

    fun stop() {
        polling?.cancel()
        polling = null
        shownChat = null
    }

    fun kill(chats: StateFlow<ChatSession?>, process: BackgroundProcess) {
        val chat = chats.value ?: return
        val owner = polling ?: return
        val state = _state.value
        if (shownChat !== chat || process.id in state.stopping ||
            state.processes?.any { it.id == process.id && it.running } != true
        ) return
        _state.update { it.copy(stopping = it.stopping + process.id, message = null) }
        scope.launch {
            val outcome = chat.killProcess(process.id)
            val processes = chat.processes()
            if (polling !== owner || chats.value !== chat) return@launch
            _state.update {
                it.copy(
                    processes = processes ?: it.processes,
                    stopping = it.stopping - process.id,
                    message = outcome,
                )
            }
        }
    }

    private companion object {
        const val POLL_MILLIS = 2_000L
    }
}

@Composable
fun ProcessesSheet(
    visible: Boolean,
    controller: ProcessesController,
    onStart: () -> Unit,
    onKill: (BackgroundProcess) -> Unit,
    onDismiss: () -> Unit,
) {
    DisposableEffect(visible, controller) {
        if (visible) onStart()
        onDispose { controller.stop() }
    }
    ProcessesSheetView(visible, controller.state.collectAsStateWithLifecycle().value, onKill, onDismiss)
}

/**
 * The processes sheet's layout, apart from its controller, so previews can draw it from sample data. What runs and what
 * ended stand on the sheet itself, each with its moon; one at a time opens to its output.
 */
@Composable
internal fun ProcessesSheetView(
    visible: Boolean,
    state: ProcessesState,
    onKill: (BackgroundProcess) -> Unit,
    onDismiss: () -> Unit,
    initiallyExpanded: String? = null,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    LunaChatSheet(visible = visible, onDismiss = onDismiss) {
        val processes = state.processes
        val running = processes?.filter { it.running }.orEmpty()
        val finished = processes?.filterNot { it.running }.orEmpty()
        val subagents = state.subagents.orEmpty()
        val active = running.size + subagents.sumOf { it.count() }
        // A first answer is still out, and what has come is empty: no claim yet that nothing runs.
        val waiting = ((processes == null && !state.unavailable) || (state.subagents == null && !state.subagentsUnavailable)) &&
            processes.isNullOrEmpty() && subagents.isEmpty()
        val row = @Composable { process: BackgroundProcess ->
            ProcessRow(
                process,
                expanded = expanded == process.id,
                stopping = process.id in state.stopping,
                onToggle = { expanded = if (expanded == process.id) null else process.id },
                onKill = { onKill(process) },
            )
        }
        LunaSheetTitle(
            stringResource(Res.string.chat_processes_title),
            subtitle = when {
                active > 0 -> null
                processes != null && state.subagents != null -> stringResource(Res.string.chat_processes_none_running)
                else -> stringResource(Res.string.chat_processes_subtitle)
            },
            badge = if (active > 0) ({ RunningNow(active) }) else null,
        )
        when {
            waiting -> LunaSheetSkeleton(rows = 3, modifier = Modifier.padding(bottom = 8.dp))
            else -> ScrollbarBox(Modifier.weight(1f, fill = false)) { listState -> LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 560.dp),
                state = listState,
                contentPadding = PaddingValues(start = LunaSheetCardEdge, end = LunaSheetCardEdge, bottom = 8.dp),
            ) {
                if (subagents.isNotEmpty()) {
                    item("subagents") { PartName(stringResource(Res.string.chat_processes_subagents), subagents.sumOf { it.count() }) }
                    items(subagents, key = { "subagent:${it.key}" }) { SubagentCard(it) }
                }
                // A chat that isn't attached yet gets neither list, and the one note below says why.
                if (state.subagentsUnavailable && processes != null) {
                    item("subagents-unavailable") { Note(stringResource(Res.string.chat_processes_subagents_unavailable), inset = LunaSheetRowEdge) }
                }
                // Finished ones have their own name.
                if (subagents.isNotEmpty() && running.isNotEmpty()) {
                    item("shell-processes") { PartName(stringResource(Res.string.chat_processes_shell), running.size) }
                }
                when {
                    processes == null -> if (state.unavailable) {
                        item("processes-unavailable") { Note(stringResource(Res.string.chat_available_after_first_reply), inset = LunaSheetRowEdge) }
                    }
                    processes.isNotEmpty() -> Unit
                    state.subagents?.isEmpty() == true -> item("empty") {
                        // It keeps to the sheet's gutter by itself.
                        LunaSheetEmpty(
                            Glyphs.Terminal,
                            stringResource(Res.string.moon_work_nothing_running),
                            stringResource(Res.string.moon_work_nothing_running_body),
                            Modifier.reach(LunaSheetCardEdge, LunaSheetCardEdge),
                        )
                    }
                    else -> item("empty-processes") { Note(stringResource(Res.string.chat_processes_shell_empty), inset = LunaSheetRowEdge) }
                }
                items(running, key = { it.id }) { row(it) }
                if (finished.isNotEmpty()) {
                    item(key = "finished") { PartName(stringResource(Res.string.chat_processes_finished), finished.size) }
                    items(finished, key = { it.id }) { row(it) }
                }
                // Holding back new subagents gateway-wide, and the limits (GatewayEvents3Delegation.kt). Last, since it's a
                // setting and comes a moment after the rest, which stays where it is.
                item("gev-delegation") { GevDelegationControls() }
            } }
        }
        state.message?.let { Note(it) }
    }
}

/** A subagent and those it started in turn. */
private fun SubagentRow.count(): Int = 1 + children.sumOf { it.count() }

/** How many are at work, under the sheet's title. Theirs is the one moon here that breathes. */
@Composable
private fun RunningNow(count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        WorkMoon(WorkState.UnderWay, size = 12.dp)
        Text(
            pluralStringResource(Res.plurals.chat_processes_running, count, count),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
        )
    }
}

/** A part of the sheet's name in the serif, whole however long it is, with how many it holds after it. */
@Composable
private fun PartName(words: String, count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = LunaSheetRowEdge, end = LunaSheetRowEdge, top = 14.dp, bottom = 4.dp)
            .semantics(mergeDescendants = true) {
                heading()
                contentDescription = "$words, $count"
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(words, Modifier.weight(1f, fill = false).alignByBaseline(), style = groupNameStyle, color = sectionInk)
        Text("$count", Modifier.alignByBaseline(), style = Theme[typography][caption], color = Theme[colors][textMuted], maxLines = 1)
    }
}

/**
 * A process as a row on its sheet: its moon, the command it runs, and under that how it stands and where. Stop ends the
 * command's line while it runs. The row opens in place to the last of the output.
 */
@Composable
private fun ProcessRow(process: BackgroundProcess, expanded: Boolean, stopping: Boolean, onToggle: () -> Unit, onKill: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val line = Theme[typography][code].lineHeightDp()
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .handCursor()
                .clickable(
                    interactionSource = null, indication = rememberHoverIndication(Theme[colors][text], shape),
                    onClickLabel = outputLabel(expanded), role = Role.Button, onClick = onToggle,
                )
                .heightIn(min = 58.dp)
                .padding(horizontal = LunaSheetRowEdge, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(SubagentWorldGap),
        ) {
            // Under the subagents' worlds, level with the command's first line.
            Box(Modifier.size(SubagentWorldSize, line), contentAlignment = Alignment.Center) {
                WorkMoon(process.workState(), size = PROCESS_MOON, breathes = false)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        process.command.trim().ifEmpty { process.id },
                        style = Theme[typography][code],
                        color = Theme[colors][if (process.running) text else textSecondary],
                        maxLines = if (expanded) Int.MAX_VALUE else if (process.running) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (process.running) StopButton(stopping, line, onKill)
                }
                Text(
                    processFacts(process, stopping),
                    style = Theme[typography][caption],
                    color = Theme[colors][textTertiary],
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                ProcessWakeNote(process)
            }
        }
        if (expanded) Output(process)
    }
}

/** The moon of a process: a mark of its own, larger than a step's. */
private val PROCESS_MOON = 18.dp

/** Ended by itself, and not well. */
private val BackgroundProcess.failed: Boolean get() = !running && (exitCode ?: 0) > 0

/**
 * How a process stands, for its moon. One that was stopped or went wrong never got there; one whose end nobody saw can't
 * claim that it did.
 */
internal fun BackgroundProcess.workState(): WorkState = when {
    running -> WorkState.UnderWay
    stopped || failed -> WorkState.Failed
    exitCode == null -> WorkState.Unknown
    else -> WorkState.Done
}

/** "Running for 12m, pid 48211, /opt/backup": how it stands, in the colour of an error if it went wrong, and what else is known. */
@Composable
private fun processFacts(process: BackgroundProcess, stopping: Boolean): AnnotatedString {
    val uptime = process.uptimeSeconds
    val exit = process.exitCode
    val stands = when {
        process.running && stopping -> stringResource(Res.string.chat_process_stopping)
        process.running && uptime != null -> stringResource(Res.string.moon_work_running_for, duration(uptime))
        process.running -> stringResource(Res.string.chat_process_running)
        process.stopped -> stringResource(Res.string.chat_process_stopped)
        exit != null -> stringResource(Res.string.chat_process_exited, exit)
        else -> stringResource(Res.string.chat_process_ended)
    }
    val rest = listOfNotNull(process.pid?.let { stringResource(Res.string.chat_process_pid, it) }, process.cwd?.takeIf { it.isNotBlank() })
    val trouble = Theme[colors][danger]
    return buildAnnotatedString {
        if (process.failed) withStyle(SpanStyle(color = trouble)) { append(stands) } else append(stands)
        rest.forEach { append(", $it") }
    }
}

/**
 * Stop, in a plain word at the end of the command's [line], over a full target. While the process stops the word goes dim
 * and stays where it is: a tap on it is swallowed here instead of folding the row, and it says that it's disabled.
 */
@Composable
private fun StopButton(stopping: Boolean, line: Dp, onClick: () -> Unit) {
    val ink = Theme[colors][if (stopping) textMuted else text]
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    Box(
        Modifier
            .lunaReachOver((MinTouchTarget - line) / 2)
            // The word ends on the margin, its light a little past it.
            .offset(x = STOP_AIR)
            .sizeIn(minWidth = MinTouchTarget, minHeight = MinTouchTarget)
            .clip(shape)
            .semantics { if (stopping) disabled() }
            .handCursor(!stopping)
            .clickable(interactionSource = null, indication = rememberHoverIndication(ink, shape), role = Role.Button) { if (!stopping) onClick() }
            .padding(horizontal = STOP_AIR),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(stringResource(Res.string.chat_stop), style = Theme[typography][label], color = ink, maxLines = 1)
    }
}

private val STOP_AIR = 8.dp

/**
 * The last of the output, in a well under its row, with a way to copy it; the newest line is brightest. Reverse scrolling
 * starts at the bottom and stays there as lines arrive, like a terminal.
 */
@Composable
private fun Output(process: BackgroundProcess) {
    val trimmed = remember(process.output) { process.output.trimEnd() }
    val lines = remember(trimmed) {
        trimmed.lines().takeLast(OUTPUT_LINES).takeUnless { it.singleOrNull()?.isEmpty() == true }
    }
    val dim = Theme[colors][textSecondary]
    val bright = Theme[colors][text]
    val desktop = LocalDesktopLayout.current
    val log = remember(lines, bright, dim) {
        lines?.let {
            buildAnnotatedString {
                it.forEachIndexed { index, printed ->
                    if (index > 0) append("\n")
                    withStyle(SpanStyle(color = if (index == it.lastIndex) bright else dim)) { append(printed) }
                }
            }
        }
    }
    // On the desktop the log scrolls the usual way, with a bar, and keeps to the newest line as lines arrive
    // unless the user scrolled up to read; its text can be selected and copied.
    val scroll = rememberScrollState()
    if (isDesktop) LaunchedEffect(scroll) {
        var follow = true
        var lastMax = -1
        snapshotFlow { scroll.value to scroll.maxValue }.collect { (at, max) ->
            if (max != lastMax) {
                lastMax = max
                if (follow) scroll.scrollTo(max)
            } else {
                follow = at >= max - FOLLOW_SLACK_PX
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(Theme[colors][well]),
    ) {
        if (log != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = LunaSheetRowEdge, end = if (desktop) 5.dp else 0.dp, top = if (desktop) 4.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    process.id,
                    style = Theme[typography][code],
                    color = Theme[colors][textTertiary],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                CopyButton(
                    text = trimmed,
                    modifier = if (desktop) Modifier else Modifier.size(MinTouchTarget),
                    label = stringResource(Res.string.chat_copy),
                )
            }
        }
        val printed = @Composable {
            Text(
                log ?: AnnotatedString(stringResource(Res.string.chat_process_no_output)),
                style = Theme[typography][if (log == null) bodySmall else code],
                color = dim,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .verticalScroll(scroll, reverseScrolling = !isDesktop)
                    .padding(start = LunaSheetRowEdge, end = LunaSheetRowEdge, top = if (log == null) 12.dp else 0.dp, bottom = 12.dp),
            )
        }
        if (isDesktop) ScrollbarBox(scroll) { SelectionContainer { printed() } } else printed()
    }
}

/** How near the end a scrolled log still counts as at it, so it goes on following. */
private const val FOLLOW_SLACK_PX = 4

private const val OUTPUT_LINES = 40

/** A line of text across a chat sheet, for its empty, off and error states. [inset] is how far in it starts and ends. */
@Composable
internal fun Note(text: String, error: Boolean = false, inset: Dp = LunaSheetEdge) {
    Text(
        text,
        style = Theme[typography][body],
        color = Theme[colors][if (error) danger else textSecondary],
        modifier = Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 14.dp),
    )
}

/** "45s", "12m", "3h 5m". */
internal fun duration(seconds: Long): String = when {
    seconds < 60 -> "${seconds}s"
    seconds < 3600 -> "${seconds / 60}m"
    else -> "${seconds / 3600}h ${(seconds % 3600) / 60}m"
}

@Composable
private fun outputLabel(expanded: Boolean): String =
    stringResource(if (expanded) Res.string.chat_process_hide_output else Res.string.chat_process_show_output)
