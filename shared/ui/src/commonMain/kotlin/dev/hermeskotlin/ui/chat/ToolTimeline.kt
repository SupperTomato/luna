package dev.hermeskotlin.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.TranscriptEvent
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.AlarmClock
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ShieldAlert
import dev.hermeskotlin.designsystem.icons.Wrench
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaMirrored
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val INLINE_TOOL_LIMIT = 10
private const val LIVE_TOOL_LIMIT = 4

/** The column a line's glyph and the moons under it stand in, on the transcript's margin, and the air before the words. */
internal val WorkMark = 20.dp
internal val WorkGap = 12.dp

/** The moon of one step. */
internal val WorkMoonSize = 14.dp

/** How far the light of a row under the pointer reaches past its words, which stay on the margin. */
private val WORK_LIGHT = 8.dp

internal val LocalOpenToolDetails = staticCompositionLocalOf<((String, String) -> Unit)?> { null }

/**
 * The finished calls of a reply: at rest one quiet line that says what was done, opened a timeline of moons. One run of
 * them ([Tools] splits a reply's).
 */
@Composable
internal fun ToolsRun(
    tools: List<ToolActivity>, messageKey: String, inlineDetails: Boolean = false, silent: Boolean = false,
    routine: TranscriptEvent.Routine? = null, reasoning: String? = null,
) {
    var expanded by rememberSaveable(messageKey) { mutableStateOf(false) }
    var selectedToolId by rememberSaveable(messageKey) { mutableStateOf<String?>(null) }
    val openToolDetails = LocalOpenToolDetails.current
    val icon = remember(tools) { tools.firstOrNull()?.let { toolIcon(it.name) } ?: Glyphs.Wrench }
    val total = remember(tools) { tools.mapNotNull { it.durationSeconds?.takeIf(::validToolDuration) }.takeIf { it.isNotEmpty() }?.sum() }
    val routineName = routine?.name
    // A long opened timeline offers a floating Close once the reader is deep in it.
    TranscriptCollapseSection(expanded, stringResource(Res.string.chat_close_activity), onClose = { expanded = false }) {
        Column {
            WorkLine(
                icon = if (routine != null) Glyphs.AlarmClock else icon,
                words = when {
                    routineName != null -> AnnotatedString(pluralStringResource(Res.plurals.moon_work_routine_ran, tools.size, routineName, tools.size))
                    silent -> AnnotatedString(pluralStringResource(Res.plurals.moon_work_silent_run, tools.size, tools.size))
                    // Hermes Desktop's words: "Explored 3 files, ran 2 commands" (ToolRunText.kt).
                    else -> toolRunWords(tools)
                },
                expanded = expanded,
                onClick = { expanded = !expanded },
            ) {
                if (!silent) total?.let {
                    Text(formatDuration(it), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1)
                }
            }
            // The run's pictures, seen without opening it (replyviews5/ToolImageStrip5.kt).
            if (!expanded && !silent) dev.hermeskotlin.ui.replyviews5.ToolRunGallery5(tools)
            if (expanded) {
                val told = routine?.body?.takeIf { it.isNotBlank() }
                if (told != null || !reasoning.isNullOrBlank()) {
                    Column(Modifier.padding(start = WorkMark + WorkGap, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (told != null) MarkdownText(told)
                        if (!reasoning.isNullOrBlank()) Reasoning(reasoning, streaming = false)
                    }
                }
                val limit = if (inlineDetails) tools.size else INLINE_TOOL_LIMIT
                // Keep early failures in a silent summary, with offsets measured from the first call.
                val visible = remember(tools, limit, silent) {
                    tools.indices.filter { it >= tools.size - limit || (silent && tools[it].failed) }
                }
                val offsets = remember(tools) { toolTimelineOffsets(tools) }
                EarlierSteps(tools.size - visible.size)
                visible.forEachIndexed { index, position ->
                    val tool = tools[position]
                    val hasPrevious = visible.getOrNull(index - 1) == position - 1
                    val hasNext = visible.getOrNull(index + 1) == position + 1
                    key(tool.id) {
                        if (inlineDetails) {
                            ToolRow(tool, messageKey, offsets[position], hasPrevious, hasNext)
                        } else {
                            StepRow(tool, offsets[position], hasPrevious, hasNext) {
                                if (openToolDetails != null) openToolDetails(messageKey, tool.id)
                                else selectedToolId = tool.id
                            }
                        }
                    }
                }
            }
        }
    }
    val selected = selectedToolId
    if (selected != null && openToolDetails == null) key(messageKey) {
        ToolDetailsViewer(tools, messageKey, selected) { selectedToolId = null }
    }
}

/** Older gateways can provide just a tool name and preview, without a result or timing. */
@Composable
internal fun SubagentActivityTimeline(activity: List<String>) {
    Column {
        activity.forEachIndexed { index, line ->
            StepRow(
                ToolActivity(id = "activity-$index", name = line.substringBefore(':').trim(), detail = line),
                offset = null, hasPrevious = index > 0, hasNext = index < activity.lastIndex,
                title = line.trim(), titleMaxLines = Int.MAX_VALUE, onClick = null,
            )
        }
    }
}

/** Keep the latest calls visible while the reply is streaming. The first tap on one shows a line of what came of it. */
@Composable
internal fun LiveSteps(tools: List<ToolActivity>, messageKey: String) {
    if (tools.isEmpty()) return

    val earlier = (tools.size - LIVE_TOOL_LIMIT).coerceAtLeast(0)
    val offsets = remember(tools) { toolTimelineOffsets(tools) }
    val openToolDetails = LocalOpenToolDetails.current
    var selectedToolId by rememberSaveable(messageKey) { mutableStateOf<String?>(null) }

    Column {
        EarlierSteps(earlier)
        for (index in earlier..tools.lastIndex) {
            val tool = tools[index]
            key(tool.id) {
                var expanded by rememberSaveable { mutableStateOf(false) }
                val title = toolStepTitle(tool)
                StepRow(
                    tool, offsets[index], hasPrevious = index > earlier, hasNext = index < tools.lastIndex,
                    title = title,
                    titleMaxLines = 1,
                    preview = if (expanded) liveToolPreview(tool, title) else null,
                    onCollapse = if (expanded) ({ expanded = false }) else null,
                    clickLabel = if (expanded) Res.string.chat_tool_details_page else Res.string.chat_show_details,
                ) {
                    if (!expanded) expanded = true
                    else if (openToolDetails != null) openToolDetails(messageKey, tool.id)
                    else selectedToolId = tool.id
                }
            }
        }
    }
    val selected = selectedToolId
    if (selected != null && openToolDetails == null) key(messageKey) {
        ToolDetailsViewer(tools, messageKey, selected) { selectedToolId = null }
    }
}

/** How many steps came before the ones shown; the details page has them all. */
@Composable
private fun EarlierSteps(count: Int) {
    if (count > 0) Text(
        pluralStringResource(Res.plurals.chat_earlier_steps, count, count),
        style = Theme[typography][caption],
        color = Theme[colors][textTertiary],
        modifier = Modifier.padding(start = WorkMark + WorkGap, bottom = 4.dp),
    )
}

@Composable
private fun liveToolPreview(tool: ToolActivity, title: String): String {
    if (tool.risk != null) return stringResource(Res.string.chat_tool_risk)
    val given = remember(tool) { toolDone(tool).detail }
    return sequenceOf(tool.summary, tool.output, tool.diff)
        .mapNotNull { it?.let(::stripAnsi)?.lineSequence()?.firstOrNull(String::isNotBlank)?.trim()?.take(240) }
        .firstOrNull { it != title && it != given }
        ?: stringResource(when {
            tool.failed -> Res.string.chat_tool_failed
            tool.running -> Res.string.chat_tool_still_running
            tool.completed -> Res.string.chat_tool_no_output
            else -> Res.string.chat_tool_completion_unknown
        })
}

/** How a piece of work stands, as its moon shows it. */
internal enum class WorkState { Waiting, UnderWay, NeedsYou, Done, Failed, Unknown }

/**
 * The moon of a piece of work: dark while it waits its turn, half and cool while it is under way, full once it is done,
 * copper when it waits for the user. One that failed stays dark, and the words beside it say why; one whose end nobody
 * saw is full but quiet. Silent, since the row it stands in says how it is. Of several under way at once in one place
 * only one [breathes].
 */
@Composable
internal fun WorkMoon(state: WorkState, modifier: Modifier = Modifier, size: Dp = WorkMoonSize, breathes: Boolean = true) {
    val mark = state.mark()
    PhaseMark(mark.lit, if (breathes && state == WorkState.UnderWay) modifier.lunaBreath() else modifier, size, mark.tone)
}

/** How much of the moon is lit in each state, and in which light: a [WorkMoon]'s, or the one a subagent's world wears. */
internal fun WorkState.mark(): WorldMark = when (this) {
    WorkState.UnderWay -> WorldMark(0.5f, PhaseTone.Working)
    WorkState.NeedsYou -> WorldMark(1f, PhaseTone.NeedsYou)
    WorkState.Done -> WorldMark(1f, PhaseTone.Lit)
    WorkState.Unknown -> WorldMark(1f, PhaseTone.Quiet)
    WorkState.Waiting, WorkState.Failed -> WorldMark(0f, PhaseTone.Quiet)
}

/** Dims and brightens slowly, like a breath, what is under way; it holds still where motion isn't wanted. */
@Composable
internal fun Modifier.lunaBreath(): Modifier {
    if (!lunaMotionAllowed()) return this
    val breath = rememberInfiniteTransition(label = "breath").animateFloat(
        initialValue = 1f,
        targetValue = 0.4f,
        animationSpec = infiniteRepeatable(tween(BREATH_MILLIS), RepeatMode.Reverse),
        label = "breath",
    )
    return graphicsLayer { alpha = breath.value }
}

private const val BREATH_MILLIS = 1_600

/** Whole seconds since [startedAtMillis], counted on the second itself, so none is skipped or shown twice. */
@Composable
internal fun secondsSince(startedAtMillis: Long): Long {
    var now by remember(startedAtMillis) { mutableStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(startedAtMillis) {
        while (true) {
            val current = Clock.System.now().toEpochMilliseconds()
            now = current
            delay(1_000L - (current - startedAtMillis).coerceAtLeast(0L) % 1_000L)
        }
    }
    return ((now - startedAtMillis) / 1_000L).coerceAtLeast(0L)
}

/**
 * One quiet line on the transcript's margin that opens something: a glyph in two tones, plain [words] and a small arrow
 * right after them, with [trailing] at the line's end. No pill and no border: a long chat holds hundreds, and it is
 * the reply that is read. [expanded] says whether what it opens is open under it; null when it opens elsewhere.
 * Something that is under way has its [moon] in the glyph's place, and [said] tells a screen reader so. [tint] is the
 * glyph's own.
 */
@Composable
internal fun WorkLine(
    icon: ImageVector,
    words: AnnotatedString,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean? = null,
    clickLabel: String? = null,
    maxLines: Int = 2,
    moon: WorkState? = null,
    said: String? = null,
    tint: Color = Theme[colors][textTertiary],
    trailing: @Composable () -> Unit = {},
) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val state = listOfNotNull(expanded?.let { stringResource(if (it) Res.string.chat_expanded else Res.string.chat_collapsed) }, said).joinToString(", ")
    Row(
        modifier
            .fillMaxWidth()
            .reach(WORK_LIGHT, WORK_LIGHT)
            .clip(shape)
            .handCursor()
            .clickable(
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][textSecondary], shape),
                onClickLabel = clickLabel,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { if (state.isNotEmpty()) stateDescription = state }
            .heightIn(min = MinTouchTarget)
            // Two lines still fit the row's height, so a failure at the end of the sentence isn't cut off.
            .padding(horizontal = WORK_LIGHT, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(WorkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (moon != null) WorkMoon(moon, Modifier.padding(horizontal = (WorkMark - WorkMoonSize) / 2))
        else TintedIcon(icon, tint, Modifier.size(WorkMark), TintedIconSize.Small)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                words,
                modifier = Modifier.weight(1f, fill = false),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
            UnstyledIcon(
                if (expanded == true) Glyphs.ChevronDown else Glyphs.ChevronRight,
                contentDescription = null,
                tint = Theme[colors][textTertiary],
                modifier = Modifier.size(12.dp).lunaMirrored(),
            )
        }
        trailing()
    }
}

/** The hairline from one moon to the next, broken where the steps between aren't shown. [middle] is where the moon stands. */
@Composable
internal fun BoxScope.WorkRail(middle: Dp, hasPrevious: Boolean, hasNext: Boolean) {
    if (!hasPrevious && !hasNext) return
    val ink = Theme[colors][strokeStrong]
    Canvas(Modifier.matchParentSize()) {
        val inset = (WorkMark / 2).toPx()
        val x = if (layoutDirection == LayoutDirection.Ltr) inset else size.width - inset
        val air = (WorkMoonSize / 2 + 4.dp).toPx()
        if (hasPrevious) drawLine(ink, Offset(x, 0f), Offset(x, middle.toPx() - air), 1.dp.toPx())
        if (hasNext) drawLine(ink, Offset(x, middle.toPx() + air), Offset(x, size.height), 1.dp.toPx())
    }
}

/** The light of a row under the pointer: it reaches past the words, while they and the target stay on the transcript's lines. */
@Composable
internal fun BoxScope.WorkLight(interaction: MutableInteractionSource) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    Box(
        Modifier.matchParentSize().reach(WORK_LIGHT, WORK_LIGHT).clip(shape)
            .indication(interaction, rememberHoverIndication(Theme[colors][textSecondary], shape)),
    )
}

private fun validToolDuration(value: Double) = value.isFinite() && value >= 0

private fun ToolActivity.workState(): WorkState = when {
    running -> WorkState.UnderWay
    failed -> WorkState.Failed
    completed -> WorkState.Done
    else -> WorkState.Unknown
}

@Composable
private fun ToolActivity.statusLabel() = stringResource(when {
    failed -> Res.string.chat_tool_failed
    running -> Res.string.chat_tool_still_running
    completed -> Res.string.chat_tool_completed
    else -> Res.string.chat_tool_completion_unknown
})

/**
 * One step of the timeline: its moon, what was done, and how long that took at the line's end. The title's first line
 * stands in the middle of a touch target whatever the text size, its moon level with it, and a longer step grows
 * downwards from there. Under it, [preview] or the word that it failed; [current] is the step in hand, or one opened.
 */
@Composable
internal fun StepRow(
    tool: ToolActivity,
    offset: String?,
    hasPrevious: Boolean,
    hasNext: Boolean,
    modifier: Modifier = Modifier,
    title: String = toolStepTitle(tool),
    titleMaxLines: Int = 2,
    current: Boolean = tool.running,
    preview: String? = null,
    extras: Boolean = true,
    onCollapse: (() -> Unit)? = null,
    clickLabel: StringResource = Res.string.chat_tool_details_page,
    onClick: (() -> Unit)?,
) {
    val status = tool.statusLabel()
    val interaction = remember { MutableInteractionSource() }
    val line = Theme[typography][bodySmall].lineHeightDp()
    val above = ((MinTouchTarget - line) / 2).coerceAtLeast(6.dp)
    val middle = above + line / 2
    val click = if (onClick == null) Modifier else Modifier.handCursor()
        .clickable(interaction, indication = null, onClickLabel = stringResource(clickLabel), role = Role.Button, onClick = onClick)
    Box(modifier) {
        WorkRail(middle, hasPrevious, hasNext)
        if (onClick != null) WorkLight(interaction)
        WorkMoon(tool.workState(), Modifier.padding(start = (WorkMark - WorkMoonSize) / 2, top = middle - WorkMoonSize / 2))
        Column(
            Modifier.fillMaxWidth()
                .heightIn(min = MinTouchTarget)
                .then(click)
                .semantics(mergeDescendants = true) { stateDescription = status }
                .padding(start = WorkMark + WorkGap, top = above, bottom = 10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Text(
                    title, Modifier.weight(1f).alignByBaseline(), style = Theme[typography][bodySmall],
                    color = Theme[colors][if (current) text else textSecondary],
                    maxLines = titleMaxLines, overflow = TextOverflow.Ellipsis,
                )
                CollapseArrow(onCollapse, line)
                if (tool.risk != null) {
                    UnstyledIcon(
                        Glyphs.ShieldAlert, stringResource(Res.string.chat_tool_suspicious), tint = Theme[colors][warning],
                        modifier = Modifier.padding(top = ((line - 16.dp) / 2).coerceAtLeast(0.dp)).size(16.dp),
                    )
                }
                if (offset != null) Text(
                    offset, Modifier.alignByBaseline(), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1,
                )
                // Beside offsets the times keep a column of their own.
                StepTime(tool, Modifier.alignByBaseline().widthIn(min = if (offset != null) 32.dp else 0.dp))
            }
            when {
                preview != null -> Text(
                    preview, Modifier.padding(top = 2.dp), style = Theme[typography][bodySmall],
                    color = Theme[colors][if (tool.failed) danger else textSecondary],
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                // The row's state says it to a screen reader.
                tool.failed -> Text(status, Modifier.padding(top = 2.dp).clearAndSetSemantics {}, style = Theme[typography][bodySmall], color = Theme[colors][danger])
            }
            // A running call's progress and the pictures it looks at (replyviews5/ToolRowExtras5.kt).
            if (extras) dev.hermeskotlin.ui.replyviews5.ToolRowExtras5(tool)
        }
    }
}

/** Folds an opened step again, while the row itself goes on to its details. It turns as it comes and fades as it goes. */
@Composable
private fun CollapseArrow(onCollapse: (() -> Unit)?, line: Dp) {
    AnimatedVisibility(
        visible = onCollapse != null,
        enter = EnterTransition.None,
        exit = fadeOut(tween(durationMillis = 90, delayMillis = 130)),
    ) {
        val rotation by transition.animateFloat(
            transitionSpec = { tween(durationMillis = 130) },
            label = "tool preview chevron",
        ) { if (it == EnterExitState.Visible) 90f else 0f }
        val label = stringResource(Res.string.chat_hide_details)
        Box(
            // A full target over the one line it's drawn on.
            Modifier.lunaReachOver((MinTouchTarget - line) / 2).size(MinTouchTarget).then(
                if (onCollapse != null) Modifier
                    .handCursor()
                    .clickable(role = Role.Button, onClick = onCollapse)
                    .semantics { contentDescription = label }
                else Modifier,
            ),
            contentAlignment = Alignment.Center,
        ) {
            UnstyledIcon(
                Glyphs.ChevronRight, contentDescription = null, tint = Theme[colors][textSecondary],
                modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = rotation },
            )
        }
    }
}

/** How long a step took. While it runs, how long it has been at it, counting, which a screen reader is spared. */
@Composable
internal fun StepTime(tool: ToolActivity, modifier: Modifier = Modifier) {
    val took = tool.durationSeconds?.takeIf(::validToolDuration)
    if (took != null) {
        Text(stepDuration(took), modifier, style = Theme[typography][caption], color = Theme[colors][textTertiary], textAlign = TextAlign.End, maxLines = 1)
        return
    }
    val started = tool.startedAt?.takeIf { tool.running && it.isFinite() } ?: return
    val seconds = secondsSince((started * 1_000).toLong())
    // More than a day is a clock that was set since, not a step that took that long.
    if (seconds < SECONDS_A_DAY) Text(
        runningTime(seconds), modifier.clearAndSetSemantics {}, style = Theme[typography][caption], color = PhaseTone.Working.color(),
        textAlign = TextAlign.End, maxLines = 1,
    )
}

private const val SECONDS_A_DAY = 86_400L

/** A step's time to the tenth, "0.4s"; past a minute the tenths say nothing. */
private fun stepDuration(seconds: Double): String {
    if (seconds >= 60) return formatDuration(seconds)
    val tenths = (seconds * 10).roundToLong()
    return "${tenths / 10}.${tenths % 10}s"
}

/**
 * Every step of a run on a page of its own, each opening in place to what went in and what came out. [docked] is the pane
 * beside a desktop's chat; otherwise the page covers the screen.
 */
@Composable
internal fun ToolDetailsViewer(
    tools: List<ToolActivity>,
    messageKey: String,
    selectedToolId: String,
    docked: Boolean = false,
    showBack: Boolean = !docked,
    onDismiss: () -> Unit,
) {
    var expandedIds by rememberSaveable { mutableStateOf(arrayOf(selectedToolId)) }
    val selectedRow = remember { BringIntoViewRequester() }
    val offsets = remember(tools) { toolTimelineOffsets(tools) }
    LaunchedEffect(selectedToolId) {
        if (selectedToolId !in expandedIds) expandedIds = expandedIds + selectedToolId
        withFrameNanos { }
        selectedRow.bringIntoView()
    }
    val focus = remember { FocusRequester() }
    PlatformBackHandler(enabled = docked, onBack = onDismiss)
    LaunchedEffect(docked) { if (docked) focus.requestFocus() }
    val page = @Composable {
        Column(
            Modifier.fillMaxSize().background(Theme[colors][background])
                .then(if (docked) Modifier.focusRequester(focus).focusable() else Modifier.windowInsetsPadding(WindowInsets.safeDrawing)),
        ) {
            LunaPageHead(stringResource(Res.string.chat_tool_details_page), onBack = if (showBack) onDismiss else null, large = false) {
                if (!showBack) IconButton(Glyphs.X, stringResource(Res.string.chat_close), onDismiss)
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScrollWithBar().padding(start = PageGutter, end = PageGutter, bottom = 24.dp)) {
                tools.forEachIndexed { index, tool ->
                    key(tool.id) {
                        val expanded = tool.id in expandedIds
                        StepRow(
                            tool, offsets[index], hasPrevious = index > 0, hasNext = index < tools.lastIndex,
                            modifier = if (tool.id == selectedToolId) Modifier.bringIntoViewRequester(selectedRow) else Modifier,
                            titleMaxLines = 3,
                            current = expanded,
                            extras = false,
                            clickLabel = if (expanded) Res.string.chat_hide_details else Res.string.chat_show_details,
                        ) {
                            expandedIds = if (expanded) expandedIds.filterNot { it == tool.id }.toTypedArray()
                            else expandedIds + tool.id
                        }
                        if (expanded) StepDetails(tool, messageKey)
                    }
                }
            }
        }
    }
    if (docked) page() else Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) { page() }
}

/** What an opened step of the details page holds; one that gave nothing back says so. */
@Composable
private fun StepDetails(tool: ToolActivity, messageKey: String) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToolDetailsContent(tool, messageKey)
        if (tool.savedOutput == null && tool.output.isNullOrBlank() && tool.diff.isNullOrBlank()) {
            val summary = tool.summary?.takeIf { it.isNotBlank() }
                ?: if (tool.running) null else stringResource(Res.string.chat_tool_no_output)
            summary?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
        }
    }
}

/** A relative offset needs the live receipt time of both this call and the first listed call. */
internal fun toolTimelineOffsets(tools: List<ToolActivity>): List<String?> {
    val origin = tools.firstOrNull()?.startedAt?.takeIf(Double::isFinite)
    return tools.map { tool ->
        val start = tool.startedAt?.takeIf(Double::isFinite)
        if (origin == null || start == null || start < origin) null else {
            val tenths = ((start - origin) * 10).roundToLong()
            val seconds = tenths / 10
            when {
                seconds >= 3600 -> "+${seconds / 3600}h ${seconds / 60 % 60}m"
                seconds >= 60 -> "+${seconds / 60}m ${seconds % 60}s"
                else -> "+$seconds.${tenths % 10}s"
            }
        }
    }
}
