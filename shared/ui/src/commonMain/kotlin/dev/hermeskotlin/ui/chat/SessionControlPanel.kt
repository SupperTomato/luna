package dev.hermeskotlin.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.ControlAction
import dev.hermeskotlin.core.chat.GoalContract
import dev.hermeskotlin.core.chat.GoalControl
import dev.hermeskotlin.core.chat.GoalGate
import dev.hermeskotlin.core.chat.GoalPhase
import dev.hermeskotlin.core.chat.HeartbeatControl
import dev.hermeskotlin.core.chat.LoopControl
import dev.hermeskotlin.core.chat.SessionControl
import dev.hermeskotlin.core.chat.WaitBarrier
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.sectionInk
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.navGlass
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.relativeTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.frostedPanel
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.groupNameStyle
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** An action in flight, and the last one's failure, shown in the sheet until the next action clears it. */
data class ControlPanelState(
    val busy: ControlAction? = null,
    val error: String? = null,
)

/**
 * Runs `/goal`-panel actions on the open chat. The snapshot the gateway answers with lands in the chat's
 * state on its own (ChatSession.runControl); this only tracks what's busy and what failed.
 */
class SessionControlController(private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(ControlPanelState())
    val state: StateFlow<ControlPanelState> = _state.asStateFlow()

    /** The chat the busy flag and the error belong to; results from another one are dropped. */
    private var followed: ChatSession? = null

    /** The open chat changed; whatever was running or failed was about the previous one. */
    fun follow(chat: ChatSession?) {
        if (chat === followed) return
        followed = chat
        _state.value = ControlPanelState()
    }

    /** Forgets the last failure: the sheet was closed on it. */
    fun clearError() = _state.update { it.copy(error = null) }

    fun run(chat: ChatSession?, action: ControlAction, text: String? = null, index: Int? = null) {
        chat ?: return
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = action, error = null) }
        scope.launch {
            val error = chat.runControl(action, text, index)
            // The user may have switched chats mid-action; that chat's result isn't ours to show.
            if (chat === followed) _state.update { it.copy(busy = null, error = error) }
        }
    }
}

/**
 * The chat's automation (goal, loop, heartbeat) above the composer, whether or not a turn is running: what each is about
 * and how it stands. Tapping it opens [SessionControlSheet].
 */
@Composable
fun SessionControlStrip(control: SessionControl?, hazeState: HazeState, onOpen: () -> Unit, onDismiss: (SessionControl) -> Unit) {
    val visible = control != null
    // Kept through the exit animation, so the panel doesn't empty before it leaves.
    var shown by remember { mutableStateOf(control) }
    if (visible) shown = control
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
    ) {
        (control ?: shown)?.let { Strip(it, hazeState, onOpen, onDismiss) }
    }
}

@Composable
private fun Strip(control: SessionControl, hazeState: HazeState, onOpen: () -> Unit, onDismiss: (SessionControl) -> Unit) {
    val use24Hour = uses24HourClock()
    val items = listOfNotNull(
        control.goal?.let { StripItem(it.mark, it.title, goalLine(it).line(), goalGlance(it).text()) },
        control.loop?.let { StripItem(it.mark, it.prompt, loopLine(it, use24Hour).line(), loopGlance(it, use24Hour).text()) },
        control.heartbeat?.let { StripItem(it.mark, it.prompt, heartbeatLine(it).line(), heartbeatStateLabel(it).text()) },
    )
    val spokenItems = items.map { if (it.title.isBlank()) it.line else stringResource(Res.string.chat_control_spoken, it.line, it.title) }
    val openLabel = stringResource(Res.string.chat_control_open)
    val spoken = stringResource(Res.string.chat_control_spoken, spokenItems.joinToString(". "), openLabel)
    val shape = RoundedCornerShape(Theme[radii][radiusLarge])
    val page = Theme[colors][background]
    val frosted = remember(page) {
        HazeBlurStyle {
            blurEnabled(true)
            blurRadius(20.dp)
            backgroundColor(page)
        }
    }
    Row(
        Modifier
            .padding(start = 12.dp, end = 12.dp, top = 6.dp)
            .fillMaxWidth()
            .frostedPanel(shape, Theme[colors][navGlass], Theme[colors][stroke], Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = frosted))
            .lunaTopHighlight(shape)
            .handCursor()
            .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onOpen)
            .semantics { contentDescription = spoken }
            .heightIn(min = MinTouchTarget)
            .padding(start = 12.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).clearAndSetSemantics {}.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val only = items.singleOrNull()
            if (only != null) OnlyItem(only) else items.forEach { ItemLine(it) }
        }
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.chat_dismiss), onClick = { onDismiss(control) })
    }
}

/** One of the strip's items: its moon, what it is about in the user's words, a [line] on how it stands, and the least of that worth a [glance]. */
private class StripItem(val mark: WorldMark, val title: String, val line: String, val glance: String)

/** The strip's item where it is the only one: what it is about, and under that how it stands. */
@Composable
private fun OnlyItem(item: StripItem) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        PhaseMark(item.mark.lit, size = 14.dp, tone = item.mark.tone)
        Column {
            if (item.title.isNotBlank()) {
                Text(item.title, style = lunaRowWords, color = Theme[colors][textColor], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(item.line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One of several items, each on a line of its own so that the strip stays low: what it is about, and at the end how it stands. */
@Composable
private fun ItemLine(item: StripItem) {
    val style = Theme[typography][bodySmall]
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        PhaseMark(item.mark.lit, size = 14.dp, tone = item.mark.tone)
        Text(
            item.title.ifBlank { item.line },
            style = style,
            color = Theme[colors][textColor],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (item.title.isNotBlank()) {
            Text(
                item.glance,
                style = style,
                color = Theme[colors][textTertiary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthAtMost(0.55f),
            )
        }
    }
}

/** No wider than [share] of the room it's offered. */
private fun Modifier.widthAtMost(share: Float): Modifier = layout { measurable, constraints ->
    val most = if (constraints.hasBoundedWidth) (constraints.maxWidth * share).roundToInt() else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = most))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/**
 * A piece of a label, chosen in plain code and put into words in a composable: a catalogue string with its
 * arguments, a count, or text that already is words (the gateway's, a clock time).
 */
internal sealed interface Words {
    data class Of(val res: StringResource, val args: List<Any> = emptyList()) : Words

    data class Count(val res: PluralStringResource, val count: Int, val args: List<Any> = listOf(count)) : Words

    data class Said(val text: String) : Words
}

@Composable
internal fun Words.text(): String = when (this) {
    is Words.Of -> stringResource(res, *args.toTypedArray())
    is Words.Count -> pluralStringResource(res, count, *args.toTypedArray())
    is Words.Said -> text
}

/** The pieces as one line, first what it is and then how it stands: "Goal: Working, 4 of 20 turns". */
@Composable
internal fun List<Words>.line(): String {
    val said = map { it.text() }
    return if (said.size < 2) said.joinToString() else stringResource(Res.string.chat_detail_line, said.first(), said.drop(1).joinToString(", "))
}

/** "Goal", "Working", "4 of 20 turns". */
internal fun goalLine(goal: GoalControl): List<Words> =
    listOfNotNull(Words.Of(Res.string.chat_goal), Words.Of(goalPhaseLabel(goal.phase)), turnsLabel(goal.turnsUsed, goal.maxTurns))

/** "Loop", "Running", "2 of 6 runs", "next 3:45 PM". */
internal fun loopLine(loop: LoopControl, use24Hour: Boolean, nowMillis: Long = Clock.System.now().toEpochMilliseconds()): List<Words> =
    listOfNotNull(
        Words.Of(Res.string.chat_loop),
        Words.Of(loopStateLabel(loop)),
        runsLabel(loop.ticksFired, loop.times),
        loopNextLabel(loop, use24Hour, nowMillis),
    )

/** "Heartbeat", "every 1 h", "3 fired"; "Heartbeat", "Paused". */
internal fun heartbeatLine(heartbeat: HeartbeatControl): List<Words> =
    if (heartbeat.status == "paused") {
        listOf(Words.Of(Res.string.chat_heartbeat), Words.Of(Res.string.chat_paused))
    } else {
        listOfNotNull(Words.Of(Res.string.chat_heartbeat), everyLabel(heartbeat.intervalSeconds.toDouble()), firedLabel(heartbeat.fireCount))
    }

/** The one thing worth seeing of a goal at a glance: how far it has come while it works, else what it stands at. */
internal fun goalGlance(goal: GoalControl): Words =
    turnsLabel(goal.turnsUsed, goal.maxTurns)?.takeIf { goal.phase == GoalPhase.Active } ?: Words.Of(goalPhaseLabel(goal.phase))

/** The one thing worth seeing of a loop at a glance: when it runs next, or how often it has; held, paused or over, that. */
internal fun loopGlance(loop: LoopControl, use24Hour: Boolean, nowMillis: Long = Clock.System.now().toEpochMilliseconds()): Words {
    val state = Words.Of(loopStateLabel(loop))
    return if (loop.running) loopNextLabel(loop, use24Hour, nowMillis) ?: runsLabel(loop.ticksFired, loop.times) ?: state else state
}

/** How a goal reads at a glance. */
internal fun goalPhaseLabel(phase: GoalPhase): StringResource = when (phase) {
    GoalPhase.Active -> Res.string.chat_goal_working
    GoalPhase.Paused -> Res.string.chat_paused
    GoalPhase.Waiting -> Res.string.chat_goal_waiting
    GoalPhase.Blocked -> Res.string.chat_goal_blocked
    GoalPhase.Done -> Res.string.chat_subagent_done
}

/** "4 of 20 turns" with a cap, "turn 4" without; nothing before the first turn. */
internal fun turnsLabel(turnsUsed: Int, maxTurns: Int): Words? = when {
    turnsUsed <= 0 -> null
    maxTurns > 0 -> Words.Count(Res.plurals.chat_goal_turns_of, maxTurns, listOf(turnsUsed, maxTurns))
    else -> Words.Of(Res.string.chat_goal_turn, listOf(turnsUsed))
}

/** What a loop is doing, held back by the goal first since that's why it's quiet. */
internal fun loopStateLabel(loop: LoopControl): StringResource = when {
    loop.deferredByGoal && loop.status == "active" -> Res.string.chat_loop_held
    loop.status == "paused" -> Res.string.chat_paused
    loop.status == "done" -> Res.string.chat_loop_finished
    else -> Res.string.chat_process_running
}

/** "next 3:45 PM" for a loop that runs, or "due now" once that went by, since a past clock time would mislead. */
internal fun loopNextLabel(loop: LoopControl, use24Hour: Boolean, nowMillis: Long = Clock.System.now().toEpochMilliseconds()): Words? = when {
    !loop.running || loop.nextDueAt <= 0 -> null
    loop.nextDueAt * 1000 <= nowMillis -> Words.Of(Res.string.chat_loop_due_now)
    else -> Words.Of(Res.string.chat_loop_next, listOf(messageTime(loop.nextDueAt, use24Hour, nowMillis)))
}

/** "2 of 6 runs" with a cap, "2 runs" ("1 run") without; nothing before the first run. */
internal fun runsLabel(ticksFired: Int, times: Int): Words? = when {
    ticksFired <= 0 -> null
    times > 0 -> Words.Count(Res.plurals.chat_loop_runs_of, times, listOf(ticksFired, times))
    else -> Words.Count(Res.plurals.chat_loop_runs, ticksFired)
}

/** How a heartbeat stands: how often it beats, or that it is paused. */
internal fun heartbeatStateLabel(heartbeat: HeartbeatControl): Words =
    if (heartbeat.status == "paused") {
        Words.Of(Res.string.chat_paused)
    } else {
        everyLabel(heartbeat.intervalSeconds.toDouble()) ?: Words.Of(Res.string.chat_process_running)
    }

/**
 * Why a goal or loop paused, as the gateway sent it. Its own reasons are sentences ("turn budget
 * exhausted (20/20)"), except a plain pause, which says `user-paused`: the Paused label says that already.
 */
internal fun pausedReasonLabel(reason: String?): String? =
    reason?.trim()?.takeIf { it.isNotEmpty() && it != USER_PAUSED }

private const val USER_PAUSED = "user-paused"

/** "3 fired"; nothing when it never has. */
internal fun firedLabel(fireCount: Int): Words? = if (fireCount <= 0) null else Words.Count(Res.plurals.chat_heartbeat_fired, fireCount)

/** "every 45 s", "every 30 min", "every 1 h", "every 1 h 30 min"; nothing for no interval at all. */
internal fun everyLabel(intervalSeconds: Double): Words? {
    val s = intervalSeconds.toLong()
    if (s <= 0) return null
    return when {
        s < 60 -> Words.Of(Res.string.chat_every_seconds, listOf(s))
        s < 3600 -> Words.Of(Res.string.chat_every_minutes, listOf(s / 60))
        s % 3600 == 0L -> Words.Of(Res.string.chat_every_hours, listOf(s / 3600))
        else -> Words.Of(Res.string.chat_every_hours_minutes, listOf(s / 3600, (s % 3600) / 60))
    }
}

/** "2 of 3 attempts"; "not run yet" before the first try. */
internal fun gateAttemptsLabel(gate: GoalGate): Words {
    if (gate.attempts <= 0) return Words.Of(Res.string.chat_gate_not_run)
    val tries = gate.maxRetries + 1
    return Words.Count(Res.plurals.chat_gate_attempts, tries, listOf(gate.attempts, tries))
}

/** Whole-number percentage (0..100) for a bounded progress track, rounded rather than truncated. */
internal fun progressPercent(used: Int, max: Int): Int =
    if (max <= 0) 0 else ((used.toFloat() / max).coerceIn(0f, 1f) * 100f).roundToInt()

/** Whether the contract has at least one non-blank field to show. */
internal fun GoalContract.hasVisibleFields(): Boolean =
    outcome.isNotBlank() || verification.isNotBlank() || constraints.isNotBlank() || boundaries.isNotBlank() || stopWhen.isNotBlank()

/**
 * "Waiting until 3:45 PM", "Waiting to resume" once that time passed, "Waiting on another chat"; the barrier's
 * reason goes after it, as [waitBarrierText] puts it.
 */
internal fun waitBarrierLabel(barrier: WaitBarrier, use24Hour: Boolean, nowMillis: Long = Clock.System.now().toEpochMilliseconds()): Words =
    when (barrier) {
        is WaitBarrier.Until ->
            // The wait's end time went by without the barrier lifting; a past clock time would mislead.
            if (barrier.untilAt * 1000 <= nowMillis) {
                Words.Of(Res.string.chat_wait_resume)
            } else {
                Words.Of(Res.string.chat_wait_until, listOf(messageTime(barrier.untilAt, use24Hour, nowMillis)))
            }
        is WaitBarrier.OnSession -> Words.Of(Res.string.chat_wait_other_chat)
        is WaitBarrier.OnProcess -> Words.Of(Res.string.chat_wait_process, listOf(barrier.pid))
    }

/** [waitBarrierLabel], then the barrier's reason when it gave one: "Waiting to resume: CI is running". */
@Composable
private fun waitBarrierText(barrier: WaitBarrier, use24Hour: Boolean): String {
    val label = waitBarrierLabel(barrier, use24Hour).text()
    return if (barrier.reason.isBlank()) label else stringResource(Res.string.chat_detail_line, label, barrier.reason)
}

/** The moon a goal stands under: half while it works, copper once it needs the user, full when done, dark while it waits. */
private val GoalControl.mark: WorldMark
    get() = when (phase) {
        GoalPhase.Active -> UNDER_WAY
        GoalPhase.Blocked -> WorldMark(1f, PhaseTone.NeedsYou)
        GoalPhase.Done -> OVER
        GoalPhase.Paused, GoalPhase.Waiting -> AT_REST
    }

private val LoopControl.mark: WorldMark get() = if (running) UNDER_WAY else if (status == "done") OVER else AT_REST

private val HeartbeatControl.mark: WorldMark get() = if (status == "paused") AT_REST else UNDER_WAY

private val UNDER_WAY = WorldMark(0.5f, PhaseTone.Working)
private val OVER = WorldMark(1f, PhaseTone.Lit)
private val AT_REST = WorldMark(0f, PhaseTone.Quiet)

/** Whether a loop's next run will come: the goal holds an active one back while it works. */
private val LoopControl.running: Boolean get() = status == "active" && !deferredByGoal

/** Whether a goal goes on with Resume: for a blocked one that follows its stored status, as Desktop has it. */
private val GoalControl.resumes: Boolean get() = phase == GoalPhase.Paused || phase == GoalPhase.Blocked && status == "paused"

/** What the sheet's one lit key does: it sets going again the first thing that was stopped. Nothing is lit while all runs. */
internal fun SessionControl.litAction(): ControlAction? = when {
    goal?.resumes == true -> ControlAction.GoalResume
    loop?.status == "paused" -> ControlAction.LoopResume
    heartbeat?.status == "paused" -> ControlAction.HeartbeatResume
    else -> null
}

@Composable
fun SessionControlSheet(
    visible: Boolean,
    control: SessionControl?,
    controller: SessionControlController,
    onAction: (ControlAction, String?, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val panel = controller.state.collectAsStateWithLifecycle().value
    SessionControlSheetView(visible, control, panel.busy, panel.error, onAction, onDismiss)
}

/** What the sheet's parts can do: [run] an action, or [ask] before one that ends something. One at a time ([busy]); [lit] is the one key that is lit. */
private class ControlKeys(
    val busy: ControlAction?,
    val lit: ControlAction?,
    val run: (ControlAction, String?, Int?) -> Unit,
    val ask: (ConfirmAction) -> Unit,
) {
    val free: Boolean get() = busy == null
}

/**
 * The goal, the loop and the heartbeat one under another, each with its name, how it stands and its own keys. Apart from
 * its controller, so previews can draw it from sample data.
 */
@Composable
internal fun SessionControlSheetView(
    visible: Boolean,
    control: SessionControl?,
    busy: ControlAction?,
    error: String?,
    onAction: (ControlAction, String?, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    // Kept while the sheet slides out, so it doesn't empty mid-animation.
    var shown by remember { mutableStateOf(control) }
    if (control != null) shown = control
    val use24Hour = uses24HourClock()
    var confirm by remember { mutableStateOf<ConfirmAction?>(null) }
    // A confirmation belongs to this showing: the sheet can close under it (the goal cleared on
    // another client), and it mustn't come back over whatever the next showing holds.
    LaunchedEffect(visible) { if (!visible) confirm = null }
    LunaChatSheet(visible = visible, onDismiss = onDismiss) {
        val current = shown ?: return@LunaChatSheet
        val keys = ControlKeys(busy, current.litAction(), run = onAction, ask = { confirm = it })
        TallSheet {
            SheetHead(stringResource(Res.string.chat_control_title), note = stringResource(Res.string.chat_control_subtitle))
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .then(if (LocalDesktopLayout.current) Modifier.heightIn(max = 560.dp) else Modifier)
                    .verticalScrollWithBar()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                current.goal?.let { GoalPart(it, use24Hour, keys) }
                current.loop?.let { LoopPart(it, use24Hour, keys) }
                current.heartbeat?.let { HeartbeatPart(it, keys) }
            }
            error?.let { CopyableOnDesktop { SheetNote(it, Modifier.padding(top = 12.dp), Theme[colors][danger]) } }
        }
        ConfirmControlAction(confirm, current.goal?.subgoals.orEmpty(), onDismiss = { confirm = null }, onAction = onAction)
    }
}

/** The sheet's confirmations, each saying what the action stops before it runs. */
private sealed interface ConfirmAction {
    val title: StringResource
    val message: Words
    val confirmLabel: StringResource

    data object ClearGoal : ConfirmAction {
        override val title = Res.string.chat_goal_clear_title
        override val message = Words.Of(Res.string.chat_goal_clear_message)
        override val confirmLabel = Res.string.chat_goal_clear
    }

    // The index isn't stored: the list may change under the open dialog, so it's resolved at confirm time.
    data class RemoveSubgoal(val text: String) : ConfirmAction {
        override val title = Res.string.chat_subgoal_remove_title
        override val message = Words.Of(Res.string.chat_subgoal_remove_message, listOf(text))
        override val confirmLabel = Res.string.common_remove
    }

    data object ClearSubgoals : ConfirmAction {
        override val title = Res.string.chat_subgoals_clear_title
        override val message = Words.Of(Res.string.chat_subgoals_clear_message)
        override val confirmLabel = Res.string.chat_clear_all
    }

    data object StopLoop : ConfirmAction {
        override val title = Res.string.chat_loop_stop_title
        override val message = Words.Of(Res.string.chat_wont_fire_again)
        override val confirmLabel = Res.string.chat_stop
    }

    data object ClearHeartbeat : ConfirmAction {
        override val title = Res.string.chat_heartbeat_clear_title
        override val message = Words.Of(Res.string.chat_wont_fire_again)
        override val confirmLabel = Res.string.chat_clear
    }
}

/** The 1-based index of [text] in [subgoals] (first match), null when it's no longer there. */
internal fun subgoalIndexOf(subgoals: List<String>, text: String): Int? =
    subgoals.indexOf(text).takeIf { it >= 0 }?.plus(1)

@Composable
private fun ConfirmControlAction(pending: ConfirmAction?, subgoals: List<String>, onDismiss: () -> Unit, onAction: (ControlAction, String?, Int?) -> Unit) {
    // Kept while the dialog fades out, so its text doesn't change under it.
    var shown by remember { mutableStateOf(pending) }
    if (pending != null) shown = pending
    val target = shown ?: return
    Dialog(
        visible = pending != null,
        onDismissRequest = onDismiss,
        title = stringResource(target.title),
        message = target.message.text(),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(
                stringResource(target.confirmLabel),
                onClick = {
                    onDismiss()
                    when (val it = pending) {
                        ConfirmAction.ClearGoal -> onAction(ControlAction.GoalClear, null, null)
                        // Resolve against the live list; if the text is gone, the dialog just closes.
                        is ConfirmAction.RemoveSubgoal -> subgoalIndexOf(subgoals, it.text)?.let { index ->
                            onAction(ControlAction.SubgoalRemove, null, index)
                        }
                        ConfirmAction.ClearSubgoals -> onAction(ControlAction.SubgoalClear, null, null)
                        ConfirmAction.StopLoop -> onAction(ControlAction.LoopStop, null, null)
                        ConfirmAction.ClearHeartbeat -> onAction(ControlAction.HeartbeatClear, null, null)
                        null -> {}
                    }
                },
                variant = ButtonVariant.Danger,
            )
        },
    )
}

@Composable
private fun GoalPart(goal: GoalControl, use24Hour: Boolean, keys: ControlKeys) {
    Part(stringResource(Res.string.chat_goal), stringResource(goalPhaseLabel(goal.phase)), goal.mark) {
        SelectionContainer {
            Text(goal.title, style = Theme[typography][headingStyle], color = Theme[colors][textColor], modifier = Modifier.inWords())
        }
        Progress(turnsLabel(goal.turnsUsed, goal.maxTurns)?.text(), goal.turnsUsed, goal.maxTurns)
        // The one line that matters now: what it's parked on, why it paused, or the judge's last word.
        val reason = goal.waitBarrier?.let { waitBarrierText(it, use24Hour) }
            ?: pausedReasonLabel(goal.pausedReason)
            ?: goal.lastReason?.takeIf { it.isNotBlank() }
        if (reason != null) {
            if (goal.phase == GoalPhase.Blocked) NeedsYou(reason) else Detail(reason, Theme[colors][textColor])
        }
        if (goal.contract.hasVisibleFields()) Contract(goal.contract)
        if (goal.subgoals.isNotEmpty() || goal.phase != GoalPhase.Done) Subgoals(goal, keys)
        if (goal.gates.isNotEmpty()) {
            Named(stringResource(Res.string.chat_goal_checks), leads = true) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { goal.gates.forEach { Check(it) } }
            }
        }
        PartKeys(
            ending = { EndingWords(stringResource(Res.string.chat_goal_clear), enabled = keys.free) { keys.ask(ConfirmAction.ClearGoal) } },
            keys = if (goal.phase == GoalPhase.Done) {
                null
            } else {
                {
                    if (goal.phase == GoalPhase.Waiting) PartKey(stringResource(Res.string.chat_resume_now), ControlAction.GoalUnwait, keys)
                    if (goal.resumes) {
                        PartKey(stringResource(Res.string.chat_resume), ControlAction.GoalResume, keys)
                    } else {
                        PartKey(stringResource(Res.string.chat_pause), ControlAction.GoalPause, keys)
                    }
                }
            },
        )
    }
}

/** What was agreed on the goal, a clause at a time. */
@Composable
private fun Contract(contract: GoalContract) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Clause(stringResource(Res.string.chat_contract_outcome), contract.outcome)
        if (contract.verification.isNotBlank()) {
            Named(stringResource(Res.string.chat_contract_verification)) { Command(contract.verification) }
        }
        Clause(stringResource(Res.string.chat_contract_constraints), contract.constraints)
        Clause(stringResource(Res.string.chat_contract_boundaries), contract.boundaries)
        Clause(stringResource(Res.string.chat_contract_stop_when), contract.stopWhen)
    }
}

@Composable
private fun Clause(name: String, words: String) {
    if (words.isBlank()) return
    Named(name) {
        CopyableOnDesktop { Text(words, style = Theme[typography][body], color = Theme[colors][textColor], modifier = Modifier.inWords()) }
    }
}

/** The goal's criteria, each removable, with the field that adds one (gone once the goal is done). */
@Composable
private fun Subgoals(goal: GoalControl, keys: ControlKeys) {
    val newSubgoal = rememberTextFieldState()
    // The field keeps what the user typed until the gateway confirms it: it's cleared only once the
    // submitted text shows up in the goal's sub-goals, so a failed add loses nothing.
    var submitted by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(goal.subgoals) {
        submitted?.takeIf { it in goal.subgoals }?.let {
            submitted = null
            if (newSubgoal.text.toString().trim() == it) newSubgoal.clearText()
        }
    }
    val add = { addSubgoal(newSubgoal, keys.busy, keys.run, onSubmitted = { submitted = it }) }
    Column {
        if (goal.subgoals.isNotEmpty()) {
            Named(stringResource(Res.string.chat_subgoals), leads = true) {
                Column { goal.subgoals.forEach { Subgoal(it, keys) } }
            }
        }
        if (goal.phase != GoalPhase.Done) {
            TextField(
                state = newSubgoal,
                placeholder = stringResource(Res.string.chat_subgoal_add_placeholder),
                onKeyboardAction = { add() },
                modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 4.dp),
                trailing = {
                    Button(
                        stringResource(Res.string.chat_add),
                        onClick = add,
                        modifier = Modifier.heightIn(min = MinTouchTarget),
                        variant = ButtonVariant.Ghost,
                        size = ButtonSize.Small,
                        enabled = keys.free && newSubgoal.text.isNotBlank(),
                        loading = keys.busy == ControlAction.SubgoalAdd,
                    )
                },
            )
        }
        if (goal.subgoals.size > 1) {
            Box(Modifier.padding(horizontal = LunaSheetCardEdge)) {
                EndingWords(stringResource(Res.string.chat_clear_all), enabled = keys.free) { keys.ask(ConfirmAction.ClearSubgoals) }
            }
        }
    }
}

/** One of the goal's criteria and the cross that takes it away. */
@Composable
private fun Subgoal(words: String, keys: ControlKeys) {
    Row(
        // The cross itself ends on the sheet's margin; the room for a finger round it goes past that.
        Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge - (MinTouchTarget - CROSS) / 2),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(words, style = Theme[typography][body], color = Theme[colors][textColor], modifier = Modifier.weight(1f).padding(vertical = 6.dp))
        // Named on hover on the desktop, as every icon button is.
        IconButton(
            Glyphs.X,
            contentDescription = stringResource(Res.string.chat_subgoal_remove),
            onClick = { keys.ask(ConfirmAction.RemoveSubgoal(words)) },
            enabled = keys.free,
            tint = Theme[colors][textTertiary],
            iconSize = CROSS,
        )
    }
}

private val CROSS = 18.dp

private fun addSubgoal(field: TextFieldState, busy: ControlAction?, onAction: (ControlAction, String?, Int?) -> Unit, onSubmitted: (String) -> Unit) {
    // The keyboard path bypasses the disabled Add button, so it has to respect busy on its own.
    if (busy != null) return
    val text = field.text.toString().trim()
    if (text.isEmpty()) return
    onSubmitted(text)
    onAction(ControlAction.SubgoalAdd, text, null)
}

/** A command the goal is measured by: what runs, how often it has, and what it last came back with. */
@Composable
private fun Check(gate: GoalGate) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Command(gate.command)
        Row(Modifier.inWords(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                gateAttemptsLabel(gate).text().replaceFirstChar { it.uppercase() },
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
                modifier = Modifier.weight(1f),
            )
            gate.lastExitCode?.takeIf { gate.attempts > 0 }?.let { exit ->
                Text(stringResource(Res.string.chat_gate_exit, exit), style = Theme[typography][bodySmall], color = Theme[colors][if (exit == 0) textSecondary else danger])
            }
        }
    }
}

/** What a machine is told to run, whole. */
@Composable
private fun Command(words: String) {
    Box(Modifier.padding(horizontal = LunaSheetCardEdge)) {
        Well {
            CopyableOnDesktop {
                Text(
                    words,
                    style = Theme[typography][code],
                    color = Theme[colors][textColor],
                    modifier = Modifier.padding(horizontal = LunaSheetRowEdge, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun LoopPart(loop: LoopControl, use24Hour: Boolean, keys: ControlKeys) {
    Part(stringResource(Res.string.chat_loop), stringResource(loopStateLabel(loop)), loop.mark) {
        Prompt(loop.prompt)
        val runs = runsLabel(loop.ticksFired, loop.times)?.text()
        if (loop.times > 0) Progress(runs, loop.ticksFired, loop.times)
        val cadence = if (loop.selfPaced) stringResource(Res.string.chat_loop_self_paced) else everyLabel(loop.intervalSeconds)?.text()
        val next = loopNextLabel(loop, use24Hour)?.text()
        Facts(
            listOfNotNull(cadence, next).joinToString(", ").replaceFirstChar { it.uppercase() },
            runs.takeIf { loop.times <= 0 },
            Modifier.inWords(),
        )
        if (loop.until.isNotBlank()) Detail(stringResource(Res.string.chat_loop_until, loop.until))
        if (loop.deferredByGoal) Detail(stringResource(Res.string.chat_loop_waits_for_goal), Theme[colors][textColor])
        if (loop.awaitingResponse) Detail(stringResource(Res.string.chat_loop_awaiting_reply))
        pausedReasonLabel(loop.pausedReason)?.let { Detail(it, Theme[colors][textColor]) }
        loop.lastStopReason?.takeIf { it.isNotBlank() }?.let { Detail(stringResource(Res.string.chat_loop_stopped_reason, it)) }
        val done = loop.status == "done"
        PartKeys(
            ending = if (done) null else { { EndingWords(stringResource(Res.string.chat_stop), enabled = keys.free) { keys.ask(ConfirmAction.StopLoop) } } },
            keys = {
                when (loop.status) {
                    "active" -> PartKey(stringResource(Res.string.chat_pause), ControlAction.LoopPause, keys)
                    "paused" -> PartKey(stringResource(Res.string.chat_resume), ControlAction.LoopResume, keys)
                    "done" -> PartKey(stringResource(Res.string.chat_dismiss), ControlAction.LoopStop, keys)
                }
            },
        )
    }
}

@Composable
private fun HeartbeatPart(heartbeat: HeartbeatControl, keys: ControlKeys) {
    val state = heartbeatStateLabel(heartbeat).text().replaceFirstChar { it.uppercase() }
    Part(stringResource(Res.string.chat_heartbeat), state, heartbeat.mark) {
        Prompt(heartbeat.prompt)
        val lastFired = when (val ago = relativeTime(heartbeat.lastFiredAt)) {
            "" -> ""
            "now" -> stringResource(Res.string.chat_heartbeat_fired_now)
            else -> stringResource(Res.string.chat_heartbeat_fired_ago, ago)
        }
        Facts(lastFired, firedLabel(heartbeat.fireCount)?.text(), Modifier.inWords())
        PartKeys(
            ending = { EndingWords(stringResource(Res.string.chat_clear), enabled = keys.free) { keys.ask(ConfirmAction.ClearHeartbeat) } },
            keys = {
                if (heartbeat.status == "paused") {
                    PartKey(stringResource(Res.string.chat_resume), ControlAction.HeartbeatResume, keys)
                } else {
                    PartKey(stringResource(Res.string.chat_pause), ControlAction.HeartbeatPause, keys)
                }
            },
        )
    }
}

/** On the sheet's text line, from margin to margin. */
private fun Modifier.inWords(): Modifier = fillMaxWidth().padding(horizontal = LunaSheetEdge)

/** One of the sheet's parts: its [name] in the serif, at the far end how it stands in words and as a moon, and under that all there is to it. */
@Composable
private fun Part(name: String, state: String, mark: WorldMark, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.inWords(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                style = groupNameStyle,
                color = sectionInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                state,
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            PhaseMark(mark.lit, tone = mark.tone)
        }
        content()
    }
}

/** What a loop or a heartbeat asks each time, as the user put it. */
@Composable
private fun Prompt(words: String) {
    if (words.isBlank()) return
    CopyableOnDesktop { Text(words, style = Theme[typography][section], color = Theme[colors][textColor], modifier = Modifier.inWords()) }
}

/** How many turns or runs of the [most] there are have been [used]: in [words], in per cent, and as a line. Without a cap, only the words. */
@Composable
private fun Progress(words: String?, used: Int, most: Int) {
    if (words == null && most <= 0) return
    Column(Modifier.inWords(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Facts(words.orEmpty(), if (most > 0) "${progressPercent(used, most)}%" else null)
        if (most > 0) ShareLine(used.toFloat() / most)
    }
}

/** Two facts on one line, the second one at its far end. */
@Composable
private fun Facts(first: String, last: String?, modifier: Modifier = Modifier) {
    if (first.isEmpty() && last == null) return
    val style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum, lnum")
    Beside(
        start = { if (first.isNotEmpty()) Text(first, style = style, color = Theme[colors][textSecondary]) },
        end = { if (last != null) Text(last, style = style, color = Theme[colors][textTertiary]) },
        modifier = modifier,
    )
}

/** Something more to know of a part, in [ink] where it is why the part stands still. A desktop selects it to copy. */
@Composable
private fun Detail(words: String, ink: Color = Theme[colors][textSecondary]) = CopyableOnDesktop { SheetNote(words, color = ink) }

/** Why nothing goes on without the user: the one thing here with a pane under it, and the copper moon that asks for them. */
@Composable
private fun NeedsYou(words: String) {
    LunaSheetCard(gold = true, padding = PaddingValues(horizontal = LunaSheetRowEdge, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PhaseMark(1f, Modifier.padding(top = 4.dp), tone = PhaseTone.NeedsYou)
            CopyableOnDesktop { Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textColor]) }
        }
    }
}

/** Something a part is made of, under its quiet [name], which is a heading where it [leads] a list. */
@Composable
private fun Named(name: String, leads: Boolean = false, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            name,
            style = Theme[typography][eyebrow],
            color = Theme[colors][textTertiary],
            modifier = Modifier.inWords().then(if (leads) Modifier.semantics { heading() } else Modifier),
        )
        content()
    }
}

/** What can be done with a part: its [keys], and at the far end the words that end it for good. */
@Composable
private fun PartKeys(ending: (@Composable () -> Unit)?, keys: (@Composable () -> Unit)?) {
    Beside(
        start = {
            if (keys != null) {
                FlowRow(
                    Modifier.padding(horizontal = LunaSheetRowEdge),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { keys() }
            } else {
                ending?.invoke()
            }
        },
        end = { if (keys != null) ending?.invoke() },
        modifier = Modifier.fillMaxWidth().padding(horizontal = LunaSheetCardEdge),
    )
}

/** A key of a part. It spins while its [action] is on its way. */
@Composable
private fun PartKey(words: String, action: ControlAction, keys: ControlKeys) {
    Button(
        words,
        onClick = { keys.run(action, null, null) },
        modifier = Modifier.heightIn(min = MinTouchTarget),
        variant = if (action == keys.lit) ButtonVariant.Primary else ButtonVariant.Secondary,
        enabled = keys.free,
        loading = keys.busy == action,
    )
}
