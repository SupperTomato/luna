package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ConversationTimeline
import dev.hermeskotlin.core.chat.TimelineEntry
import dev.hermeskotlin.core.chat.TimelineProblem
import dev.hermeskotlin.core.chat.TimelineState
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListOrdered
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** A menu can outlive the transcript it was opened on. Check the binding again at the tap. */
@Composable
internal fun TimelineMenuAction(viewModel: ChatViewModel, target: ChatTarget, id: String?, dismiss: () -> Unit) {
    val session by viewModel.gatewayScreenOwner.collectAsStateWithLifecycle()
    val version by viewModel.chatOwnerVersion.collectAsStateWithLifecycle()
    val source = session ?: return
    fun current() = id != null && source.state.value.storedSessionId == id &&
        (target.storedSessionId == null || target.storedSessionId == id) &&
        source.gateway == target.gateway.gatewayUrl && source.profile == target.profile &&
        viewModel.gatewayScreenOwner.value === source && viewModel.chatOwnerVersion.value == source.ownerVersion &&
        viewModel.targetFor(source)?.copy(readUpTo = null) == target.copy(readUpTo = null)
    if (version != source.ownerVersion || !current()) return
    SheetAction(stringResource(Res.string.timeline85_title), Glyphs.ListOrdered, {
        dismiss()
        if (current()) source.timeline.open()
    })
}

internal data class TimelinePrompt(val rowId: Long?, val localKey: String?, val preview: String, val timestamp: Double?)

private fun ChatMessage.User.timelineRowId() = rowId ?: reactionRowId
    ?: key.takeIf { it.startsWith("row-") }?.drop(4)?.toLongOrNull()

private val promptSpaces = Regex("\\s+")

/** Mirror the index preview: collapsed whitespace, at most 120 Unicode characters including the ellipsis. */
private fun String.indexPreview(): String {
    val text = trim().replace(promptSpaces, " ")
    var end = 0
    var cut = 0
    repeat(120) {
        if (end >= text.length) return text
        cut = end
        end += if (text[end].isHighSurrogate() && text.getOrNull(end + 1)?.isLowSurrogate() == true) 2 else 1
    }
    return if (end == text.length) text else text.take(cut).trimEnd() + "…"
}

// On the session authority a running turn is indexed before message.complete gives the bubble its row id.
// Only reconcile the unclaimed end of a complete index; repeated prompts elsewhere remain separate visits.
private fun List<ChatMessage>.liveMatch(last: TimelineEntry): ChatMessage.User? {
    val prompt = lastOrNull { it is ChatMessage.User && !it.hidden && !it.queued } as? ChatMessage.User ?: return null
    if (!prompt.key.startsWith("local-") || prompt.timelineRowId() != null || prompt.pending || prompt.check != null) return null
    val sent = prompt.timestamp
    val stored = last.timestamp
    if (sent != null && stored != null && kotlin.math.abs(sent - stored) > 60) return null
    if (prompt.text.isBlank() || prompt.text.indexPreview() != last.preview) return null
    return prompt.takeUnless { any { it is ChatMessage.User && it.timelineRowId() == last.rowId } }
}

/** Keep the display index's order, not row-id order. A loaded mark can use its actual list key, even after compaction. */
internal fun timelinePrompts(index: List<TimelineEntry>, loaded: List<ChatMessage>, complete: Boolean = true): List<TimelinePrompt> {
    val last = index.lastOrNull()?.takeIf { complete }
    val live = last?.let { loaded.liveMatch(it) }
    val local = loaded.mapNotNull { message ->
        if (message !is ChatMessage.User || message.hidden) return@mapNotNull null
        val id = if (message === live) last.rowId else message.timelineRowId()
        val text = message.text.ifBlank { message.attachments.joinToString { it.name } }
        TimelinePrompt(id, message.key, text.take(240).replace('\n', ' ').replace('\r', ' ').trim(), message.timestamp)
    }
    val byId = local.associateBy { it.rowId }
    val seen = mutableSetOf<Long>()
    return buildList {
        for (entry in index) if (seen.add(entry.rowId)) {
            add(byId[entry.rowId] ?: TimelinePrompt(entry.rowId, null, entry.preview, entry.timestamp))
        }
        for (prompt in local) if (prompt.rowId == null || seen.add(prompt.rowId)) add(prompt)
    }
}

@Composable
internal fun TimelineDialog(timeline: ConversationTimeline, page: TimelineState, loaded: List<ChatMessage>, fold: ComposerFold) {
    fun navigate(key: String?) {
        if (timeline.state.value !== page) return
        fold.timelineJump(key)
        timeline.close()
    }
    key(timeline) {
        ThreadSurface(docked = false, onDismiss = timeline::back) {
            TimelineContent(timeline, page, loaded, onLocal = { navigate(it) }, onLatest = { navigate(null) })
        }
    }
}

@Composable
internal fun TimelineContent(
    timeline: ConversationTimeline,
    state: TimelineState,
    loaded: List<ChatMessage>,
    onLocal: (String) -> Unit,
    onLatest: () -> Unit,
) {
    // The list and filter survive a trip into a prompt. Filtering never starts Find's whole-chat read.
    val filter = rememberTextFieldState()
    val list = rememberLazyListState()
    val query = filter.text.toString().trim()
    LaunchedEffect(query) { list.requestScrollToItem(0) }
    val window = state.window
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ThreadHeader(
                stringResource(if (window == null) Res.string.timeline85_title else Res.string.timeline85_history),
                docked = true, onClose = timeline::close, onBack = if (window != null) timeline::back else null,
            )
            if (window != null) {
                TimelineHistory(window, Modifier.fillMaxWidth().weight(1f))
            } else {
                TextField(filter, Modifier.fillMaxWidth(), placeholder = stringResource(Res.string.composer3_outline_filter),
                    leadingIcon = Glyphs.Search, clearable = true)
                val problem = state.problem
                val localOnly = problem == TimelineProblem.Unsupported
                when {
                    state.loading -> Spinner(Modifier.size(24.dp).align(Alignment.CenterHorizontally))
                    problem != null -> TimelineError(problem, timeline::retry)
                    state.nextCursor != null -> Button(
                        stringResource(Res.string.timeline85_more, state.entries.size, state.total),
                        onClick = timeline::more, modifier = Modifier.fillMaxWidth(), variant = ButtonVariant.Secondary,
                    )
                }
                // An assistant streaming new words hasn't changed any of the prompt marks.
                val settled = loaded.takeUnless { (it.lastOrNull() as? ChatMessage.Assistant)?.streaming == true }
                // Don't pin a loaded tail key at the top while waiting for the first, older index page.
                val firstRead = state.loading && state.entries.isEmpty()
                val complete = state.nextCursor == null
                val prompts = remember(
                    state.entries, firstRead, localOnly, complete, loaded.size, loaded.firstOrNull()?.key, loaded.lastOrNull()?.key, settled,
                ) {
                    if (firstRead) emptyList() else timelinePrompts(if (localOnly) emptyList() else state.entries, loaded, complete)
                }
                val shown = remember(prompts, query) {
                    if (query.isEmpty()) prompts else prompts.filter { it.preview.contains(query, ignoreCase = true) }
                }
                FadingColumn(Modifier.fillMaxWidth().weight(1f), state = list) {
                    if (shown.isEmpty() && !state.loading && (problem == null || localOnly)) item {
                        Text(stringResource(if (query.isEmpty()) Res.string.timeline85_empty else Res.string.composer3_outline_none),
                            Modifier.padding(vertical = 12.dp), color = Theme[colors][textSecondary])
                    }
                    items(shown, key = { it.rowId?.let { id -> "id:$id" } ?: "key:${it.localKey}" }) { prompt ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).handCursor().clickable(enabled = !state.loading) {
                            if (prompt.localKey != null) onLocal(prompt.localKey) else prompt.rowId?.let(timeline::jump)
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(prompt.preview.ifBlank { "…" }, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            MessageTimeLabel(prompt.timestamp)
                        }
                    }
                }
            }
            Button(stringResource(Res.string.chat_jump_latest), onClick = onLatest, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TimelineError(problem: TimelineProblem, retry: () -> Unit) {
    val message = when (problem) {
        TimelineProblem.Unsupported -> Res.string.timeline85_unsupported
        TimelineProblem.Missing -> Res.string.timeline85_missing
        TimelineProblem.Invalid -> Res.string.timeline85_invalid
        TimelineProblem.Refused -> Res.string.timeline85_refused
        TimelineProblem.SignIn -> Res.string.app_sign_in_again
        TimelineProblem.Unavailable -> Res.string.chat_history_failed
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(message), Modifier.weight(1f), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        if (problem != TimelineProblem.Unsupported) {
            Button(stringResource(Res.string.chat_retry), onClick = retry, variant = ButtonVariant.Secondary)
        }
    }
}
