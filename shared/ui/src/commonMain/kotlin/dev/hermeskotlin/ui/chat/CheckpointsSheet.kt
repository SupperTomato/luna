package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.Checkpoint
import dev.hermeskotlin.core.chat.CheckpointDiff
import dev.hermeskotlin.core.chat.Checkpoints
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.HorizontalScrollbar
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.ledgerTimeWidth
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.dangerSoft
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.success
import dev.hermeskotlin.designsystem.successSoft
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.agents4.SessionChangesCard
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

data class CheckpointsState(
    /** Null until the first answer arrives. */
    val list: Checkpoints? = null,
    /** Offline, or a chat with nothing on the gateway yet. */
    val unavailable: Boolean = false,
    /** Why the gateway couldn't list them; empty when it gave no reason. */
    val error: String? = null,
    /** Each opened checkpoint's changes since; a key with a null value is still loading. */
    val diffs: Map<String, CheckpointDiff?> = emptyMap(),
    /** The checkpoint being restored right now. */
    val restoring: String? = null,
    /** How the last restore went. */
    val message: String? = null,
)

/**
 * The open chat's checkpoints: Hermes snapshots the chat's folder just before the agent changes files, and
 * any snapshot can be compared with the folder now, or restored (Desktop's and the terminal's `/rollback`).
 */
class CheckpointsController(private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(CheckpointsState())
    val state: StateFlow<CheckpointsState> = _state.asStateFlow()

    private var loading: Job? = null

    /** The chat the sheet shows; answers that come back for another one, after a switch, are dropped. */
    private var shown: ChatSession? = null
    private var open = false

    /** The chat the sheet shows, for its whole-session card (agents4/SessionChangesCard.kt). */
    internal val shownChat: ChatSession? get() = shown

    /** Bumped whenever the folder or the chat may have changed, so a diff read before then is dropped. */
    private var folderVersion = 0

    fun load(chat: ChatSession?) {
        loading?.cancel()
        // Reopened on the same chat mid-restore: Restore stays off until that one ends.
        val restoring = _state.value.restoring.takeIf { chat != null && chat === shown }
        open = true
        shown = chat
        folderVersion++
        _state.value = CheckpointsState(restoring = restoring)
        loading = scope.launch {
            if (chat == null) return@launch _state.update { it.copy(unavailable = true) }
            read(chat).fold(
                onSuccess = { list -> _state.update { if (list == null) it.copy(unavailable = true) else it.copy(list = list) } },
                onFailure = { e -> _state.update { it.copy(error = e.message.orEmpty()) } },
            )
        }
    }

    fun close() {
        open = false
    }

    /** The open chat changed; while the sheet is up, it shows the new chat's checkpoints. */
    fun follow(chat: ChatSession?) {
        if (open && chat !== shown) load(chat)
    }

    /** Reads what changed since [checkpoint], once; a failed read is tried again on the next call. */
    fun loadDiff(chat: ChatSession?, checkpoint: Checkpoint) {
        if (chat == null || chat !== shown) return
        val known = _state.value.diffs
        if (checkpoint.hash in known && known[checkpoint.hash]?.error == null) return
        _state.update { it.copy(diffs = it.diffs + (checkpoint.hash to null)) }
        val asked = folderVersion
        scope.launch {
            val diff = chat.checkpointDiff(checkpoint)
            if (asked == folderVersion) _state.update { it.copy(diffs = it.diffs + (checkpoint.hash to diff)) }
        }
    }

    fun restore(chat: ChatSession?, checkpoint: Checkpoint) {
        if (!open || chat == null || chat !== shown || _state.value.restoring != null) return
        if (_state.value.list?.checkpoints?.none { it === checkpoint } == true) return
        folderVersion++
        _state.update { it.copy(restoring = checkpoint.hash, message = null) }
        scope.launch {
            val outcome = chat.restoreCheckpoint(checkpoint)
            // The folder changed, so every diff read so far is stale; the gateway also snapshots it before restoring.
            val list = read(chat).getOrNull()
            if (chat === shown) {
                folderVersion++
                _state.update { it.copy(list = list ?: it.list, diffs = emptyMap(), restoring = null, message = outcome) }
            }
        }
    }

    private suspend fun read(chat: ChatSession): Result<Checkpoints?> = try {
        Result.success(chat.checkpoints())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

@Composable
fun CheckpointsSheet(
    visible: Boolean,
    controller: CheckpointsController,
    onLoad: () -> Unit,
    onDiff: (Checkpoint) -> Unit,
    onRestore: (Checkpoint) -> Unit,
    /** A reply is running; the gateway won't restore until it ends. */
    running: Boolean,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(visible) { if (visible) onLoad() else controller.close() }
    CheckpointsSheetView(
        visible, controller.state.collectAsStateWithLifecycle().value, onDiff, { target ->
            if (controller.state.value.list?.checkpoints?.any { it === target } == true) onRestore(target)
        }, running, onDismiss,
        // Everything this session changed, and how it was checked, above the checkpoints (agents4/SessionChangesCard.kt).
        top = { SessionChangesCard(controller.shownChat) },
    )
}

/**
 * The checkpoints as a ledger: under each day the times they were taken at, what the agent was about to do, and one quiet
 * way back. A line opens to what has changed since. Apart from its controller, so previews can draw it from sample data.
 */
@Composable
internal fun CheckpointsSheetView(
    visible: Boolean,
    state: CheckpointsState,
    onDiff: (Checkpoint) -> Unit,
    onRestore: (Checkpoint) -> Unit,
    running: Boolean,
    onDismiss: () -> Unit,
    initiallyExpanded: String? = null,
    /** Drawn above the checkpoints while there are any: the whole session's changes. */
    top: (@Composable () -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    var confirm by remember(visible, state.list, running, state.restoring) { mutableStateOf<Checkpoint?>(null) }
    val use24Hour = uses24HourClock()
    LunaChatSheet(visible = visible, onDismiss = onDismiss) {
        val list = state.list
        val checkpoints = list?.takeIf { it.enabled }?.checkpoints.orEmpty()
        TallSheet {
            SheetHead(
                stringResource(Res.string.chat_checkpoints_title),
                note = if (checkpoints.isEmpty()) {
                    stringResource(Res.string.chat_checkpoints_subtitle)
                } else {
                    pluralStringResource(Res.plurals.moon_sheets_checkpoints, checkpoints.size, checkpoints.size)
                },
            )
            state.message?.let { SheetNote(it, Modifier.padding(bottom = 10.dp), Theme[colors][textColor]) }
            if (running && checkpoints.isNotEmpty()) {
                SheetNote(stringResource(Res.string.chat_checkpoints_restore_waits), Modifier.padding(bottom = 10.dp), Theme[colors][textColor])
            }
            when {
                list == null && state.error != null ->
                    LunaSheetEmpty(Glyphs.CloudOff, state.error.ifEmpty { stringResource(Res.string.chat_checkpoints_read_failed) }, error = true)
                list == null && state.unavailable ->
                    LunaSheetEmpty(Glyphs.History, stringResource(Res.string.chat_available_after_first_reply))
                list == null -> LunaSheetSkeleton(rows = 3)
                !list.enabled -> LunaSheetEmpty(
                    Glyphs.History,
                    stringResource(Res.string.moon_sheets_checkpoints_off),
                    body = stringResource(Res.string.moon_sheets_checkpoints_off_body),
                )
                checkpoints.isEmpty() -> LunaSheetEmpty(
                    Glyphs.History,
                    stringResource(Res.string.moon_sheets_checkpoints_none),
                    body = stringResource(Res.string.moon_sheets_checkpoints_none_body),
                )
                else -> {
                    val days = remember(checkpoints) { checkpointDays(checkpoints) }
                    // The column of times, with no room kept for it where none of them has one.
                    val times = if (days.keys.all { it == null }) 0.dp else ledgerClockWidth(use24Hour)
                    val listState = rememberLazyListState()
                    ScrollbarBox(listState, Modifier.fillMaxWidth().weight(1f, fill = false)) {
                        LazyColumn(
                            Modifier.fillMaxWidth().then(if (LocalDesktopLayout.current) Modifier.heightIn(max = 560.dp) else Modifier),
                            state = listState,
                        ) {
                            if (top != null) item(key = "session") { Box(Modifier.padding(horizontal = LunaSheetCardEdge)) { top() } }
                            for ((day, taken) in days) {
                                if (day != null) item(key = "day-$day") { LunaSheetLabel(day) }
                                items(taken, key = { it.hash }) { checkpoint ->
                                    CheckpointRow(
                                        checkpoint,
                                        clock = remember(checkpoint, use24Hour) { checkpoint.clock(use24Hour) },
                                        times = times,
                                        expanded = expanded == checkpoint.hash,
                                        diff = state.diffs[checkpoint.hash],
                                        diffAsked = checkpoint.hash in state.diffs,
                                        restoring = state.restoring == checkpoint.hash,
                                        canRestore = state.restoring == null && !running,
                                        onToggle = { expanded = if (expanded == checkpoint.hash) null else checkpoint.hash },
                                        onDiff = { onDiff(checkpoint) },
                                        onRestore = { confirm = checkpoint },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    val reviewed = confirm?.takeIf { target -> state.list?.checkpoints?.any { it === target } == true }
    RestoreDialog(reviewed, use24Hour, onDismiss = { confirm = null }, onConfirm = { target ->
        if (visible && !running && state.restoring == null && reviewed === target) onRestore(target)
    })
}

@Composable
private fun RestoreDialog(checkpoint: Checkpoint?, use24Hour: Boolean, onDismiss: () -> Unit, onConfirm: (Checkpoint) -> Unit) {
    // Kept while the dialog fades out, so its text doesn't lose the time.
    var shown by remember { mutableStateOf(checkpoint) }
    if (checkpoint != null) shown = checkpoint
    val target = shown ?: return
    Dialog(
        visible = checkpoint != null,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.chat_checkpoints_restore_title),
        message = stringResource(Res.string.chat_checkpoints_restore_message, checkpointTime(target, use24Hour)),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.chat_restore), onClick = { onDismiss(); onConfirm(target) }, variant = ButtonVariant.Danger)
        },
    )
}

/** One checkpoint: its [clock] in the column of [times], what was about to happen, its hash as git shows it, and the way back. */
@Composable
private fun CheckpointRow(
    checkpoint: Checkpoint,
    clock: String?,
    times: Dp,
    expanded: Boolean,
    diff: CheckpointDiff?,
    diffAsked: Boolean,
    restoring: Boolean,
    canRestore: Boolean,
    onToggle: () -> Unit,
    onDiff: () -> Unit,
    onRestore: () -> Unit,
) {
    // Also asks again once a restore or reopening the sheet drops the changes read so far.
    LaunchedEffect(expanded, diffAsked) { if (expanded) onDiff() }
    val start = LunaSheetEdge + times
    Column(Modifier.fillMaxWidth()) {
        LineAndKey(
            start,
            line = {
                val opens = stringResource(if (expanded) Res.string.chat_checkpoints_hide_changes else Res.string.chat_checkpoints_show_changes)
                Row(Modifier.sheetLine(clickLabel = opens, onClick = onToggle)) {
                    if (times > 0.dp) {
                        Text(
                            clock.orEmpty(),
                            style = Theme[typography][caption],
                            color = Theme[colors][textMuted],
                            singleLine = true,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.width(times).alignByBaseline(),
                        )
                    }
                    Column(Modifier.weight(1f).alignByBaseline(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            checkpoint.message.ifBlank { stringResource(Res.string.chat_checkpoint) },
                            style = lunaRowWords,
                            color = Theme[colors][textColor],
                            maxLines = if (expanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // A time that can't be read is shown as git wrote it.
                        val raw = checkpoint.timestamp.takeIf { clock == null && it.isNotBlank() }
                        Text(
                            listOfNotNull(raw, checkpoint.shortHash).joinToString(", "),
                            style = Theme[typography][code],
                            color = Theme[colors][textTertiary],
                        )
                    }
                }
            },
            key = {
                Button(
                    stringResource(Res.string.chat_restore),
                    onClick = onRestore,
                    modifier = Modifier.heightIn(min = MinTouchTarget),
                    variant = ButtonVariant.Ghost,
                    size = ButtonSize.Small,
                    loading = restoring,
                    enabled = canRestore,
                )
            },
        )
        if (expanded) ChangesSince(diff.takeIf { diffAsked }, start)
    }
}

/** The ledger's column of times where a row has no other: the whole clock fits, also one that says which half of the day it is. */
@Composable
internal fun ledgerClockWidth(use24Hour: Boolean): Dp = ledgerTimeWidth() * (if (use24Hour) 1f else WITH_AM_PM)

/**
 * A [line] of the ledger and at its end the quiet [key] that goes with it, their words on one baseline. Rows with the same
 * key either all have it there or, where that leaves the line's words, which begin at [start], too little room, all have it
 * under them.
 */
@Composable
internal fun LineAndKey(start: Dp, line: @Composable () -> Unit, key: @Composable () -> Unit) {
    Layout(contents = listOf(line, key)) { (lines, keys), constraints ->
        val width = constraints.maxWidth
        val back = keys.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        // A quiet key's word stands in from its edge: it ends on the sheet's margin, or begins where the line's words do.
        val inset = ButtonSize.Small.horizontalPadding
        val end = width - (LunaSheetEdge - inset).roundToPx()
        // The line's own margin may lie under the key; the light it has under a finger may not.
        val room = end - back.width + LunaSheetCardEdge.roundToPx()
        if (room - (start + LunaSheetEdge).roundToPx() < NARROWEST_WORDS.roundToPx()) {
            val words = lines.first().measure(Constraints.fixedWidth(width))
            val under = words.height - 8.dp.roundToPx()
            return@Layout layout(width, under + back.height) {
                words.placeRelative(0, 0)
                back.placeRelative((start - inset).roundToPx(), under)
            }
        }
        val words = lines.first().measure(Constraints.fixedWidth(room))
        val level = words[FirstBaseline] != AlignmentLine.Unspecified && back[FirstBaseline] != AlignmentLine.Unspecified
        val drop = if (level) words[FirstBaseline] - back[FirstBaseline] else 0
        val head = maxOf(0, -drop)
        layout(width, head + maxOf(words.height, back.height + drop)) {
            words.placeRelative(0, head)
            back.placeRelative(end - back.width, head + drop)
        }
    }
}

/** What has changed since a checkpoint, under its line: the diff, or in words that nothing has or why it isn't known. */
@Composable
private fun ChangesSince(diff: CheckpointDiff?, start: Dp) {
    val inWords = Modifier.padding(start = start, end = LunaSheetEdge, bottom = 12.dp)
    when {
        diff == null -> {
            val loading = stringResource(Res.string.app_loading)
            Column(
                inWords.padding(top = 4.dp).semantics(mergeDescendants = true) { contentDescription = loading },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Skeleton(Modifier.fillMaxWidth(0.8f).height(12.dp), CircleShape)
                Skeleton(Modifier.fillMaxWidth(0.5f).height(12.dp), CircleShape)
            }
        }
        diff.error != null -> CopyableOnDesktop {
            Text(diff.error.orEmpty(), style = Theme[typography][bodySmall], color = Theme[colors][danger], modifier = inWords)
        }
        diff.unchanged -> Text(
            stringResource(Res.string.chat_checkpoints_unchanged),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            modifier = inWords,
        )
        else -> Box(Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, top = 2.dp, bottom = 12.dp)) { Well { DiffText(diff) } }
    }
}

/** A recess for what a machine wrote, as wide as its place: a diff, a command's output. */
@Composable
internal fun Well(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well])) { content() }
}

/**
 * What [CheckpointDiff.stat] comes to, then the unified diff. The words keep the ink of text: which lines came and went
 * shows in the light behind them, and git's own headings stand back. Long lines scroll sideways.
 */
@Composable
internal fun DiffText(diff: CheckpointDiff) {
    val stat = remember(diff.stat) { parseDiffStat(diff.stat) }
    val lines = remember(diff.diff) {
        if (diff.diff.isBlank()) {
            emptyList()
        } else {
            val raw = stripAnsi(diff.diff).trimEnd().lines().take(DIFF_LINES)
            val kinds = classifyDiffLines(raw)
            raw.zip(kinds) { line, kind -> trimDiffLine(line) to kind }
        }
    }
    val style = Theme[typography][code]
    val changed = Theme[colors][textColor]
    val context = Theme[colors][textSecondary]
    val heading = Theme[colors][textTertiary]
    val added = Theme[colors][successSoft]
    val removed = Theme[colors][dangerSoft]
    Column(Modifier.fillMaxWidth()) {
        if (diff.stat.isNotBlank()) DiffSummary(diff.stat, stat)
        if (lines.isNotEmpty()) {
            val sideways = rememberScrollState()
            // On the desktop the diff can be selected and copied, and a bar along its foot scrolls the long lines.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val across = maxWidth
                CopyableOnDesktop {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScrollWithBar()
                            .fadeWhereMore(sideways, sideways = true).horizontalScroll(sideways)
                            .padding(vertical = 10.dp),
                    ) {
                        // Every line is as wide as the longest, so the light behind a changed one reaches the end.
                        Column(Modifier.widthIn(min = across).width(IntrinsicSize.Max)) {
                            for ((line, kind) in lines) {
                                Text(
                                    line,
                                    style = style,
                                    color = when (kind) {
                                        DiffLineKind.Added, DiffLineKind.Removed -> changed
                                        DiffLineKind.Context -> context
                                        DiffLineKind.Hunk, DiffLineKind.FileHeader -> heading
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            when (kind) {
                                                DiffLineKind.Added -> added
                                                DiffLineKind.Removed -> removed
                                                else -> Color.Transparent
                                            },
                                        )
                                        .padding(horizontal = DIFF_EDGE, vertical = if (kind == DiffLineKind.Hunk) 4.dp else 0.dp),
                                )
                            }
                        }
                    }
                }
                if (isDesktop) Box(Modifier.matchParentSize()) { HorizontalScrollbar(sideways, Modifier.align(Alignment.BottomStart).fillMaxWidth()) }
            }
        }
    }
}

/** The file a diff is of, how many more it takes in, and the lines that came and went; git's own words where they can't be read. */
@Composable
private fun DiffSummary(raw: String, stat: DiffStat?) {
    val style = Theme[typography][code]
    Row(
        Modifier.fillMaxWidth().padding(start = DIFF_EDGE, end = DIFF_EDGE, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (stat == null) {
            Text(raw.trim(), style = style, color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            return@Row
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stat.files.first(),
                style = style,
                color = Theme[colors][textColor],
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (stat.extraFiles > 0) Text("+${stat.extraFiles}", style = style, color = Theme[colors][textTertiary], maxLines = 1)
        }
        if (stat.insertions > 0) Text("+${stat.insertions}", style = style, color = Theme[colors][success], maxLines = 1)
        if (stat.deletions > 0) Text("-${stat.deletions}", style = style, color = Theme[colors][danger], maxLines = 1)
    }
}

/** Where a diff's words start in its well. */
private val DIFF_EDGE = 14.dp

internal data class DiffStat(
    val files: List<String>,
    val insertions: Int,
    val deletions: Int,
    val fileCount: Int = files.size,
) {
    val extraFiles: Int get() = (fileCount - 1).coerceAtLeast(0)
}

internal enum class DiffLineKind { Added, Removed, Hunk, FileHeader, Context }

internal fun classifyDiffLine(line: String, inHunk: Boolean = false): DiffLineKind = when {
    line.startsWith("diff --git ") -> DiffLineKind.FileHeader
    !inHunk && isFileHeaderLine(line) -> DiffLineKind.FileHeader
    line.startsWith("@@") -> DiffLineKind.Hunk
    line.startsWith("+") -> DiffLineKind.Added
    line.startsWith("-") -> DiffLineKind.Removed
    else -> DiffLineKind.Context
}

internal fun classifyDiffLines(lines: List<String>): List<DiffLineKind> {
    var inHunk = false
    return List(lines.size) { index ->
        val line = lines[index]
        when {
            line.startsWith("diff --git ") -> {
                inHunk = false
                DiffLineKind.FileHeader
            }
            inHunk && isNextFileHeaderStart(lines, index) -> {
                inHunk = false
                DiffLineKind.FileHeader
            }
            !inHunk && isFileHeaderLine(line) -> DiffLineKind.FileHeader
            line.startsWith("@@") -> {
                inHunk = true
                DiffLineKind.Hunk
            }
            line.startsWith("+") -> DiffLineKind.Added
            line.startsWith("-") -> DiffLineKind.Removed
            else -> DiffLineKind.Context
        }
    }
}

private fun isFileHeaderLine(line: String): Boolean =
    line.startsWith("+++ ") ||
        line.startsWith("--- ") ||
        line.startsWith("index ") ||
        line.startsWith("new file mode ") ||
        line.startsWith("deleted file mode ") ||
        line.startsWith("old mode ") ||
        line.startsWith("new mode ") ||
        line.startsWith("similarity index ") ||
        line.startsWith("rename from ") ||
        line.startsWith("rename to ") ||
        line.startsWith("Binary files ")

private fun isNextFileHeaderStart(lines: List<String>, index: Int): Boolean =
    lines[index].startsWith("--- ") &&
        lines.getOrNull(index + 1)?.startsWith("+++ ") == true &&
        lines.getOrNull(index + 2)?.startsWith("@@") == true

internal fun trimDiffLine(line: String): String =
    if (line.length <= DIFF_LINE_MAX_CHARS) line else line.take(DIFF_LINE_MAX_CHARS) + "…"

internal fun parseDiffStat(stat: String): DiffStat? {
    val lines = stat.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return null
    val summary = lines.last()
    val summaryFiles = STAT_FILES_RE.find(summary)?.groupValues?.get(1)?.toIntOrNull() ?: return null
    val insertions = STAT_INSERTIONS_RE.find(summary)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val deletions = STAT_DELETIONS_RE.find(summary)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val files = lines.dropLast(1).mapNotNull { line ->
        val sep = line.lastIndexOf(" | ")
        if (sep > 0) line.substring(0, sep).trim().takeIf { it.isNotEmpty() } else null
    }
    if (files.isEmpty()) return null
    return DiffStat(
        files = files,
        insertions = insertions,
        deletions = deletions,
        fileCount = maxOf(summaryFiles, files.size),
    )
}

private val STAT_FILES_RE = Regex("""(\d+)\s+files?\s+changed""")
private val STAT_INSERTIONS_RE = Regex("""(\d+)\s+insertions?\(\+\)""")
private val STAT_DELETIONS_RE = Regex("""(\d+)\s+deletions?\(-\)""")

/** When [checkpoint] was taken, in the phone's time zone and as a message's time reads; its hash without a time. */
internal fun checkpointTime(checkpoint: Checkpoint, use24Hour: Boolean, nowMillis: Long = Clock.System.now().toEpochMilliseconds()): String =
    messageTime(checkpoint.epochSeconds, use24Hour, nowMillis).ifEmpty { checkpoint.timestamp.ifBlank { checkpoint.shortHash } }

/** The [checkpoints] by the name of the day they were taken on, in the order they came; under null those without a time. */
internal fun checkpointDays(checkpoints: List<Checkpoint>, nowMillis: Long = Clock.System.now().toEpochMilliseconds()): Map<String?, List<Checkpoint>> =
    checkpoints.groupBy { checkpoint -> checkpoint.takenAt?.let { dayHeading(it.toLong(), nowMillis) } }

/** What the clock said when a checkpoint was taken; null without a time. */
private fun Checkpoint.clock(use24Hour: Boolean): String? =
    takenAt?.let { clockTime(localMoment((it * 1000).toLong()), use24Hour, TimeWords.current) }

/** A checkpoint's time where it is one: git writes the epoch for a commit without. */
private val Checkpoint.takenAt: Double? get() = epochSeconds?.takeIf { it > 0 && it.isFinite() }

/** How much wider the column of times is where a clock also says which half of the day it is. */
private const val WITH_AM_PM = 1.3f

/** The least room a line's words get beside its key, at the usual text size: a dozen letters or so. */
private val NARROWEST_WORDS = 120.sp

/** The gateway sends at most 4000 characters of diff; this many lines keeps the sheet light on a phone. */
private const val DIFF_LINES = 400
/** Caps any single line so horizontal intrinsic measurement stays well within Compose's Constraints limit. */
internal const val DIFF_LINE_MAX_CHARS = 2_000
