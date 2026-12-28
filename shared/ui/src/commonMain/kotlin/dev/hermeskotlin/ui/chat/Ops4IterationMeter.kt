package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.Ops4Budget
import dev.hermeskotlin.core.chat.Ops4Iterations
import dev.hermeskotlin.core.chat.Ops4StepStats
import dev.hermeskotlin.core.chat.Ops4TurnBudgets
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.proactive.LocalProactiveChat
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * While a reply runs, its steps (model calls) against the agent's step budget: "Step 23 of 60", or "23 steps" with
 * no cap (Hermes' default). It shows from the second step on, so a quick answer doesn't flash it. A tap shows the
 * chat's per-reply steps, their average and how often a reply hit the cap. The budget is read once per gateway and
 * profile the first time the meter shows; nothing else is fetched.
 */
@Composable
internal fun Ops4IterationMeter(state: ChatState) {
    if (!LocalAppSettings.current.ops4.iterationMeter) return
    val steps = Ops4Iterations.running(state)?.takeIf { it >= MIN_STEPS } ?: return
    val chat = LocalProactiveChat.current
    val budgets = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Ops4TurnBudgets>() }.getOrNull() }
    var budget by remember(chat?.gateway, chat?.profile) { mutableStateOf(Ops4TurnBudgets.Unknown) }
    LaunchedEffect(chat?.gateway, chat?.profile, budgets) {
        val gateway = chat?.gateway ?: return@LaunchedEffect
        budget = budgets?.of(gateway, chat.profile) ?: Ops4TurnBudgets.Unknown
    }
    var open by remember { mutableStateOf(false) }
    Ops4IterationPill(steps, budget, onClick = { open = true })
    if (open) {
        val stats = remember(state.messages, budget) { runCatching { Ops4Iterations.stats(state.messages, budget.cap) }.getOrNull() }
        Ops4IterationSheet(steps, budget, stats, onDismiss = { open = false })
    }
}

/** The count over the chat. Its moon is as full as the budget is spent, and the words warn once little of it is left. */
@Composable
internal fun Ops4IterationPill(steps: Long, budget: Ops4Budget, onClick: () -> Unit) {
    val spent = Ops4Iterations.fraction(steps, budget.cap)
    Ops4StatusLine(
        budget.cap?.let { stringResource(Res.string.chat_plan_step_of, steps.toInt(), it) } ?: stringResource(Res.string.ops4_steps, steps.toInt()),
        label = stringResource(Res.string.ops4_steps_open),
        onClick = onClick,
        ink = Theme[colors][if (nearCap(spent)) warning else textSecondary],
    ) {
        // Without a cap there is no share to show: half, as whatever is under way.
        PhaseMark(spent ?: 0.5f, size = 12.dp, tone = PhaseTone.Working)
    }
}

private fun nearCap(spent: Float?): Boolean = spent != null && spent >= NEAR_CAP

/** The running reply's steps as the one large figure, how much of the budget they are, and the chat's other replies beside it. */
@Composable
private fun Ops4IterationSheet(steps: Long, budget: Ops4Budget, stats: Ops4StepStats?, onDismiss: () -> Unit) {
    LunaChatSheet(visible = true, onDismiss = onDismiss) {
        LunaSheetTitle(stringResource(Res.string.ops4_steps_title), stringResource(Res.string.ops4_steps_subtitle))
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar().padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LunaBigNumber(steps.toString(), stringResource(Res.string.ops4_steps_now))
            Ops4Iterations.fraction(steps, budget.cap)?.let { ShareLine(it, Theme[colors][if (nearCap(it)) warning else accent]) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Ops4StatLine(
                    stringResource(Res.string.ops4_steps_budget),
                    when {
                        budget.cap != null -> budget.cap.toString()
                        budget.known -> stringResource(Res.string.ops4_steps_no_cap)
                        else -> stringResource(Res.string.common_unknown)
                    },
                )
                if (stats != null && stats.turns > 0) {
                    Ops4StatLine(stringResource(Res.string.ops4_steps_replies), stats.turns.toString())
                    stats.average?.let { Ops4StatLine(stringResource(Res.string.ops4_steps_average), ((it * 10).toLong() / 10.0).toString()) }
                    stats.most?.let { Ops4StatLine(stringResource(Res.string.ops4_steps_most), it.toString()) }
                    if (budget.cap != null) Ops4StatLine(stringResource(Res.string.ops4_steps_at_cap), stats.atCeiling.toString())
                }
            }
            Text(stringResource(Res.string.ops4_steps_note), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
}

/** A [share] of something as a thin line, drawn in [ink] as far as it goes. The figures beside it say the same, so it is silent. */
@Composable
internal fun ShareLine(share: Float, ink: Color) {
    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Theme[colors][strokeStrong])) {
        Box(Modifier.fillMaxWidth(share).fillMaxHeight().clip(CircleShape).background(ink))
    }
}

/** A figure at the end of its name's line, the digits of one width so that they stand in a column. One node for a screen reader. */
@Composable
private fun Ops4StatLine(name: String, value: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(name, modifier = Modifier.weight(1f), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        Text(value, style = Theme[typography][bodySmall].tabular(), color = Theme[colors][text])
    }
}

private const val MIN_STEPS = 2L
private const val NEAR_CAP = 0.8f
