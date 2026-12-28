package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.CheckCheck
import dev.hermeskotlin.designsystem.icons.CircleDot
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.MessageSquarePlus
import dev.hermeskotlin.designsystem.icons.MessageSquareReply
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.ui.bots.PickMark
import dev.hermeskotlin.ui.components.LocalPageEnd
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.LunaUnreadDot
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.SelectionState
import dev.hermeskotlin.ui.sessions.SwipeAction
import dev.hermeskotlin.ui.sessions.SwipeKind
import dev.hermeskotlin.ui.sessions.SwipeRow
import kotlin.time.Clock
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * What came earlier: the Inbox's reports as a ledger on the page itself, a folder or a run a line.
 */

/**
 * The folders, then the failed runs as one more. [above] them something waits for the user, so that they are what came
 * earlier; [key] stands at the end of their heading.
 */
internal fun LazyListScope.folderRows(
    state: InboxUiState,
    above: Boolean,
    key: (@Composable RowScope.() -> Unit)?,
    onOpen: (InboxFilter) -> Unit,
    onMenu: (InboxFolder) -> Unit,
) {
    item(key = "folders") { LunaFeedLabel(stringResource(if (above) Res.string.moon_feed_earlier else Res.string.luna_inbox_reports), trailing = key) }
    items(state.folders, key = { it.filter.key }, contentType = { "folder" }) { folder ->
        FolderRow(
            folder,
            recent = state.more,
            newestName = state.nameOf(folder.newest),
            onClick = { onOpen(folder.filter) },
            // Groups are renamed on the groups page. Their folder menu marks unread reports as read.
            onHold = { onMenu(folder) }.takeIf { folder.unread > 0 || folder.filter is InboxFilter.Job },
        )
    }
    val failed = state.botRuns.filter { it.failed }
    if (failed.isNotEmpty()) item(key = "failed") {
        FolderLine(
            time = ledgerTime(failed.maxOf { it.at }.toDouble()),
            name = stringResource(Res.string.inbox_failed_runs),
            words = null,
            facts = null,
            failed = pluralStringResource(Res.plurals.inbox_failed_count, failed.size, failed.size),
            unread = false,
            modifier = Modifier.lunaFeedKey(onClick = { onOpen(InboxFilter.Failed) }, label = stringResource(Res.string.inbox_open_failed_runs)),
        )
    }
}

/**
 * The reports under the day each came. With something that waits [above] them, today's are what came earlier. While
 * several are being [picks]ed a tap ticks one ([onPick]), and neither the menu nor a swipe is in the way of that.
 */
internal fun LazyListScope.runRows(
    state: InboxUiState,
    days: List<Pair<Long, List<InboxRun>>>,
    above: Boolean,
    picks: SelectionState,
    key: (@Composable RowScope.() -> Unit)?,
    viewModel: InboxActions,
    onPick: (InboxRun) -> Unit,
    onMenu: (InboxRun) -> Unit,
) {
    // In one job's own folder its name heads the page already.
    val ofOneJob = state.shownFilter is InboxFilter.Job
    days.forEachIndexed { index, (day, runs) ->
        item(key = "day-$day") {
            val today = remember(day) { localMoment(Clock.System.now().toEpochMilliseconds()).epochDay == day }
            LunaFeedLabel(
                if (above && index == 0 && today) stringResource(Res.string.moon_feed_earlier) else dayHeading(runs.first().at),
                trailing = if (index == 0) key else null,
            )
        }
        items(runs, key = { it.key }, contentType = { "report" }) { run ->
            val unread = state.isUnread(run)
            val swipe = when {
                picks.active -> null
                unread -> SwipeAction(stringResource(Res.string.inbox_mark_read), Glyphs.Check, SwipeKind.Pin) { viewModel.setRead(run, read = true) }
                state.canMarkUnread(run) ->
                    SwipeAction(stringResource(Res.string.inbox_mark_unread), Glyphs.CircleDot, SwipeKind.Pin) { viewModel.setRead(run, read = false) }
                else -> null
            }
            SwipeRow(start = swipe, end = swipe, shape = RoundedCornerShape(Theme[radii][radiusMedium])) { swipeActions ->
                RunRow(
                    run,
                    state.nameOf(run),
                    ofOneJob = ofOneJob,
                    bot = run.bot.takeIf { state.manyBots },
                    unread = unread,
                    picked = if (picks.active) run.key in picks.ids else null,
                    fetching = state.fetching?.key == run.key,
                    onClick = { if (picks.active) onPick(run) else viewModel.open(run) },
                    onHold = if (picks.active) null else ({ onMenu(run) }),
                    modifier = swipeActions,
                )
            }
        }
    }
    if (state.more || state.moreError != null) item(key = "more") {
        MoreRow(state.loadingMore, state.moreError, onClick = viewModel::loadMore)
    }
    // The last report can be scrolled clear of the keys that float over the page's foot.
    if (picks.active) item(key = "picked") { Spacer(Modifier.height(80.dp)) }
}

/** A folder: when it last reported, its name, how the newest report starts, and how many there are and what became of them. */
@Composable
private fun FolderRow(folder: InboxFolder, newestName: String, recent: Boolean, onClick: () -> Unit, onHold: (() -> Unit)?) {
    val name = folderLabel(folder.filter, folder.label)
    val start = remember(folder.newest) { folder.newest.rowPreview() }
    // Only the newest runs are on the phone while the gateway has more: the count says so.
    val reports = pluralStringResource(if (recent) Res.plurals.inbox_recent_reports else Res.plurals.inbox_reports, folder.runs, folder.runs)
    val unread = if (folder.unread > 0) pluralStringResource(Res.plurals.inbox_unread_count, folder.unread, folder.unread) else null
    FolderLine(
        time = ledgerTime(folder.newest.at.toDouble()),
        name = name,
        // A group's is one of several jobs', so it says whose.
        words = if (folder.filter is InboxFilter.Group && start.isNotEmpty()) "$newestName: $start" else start,
        facts = listOfNotNull(reports, unread).joinToString(", "),
        failed = if (folder.failed > 0) pluralStringResource(Res.plurals.inbox_failed_count, folder.failed, folder.failed) else null,
        unread = folder.unread > 0,
        modifier = Modifier.lunaFeedKey(
            onClick,
            label = stringResource(Res.string.inbox_open_named, name),
            onHold = onHold,
            holdLabel = onHold?.let { stringResource(Res.string.inbox_more_for_named, name) },
        ),
    )
}

/** A folder as a line of the ledger: how its newest report starts ([words]), then what it holds ([facts]) and what of that [failed]. */
@Composable
private fun FolderLine(time: String, name: String, words: String?, facts: String?, failed: String?, unread: Boolean, modifier: Modifier) {
    LunaFeedLine(time, name, modifier, fresh = unread, mark = if (unread) ({ LunaUnreadDot() }) else null) {
        if (!words.isNullOrEmpty()) {
            Text(words, style = Theme[typography][bodySmall], color = Theme[colors][if (unread) textSecondary else textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val alarm = SpanStyle(color = Theme[colors][danger])
        Text(
            buildAnnotatedString {
                if (facts != null) append(facts)
                if (failed != null) {
                    if (facts != null) append(", ")
                    withStyle(alarm) { append(failed) }
                }
            },
            style = Theme[typography][bodySmall], color = Theme[colors][textTertiary],
        )
    }
}

/**
 * A run: the clock, its job, and how its report starts, with a small full moon while it's unread; in its own job's folder
 * ([ofOneJob]) the report's first words head it. A failed one says so in words and in red. [picked] is its tick while
 * several are being picked. [modifier] goes on its clickable node, as [SwipeRow]'s screen-reader actions must.
 */
@Composable
private fun RunRow(
    run: InboxRun,
    name: String,
    ofOneJob: Boolean,
    /** The run's bot, named when reports of more than one bot are here; null hides it. */
    bot: String?,
    unread: Boolean,
    picked: Boolean?,
    /** Its whole report is on its way, for Ask or Copy from its menu. */
    fetching: Boolean,
    onClick: () -> Unit,
    onHold: (() -> Unit)?,
    modifier: Modifier,
) {
    val noReply = stringResource(Res.string.obsidian_activity_no_reply)
    val (start, rest) = remember(run, name, ofOneJob) { if (ofOneJob) run.rowStart() else name to run.rowPreview() }
    val line = if (ofOneJob) rest else rest.orEmpty().ifBlank { noReply }
    LedgerRow(
        // Under its day's heading: the clock alone.
        time = ledgerTime(run.at.toDouble(), nowMillis = run.at * 1000),
        title = start.ifBlank { noReply },
        modifier = modifier.lunaFeedKey(
            onClick,
            label = stringResource(if (picked == null) Res.string.inbox_read_named else Res.string.sessions_select_chat, name),
            onHold = onHold,
            holdLabel = stringResource(Res.string.inbox_more_for_report),
            picked = picked,
        ),
        detail = when {
            !run.failed -> line
            line.isNullOrBlank() -> stringResource(Res.string.inbox_failed)
            else -> stringResource(Res.string.moon_feed_failed_because, line)
        },
        fresh = unread,
        detailColor = Theme[colors][if (run.failed) danger else if (unread) textSecondary else textTertiary],
        gutter = LunaFeedInset,
        lead = when {
            picked != null -> ({ PickMark(picked) })
            fetching -> ({ Box(Modifier.height(23.dp), contentAlignment = Alignment.Center) { Spinner() } })
            else -> null
        },
        after = if (bot != null) ({ LunaFeedBy(bot) }) else null,
        mark = if (unread) ({ LunaUnreadDot() }) else null,
    )
}

/** The foot of the list: the reports before the oldest one shown, from the gateway. */
@Composable
private fun MoreRow(loading: Boolean, error: Words?, onClick: () -> Unit) {
    // Under the words of the rows it goes on from.
    Column(Modifier.fillMaxWidth().padding(start = LunaFeedInset + ledgerTimeWidth(), end = LunaFeedInset, top = 14.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (error != null) Text(error.text(), style = Theme[typography][bodySmall], color = Theme[colors][danger])
        Button(
            stringResource(
                when {
                    loading -> Res.string.inbox_loading
                    error != null -> Res.string.inbox_try_again
                    else -> Res.string.inbox_older_reports
                },
            ),
            onClick = onClick,
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
            enabled = !loading,
            loading = loading,
            modifier = Modifier.heightIn(min = MinTouchTarget),
        )
    }
}

/**
 * What can be done with the reports picked, on a pane over the page's foot: count them as read, or as unread again. A key
 * that would change nothing is off.
 */
@Composable
internal fun PickedKeys(runs: List<InboxRun>, state: InboxUiState, onSetRead: (List<InboxRun>, Boolean) -> Unit, modifier: Modifier = Modifier) {
    val unread = runs.filter(state::isUnread)
    val read = runs.filter { !state.isUnread(it) && state.canMarkUnread(it) }
    Row(
        modifier
            .padding(start = LunaFeedEdge, end = LunaFeedEdge, bottom = LunaFeedEdge + LocalPageEnd.current)
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated], floating = true)
            // Between its keys it is still the pane, not the row behind it.
            .pointerInput(Unit) {}
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val half = Modifier.weight(1f).heightIn(min = DecisionButtonHeight)
        Button(stringResource(Res.string.inbox_mark_read), onClick = { onSetRead(unread, true) }, half, enabled = unread.isNotEmpty())
        Button(stringResource(Res.string.inbox_mark_unread), onClick = { onSetRead(read, false) }, half, ButtonVariant.Secondary, enabled = read.isNotEmpty())
    }
}

/** A folder's long press: rename its job (a job's folder only), or count every report in it as read. */
@Composable
internal fun FolderMenu(
    folder: InboxFolder?,
    canRename: Boolean,
    onDismiss: () -> Unit,
    onRename: (InboxFolder) -> Unit,
    onMarkRead: (InboxFolder) -> Unit,
) {
    // Kept while the sheet slides away, so it doesn't empty as it goes.
    var shown by remember { mutableStateOf(folder) }
    if (folder != null) shown = folder
    ActionSheet(visible = folder != null, onDismiss = onDismiss) {
        val f = shown ?: return@ActionSheet
        SheetHeader(
            folderLabel(f.filter, f.label),
            if (f.unread > 0) pluralStringResource(Res.plurals.inbox_unread_count, f.unread, f.unread) else stringResource(Res.string.inbox_folder),
        )
        if (f.unread > 0) SheetAction(stringResource(Res.string.inbox_mark_folder_read), Glyphs.CheckCheck, onClick = { onMarkRead(f) })
        if (canRename) SheetAction(stringResource(Res.string.inbox_rename), Glyphs.Pencil, onClick = { onRename(f) })
    }
}

/** A report's long press: ask about it, continue its chat when known, mark it read or unread, copy it, or start picking with it. */
@Composable
internal fun RunMenu(
    run: InboxRun?,
    name: String,
    unread: Boolean,
    canMarkUnread: Boolean,
    onDismiss: () -> Unit,
    onAsk: (InboxRun) -> Unit,
    onContinue: (InboxRun) -> Unit,
    onSetRead: (InboxRun, Boolean) -> Unit,
    onCopy: (InboxRun) -> Unit,
    onSelect: (InboxRun) -> Unit,
) {
    var shown by remember { mutableStateOf(run) }
    var shownName by remember { mutableStateOf(name) }
    if (run != null) {
        shown = run
        shownName = name
    }
    ActionSheet(visible = run != null, onDismiss = onDismiss) {
        val r = shown ?: return@ActionSheet
        SheetHeader(shownName, runWhen(r))
        SheetAction(stringResource(Res.string.inbox_ask_about_this), Glyphs.MessageSquarePlus, onClick = { onAsk(r) })
        if (r.session != null) SheetAction(stringResource(runChatLabel(r)), Glyphs.MessageSquareReply, onClick = { onContinue(r) })
        when {
            unread -> SheetAction(stringResource(Res.string.inbox_mark_read), Glyphs.Check, onClick = { onSetRead(r, true) })
            canMarkUnread -> SheetAction(stringResource(Res.string.inbox_mark_unread), Glyphs.CircleDot, onClick = { onSetRead(r, false) })
        }
        SheetAction(stringResource(Res.string.inbox_copy), Glyphs.Copy, onClick = { onCopy(r) })
        SheetAction(stringResource(Res.string.sessions_select), Glyphs.ListChecks, onClick = { onSelect(r) })
    }
}

/** When [run] was, and that it failed if it did. */
@Composable
internal fun runWhen(run: InboxRun): String {
    val time = messageTime(run.at.toDouble(), uses24HourClock())
    return if (run.failed) stringResource(Res.string.moon_feed_failed_when, time) else time
}

/** What a folder or a key that picks one is called: the one for jobs in no group in the app's language, any other as named. */
@Composable
internal fun folderLabel(filter: InboxFilter, label: String): String =
    if (filter == InboxFilter.Group(null)) stringResource(Res.string.inbox_other) else label
