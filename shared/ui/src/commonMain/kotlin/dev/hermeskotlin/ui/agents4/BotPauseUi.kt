package dev.hermeskotlin.ui.agents4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.agents4.BotPause
import dev.hermeskotlin.core.agents4.BotPausePlan
import dev.hermeskotlin.core.agents4.BotPauseRecord
import dev.hermeskotlin.core.agents4.BotPauseReport
import dev.hermeskotlin.core.agents4.BotPausedRoutine
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.chat.WorkGap
import dev.hermeskotlin.ui.chat.WorkMoon
import dev.hermeskotlin.ui.chat.WorkState
import dev.hermeskotlin.ui.chat.lineHeightDp
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** The app's [BotPause], or null without Koin (previews, the roster's own tests). */
@Composable
internal fun rememberBotPause(): BotPause? = remember {
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<BotPause>() }.getOrNull()
}

/** The ids the app knows for [bot]'s chats: its Bot Chat and its newest chat, stored and resolved. */
internal fun botPauseChatIds(bot: Bot): Set<String> = listOfNotNull(
    bot.canonicalSession?.id,
    bot.canonicalSession?.openId,
    bot.lastSession?.id,
    bot.lastSession?.openId,
).filterTo(LinkedHashSet()) { it.isNotBlank() }

/**
 * "Pause bot" (or "Resume bot" once it's paused) in a bot's long-press menu (BotsRoster.kt): asks first, listing what it
 * stops and switches off. A pause the app was closed in the middle of is finished when the menu is next drawn.
 */
@Composable
internal fun rememberBotPauseMenuItem(bot: Bot): RowMenuItem? {
    val pause = rememberBotPause() ?: return null
    val paused by pause.paused.collectAsState()
    LaunchedEffect(pause) { pause.load() }
    val record = remember(paused, bot.name) { pause.recordOf(bot.name) }
    LaunchedEffect(record?.pending) { if (record?.pending?.isNotEmpty() == true) pause.finishInterrupted(bot.name) }
    val label = stringResource(if (record != null) Res.string.ag4_resume_bot else Res.string.ag4_pause_bot)
    return RowMenuItem(label, if (record != null) Glyphs.Play else Glyphs.Pause) {
        Agents4Pages.open(Agents4Page.PauseBot(bot.name, bot.label, botPauseChatIds(bot), resume = record != null))
    }
}

private sealed interface PauseStep {
    data object Reading : PauseStep
    data class Asking(val plan: BotPausePlan?, val record: BotPauseRecord?) : PauseStep
    data object Working : PauseStep
    data class Done(val report: BotPauseReport) : PauseStep
}

/** The question before a pause or resume, then what it did. */
@Composable
internal fun BotPauseDialog(ask: Agents4Page.PauseBot, visible: Boolean, onClose: () -> Unit) {
    val pause = rememberBotPause()
    var step by remember(ask) { mutableStateOf<PauseStep>(PauseStep.Reading) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(ask, pause) {
        if (pause == null) return@LaunchedEffect
        pause.load()
        step = if (ask.resume) PauseStep.Asking(null, pause.recordOf(ask.bot)) else PauseStep.Asking(pause.plan(ask.bot, ask.chatIds), null)
    }
    val title = when {
        step is PauseStep.Done && ask.resume -> stringResource(Res.string.ag4_resumed_title, ask.label)
        step is PauseStep.Done -> stringResource(Res.string.ag4_paused_title, ask.label)
        ask.resume -> stringResource(Res.string.ag4_resume_title, ask.label)
        else -> stringResource(Res.string.ag4_pause_title, ask.label)
    }
    val message = when (step) {
        is PauseStep.Done -> null
        else -> stringResource(if (ask.resume) Res.string.ag4_resume_detail else Res.string.ag4_pause_detail)
    }
    BotPauseDialogView(
        visible = visible,
        title = title,
        message = message,
        step = step,
        resume = ask.resume,
        onDismiss = onClose,
        onConfirm = {
            val current = step as? PauseStep.Asking ?: return@BotPauseDialogView
            val bot = pause ?: return@BotPauseDialogView
            step = PauseStep.Working
            scope.launch {
                val report = if (ask.resume) bot.resume(ask.bot) else bot.pause(ask.bot, current.plan ?: BotPausePlan(emptyList(), emptyList()))
                step = PauseStep.Done(report)
            }
        },
    )
}

@Composable
private fun BotPauseDialogView(
    visible: Boolean,
    title: String,
    message: String?,
    step: PauseStep,
    resume: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    /** Drawn in place (snapshots) rather than as a window. */
    inPlace: Boolean = false,
) {
    // What was asked stays on show while it is being done, so the dialog keeps its size.
    var asked by remember { mutableStateOf<PauseStep.Asking?>(null) }
    if (step is PauseStep.Asking) asked = step
    val actions: @Composable RowScope.() -> Unit = {
        LunaHermesActions(alignment = Alignment.End) {
            when (step) {
                is PauseStep.Done -> Button(stringResource(Res.string.ag4_done), onClick = onDismiss, variant = ButtonVariant.Primary, size = ButtonSize.Small)
                else -> {
                    val unreachable = (step as? PauseStep.Asking)?.plan?.unreachable == true
                    Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = step !is PauseStep.Working)
                    Button(
                        stringResource(if (resume) Res.string.ag4_resume else Res.string.ag4_pause),
                        onClick = onConfirm,
                        variant = ButtonVariant.Primary,
                        size = ButtonSize.Small,
                        loading = step is PauseStep.Working,
                        enabled = step is PauseStep.Asking && !unreachable,
                    )
                }
            }
        }
    }
    val content: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            when (step) {
                PauseStep.Reading -> LinesLoading()
                PauseStep.Working, is PauseStep.Asking -> asked?.let { if (resume) ResumeList(it.record) else PauseList(it.plan) }
                is PauseStep.Done -> DoneLines(step.report, resume)
            }
        }
    }
    if (inPlace) {
        DialogCard(title, message, actions = actions, content = content)
    } else {
        Dialog(
            visible = visible,
            onDismissRequest = { if (step !is PauseStep.Working) onDismiss() },
            title = title,
            message = message,
            actions = actions,
            content = content,
        )
    }
}

@Composable
private fun PauseList(plan: BotPausePlan?) {
    plan ?: return
    when {
        plan.unreachable -> Line(stringResource(Res.string.ag4_pause_unreachable), Theme[colors][danger])
        plan.turns.isEmpty() && plan.routines.isEmpty() -> Line(stringResource(Res.string.ag4_pause_nothing), Theme[colors][textSecondary])
        else -> {
            Items(stringResource(Res.string.ag4_pause_stops), plan.turns.map { it.title }, WorkState.UnderWay)
            Items(stringResource(Res.string.ag4_pause_switches_off), plan.routines.names(), WorkState.Done)
        }
    }
}

@Composable
private fun ResumeList(record: BotPauseRecord?) {
    val routines = record?.let { it.routines + it.pending }.orEmpty()
    if (routines.isEmpty()) {
        Line(stringResource(Res.string.ag4_resume_nothing), Theme[colors][textSecondary])
        return
    }
    Items(stringResource(Res.string.ag4_resume_switches_on), routines.names(), WorkState.Waiting)
    Line(stringResource(Res.string.ag4_resume_left_alone), Theme[colors][textTertiary])
}

private fun List<BotPausedRoutine>.names(): List<String> = map { it.name.ifBlank { it.id } }

@Composable
private fun DoneLines(report: BotPauseReport, resume: Boolean) {
    if (report.unreachable) {
        Line(stringResource(Res.string.ag4_pause_unreachable), Theme[colors][danger])
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (resume) {
            Line(stringResource(Res.string.ag4_resumed_routines, report.routinesResumed), Theme[colors][text])
        } else {
            Line(stringResource(Res.string.ag4_paused_turns, report.turnsStopped), Theme[colors][text])
            Line(stringResource(Res.string.ag4_paused_routines, report.routinesPaused), Theme[colors][text])
        }
        if (report.failed.isNotEmpty()) {
            Line(stringResource(Res.string.ag4_pause_failed, report.failed.joinToString(", ")), Theme[colors][danger])
        }
    }
    if (!resume) Line(stringResource(Res.string.ag4_paused_how_back), Theme[colors][textTertiary])
}

/**
 * One kind of the bot's work under what the answer does to it. The moons say how it stands before that: half while it
 * runs, full while it is switched on, dark while it is off.
 */
@Composable
private fun Items(name: String, items: List<String>, state: WorkState) {
    if (items.isEmpty()) return
    val style = Theme[typography][bodySmall]
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, style = Theme[typography][label], color = Theme[colors][textSecondary])
        for (item in items) {
            Row(horizontalArrangement = Arrangement.spacedBy(WorkGap)) {
                // Level with the first line, however many the name takes.
                Box(Modifier.height(style.lineHeightDp()), contentAlignment = Alignment.Center) { WorkMoon(state, breathes = false) }
                Text(item, style = style, color = Theme[colors][text], modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Line(words: String, color: Color) {
    Text(words, style = Theme[typography][bodySmall], color = color)
}

/** The dialog as it looks at each step, for the snapshot tests. */
@Composable
internal fun BotPauseDialogPreview(label: String, plan: BotPausePlan?, record: BotPauseRecord?, report: BotPauseReport?, resume: Boolean) {
    val step = when {
        report != null -> PauseStep.Done(report)
        else -> PauseStep.Asking(plan, record)
    }
    val title = when {
        report != null && resume -> stringResource(Res.string.ag4_resumed_title, label)
        report != null -> stringResource(Res.string.ag4_paused_title, label)
        resume -> stringResource(Res.string.ag4_resume_title, label)
        else -> stringResource(Res.string.ag4_pause_title, label)
    }
    val message = if (report != null) null else stringResource(if (resume) Res.string.ag4_resume_detail else Res.string.ag4_pause_detail)
    BotPauseDialogView(true, title, message, step, resume, onDismiss = {}, onConfirm = {}, inPlace = true)
}
