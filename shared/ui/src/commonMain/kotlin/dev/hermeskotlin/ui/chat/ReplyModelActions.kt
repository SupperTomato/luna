package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.GitCompare
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Repeat
import dev.hermeskotlin.designsystem.icons.X
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.ReplyRetry
import dev.hermeskotlin.core.chat.compareSeed
import dev.hermeskotlin.core.chat.regenerateTarget
import dev.hermeskotlin.core.chat.retryReplyOn
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.models.HiddenTurnRunner
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.getKoin

/** Running a reply's question on another model: again in the chat, or beside the reply. */
enum class ReplyModelAction { Retry, Compare }

/** A reply's answer from another model, shown beside it: [text] so far, until it [done]s or fails with [error]. */
data class ReplyComparison(
    val requested: ModelOption,
    val model: String = requested.id,
    val text: String = "",
    val done: Boolean = false,
    val error: StringResource? = null,
    val errorCode: String? = null,
)

private const val MAX_COMPARISONS = 3

/** The reply menu's "on another model" actions for the open chat, and what they're doing. */
@Stable
class ReplyModelActions internal constructor(
    private val session: ChatSession?,
    private val runner: HiddenTurnRunner?,
    private val scope: CoroutineScope,
) {
    /** The action and reply a model is being picked for. */
    var picking by mutableStateOf<Pair<ReplyModelAction, String>?>(null)
        internal set

    /** Picked, waiting for a yes: it runs a real turn, which costs. [message] is the gateway's for a pricey model. */
    var confirming by mutableStateOf<PendingReplyModel?>(null)
        internal set

    /** The reply being run again on another model. */
    var retrying by mutableStateOf<String?>(null)
        private set

    val comparisons = mutableStateMapOf<String, List<ReplyComparison>>()

    private fun canCompare(key: String): Boolean {
        val answers = comparisons[key].orEmpty()
        return answers.size < MAX_COMPARISONS && answers.lastOrNull()?.done != false
    }

    /** The menu rows for [message]; none while the chat can't take them. */
    internal fun items(message: ChatMessage.Assistant, retryLabel: String, compareLabel: String): List<RowMenuItem> {
        // Read, not observed: every reply follows the chat's state only through its own message.
        val state = session?.state?.value ?: return emptyList()
        if (message.streaming || state.running || retrying != null) return emptyList()
        return listOfNotNull(
            RowMenuItem(retryLabel, Glyphs.Repeat) { picking = ReplyModelAction.Retry to message.key }
                .takeIf { state.regenerateTarget(message.key) != null },
            RowMenuItem(compareLabel, Glyphs.GitCompare) { picking = ReplyModelAction.Compare to message.key }
                .takeIf { runner != null && state.compareSeed(message.key) != null && canCompare(message.key) },
        )
    }

    internal fun pick(model: ModelOption) {
        val (action, key) = picking ?: return
        picking = null
        confirming = PendingReplyModel(action, key, model, connection = session?.let { runner?.connectionFor(it.gateway) })
    }

    internal fun run(pending: PendingReplyModel, confirmExpensive: Boolean = false) {
        if (confirming !== pending) return
        confirming = null
        val chat = session ?: return
        when (pending.action) {
            ReplyModelAction.Retry -> scope.launch {
                retrying = pending.replyKey
                try {
                    val outcome = chat.retryReplyOn(pending.replyKey, pending.model, confirmExpensive)
                    if (outcome is ReplyRetry.NeedsConfirmation) confirming = pending.copy(expensive = outcome.message)
                } finally {
                    retrying = null
                }
            }
            ReplyModelAction.Compare -> {
                val runner = runner ?: return
                val key = pending.replyKey
                if (!canCompare(key)) return
                val answer = ReplyComparison(pending.model)
                comparisons[key] = comparisons[key].orEmpty() + answer
                // Only the final card streams. Completed siblings can be dismissed while it runs.
                fun publish(next: ReplyComparison) {
                    comparisons[key] = comparisons.getValue(key).dropLast(1) + next
                }
                scope.launch {
                    val state = chat.state.value
                    val input = state.compareSeed(key)
                    val expected = pending.connection
                    if (expected == null || state.running || input == null || runner.connectionFor(chat.gateway) !== expected) {
                        publish(answer.copy(done = true, error = Res.string.model85_compare_changed))
                        return@launch
                    }
                    val (seed, question) = input
                    val result = runner.run(chat.profile, pending.model.id, pending.model.provider, question, seed,
                        expectedConnection = expected) { text -> publish(answer.copy(text = text)) }
                    publish(answer.copy(
                        model = result.model ?: pending.model.id,
                        text = result.text,
                        done = true,
                        errorCode = result.errorCode,
                        error = when {
                            result.dropped -> Res.string.chat_link_none
                            result.timedOut -> Res.string.models_usage_reason_timeout
                            result.error != null || result.status != "complete" || result.text.isBlank() -> Res.string.chat_event_failed_turn
                            else -> null
                        },
                    ))
                }
            }
        }
    }

    internal fun dismissComparison(key: String, answer: ReplyComparison) {
        if (!answer.done) return
        val remaining = comparisons[key].orEmpty().filterNot { it === answer }
        if (remaining.isEmpty()) comparisons.remove(key) else comparisons[key] = remaining
    }
}

/** A pick for [action] on [replyKey], and the gateway's word when [model] is an expensive one. */
data class PendingReplyModel(
    val action: ReplyModelAction,
    val replyKey: String,
    val model: ModelOption,
    val expensive: String? = null,
    val connection: ConnectionState.Connected? = null,
)

val LocalReplyModelActions = staticCompositionLocalOf<ReplyModelActions?> { null }

/** The actions for the open chat [session]; null without one. */
@Composable
internal fun rememberReplyModelActions(session: ChatSession?): ReplyModelActions? {
    val scope = rememberCoroutineScope()
    val koin = getKoin()
    val actions = remember(session) {
        session?.let { ReplyModelActions(it, koin.getOrNull<GatewayConnection>()?.let(::HiddenTurnRunner), scope) }
    }
    DisposableEffect(actions) {
        onDispose {
            actions?.confirming = null
            actions?.picking = null
        }
    }
    return actions
}

/** The menu rows [ReplyModelActions.items] gives, with their words. */
@Composable
internal fun replyModelItems(message: ChatMessage.Assistant): List<RowMenuItem> {
    val actions = LocalReplyModelActions.current ?: return emptyList()
    return actions.items(message, stringResource(Res.string.models_usage_retry_on), stringResource(Res.string.models_usage_compare_with))
}

/** The model picker and the cost confirmation for [actions]. */
@Composable
internal fun ReplyModelActionsDialogs(actions: ReplyModelActions?, state: ChatState, picker: ModelPickerState, onRefresh: () -> Unit) {
    actions ?: return
    val picking = actions.picking?.first
    // What the list was last opened for, so that it keeps its words while it slides away.
    val lastPicking = remember { arrayOf(ReplyModelAction.Retry) }
    if (picking != null) lastPicking[0] = picking
    val comparing = lastPicking[0] == ReplyModelAction.Compare
    ModelSheet(
        visible = picking != null,
        onDismiss = { actions.picking = null },
        state = state,
        picker = picker,
        onRefresh = onRefresh,
        onSelectModel = actions::pick,
        onSelectEffort = {},
        onFast = {},
        modelOnly = true,
        note = stringResource(if (comparing) Res.string.models_usage_compare_note else Res.string.models_usage_retry_note),
        // The menu's own words, which end in dots because they lead here.
        title = stringResource(if (comparing) Res.string.models_usage_compare_with else Res.string.models_usage_retry_on).trimEnd('…'),
    )
    val pending = actions.confirming
    // Kept while the dialog fades out, so its question stays whole.
    val lastPending = remember { arrayOfNulls<PendingReplyModel>(1) }
    if (pending != null) lastPending[0] = pending
    val shown = lastPending[0] ?: return
    Dialog(
        visible = pending != null,
        onDismissRequest = { actions.confirming = null },
        title = stringResource(
            if (shown.action == ReplyModelAction.Compare) Res.string.models_usage_compare_title else Res.string.models_usage_retry_title,
            displayModelName(shown.model.id),
        ),
        message = shown.expensive ?: stringResource(
            when {
                shown.action != ReplyModelAction.Compare -> Res.string.models_usage_retry_cost
                shown.connection?.client?.sessionAuthority == true -> Res.string.model85_compare_question
                else -> Res.string.model85_compare_cost
            },
        ),
        actions = {
            Button(stringResource(Res.string.models_usage_cancel), onClick = { actions.confirming = null }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.models_usage_run), onClick = { pending?.let { actions.run(it, confirmExpensive = it.expensive != null) } })
        },
    ) {
        Text(shown.model.route, style = Theme[typography][code], color = Theme[colors][textTertiary])
    }
}

/** Another model's answer to the reply's question, under the reply. */
@Composable
internal fun ReplyComparisonCard(message: ChatMessage.Assistant) {
    val actions = LocalReplyModelActions.current ?: return
    for (answer in actions.comparisons[message.key].orEmpty()) {
        ComparisonCard(answer) { actions.dismissComparison(message.key, answer) }
    }
}

/** One such answer on a pane of its own: whose it is in the serif, what was asked for, a half moon while it comes, its words. */
@Composable
private fun ComparisonCard(comparison: ReplyComparison, dismiss: () -> Unit) {
    val quiet = Theme[typography][bodySmall]
    Box(Modifier.fillMaxWidth().padding(top = 10.dp).glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surface2])) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                stringResource(Res.string.models_usage_compared_with, displayModelName(comparison.model)),
                style = Theme[typography][section],
                color = Theme[colors][textColor],
                modifier = Modifier.padding(end = 32.dp).semantics { heading() },
            )
            // The gateway's own name for what answered, where that isn't what was asked for.
            if (comparison.model != comparison.requested.id) Text(comparison.model, style = Theme[typography][code], color = Theme[colors][textTertiary])
            Text(stringResource(Res.string.moon_sheets_compare_requested, comparison.requested.route), style = quiet, color = Theme[colors][textTertiary])
            if (!comparison.done) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PhaseMark(0.5f, tone = PhaseTone.Working)
                    Text(stringResource(Res.string.compare86_running), style = quiet, color = Theme[colors][textSecondary])
                }
            }
            comparison.error?.let { error ->
                val reason = comparison.errorCode?.takeIf { it.isNotBlank() } ?: stringResource(error)
                Text(stringResource(Res.string.models_usage_compare_failed, reason), Modifier.padding(top = 10.dp), style = quiet, color = Theme[colors][danger])
            }
            if (comparison.text.isNotBlank()) MarkdownText(comparison.text, Modifier.padding(top = 10.dp))
        }
        if (comparison.done) {
            // Its glyph is level with the first line of the title.
            IconButton(
                Glyphs.X, stringResource(Res.string.models_usage_dismiss), onClick = dismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 5.dp), tint = Theme[colors][textTertiary], iconSize = 18.dp,
            )
        }
    }
}
