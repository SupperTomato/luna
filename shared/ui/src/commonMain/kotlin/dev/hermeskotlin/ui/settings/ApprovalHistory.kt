package dev.hermeskotlin.ui.settings

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog as WindowDialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ApprovalChoice
import dev.hermeskotlin.core.chat.ApprovalDecision
import dev.hermeskotlin.core.chat.ApprovalDecisionLog
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ShieldCheck
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.DialogStatusBarAppearance
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.approvals3.AskCommand
import dev.hermeskotlin.ui.approvals3.AskWord
import dev.hermeskotlin.ui.approvals3.askStopped
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.ScreenScaffold
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.fullMessageTime
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Settings › Approval history: every approval answered on this device, newest first, to read back and export. Reads
 * the log straight from Koin, so a Settings drawn without it (a test, a preview) leaves the row out.
 */
@Composable
internal fun ApprovalHistoryRow() {
    val log = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ApprovalDecisionLog>() }.getOrNull() } ?: return
    val entries by log.entries.collectAsState()
    LaunchedEffect(log) { log.load() }
    var open by remember { mutableStateOf(false) }
    val title = stringResource(Res.string.port2_approval_history)
    val detail = if (entries.isEmpty()) stringResource(Res.string.port2_approval_history_detail_empty)
    else pluralStringResource(Res.plurals.port2_approval_history_detail, entries.size, entries.size)
    if (!settingShown(title, detail)) return
    Divider()
    NavRow(title, detail, Glyphs.ShieldCheck, onClick = { open = true })
    if (open) ApprovalHistoryPage(log, entries, onDismiss = { open = false })
}

@Composable
private fun ApprovalHistoryPage(log: ApprovalDecisionLog, entries: List<ApprovalDecision>, onDismiss: () -> Unit) {
    val media = rememberMediaActions()
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    WindowDialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        DialogStatusBarAppearance(lightBackground = Theme[colors][background].luminance() > 0.5f)
        ApprovalHistoryView(
            entries,
            onBack = onDismiss,
            onExport = {
                val bytes = ApprovalDecisionLog.exportJson(entries).encodeToByteArray()
                if (isDesktop) scope.launch { media.saveOutcome(bytes, APPROVAL_EXPORT_NAME) } else media.share(bytes, APPROVAL_EXPORT_NAME)
            },
            onClear = { confirmClear = true },
        )
        Dialog(
            visible = confirmClear,
            onDismissRequest = { confirmClear = false },
            title = stringResource(Res.string.port2_approval_history_clear_title),
            message = stringResource(Res.string.port2_approval_history_clear_detail),
            actions = {
                Button(stringResource(Res.string.common_cancel), onClick = { confirmClear = false }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.port2_approval_history_clear), onClick = {
                    confirmClear = false
                    scope.launch { log.clear() }
                }, variant = ButtonVariant.Danger)
            },
        )
    }
}

/**
 * The history as a ledger, a day at a time: when each was answered, what was decided, and the command it was about. One
 * at a time opens where it stands, with the whole command and why it was asked.
 */
@Composable
internal fun ApprovalHistoryView(entries: List<ApprovalDecision>, onBack: () -> Unit, onExport: () -> Unit, onClear: () -> Unit) {
    ScreenScaffold(
        title = stringResource(Res.string.port2_approval_history),
        onBack = onBack,
        actions = {
            if (entries.isNotEmpty()) IconButton(Glyphs.Download, stringResource(Res.string.port2_approval_history_export), onExport)
        },
        scrollable = false,
    ) {
        if (entries.isEmpty()) {
            EmptyState(
                Glyphs.ShieldCheck,
                stringResource(Res.string.port2_approval_history_empty),
                stringResource(Res.string.port2_approval_history_detail_empty),
            )
        } else {
            val days = remember(entries) { entries.groupBy { localMoment(it.at).epochDay }.toList() }
            val use24Hour = uses24HourClock()
            val moves = lunaMotionAllowed()
            val list = rememberLazyListState()
            var open by remember { mutableStateOf<String?>(null) }
            ScrollbarBox(list, Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = PageFoot)) {
                    item(key = "count") {
                        Text(
                            pluralStringResource(Res.plurals.port2_approval_history_detail, entries.size, entries.size),
                            style = Theme[typography][bodySmall],
                            color = Theme[colors][textSecondary],
                            modifier = Modifier.padding(horizontal = PageGutter),
                        )
                    }
                    for ((day, answers) in days) {
                        item(key = "day $day") {
                            SectionLabel(dayHeading(answers.first().at / 1000), Modifier.padding(start = PageGutter, end = PageGutter, top = 22.dp, bottom = 2.dp))
                        }
                        items(answers, key = ::decisionKey) { entry ->
                            val key = decisionKey(entry)
                            DecisionRow(entry, use24Hour, open = open == key, moves = moves, onToggle = { open = if (open == key) null else key })
                        }
                    }
                    item(key = "clear") {
                        AskWord(
                            stringResource(Res.string.approvals3_calls_clear),
                            onClick = onClear,
                            // Its room for a press stands outside the words' margin.
                            modifier = Modifier.padding(start = PageGutter - 8.dp, top = 14.dp),
                            color = Theme[colors][danger],
                        )
                    }
                }
            }
        }
    }
}

/** One answer: the clock and what was decided, with the first of the command under it until a tap opens the rest. */
@Composable
private fun DecisionRow(entry: ApprovalDecision, use24Hour: Boolean, open: Boolean, moves: Boolean, onToggle: () -> Unit) {
    val at = remember(entry.at) { localMoment(entry.at) }
    val command = entry.command.takeIf { it.isNotBlank() }
    val state = stringResource(if (open) Res.string.sessions_expanded else Res.string.sessions_collapsed)
    Column(Modifier.fillMaxWidth().then(if (moves) Modifier.animateContentSize() else Modifier)) {
        Column(
            Modifier
                .padding(horizontal = PageCardSide)
                .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                .handCursor()
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = state },
        ) {
            LedgerRow(
                // Its day stands over it, so the clock alone says when.
                time = ledgerTime(at, now = at, use24Hour = use24Hour),
                title = decisionWords(entry),
                modifier = if (command != null) Modifier.closer(8.dp) else Modifier,
                detail = if (command == null && !open) entry.description else null,
                gutter = LunaRowInset,
                mark = { PhaseMark(decisionLight(entry.decision)) },
            )
            if (command != null && !open) {
                Text(
                    command,
                    style = Theme[typography][code].copy(textDirection = TextDirection.Ltr),
                    color = Theme[colors][textSecondary],
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = LunaRowInset + ledgerTimeWidth(), end = LunaRowInset, bottom = 11.dp),
                )
            }
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (command != null) AskCommand(command)
                CopyableOnDesktop {
                    Column {
                        val said = Theme[typography][bodySmall]
                        if (entry.description.isNotBlank()) Text(askStopped(entry.description), style = said, color = Theme[colors][textSecondary])
                        // Where it was asked: the chat, the tool and the gateway, each where it's known.
                        val where = listOfNotNull(entry.chatTitle, entry.toolName?.takeIf { it.isNotBlank() }, entry.gateway).joinToString(", ")
                        if (where.isNotEmpty()) Text(where, style = said, color = Theme[colors][textTertiary])
                        Text(fullMessageTime(entry.at / 1000.0, use24Hour), style = said, color = Theme[colors][textTertiary])
                    }
                }
            }
        }
    }
}

private fun decisionKey(entry: ApprovalDecision) = "${entry.at}|${entry.command.hashCode()}|${entry.choice}"

/** What was decided. An answer the app has no word for keeps the gateway's own. */
@Composable
private fun decisionWords(entry: ApprovalDecision): String = when (entry.decision) {
    ApprovalChoice.Once -> stringResource(Res.string.port2_approval_once)
    ApprovalChoice.Session -> stringResource(Res.string.port2_approval_session)
    ApprovalChoice.Always -> stringResource(Res.string.port2_approval_always)
    ApprovalChoice.Deny -> stringResource(Res.string.port2_approval_deny)
    null -> entry.choice.ifBlank { "?" }
}

/** How full the moon beside an answer is: the more it allowed, the fuller. */
private fun decisionLight(choice: ApprovalChoice?): Float = when (choice) {
    ApprovalChoice.Once -> 0.25f
    ApprovalChoice.Session -> 0.5f
    ApprovalChoice.Always -> 1f
    ApprovalChoice.Deny, null -> 0f
}

/** Takes [by] off the room an element leaves under itself, for what belongs closer to it. */
private fun Modifier.closer(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height - by.roundToPx()).coerceAtLeast(0)) { placeable.placeRelative(0, 0) }
}

private const val APPROVAL_EXPORT_NAME = "approval-history.json"
