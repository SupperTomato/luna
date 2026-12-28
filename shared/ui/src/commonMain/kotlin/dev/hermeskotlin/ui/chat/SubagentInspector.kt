package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.admin.SubagentTail
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.Subagent
import dev.hermeskotlin.core.chat.SubagentRow
import dev.hermeskotlin.core.chat.SubagentStatus
import dev.hermeskotlin.core.chat.SubagentTranscriptRead
import dev.hermeskotlin.core.chat.ToolActivity
import dev.hermeskotlin.core.chat.linkFileUris
import dev.hermeskotlin.core.chat.pollSubagentTranscript
import dev.hermeskotlin.core.chat.subagentRows
import dev.hermeskotlin.core.chat.subagentTranscriptMessages
import dev.hermeskotlin.core.media.GatewayFile
import dev.hermeskotlin.core.sessions.SessionMessage
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalFileLinks
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.TintedIconSize
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.FileText
import dev.hermeskotlin.designsystem.icons.GitFork
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MessageSquarePlus
import dev.hermeskotlin.designsystem.icons.ScrollText
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.admin.AdminField
import dev.hermeskotlin.ui.admin.AdminForm
import dev.hermeskotlin.ui.admin.AdminFormDialog
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.rememberAdminForm
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal class SubagentContext(
    val subagents: List<Subagent>,
    val onStop: ((String) -> Unit)? = null,
    val onOpen: (String, String) -> Unit,
)

internal val LocalSubagents = compositionLocalOf { SubagentContext(emptyList()) { _, _ -> } }

@Composable
internal fun rememberSubagentToolOwners(state: ChatState): List<Subagent> {
    return remember(state.messages, state.subagents) {
        if (state.subagents.isEmpty()) state.subagents else {
            val owners = state.messages.asSequence().filterIsInstance<ChatMessage.Assistant>()
                .flatMap { it.tools.asSequence() }.filter { it.name == "delegate_task" }
                .flatMap { call -> call.tasks.mapNotNull { task -> task.transcriptId?.let { it to call.id } } }
                .toMap()
            state.subagents.map { child -> owners[child.id]?.let { child.copy(toolId = it) } ?: child }
        }
    }
}

internal data class InspectorRow(val key: String, val task: SubagentRow, val depth: Int = 0) {
    val selectionKey: String get() = task.transcriptId?.let { "child:$it" } ?: key
}

internal fun selectedDelegationRow(
    messages: List<ChatMessage>,
    subagents: List<Subagent>,
    replyKey: String,
    selection: String,
): InspectorRow? {
    val reply = messages.filterIsInstance<ChatMessage.Assistant>().firstOrNull { it.key == replyKey } ?: return null
    val rows = delegationRows(reply.tools.filter { it.name == "delegate_task" }, subagents)
    return rows.firstOrNull { it.selectionKey == selection || it.key == selection }
}

internal fun delegationRows(calls: List<ToolActivity>, subagents: List<Subagent>): List<InspectorRow> {
    val owners = calls.flatMapIndexed { index, call -> call.tasks.mapNotNull { task -> task.transcriptId?.let { it to index } } }.toMap()
    return calls.flatMapIndexed { callIndex, call ->
        val candidates = subagents.filter { owners[it.id]?.let { owner -> owner == callIndex } != false }
        subagentRows(call, candidates).flatMapIndexed { index, row ->
            val slot = if (index < call.tasks.size) "call:$callIndex:$index" else row.key
            InspectorRow(slot, row).withChildren()
        }
    }.distinctBy { it.selectionKey }
}

private fun InspectorRow.withChildren(): List<InspectorRow> =
    listOf(this) + task.children.flatMap { InspectorRow(it.key, it, depth + 1).withChildren() }

/**
 * The subagents a reply sent off: one quiet line that counts them, opened a row for each with its world, its goal and
 * what it does right now. While any of them runs the line has a half moon and the time it has taken so far.
 */
@Composable
internal fun DelegationActivity(calls: List<ToolActivity>, messageKey: String) {
    val context = LocalSubagents.current
    val rows = remember(calls, context.subagents) { delegationRows(calls, context.subagents) }
    if (rows.isEmpty()) return
    var expanded by rememberSaveable(messageKey) { mutableStateOf(false) }
    var expandedRow by rememberSaveable(messageKey) { mutableStateOf<String?>(null) }
    val count = rows.count { !it.task.refused }
    val running = rows.any { it.task.status == SubagentStatus.Running }
    Column {
        WorkLine(
            icon = Glyphs.GitFork,
            words = AnnotatedString(pluralStringResource(Res.plurals.chat_subagent_count, count, count)),
            onClick = {
                expanded = !expanded
                if (expanded) expandedRow = rows.singleOrNull { !it.task.refused }?.key
            },
            expanded = expanded,
            moon = if (running) WorkState.UnderWay else null,
            said = if (running) stringResource(Res.string.chat_subagent_running) else null,
        ) {
            calls.firstOrNull { it.running }?.let { StepTime(it) }
        }
        if (expanded) {
            rows.forEach { row ->
                key(row.key) {
                    val rowExpanded = expandedRow == row.key
                    val stopId = row.task.subagentId?.takeIf { rowExpanded && row.task.status == SubagentStatus.Running }
                    val stop = context.onStop
                    SubagentListRow(
                        row, rowExpanded,
                        onToggle = { expandedRow = if (rowExpanded) null else row.key },
                        onOpen = { context.onOpen(messageKey, row.selectionKey) },
                        onStop = if (stopId != null && stop != null) ({ stop(stopId) }) else null,
                    )
                }
            }
        }
    }
}

/**
 * One subagent's work on a page of its own, which reads like a conversation: its goal for a title, how it stands and its
 * figures in one line, what can be done about it while it runs, then what it was asked, what it did and what it said.
 */
@Composable
internal fun SubagentInspector(
    selected: InspectorRow,
    runtimeId: String?,
    load: suspend (String, String?) -> SubagentTranscriptRead?,
    onStop: (String) -> Unit,
    onDismiss: () -> Unit,
    desktop: Boolean,
    modifier: Modifier,
    onSteer: (suspend (String, String) -> Boolean)? = null,
    onTail: (suspend (String) -> SubagentTail?)? = null,
) {
    val focus = remember { FocusRequester() }
    val keyboard = if (desktop) {
        Modifier.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                onDismiss()
                true
            } else false
        }.focusRequester(focus).focusable()
    } else Modifier
    val task = selected.task
    Column(modifier.then(keyboard)) {
        LunaPageHead(task.goal, onBack = null, over = stringResource(Res.string.chat_subagent_transcript), large = false) {
            IconButton(Glyphs.X, stringResource(Res.string.chat_close), onDismiss)
        }
        SubagentStatusLine(task)
        val liveId = task.subagentId?.takeIf { runtimeId != null && task.status.live }
        if (liveId != null) SubagentControls(liveId, onStop, onSteer, onTail)
        SubagentDetail(task, runtimeId, load, Modifier.weight(1f))
    }
    if (desktop) LaunchedEffect(Unit) { focus.requestFocus() }
}

/**
 * What can be done about a subagent at work: stopping it, steering it with a message it reads at its next step, and
 * following its live output, read again every two seconds while shown (`subagent.steer`, `subagent.tail`).
 */
@Composable
private fun SubagentControls(
    subagentId: String,
    onStop: (String) -> Unit,
    onSteer: (suspend (String, String) -> Boolean)?,
    onTail: (suspend (String) -> SubagentTail?)?,
) {
    val scope = rememberCoroutineScope()
    val forms = rememberAdminForm()
    var following by remember(subagentId) { mutableStateOf(false) }
    var tail by remember(subagentId) { mutableStateOf<SubagentTail?>(null) }
    var note by remember(subagentId) { mutableStateOf<String?>(null) }
    val queued = stringResource(Res.string.gwadmin_steer_queued)
    val missed = stringResource(Res.string.gwadmin_steer_missed)
    val steerTitle = stringResource(Res.string.gwadmin_steer)
    val steerDetail = stringResource(Res.string.gwadmin_steer_detail)
    val messageLabel = stringResource(Res.string.gwadmin_steer_message)
    val send = stringResource(Res.string.gwadmin_send)
    if (following && onTail != null) {
        LaunchedEffect(subagentId) {
            while (true) {
                tail = runCatching { onTail(subagentId) }.getOrNull() ?: tail
                delay(2_000)
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LunaHermesActions {
            Button(
                stringResource(Res.string.chat_stop), onClick = { onStop(subagentId) }, variant = ButtonVariant.Secondary, size = ButtonSize.Small,
                leadingIcon = Glyphs.Square, accessibleLabel = stringResource(Res.string.chat_subagent_stop),
            )
            if (onSteer != null) {
                Button(steerTitle, size = ButtonSize.Small, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.MessageSquarePlus, onClick = {
                    forms.open(AdminForm(steerTitle, steerDetail, listOf(AdminField("text", messageLabel, multiline = true)), send) { v ->
                        val text = v["text"].orEmpty()
                        scope.launch {
                            note = try {
                                if (onSteer(subagentId, text)) queued else missed
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                e.message ?: missed
                            }
                        }
                    })
                })
            }
            if (onTail != null) {
                Button(
                    stringResource(if (following) Res.string.gwadmin_tail_stop else Res.string.gwadmin_tail),
                    size = ButtonSize.Small, variant = ButtonVariant.Ghost, leadingIcon = Glyphs.ScrollText,
                    onClick = { following = !following },
                )
            }
        }
        note?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
        val shown = tail
        if (following && shown != null) {
            val words = if (shown.available) shown.text.takeLast(TAIL_CHARS) else stringResource(Res.string.gwadmin_tail_unavailable)
            Box(Modifier.workWell()) {
                SelectionContainer {
                    Text(
                        words.ifBlank { "…" },
                        style = Theme[typography][bodySmall], color = Theme[colors][textSecondary],
                        modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScrollWithBar().padding(PageCardSide),
                    )
                }
            }
        }
    }
    AdminFormDialog(forms.form, forms::dismiss)
}

private const val TAIL_CHARS = 4_000

/**
 * A subagent under the line that counts them: its world, its goal, and what it does right now or how it ended. Tapped, it
 * tells the last of what it did, which leads on to its transcript; one that runs can be stopped then.
 */
@Composable
private fun SubagentListRow(row: InspectorRow, expanded: Boolean, onToggle: () -> Unit, onOpen: () -> Unit, onStop: (() -> Unit)?) {
    val task = row.task
    val failed = task.status == SubagentStatus.Failed
    val status = stringResource(statusWords(task.status))
    val disclosure = stringResource(if (expanded) Res.string.chat_expanded else Res.string.chat_collapsed)
    val interaction = remember { MutableInteractionSource() }
    Column(Modifier.padding(start = NESTED_INDENT * row.depth.coerceAtMost(4))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                WorkLight(interaction)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .handCursor()
                        .clickable(interaction, indication = null, role = Role.Button, onClick = onToggle)
                        .semantics { stateDescription = "$status, $disclosure" }
                        .heightIn(min = MinTouchTarget)
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(SubagentWorldGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SubagentWorld(task)
                    Column(Modifier.weight(1f)) {
                        Text(
                            task.goal, style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium), color = Theme[colors][text],
                            maxLines = if (expanded) 5 else 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (!expanded) Text(
                            nowOrEnd(task, status), style = Theme[typography][bodySmall], color = Theme[colors][if (failed) danger else textSecondary],
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!task.status.live) task.durationSeconds?.let {
                        Text(formatDuration(it), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1)
                    }
                }
            }
            if (onStop != null) {
                IconButton(Glyphs.Square, stringResource(Res.string.chat_subagent_stop), onStop, tint = Theme[colors][text], iconSize = 16.dp)
            }
        }
        if (expanded) {
            val told = remember(task, status) {
                (task.activity.takeLast(2) + listOfNotNull(task.thinking, task.summary.takeUnless { task.status.live }))
                    .mapNotNull { it.lineSequence().firstOrNull()?.trim()?.takeIf(String::isNotEmpty) }
                    .distinct().takeLast(2).ifEmpty { listOf(status) }
            }
            val open = stringResource(Res.string.chat_subagent_open_transcript)
            Column(
                Modifier
                    .padding(start = SubagentWorldSize + SubagentWorldGap)
                    .fillMaxWidth()
                    .heightIn(min = MinTouchTarget)
                    .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                    .handCursor()
                    .clickable(onClickLabel = open, role = Role.Button, onClick = onOpen)
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                told.forEachIndexed { index, line ->
                    // Why it failed is what it said last.
                    val why = failed && index == told.lastIndex
                    Text(line, style = Theme[typography][bodySmall], color = Theme[colors][if (why) danger else textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                // A screen reader has it as what the tap does.
                Text(open, Modifier.padding(top = 4.dp).clearAndSetSemantics {}, style = Theme[typography][label], color = Theme[colors][accentText])
            }
        }
    }
}

private val NESTED_INDENT = 16.dp

/** What a subagent does right now, in one line, else how it ended and what with. */
@Composable
private fun nowOrEnd(task: SubagentRow, status: String): String {
    val now = listOfNotNull(task.thinking, task.activity.lastOrNull()).takeIf { task.status.live }
        ?.firstNotNullOfOrNull { said -> said.lineSequence().firstOrNull(String::isNotBlank)?.trim() }
    val meta = subagentMeta(task, includeStatus = false, includeTime = false)
    return now ?: if (meta.isEmpty()) status else "$status, $meta"
}

/** How the subagent stands and its figures, beside its world. */
@Composable
private fun SubagentStatusLine(task: SubagentRow) {
    val status = stringResource(statusWords(task.status))
    val meta = subagentMeta(task, includeStatus = false)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(SubagentWorldGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SubagentWorld(task)
        Text(
            if (meta.isEmpty()) status else "$status, $meta",
            style = Theme[typography][bodySmall].tabular(),
            color = Theme[colors][if (task.status == SubagentStatus.Failed) danger else textSecondary],
        )
    }
}

@Composable
private fun SubagentDetail(
    task: SubagentRow,
    runtimeId: String?,
    load: suspend (String, String?) -> SubagentTranscriptRead?,
    modifier: Modifier,
) {
    val id = task.transcriptId
    val fetch by rememberUpdatedState(load)
    val childLive by rememberUpdatedState(task.status.live)
    val list = rememberLazyListState()
    var followTail by remember(id, runtimeId) { mutableIntStateOf(0) }
    var rows by remember(id, runtimeId) { mutableStateOf(emptyList<SessionMessage>()) }
    var loading by remember(id, runtimeId) { mutableStateOf(id != null && runtimeId != null) }
    var available by remember(id, runtimeId) { mutableStateOf(false) }
    LaunchedEffect(id, runtimeId) {
        if (id == null || runtimeId == null) return@LaunchedEffect
        pollSubagentTranscript(load = { fetch(id, it) }, isChildLive = { childLive }) { ready, updated ->
            if (rows.isNotEmpty() && updated != rows && !list.canScrollForward && !list.isScrollInProgress) {
                followTail++
            }
            rows = updated
            available = ready
            loading = false
        }
    }
    LaunchedEffect(id, runtimeId, followTail) {
        if (followTail == 0) return@LaunchedEffect
        // Let the appended text remeasure before following the bottom, including a growing last item.
        withFrameNanos {}
        withFrameNanos {}
        val last = list.layoutInfo.totalItemsCount - 1
        if (last >= 0 && !list.isScrollInProgress) {
            list.scrollToItem(last, scrollOffset = Int.MAX_VALUE / 2)
        }
    }
    val showReasoning = LocalAppSettings.current.showReasoning
    val messages = remember(rows) {
        subagentTranscriptMessages(rows).filter { it is ChatMessage.User || it is ChatMessage.Assistant }
    }
    // Prefer the stored instruction over the short goal used as the header.
    val firstPrompt = messages.firstOrNull() as? ChatMessage.User
    val instructions = firstPrompt?.text?.takeIf { it.isNotBlank() } ?: task.goal
    val transcript = if (firstPrompt == null) messages else messages.drop(1)
    val finalText = (transcript.lastOrNull() as? ChatMessage.Assistant)?.text?.trim()
    val result = task.summary?.trim()?.takeIf { it.isNotEmpty() && it != finalText }
    val openFile = LocalFileLinks.current
    FadingColumn(
        modifier.fillMaxWidth(), state = list,
        contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = 14.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item("task") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PartName(stringResource(Res.string.chat_subagent_instructions))
                SubagentPrompt(instructions)
            }
        }
        if (messages.isEmpty()) {
            item("transcript-status") {
                if (loading) TranscriptOnItsWay() else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PartName(stringResource(if (available) Res.string.chat_subagent_transcript_empty else Res.string.chat_subagent_transcript_unavailable))
                    SubagentActivityTimeline(task.activity)
                    task.thinking?.let {
                        // What it thinks is set apart from what it says: the serif's italic, a little further in.
                        val thought = Theme[typography][section].copy(fontSize = 16.sp, lineHeight = 24.sp, fontStyle = FontStyle.Italic)
                        Text(it, Modifier.padding(start = WorkMark + WorkGap), style = thought, color = Theme[colors][textSecondary])
                    }
                }
            }
        }
        items(transcript, key = { it.key }) { message ->
            when (message) {
                is ChatMessage.User -> SubagentPrompt(message.text)
                is ChatMessage.Assistant -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (showReasoning && message.reasoning.isNotBlank()) {
                        Reasoning(message.reasoning, streaming = false)
                    }
                    message.commentary.forEach { update ->
                        MarkdownText(remember(update) { linkFileUris(update) })
                    }
                    if (message.tools.isNotEmpty()) Tools(message.tools, message.key, inlineDetails = true)
                    if (message.text.isNotBlank()) SelectionContainer { MarkdownText(message.text) }
                }
                else -> Unit
            }
        }
        if (result != null && (!task.status.live || messages.isEmpty())) {
            item("result") {
                CommentableSelection(CommentSource(task.key, "the result of the subagent working on “${task.goal.take(80)}”")) {
                    MarkdownText(result)
                }
            }
        }
        val files = task.filesWritten.distinct()
        items(files, key = { "file:$it" }) { path ->
            Column {
                if (path == files.first()) PartName(stringResource(Res.string.chat_subagent_files_written))
                WrittenFile(path, openFile)
            }
        }
    }
}

/** The name of a part of the page, quiet over what it names. */
@Composable
private fun PartName(words: String) = Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])

/** A file the subagent wrote. One the app can open does so on a tap, and is in full ink. */
@Composable
private fun WrittenFile(path: String, openFile: ((String) -> Unit)?) {
    val file = remember(path) { GatewayFile.fromLink(path) }
    val open = openFile.takeIf { file != null }
    Row(
        Modifier.fillMaxWidth().heightIn(min = MinTouchTarget)
            .then(if (open != null) Modifier.handCursor().clickable(role = Role.Button) { open(path) } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(WorkGap), verticalAlignment = Alignment.CenterVertically,
    ) {
        TintedIcon(Glyphs.FileText, Theme[colors][textTertiary], Modifier.size(WorkMark), TintedIconSize.Small)
        Text(
            file?.name ?: path, Modifier.weight(1f), style = Theme[typography][bodySmall], color = Theme[colors][if (open != null) text else textSecondary],
            maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

/** What the subagent was asked, in the serif of the user's own prompts. A long brief is set as text to read. */
@Composable
private fun SubagentPrompt(text: String) = SelectionContainer {
    MarkdownText(text, Modifier.fillMaxWidth(), textStyle = Theme[typography][if (text.length <= SHORT_PROMPT) section else body])
}

private const val SHORT_PROMPT = 280

/** The transcript on its way: the lines of a reply, without words yet. */
@Composable
private fun TranscriptOnItsWay() {
    val loading = stringResource(Res.string.sessions_loading)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = loading }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(1f, 0.92f, 0.56f).forEach { Skeleton(Modifier.fillMaxWidth(it).height(12.dp), CircleShape) }
    }
}
