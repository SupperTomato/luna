package dev.hermeskotlin.ui.memorybots

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.journey.JourneyCommit
import dev.hermeskotlin.core.journey.JourneyNodeDetail
import dev.hermeskotlin.core.memorybots.DocDiff
import dev.hermeskotlin.core.memorybots.DocKind
import dev.hermeskotlin.core.memorybots.DocRef
import dev.hermeskotlin.core.memorybots.DocVersion
import dev.hermeskotlin.core.memorybots.DocumentVersions
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.History
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.DiffView
import dev.hermeskotlin.ui.chat.LunaSheetCard
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** A save waiting for its review: from [base] (what was read) to [draft]. [conflict]: [base] is the gateway's newer text. */
data class DocReview(
    val base: String,
    val draft: String,
    val conflict: Boolean = false,
    val original: String = base,
    val snapshot: JourneyNodeDetail? = null,
) {
    val diff: DocDiff by lazy { DocDiff.of(base, draft) }
    internal val combined by lazy {
        if (conflict) combineDocEdits(original, draft, base)?.takeIf { it.isNotBlank() && it != draft && it != base } else null
    }
}

/**
 * Saving an agent document the careful way: edit, then review the exact line diff with its counts, then save. Saving
 * reads the document again first ([reread]); when it changed since it was read, nothing
 * is written: the draft stays and is reviewed again against the new text. What a save replaces is kept on this
 * device as a version ([versions]). [write] returns null when saved, else why not.
 */
@Stable
class DocSaveFlow private constructor(
    private val doc: () -> DocRef?,
    private val versions: DocumentVersions?,
    private val reread: (suspend () -> String?)?,
    private val write: (suspend (String) -> String?)?,
    private val conditional: (suspend (DocReview) -> JourneyCommit)?,
) {
    constructor(doc: () -> DocRef?, versions: DocumentVersions?, reread: suspend () -> String?, write: suspend (String) -> String?) :
        this(doc, versions, reread, write, null)

    internal constructor(doc: () -> DocRef?, versions: DocumentVersions?, conditional: suspend (DocReview) -> JourneyCommit) :
        this(doc, versions, null, null, conditional)

    var review by mutableStateOf<DocReview?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    internal var warning by mutableStateOf<StringResource?>(null)
        private set
    internal var historyFailed by mutableStateOf(false)
    private var target: DocRef? = null

    /** Opens the review of [draft] over [base]; nothing to review when only the final newline differs. */
    fun request(base: String, draft: String, snapshot: JourneyNodeDetail? = null): Boolean {
        if (busy || review != null || historyFailed || normalized(base).removeSuffix("\n") == normalized(draft).removeSuffix("\n")) return false
        target = doc()
        error = null
        warning = null
        review = DocReview(base, draft, snapshot = snapshot)
        return true
    }

    fun cancel() {
        if (!busy) review = null
    }

    // SOUL is part of a separate multi-field form; only the Journey editor can accept a new draft.
    internal fun canMerge(r: DocReview) = target != null && target?.kind != DocKind.Soul && r.combined != null

    /** Replace only the proposed diff. The combined draft still needs a fresh confirmation and check. */
    fun merge(expected: DocReview): Boolean {
        if (busy || review !== expected || !canMerge(expected) || doc() != target) return false
        review = DocReview(expected.base, expected.combined ?: return false, snapshot = expected.snapshot)
        warning = null
        return true
    }

    /** A confirmation belongs to exactly the diff on screen, not a conflict a second tap hasn't seen. */
    suspend fun confirm(expected: DocReview? = review): Boolean {
        val pending = expected ?: return false
        if (busy || review !== pending) return false
        busy = true
        warning = null
        val owner = target
        try {
            if (conditional != null) return confirmJourney(owner, pending, conditional)
            val current = try {
                if (owner == doc()) checkNotNull(reread)() else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            currentCoroutineContext().ensureActive()
            if (current == null || owner != doc()) {
                warning = Res.string.mem85_check_failed
                return false
            }
            if (owner != null && owner.kind != DocKind.Soul && normalized(current) == normalized(pending.draft)) {
                // A previous acknowledgement may have been lost. Do not resend the same edit.
                review = null
                return true
            }
            if (normalized(current) != normalized(pending.base)) {
                review = DocReview(current, pending.draft, conflict = true, original = pending.original)
                return false
            }
            val problem = try {
                checkNotNull(write)(pending.draft)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                warning = Res.string.mem85_unconfirmed
                return false
            }
            if (owner != doc()) {
                warning = Res.string.mem85_unconfirmed
                return false
            }
            if (problem != null) {
                error = problem
                review = null
                return false
            }
            return finish(owner, current, pending.draft)
        } finally {
            busy = false
        }
    }

    private suspend fun confirmJourney(owner: DocRef?, pending: DocReview, commit: suspend (DocReview) -> JourneyCommit): Boolean {
        if (owner == null || owner != doc() || pending.snapshot?.content != pending.base) {
            warning = Res.string.mem85_check_failed
            return false
        }
        val result = try {
            commit(pending)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            JourneyCommit.Unconfirmed
        }
        currentCoroutineContext().ensureActive()
        if (owner != doc()) {
            warning = Res.string.mem85_unconfirmed
            return false
        }
        warning = when (result) {
            is JourneyCommit.Done -> return finish(owner.takeUnless { result.alreadyCurrent }, pending.base, pending.draft)
            is JourneyCommit.Conflict -> {
                val latest = result.current
                if (latest?.content == null) Res.string.mem86_moved else {
                    review = DocReview(latest.content.orEmpty(), pending.draft, conflict = true, original = pending.original, snapshot = latest)
                    null
                }
            }
            JourneyCommit.Unsupported -> Res.string.mem86_update
            JourneyCommit.Unchecked -> Res.string.mem85_check_failed
            JourneyCommit.Unconfirmed -> Res.string.mem85_unconfirmed
            JourneyCommit.Refused -> Res.string.mem86_refused
        }
        return false
    }

    /** Never record a refused or uncertain write as a version. */
    private suspend fun finish(owner: DocRef?, current: String, draft: String): Boolean {
        if (owner != null && versions != null) {
            try {
                versions.capture(owner, current, replacement = draft)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                historyFailed = true
            }
        }
        review = null
        return true
    }

    private fun normalized(text: String) = text.replace("\r\n", "\n")
}

/** The document versions store, where the app's graph has one (a host test's partial graph may not). */
internal fun memoryBotsVersions(): DocumentVersions? = runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<DocumentVersions>() }.getOrNull()

/** The review before a save: the counts, the changed lines with their numbers, and a note when it changed meanwhile. */
@Composable
internal fun DocReviewDialog(flow: DocSaveFlow, name: String, onMerge: (DocReview) -> Unit = {}, onSaved: () -> Unit = {}) {
    val review = flow.review
    val scope = rememberCoroutineScope()
    val conflict = review?.conflict == true
    val title = name.take(48)
    Dialog(
        visible = review != null,
        onDismissRequest = flow::cancel,
        title = stringResource(if (conflict) Res.string.mbots_review_conflict_title else Res.string.mbots_review_title, title),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = flow::cancel, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = !flow.busy)
            Button(
                stringResource(if (conflict) Res.string.af2_edit_overwrite else Res.string.mbots_review_save),
                onClick = { scope.launch { if (flow.confirm(review) && !flow.historyFailed) onSaved() } },
                variant = if (conflict) ButtonVariant.Danger else ButtonVariant.Primary,
                size = ButtonSize.Small,
                loading = flow.busy,
            )
        },
    ) {
        review?.let { r ->
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                flow.warning?.let { Text(stringResource(it), style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
                if (r.conflict) {
                    if (r.snapshot?.kind == "memory") {
                        Text(stringResource(Res.string.mem86_check_entry), style = Theme[typography][bodySmall], color = Theme[colors][danger])
                    }
                    Text(stringResource(Res.string.mbots_review_conflict_detail), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                    if (flow.canMerge(r)) {
                        Button(
                            stringResource(Res.string.mem85_merge),
                            onClick = { if (flow.merge(r)) flow.review?.let(onMerge) },
                            variant = ButtonVariant.Secondary,
                            size = ButtonSize.Small,
                            enabled = !flow.busy,
                        )
                    }
                }
                Text(stringResource(Res.string.mbots_review_counts, r.diff.added, r.diff.removed), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                DiffView(remember(r, title) { r.diff.unified(title) }, title = title)
            }
        }
    }
    if (flow.historyFailed) {
        val close = {
            if (flow.historyFailed) {
                flow.historyFailed = false
                onSaved()
            }
        }
        Dialog(
            visible = true,
            onDismissRequest = close,
            title = stringResource(Res.string.af2_journey_changed),
            message = stringResource(Res.string.mem85_history_failed),
            actions = { Button(stringResource(Res.string.app_dismiss), onClick = close, size = ButtonSize.Small) },
        )
    }
}

/** When something was kept on this device, said as the time of a message is. */
@Composable
internal fun versionTime(millis: Long): String = messageTime(millis / 1000.0, uses24HourClock())

/**
 * The document's earlier versions kept on this device, newest first under the names of their days: each one's diff against
 * [current] on a tap, and Restore, which puts it back in the editor for a normal review and save (nothing is sent from
 * here). Clear history asks first.
 */
@Composable
internal fun DocHistorySheet(visible: Boolean, doc: DocRef?, current: String, onRestore: (String) -> Unit, onDismiss: () -> Unit) {
    val versions = remember { memoryBotsVersions() }
    var list by remember(doc, current) { mutableStateOf<List<DocVersion>?>(null) }
    var open by remember(doc, current) { mutableStateOf<DocVersion?>(null) }
    var clearing by remember(doc, current) { mutableStateOf(false) }
    var failed by remember(doc, current) { mutableStateOf(false) }
    var busy by remember(doc, current) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(visible, doc, current) {
        open = null
        list = null
        clearing = false
        failed = false
        if (visible && doc != null) {
            try {
                list = versions?.list(doc, current)
                failed = list == null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
    }
    BottomSheet(visible = visible, onDismiss = onDismiss, onEscape = if (open != null) ({ open = null }) else null) {
        val shown = open
        val all = list
        if (shown != null && !failed) {
            val diff = remember(shown, current) { DocDiff.of(current, shown.text) }
            SheetItemTitle(
                versionTime(shown.savedAt),
                if (shown.truncated) stringResource(Res.string.mem85_partial)
                else stringResource(Res.string.mbots_history_vs_now, versionTime(shown.savedAt), diff.added, diff.removed),
                onBack = { open = null },
            )
            Box(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 380.dp).padding(horizontal = LunaSheetEdge)) {
                if (diff.unchanged) Text(stringResource(Res.string.mbots_history_same), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                else DiffView(diff.unified(doc?.label ?: "document"), title = doc?.label ?: "")
            }
            SheetKey(stringResource(Res.string.mbots_history_restore), onClick = { onRestore(shown.text) }, enabled = !diff.unchanged && !shown.truncated)
            return@BottomSheet
        }
        LunaSheetTitle(stringResource(Res.string.mbots_history_title, doc?.label.orEmpty()), stringResource(Res.string.mbots_history_detail, DocumentVersions.MAX_VERSIONS))
        when {
            failed -> LunaSheetEmpty(Glyphs.History, stringResource(Res.string.mem85_history_failed), error = true)
            all == null -> LunaSheetSkeleton(rows = 3)
            all.isEmpty() -> Text(stringResource(Res.string.mbots_history_empty), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = LunaSheetEdge, vertical = 8.dp))
            else -> {
                val days = remember(all) { all.groupBy { dayHeading(it.savedAt / 1000) } }
                val clock24 = uses24HourClock()
                ScrollbarBox(Modifier.weight(1f, fill = false)) { state ->
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), state = state) {
                        days.forEach { (day, kept) ->
                            item { LunaSheetLabel(day) }
                            items(kept) { version ->
                                val diff = remember(version, current) { DocDiff.of(current, version.text) }
                                LedgerRow(
                                    time = clockTime(localMoment(version.savedAt), clock24, TimeWords.current),
                                    title = firstWords(version.text),
                                    modifier = Modifier.handCursor().clickable(role = Role.Button) { open = version },
                                    detail = stringResource(Res.string.mbots_review_counts, diff.added, diff.removed),
                                )
                            }
                        }
                    }
                }
                LunaSheetCard(Modifier.padding(top = 10.dp)) {
                    LunaSheetRow(stringResource(Res.string.mbots_history_clear), icon = Glyphs.Trash2, danger = true, onClick = { if (!busy) clearing = true })
                }
            }
        }
    }
    Dialog(
        visible = clearing,
        onDismissRequest = { clearing = false },
        title = stringResource(Res.string.mbots_history_clear),
        message = stringResource(Res.string.mbots_history_clear_detail),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { clearing = false }, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.mbots_history_clear), onClick = {
                if (clearing && !busy && doc != null && versions != null) {
                    clearing = false
                    busy = true
                    scope.launch {
                        try {
                            versions.clear(doc, current)
                            list = emptyList()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                }
            }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
        },
    )
}

/** The History button an editor shows beside its other actions. */
@Composable
internal fun DocHistoryButton(onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(Glyphs.History, contentDescription = stringResource(Res.string.mbots_history_open), onClick = onClick, enabled = enabled)
}
