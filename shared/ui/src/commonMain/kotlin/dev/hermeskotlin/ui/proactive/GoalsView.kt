package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.proactive.ProactiveGoal
import dev.hermeskotlin.core.proactive.ProactiveGoalsApi
import dev.hermeskotlin.core.proactive.ProactiveGoalsResult
import dev.hermeskotlin.core.proactive.ProactiveMilestone
import dev.hermeskotlin.core.proactive.proactiveMeasure
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Target
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.bots.DialogBody
import dev.hermeskotlin.ui.bots.FormHeading
import dev.hermeskotlin.ui.inbox.LunaFeedEmpty
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.LunaFeedLabel
import dev.hermeskotlin.ui.inbox.LunaFeedSkeleton
import dev.hermeskotlin.ui.inbox.lunaFeedKey
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Goals tracked across chats, from the kyllene-proactive gateway plugin: the user's own and the ones the agent set
 * itself, each a moon as full as the goal is far. One opens with its milestones to tick, a chat about it, and what can be
 * done with it. Without the plugin the page says what's missing.
 */
@Composable
internal fun GoalsView(gateway: GatewayUrl, opener: ProactiveOpener, onBack: () -> Unit) {
    val api = remember { proactiveKoin<ProactiveGoalsApi>() } ?: return TodayUnavailable(TodayTab.Goals, onBack)
    val scope = rememberCoroutineScope()
    var result by remember(gateway) { mutableStateOf<ProactiveGoalsResult?>(null) }
    var loads by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<ProactiveGoal?>(null) }
    var opened by remember(gateway) { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<ProactiveGoal?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(gateway, loads) { result = api.list(gateway) }

    fun save(goal: ProactiveGoal) = scope.launch {
        val done = if (goal.id.isBlank()) api.create(gateway, goal) else api.update(gateway, goal)
        problem = if (done is ApiResult.Success) null else (done as? ApiResult.Failed)?.message ?: done.toString()
        loads++
    }
    val add = { editing = ProactiveGoal(title = "") }
    val goals = (result as? ProactiveGoalsResult.Loaded)?.goals
    TodaySubpage(
        TodayTab.Goals,
        onBack,
        subtitle = stringResource(Res.string.luna_today_goals_detail),
        scrolls = result == null || !goals.isNullOrEmpty(),
        // A page without goals has the key in it.
        actions = { if (!goals.isNullOrEmpty()) IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.proactive_goals_add), onClick = add) },
    ) {
        TodayProblem(problem)
        when (val r = result) {
            null -> LunaFeedSkeleton(cards = 2, rows = 2, inset = false)
            ProactiveGoalsResult.NoPlugin ->
                LunaFeedEmpty(stringResource(Res.string.proactive_goals_no_plugin), stringResource(Res.string.proactive_goals_no_plugin_detail), icon = Glyphs.Target)
            is ProactiveGoalsResult.Failed -> TodayOffline { loads++ }
            is ProactiveGoalsResult.Loaded -> if (r.goals.isEmpty()) {
                LunaFeedEmpty(stringResource(Res.string.proactive_goals_none), stringResource(Res.string.proactive_goals_none_agent), icon = Glyphs.Target) {
                    Button(stringResource(Res.string.proactive_goals_add), onClick = add)
                }
            } else {
                GoalsList(r.goals, onOpen = { opened = it.id })
            }
        }
    }
    GoalSheet(
        goals?.firstOrNull { it.id == opened },
        problem = problem,
        onDismiss = { opened = null },
        onSave = { save(it) },
        onDiscuss = {
            opened = null
            discuss(opener, it)
        },
        onEdit = {
            opened = null
            editing = it
        },
        onDelete = {
            opened = null
            deleting = it
        },
    )
    editing?.let { goal ->
        GoalEditor(goal, onDismiss = { editing = null }, onSave = { save(it); editing = null })
    }
    deleting?.let { goal ->
        Dialog(
            visible = true,
            onDismissRequest = { deleting = null },
            title = stringResource(Res.string.proactive_apps_delete_title, goal.title),
            message = stringResource(Res.string.moon_feed_goal_delete_detail),
            actions = {
                Button(stringResource(Res.string.proactive_cancel), onClick = { deleting = null }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.proactive_delete), variant = ButtonVariant.Danger, onClick = {
                    deleting = null
                    scope.launch {
                        api.delete(gateway, goal.id)
                        loads++
                    }
                })
            },
        )
    }
}

private fun discuss(opener: ProactiveOpener, goal: ProactiveGoal) {
    val text = buildString {
        append("About my goal \"").append(goal.title).append("\"")
        goal.status?.let { append(" (now: ").append(it).append(')') }
        append(": ")
    }
    opener.open(goal.lead, null, goal.title, ComposeDraft(text, start = DraftStart.Typing))
}

/** The goals under whose they are: the user's own, the agent's, and those that are done or dropped. */
@Composable
internal fun GoalsList(goals: List<ProactiveGoal>, onOpen: (ProactiveGoal) -> Unit) {
    val (active, closed) = goals.partition { it.state == "active" }
    val (agent, mine) = active.partition { it.byAgent }
    LunaFeedLabel(stringResource(Res.string.proactive_goals_mine))
    if (mine.isEmpty()) TodayNote(stringResource(Res.string.proactive_goals_none))
    for (goal in mine) key(goal.id) { GoalLine(goal, onOpen) }
    LunaFeedLabel(stringResource(Res.string.proactive_goals_tracking), Modifier.padding(top = 12.dp))
    if (agent.isEmpty()) TodayNote(stringResource(Res.string.proactive_goals_none_agent))
    for (goal in agent) key(goal.id) { GoalLine(goal, onOpen) }
    if (closed.isEmpty()) return
    LunaFeedLabel(stringResource(Res.string.proactive_goals_closed), Modifier.padding(top = 12.dp))
    for (goal in closed) key(goal.id) { GoalLine(goal, onOpen) }
}

/** One goal: its moon, what it is and how far in figures, and in quiet lines where it stands. */
@Composable
private fun GoalLine(goal: ProactiveGoal, onOpen: (ProactiveGoal) -> Unit) {
    val open = goal.state == "active"
    Row(
        Modifier.lunaFeedKey({ onOpen(goal) }, label = stringResource(Res.string.sessions_open)).heightIn(min = 56.dp).padding(horizontal = LunaFeedInset, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
    ) {
        PhaseMark(goal.lit(), size = LunaMarkColumn, tone = goal.tone())
        Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(goal.title, style = lunaRowWords, color = Theme[colors][if (open) text else textSecondary], modifier = Modifier.weight(1f).alignByBaseline())
                goal.progress?.takeIf { open }?.let {
                    Text(percent(it), style = Theme[typography][caption], color = Theme[colors][textTertiary], singleLine = true, modifier = Modifier.alignByBaseline())
                }
            }
            val quiet = Theme[typography][bodySmall]
            if (open) goal.status?.let { Text(it, style = quiet, color = Theme[colors][textSecondary]) }
            val facts = if (open) goalFacts(goal) else stringResource(if (goal.state == "done") Res.string.proactive_goals_state_done else Res.string.proactive_goals_state_dropped)
            if (facts.isNotEmpty()) Text(facts, style = quiet, color = Theme[colors][textTertiary])
        }
    }
}

/** How much of a goal's moon is lit: as far as it is, whole once it is done, none of one that was dropped. */
internal fun ProactiveGoal.lit(): Float = when (state) {
    "done" -> 1f
    "dropped" -> 0f
    else -> (progress ?: 0.0).toFloat()
}

/** The agent's own goals are lit as what Hermes sees to by itself is everywhere. */
private fun ProactiveGoal.tone(): PhaseTone = if (byAgent) PhaseTone.Working else PhaseTone.Lit

@Composable
private fun percent(far: Double): String = stringResource(Res.string.moon_feed_percent, (far * 100).roundToInt())

/** What is known of a goal beside its status, in one line: how [far] it is where that isn't said beside it, its measure, when it is due and who leads it. */
@Composable
private fun goalFacts(goal: ProactiveGoal, far: Boolean = false): String = listOfNotNull(
    goal.progress?.takeIf { far }?.let { percent(it) },
    proactiveMeasure(goal),
    goal.due?.let { stringResource(Res.string.moon_feed_goal_due, it) },
    goal.lead?.let { stringResource(Res.string.moon_feed_goal_led_by, it) },
).joinToString(", ").replaceFirstChar { it.uppercase() }

/**
 * A goal by itself, over the list: the Moon as full as it is far, what done looks like, its milestones to tick, and what
 * can be done with it. The [goal] is null once it has been closed or is gone.
 */
@Composable
private fun GoalSheet(
    goal: ProactiveGoal?,
    problem: String?,
    onDismiss: () -> Unit,
    onSave: (ProactiveGoal) -> Unit,
    onDiscuss: (ProactiveGoal) -> Unit,
    onEdit: (ProactiveGoal) -> Unit,
    onDelete: (ProactiveGoal) -> Unit,
) {
    // Kept while the sheet slides away, so it doesn't empty as it goes.
    var shown by remember { mutableStateOf(goal) }
    if (goal != null) shown = goal
    BottomSheet(visible = goal != null, onDismiss = onDismiss) {
        val g = shown ?: return@BottomSheet
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) {
            Row(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(g.title, style = Theme[typography][dev.hermeskotlin.designsystem.heading], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
                    val facts = goalFacts(g, far = true)
                    if (facts.isNotEmpty()) Text(facts, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                    g.status?.let { Text(it, style = Theme[typography][body], color = Theme[colors][textSecondary]) }
                }
                RealMoon(72.dp, phase = remember(g) { goalMoon(g.lit().toDouble()) })
            }
            g.detail?.let {
                FormHeadingLine(stringResource(Res.string.proactive_goals_detail_label))
                Text(it, style = Theme[typography][body], color = Theme[colors][text], modifier = Modifier.padding(horizontal = SheetGutter))
            }
            if (g.milestones.isNotEmpty()) {
                FormHeadingLine(stringResource(Res.string.moon_feed_goal_milestones))
                g.milestones.forEachIndexed { i, milestone -> MilestoneLine(milestone, onTick = { onSave(g.ticked(i)) }) }
            }
            if (problem != null) Text(problem, style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = Modifier.padding(horizontal = SheetGutter, vertical = 6.dp))
            Spacer(Modifier.height(10.dp))
            SheetAction(stringResource(Res.string.proactive_goals_edit), Glyphs.Pencil, onClick = { onEdit(g) })
            SheetAction(stringResource(Res.string.proactive_delete), Glyphs.Trash2, onClick = { onDelete(g) }, destructive = true)
        }
        Button(stringResource(Res.string.proactive_discuss), onClick = { onDiscuss(g) }, modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 12.dp, bottom = 16.dp))
    }
}

/** What a part of a goal's sheet is about. */
@Composable
private fun FormHeadingLine(words: String) = Box(Modifier.padding(start = SheetGutter, end = SheetGutter, top = 10.dp, bottom = 4.dp)) { FormHeading(words) }

/** A step on the way, which a tap ticks or takes back: a full moon once it is done. */
@Composable
private fun MilestoneLine(milestone: ProactiveMilestone, onTick: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SheetGutter - LunaFeedInset)
            .clip(shape)
            .handCursor()
            .toggleable(milestone.done, interactionSource = null, indication = rememberHoverIndication(Theme[colors][text], shape), role = Role.Checkbox) { onTick() }
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaFeedInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(LunaMarkColumn), contentAlignment = Alignment.CenterStart) { PhaseMark(if (milestone.done) 1f else 0f, size = 18.dp) }
        Text(milestone.title, style = Theme[typography][body], color = Theme[colors][if (milestone.done) textTertiary else text], modifier = Modifier.weight(1f))
    }
}

/** This goal with its [index]th milestone ticked, or no longer. */
internal fun ProactiveGoal.ticked(index: Int): ProactiveGoal =
    copy(milestones = milestones.mapIndexed { i, m -> if (i == index) m.copy(done = !m.done) else m })

/** The waxing Moon with [lit] of its face (0 to 1) in the light. */
internal fun goalMoon(lit: Double): MoonPhase = MoonPhase.ofAge(acos(1 - 2 * lit.coerceIn(0.0, 1.0)) / (2 * PI) * MoonPhase.SYNODIC_DAYS)

@Composable
private fun GoalEditor(goal: ProactiveGoal, onDismiss: () -> Unit, onSave: (ProactiveGoal) -> Unit) {
    val title = remember(goal) { TextFieldState(goal.title) }
    val detail = remember(goal) { TextFieldState(goal.detail.orEmpty()) }
    val current = remember(goal) { TextFieldState(goal.current?.let(::number).orEmpty()) }
    val target = remember(goal) { TextFieldState(goal.target?.let(::number).orEmpty()) }
    val unit = remember(goal) { TextFieldState(goal.unit.orEmpty()) }
    val milestones = remember(goal) { TextFieldState(goal.milestones.joinToString("\n") { it.title }) }
    var owner by remember(goal) { mutableStateOf(goal.owner) }
    var state by remember(goal) { mutableStateOf(goal.state) }
    val owners = mapOf("user" to stringResource(Res.string.proactive_goals_mine), "agent" to stringResource(Res.string.proactive_goals_tracking))
    val states = mapOf(
        "active" to stringResource(Res.string.proactive_goals_state_active),
        "done" to stringResource(Res.string.proactive_goals_state_done),
        "dropped" to stringResource(Res.string.proactive_goals_state_dropped),
    )
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(if (goal.id.isBlank()) Res.string.proactive_goals_add else Res.string.proactive_goals_edit),
        actions = {
            Button(stringResource(Res.string.proactive_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.proactive_save), enabled = title.text.isNotBlank(), onClick = {
                val done = goal.milestones.associate { it.title to it.done }
                onSave(
                    goal.copy(
                        title = title.text.toString().trim(),
                        detail = detail.text.toString().trim().ifBlank { null },
                        current = current.text.toString().toDoubleOrNull(),
                        target = target.text.toString().toDoubleOrNull(),
                        unit = unit.text.toString().trim().ifBlank { null },
                        milestones = milestones.text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { ProactiveMilestone(it, done[it] ?: false) },
                        owner = owner,
                        state = state,
                    ),
                )
            })
        },
    ) {
        DialogBody {
            TextField(title, label = stringResource(Res.string.proactive_goals_title_label), autofocus = true)
            TextField(detail, label = stringResource(Res.string.proactive_goals_detail_label), singleLine = false, maxLines = 4)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(current, label = stringResource(Res.string.proactive_goals_current), modifier = Modifier.weight(1f))
                TextField(target, label = stringResource(Res.string.proactive_goals_target), modifier = Modifier.weight(1f))
                TextField(unit, label = stringResource(Res.string.proactive_goals_unit), modifier = Modifier.weight(1f))
            }
            TextField(milestones, label = stringResource(Res.string.proactive_goals_milestones), singleLine = false, maxLines = 6)
            FormHeading(stringResource(Res.string.moon_feed_goal_whose))
            SegmentedControl(owners.keys.toList(), owner, { owner = it }, optionLabel = { owners.getValue(it) })
            FormHeading(stringResource(Res.string.moon_feed_goal_stands))
            SegmentedControl(states.keys.toList(), state, { state = it }, optionLabel = { states.getValue(it) })
        }
    }
}

private fun number(v: Double): String = if (v == kotlin.math.floor(v)) v.toLong().toString() else v.toString()
