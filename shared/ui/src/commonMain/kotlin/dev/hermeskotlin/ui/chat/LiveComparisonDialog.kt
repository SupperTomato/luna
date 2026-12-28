package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.models.ComparisonTurns
import dev.hermeskotlin.core.models.ModelOption
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.GitCompare
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource

internal val LocalLiveComparison = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** Like local Compare, copy only visible prompt text. An earlier wire prompt may include private context. */
@Composable
internal fun liveComparisonItem(message: ChatMessage.User): RowMenuItem? {
    val open = LocalLiveComparison.current ?: return null
    val words = remember(message) { message.comparisonText() } ?: return null
    return RowMenuItem(stringResource(Res.string.compare86_title), Glyphs.GitCompare) { open(words) }
}

@Composable
internal fun comparisonTools(open: ((String) -> Unit)?, draft: () -> String): List<ComposerTool> {
    if (open == null) return emptyList()
    return listOf(ComposerTool(stringResource(Res.string.compare86_title), Glyphs.GitCompare) { open(draft()) })
}

/**
 * One question to two models: a sheet takes the question and the two, then says what they cost and exactly what is sent, then
 * shows both answers. Nothing is sent before the second page's key.
 */
@Composable
internal fun LiveComparisonDialog(panel: LiveComparison, close: () -> Unit) {
    val desktop = LocalDesktopLayout.current
    val approval = panel.pending
    val side = panel.picking
    // The one last asked for, so that the list of models keeps its title while it slides away.
    val lastSide = remember { IntArray(1) }
    if (side != null) lastSide[0] = side
    val answers = rememberScrollState()
    // A phone's sheet swiped away from the question of cost is gone though the comparison isn't: a new one comes up with
    // the page that was there before.
    var sheet by remember { mutableIntStateOf(0) }
    key(sheet) {
        LunaChatSheet(
            visible = side == null,
            onDismiss = {
                if (approval == null) {
                    close()
                } else {
                    panel.back()
                    if (!desktop) sheet++
                }
            },
            onEscape = if (approval != null) panel::back else null,
        ) {
            if (!desktop) PlatformBackHandler(enabled = approval != null, onBack = panel::back)
            TallSheet {
                when {
                    approval != null -> ReviewPage(approval, onSend = { panel.approve(approval) }, onBack = panel::back)
                    panel.answers.isEmpty() -> QuestionPage(panel)
                    else -> AnswersPage(panel, answers, close)
                }
            }
        }
    }
    ModelSheet(
        visible = side != null, onDismiss = { panel.picking = null }, state = remember { ChatState() },
        picker = ModelPickerState(panel.catalog), onRefresh = {}, modelOnly = true, listedOnly = true,
        onSelectModel = { model -> panel.picking?.let { panel.select(it, model) } }, onSelectEffort = {}, onFast = {}, onSettings = {},
        note = stringResource(Res.string.compare86_distinct),
        title = stringResource(Res.string.compare86_choose, letter(lastSide[0])),
    )
}

/** The question and the two it goes to. The key lights up once both are picked. */
@Composable
private fun ColumnScope.QuestionPage(panel: LiveComparison) {
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        LunaSheetTitle(stringResource(Res.string.compare86_title))
        TextField(
            state = panel.question,
            modifier = Modifier.padding(horizontal = LunaSheetEdge),
            label = stringResource(Res.string.compare86_question),
            error = if (panel.question.text.length > ComparisonTurns.MAX_QUESTION) {
                stringResource(Res.string.compare86_limit, ComparisonTurns.MAX_QUESTION)
            } else null,
            singleLine = false,
            maxLines = 5,
        )
        SheetNote(stringResource(Res.string.compare86_text_only), Modifier.padding(vertical = 12.dp))
        if (panel.loading || panel.catalog == null) {
            ModelsPending(ModelPickerState(loading = panel.loading), onRefresh = panel::refresh)
        } else {
            panel.picks.forEachIndexed { index, model -> ComparedModel(index, model) { panel.picking = index } }
            if (!panel.ready) SheetNote(stringResource(Res.string.compare86_distinct), Modifier.padding(top = 8.dp), Theme[colors][textTertiary])
        }
    }
    SheetKeys {
        Button(stringResource(Res.string.compare86_review), onClick = { panel.review() }, size = ButtonSize.Large, enabled = panel.ready)
    }
}

/** One of the two: its letter and the model picked for it, or the words that ask for one. A tap opens the list. */
@Composable
private fun ComparedModel(index: Int, model: ModelOption?, onClick: () -> Unit) {
    val ask = stringResource(Res.string.compare86_choose, letter(index))
    Row(
        Modifier.sheetLine(clickLabel = ask.takeIf { model != null }, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (model == null) {
            Text(ask, style = lunaRowWords, color = Theme[colors][textColor])
        } else {
            Letter(index, Modifier.alignByBaseline())
            RouteWords(model, Modifier.weight(1f).alignByBaseline())
        }
    }
}

/** What a yes sends, to whom and at whose cost. */
@Composable
private fun ColumnScope.ReviewPage(approval: ComparisonApproval, onSend: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar()) {
        SheetHeadline(stringResource(if (approval.retry == null) Res.string.compare86_both_cost else Res.string.compare86_one_cost))
        approval.routes.forEachIndexed { index, model ->
            Row(Modifier.padding(horizontal = LunaSheetEdge, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(LunaMarkGap)) {
                Letter(approval.retry ?: index, Modifier.alignByBaseline())
                RouteWords(model, Modifier.weight(1f).alignByBaseline())
            }
        }
        SheetNote(stringResource(Res.string.compare86_text_only), Modifier.padding(top = 12.dp))
        PlainText(approval.text, Theme[typography][section], Modifier.padding(horizontal = LunaSheetEdge, vertical = 12.dp))
        SheetNote(stringResource(Res.string.compare86_policy))
    }
    // The paid key first: the way back lies where Review was, under a second tap on that.
    SheetKeys {
        Button(stringResource(Res.string.chat_send), onClick = onSend, size = ButtonSize.Large)
        Button(stringResource(Res.string.common_back), onClick = onBack, variant = ButtonVariant.Ghost)
    }
}

/** The question over both answers, side by side where there is room to read them so. */
@Composable
private fun ColumnScope.AnswersPage(panel: LiveComparison, scroll: ScrollState, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).nestedScroll(HoldsSheet).scrollbar(scroll).verticalScroll(scroll)) {
        SheetHeadline(panel.question.text.toString(), maxLines = 4)
        SheetNote(stringResource(Res.string.compare86_closing), color = Theme[colors][textTertiary])
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 24.dp)) {
            if (maxWidth >= SIDE_BY_SIDE * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    panel.answers.forEachIndexed { index, answer -> Answer(panel, index, answer, Modifier.weight(1f)) }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(32.dp)) {
                    panel.answers.forEachIndexed { index, answer -> Answer(panel, index, answer, Modifier.fillMaxWidth()) }
                }
            }
        }
    }
    SheetKeys { Button(stringResource(Res.string.chat_close), onClick = onClose, variant = ButtonVariant.Secondary) }
}

/** Keeps a pull past the top of the answers from taking the sheet along: they were paid for, and closing clears them. */
private object HoldsSheet : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

/** One model's answer: who was asked, how far it is, and its words as plain text. */
@Composable
private fun Answer(panel: LiveComparison, index: Int, answer: ComparisonAnswer, modifier: Modifier) {
    val running = answer.phase == ComparisonPhase.Running
    val done = answer.phase == ComparisonPhase.Complete
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Letter(index, Modifier.alignByBaseline())
            Text(
                displayModelName(answer.requested.id),
                style = Theme[typography][headingStyle],
                color = Theme[colors][textColor],
                modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() },
            )
        }
        Text(answer.requested.route, style = Theme[typography][code], color = Theme[colors][textTertiary], modifier = Modifier.padding(top = 2.dp))
        Beside(
            start = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PhaseMark(
                        when {
                            running -> 0.5f
                            done -> 1f
                            else -> 0f
                        },
                        Modifier.padding(top = 4.dp),
                        tone = if (running) PhaseTone.Working else if (done) PhaseTone.Lit else PhaseTone.Quiet,
                    )
                    Text(answer.outcome(), style = Theme[typography][bodySmall], color = Theme[colors][if (answer.failed) danger else textSecondary])
                }
            },
            end = {
                when {
                    running -> Button(stringResource(Res.string.chat_stop), onClick = { panel.cancel(index) }, Modifier.padding(vertical = 6.dp), ButtonVariant.Secondary, ButtonSize.Small)
                    answer.canRetry -> Button(stringResource(Res.string.chat_retry), onClick = { panel.review(index) }, Modifier.padding(vertical = 6.dp), ButtonVariant.Secondary, ButtonSize.Small)
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            onBaseline = false,
        )
        if (answer.text.isNotEmpty()) PlainText(answer.text, Theme[typography][body], Modifier.padding(top = 8.dp))
    }
}

/** What became of a request, in words: which model the gateway says answered, or why there is no answer. */
@Composable
private fun ComparisonAnswer.outcome(): String = when (phase) {
    ComparisonPhase.Running -> stringResource(Res.string.compare86_running)
    ComparisonPhase.Complete -> model?.let { stringResource(Res.string.compare86_reported, listOfNotNull(provider, it).joinToString("/")) }
        ?: stringResource(Res.string.compare86_unknown)
    ComparisonPhase.Stopped -> stringResource(Res.string.compare86_stopped)
    ComparisonPhase.Unverified -> stringResource(Res.string.compare86_unverified)
    ComparisonPhase.TimedOut -> stringResource(Res.string.models_usage_reason_timeout)
    ComparisonPhase.TooLarge -> stringResource(Res.string.compare86_large)
    ComparisonPhase.Blocked -> stringResource(Res.string.compare86_blocked)
    ComparisonPhase.Failed -> stringResource(
        when (errorCode) {
            "auth", "auth_failed", "unauthorized" -> Res.string.models_usage_reason_auth
            "billing", "insufficient_credits", "payment_required" -> Res.string.models_usage_reason_billing
            "model_not_found", "model_resolution_failed" -> Res.string.models_usage_reason_model
            "rate_limit", "rate_limited" -> Res.string.models_usage_reason_rate
            "timeout" -> Res.string.models_usage_reason_timeout
            else -> Res.string.chat_event_failed_turn
        },
    )
}

/** It went wrong, rather than being stopped or cut short. */
private val ComparisonAnswer.failed: Boolean
    get() = phase == ComparisonPhase.Failed || phase == ComparisonPhase.TimedOut || phase == ComparisonPhase.Unverified

/** Exactly what is asked for: who has the model, and its id there. */
internal val ModelOption.route: String get() = "$provider/$id"

/** A model by its name, its [route] under it. */
@Composable
internal fun RouteWords(model: ModelOption, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(displayModelName(model.id), style = lunaRowWords, color = Theme[colors][textColor])
        Text(model.route, style = Theme[typography][code], color = Theme[colors][textTertiary])
    }
}

/** What a page of a sheet asks or is about, where that is a sentence: the serif, a step smaller than a sheet's title. */
@Composable
internal fun SheetHeadline(words: String, maxLines: Int = Int.MAX_VALUE) {
    Text(
        words,
        style = Theme[typography][headingStyle],
        color = Theme[colors][textColor],
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = LunaSheetEdge, end = LunaSheetEdge, bottom = 10.dp).semantics { heading() },
    )
}

private fun letter(index: Int): String = if (index == 0) "A" else "B"

/** Which of the two something is about, from the question to the answers. The words beside it say so to a screen reader. */
@Composable
private fun Letter(index: Int, modifier: Modifier) {
    Text(letter(index), style = Theme[typography][headingStyle], color = Theme[colors][textTertiary], modifier = modifier.clearAndSetSemantics {})
}

/** From this width on, at the usual text size, two answers are read side by side. */
private val SIDE_BY_SIDE = 480.dp

/** Words that came from elsewhere, to read and copy. Never render links, tool widgets, previews or commands from an alternative reply. */
@Composable
internal fun PlainText(words: String, style: TextStyle, modifier: Modifier = Modifier) {
    SelectionContainer(modifier) {
        Column(Modifier.fillMaxWidth()) {
            val parts = remember(words) {
                buildList {
                    var start = 0
                    while (start < words.length) {
                        var end = markdown3SafeCut(words, start + 2_000)
                        if (words.getOrNull(end) == '\n' && words[end - 1] == '\r') end++
                        add(words.substring(start, end))
                        start = end
                    }
                }
            }
            for (part in parts) Text(part, style = style, color = Theme[colors][textColor])
        }
    }
}
