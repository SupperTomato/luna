package dev.hermeskotlin.ui.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Pencil
import dev.hermeskotlin.designsystem.icons.Trash2
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.journey.JourneyCommit
import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.core.journey.guardedFor
import dev.hermeskotlin.core.journey.JourneyNodeDetail
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import dev.hermeskotlin.designsystem.text as textColor

/** How a change to a journey node went: done (with the gateway's words, if any), or refused with its reason. */
sealed interface JourneyEditOutcome {
    data class Done(val message: String?) : JourneyEditOutcome

    data class Failed(val message: String) : JourneyEditOutcome
}

/** Rewriting or deleting what the agent learned: a memory chunk, or a skill's SKILL.md (archived, not deleted). */
interface JourneyEdits {
    /** The sheet uses only this method. Implementations without atomic writes are read-only. */
    suspend fun commit(
        node: JourneyNode,
        owner: Pair<GatewayUrl, String?>?,
        snapshot: JourneyNodeDetail,
        draft: String?,
    ): JourneyCommit = JourneyCommit.Unsupported

    suspend fun save(node: JourneyNode, content: String): JourneyEditOutcome

    suspend fun delete(node: JourneyNode): JourneyEditOutcome

    /** The node's text on the gateway now, so a save over a change made meanwhile is refused; null when unknown. */
    suspend fun current(node: JourneyNode): String? = null

    /** The gateway and profile the list was read from, which versions of its nodes are kept under; null keeps none. */
    val versionScope: Pair<GatewayUrl, String?>? get() = null
}

/**
 * A node's Edit and Delete, and the editor they open on its page. Both ask first: saving
 * rewrites the memory or SKILL.md on the gateway, and deleting removes a memory for good (a skill is archived,
 * so `hermes curator restore` brings it back). After either, [onChanged] takes the page back to the list,
 * which reads the graph again: a memory's id is its place in its file, so the others' ids move.
 */
internal class JourneyNodeEditing(val node: JourneyNode) {
    var detail by mutableStateOf<Result<JourneyNodeDetail?>?>(null)
    var discard by mutableStateOf<(() -> Unit)?>(null)

    fun leave(action: () -> Unit) {
        if (busy) return
        if (dirty) discard = action else action()
    }

    val draft = TextFieldState()
    var editing by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    class Removal(val snapshot: JourneyNodeDetail)
    var removal by mutableStateOf<Removal?>(null)

    fun checked(edits: JourneyEdits?) = detail?.getOrNull()?.takeIf { snapshot ->
        val owner = edits?.versionScope ?: return@takeIf false
        snapshot.guardedFor(node, owner.second, snapshot)
    }
    var opened: String = ""
        private set

    fun start(content: String) {
        opened = content
        draft.setTextAndPlaceCursorAtEnd(content)
        error = null
        editing = true
    }

    val dirty: Boolean get() = editing && draft.text.toString() != opened

    /** The node's earlier versions are shown (memorybots/DocReview.kt). */
    var history by mutableStateOf(false)
}

/** The Edit and Delete keys on a node's page; shown once its text has come. */
@Composable
internal fun JourneyNodeActions(node: JourneyNode, editing: JourneyNodeEditing, content: String?, edits: JourneyEdits? = null) {
    // Earlier versions kept on this device, restored into the editor (memorybots/JourneyHooks.kt).
    val checked = editing.checked(edits)
    if (content != null && edits != null && checked != null) dev.hermeskotlin.ui.memorybots.JourneyNodeHistory(node, editing, content, edits)
    if (content == null || editing.editing) return
    IconButton(
        Glyphs.Pencil,
        contentDescription = stringResource(Res.string.af2_journey_edit),
        onClick = { editing.start(content) },
        enabled = !editing.busy,
    )
    if (checked == null) return
    IconButton(
        Glyphs.Trash2,
        contentDescription = stringResource(if (node.isMemory) Res.string.af2_journey_delete else Res.string.af2_journey_archive),
        onClick = { if (!editing.busy && editing.removal == null) editing.removal = JourneyNodeEditing.Removal(checked) },
        enabled = !editing.busy,
    )
}

/**
 * The node's text to rewrite, with Cancel and Save at the sheet's foot; on the desktop Ctrl+S (⌘S) saves too. A save or
 * delete that's refused says why here.
 */
@Composable
internal fun JourneyNodeEditor(node: JourneyNode, editing: JourneyNodeEditing, edits: JourneyEdits, onChanged: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    val emptyMemory = stringResource(Res.string.af2_journey_empty_memory)
    val owner = remember(editing) { edits.versionScope }
    val unavailable = stringResource(Res.string.mem85_check_failed)
    val changed = stringResource(Res.string.mem85_delete_changed)
    val unconfirmed = stringResource(Res.string.mem85_unconfirmed)
    val update = stringResource(Res.string.mem86_update)
    val refused = stringResource(Res.string.mem86_refused)
    val checked = editing.checked(edits)
    if (editing.detail?.getOrNull()?.content != null && checked == null) JourneyNote(update)
    // Save goes through a review of the line diff, refused when the node changed since it was read; what it
    // replaces is kept on this device (memorybots/JourneyHooks.kt).
    var savedWords by remember { mutableStateOf<String?>(null) }
    val review = dev.hermeskotlin.ui.memorybots.rememberJourneySaveFlow(editing, edits) { savedWords = it }
    androidx.compose.runtime.LaunchedEffect(review.error) { review.error?.let { editing.error = it } }
    fun requestSave() {
        if (editing.busy || review.busy || review.review != null || review.historyFailed) return
        editing.error = null
        when {
            owner !== edits.versionScope -> editing.error = unavailable
            checked == null -> editing.error = update
            !editing.dirty -> editing.editing = false
            node.isMemory && editing.draft.text.isBlank() -> editing.error = emptyMemory
            !review.request(editing.opened, editing.draft.text.toString(), checked) -> editing.editing = false
        }
    }

    val removal = editing.removal
    fun performDelete() {
        // A delayed click cannot accept a newer prompt, even if the text is identical.
        if (editing.busy || removal == null || removal !== editing.removal || removal.snapshot !== checked) return
        editing.removal = null
        editing.busy = true
        editing.error = null
        scope.launch {
            try {
                val result = edits.commit(node, owner, removal.snapshot, null)
                currentCoroutineContext().ensureActive()
                if (owner !== edits.versionScope) return@launch
                when (result) {
                    is JourneyCommit.Done -> onChanged(result.message)
                    is JourneyCommit.Conflict -> editing.error = changed
                    JourneyCommit.Unsupported -> editing.error = update
                    JourneyCommit.Unchecked -> editing.error = unavailable
                    JourneyCommit.Unconfirmed -> editing.error = unconfirmed
                    JourneyCommit.Refused -> editing.error = refused
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                editing.error = unconfirmed
            } finally {
                editing.busy = false
            }
        }
    }

    if (editing.editing) {
        val label = stringResource(Res.string.af2_journey_editor_label, node.title)
        Column(Modifier.fillMaxWidth()) {
            // A memory keeps the hand and the margin it was read in; the well under it says that it can be written in.
            BasicTextField(
                state = editing.draft,
                readOnly = editing.busy || review.review != null || review.busy,
                textStyle = (if (node.isMemory) memoryStyle(editing.opened) else Theme[typography][code]).copy(color = Theme[colors][textColor]),
                cursorBrush = SolidColor(Theme[colors][accent]),
                lineLimits = TextFieldLineLimits.MultiLine(),
                keyboardOptions = KeyboardOptions(capitalization = if (node.isMemory) KeyboardCapitalization.Sentences else KeyboardCapitalization.None),
                modifier = Modifier
                    .fillMaxWidth()
                    // As tall as its text, up to what the title and the keys leave it.
                    .weight(1f, fill = false)
                    .padding(horizontal = LunaSheetCardEdge, vertical = 6.dp)
                    .heightIn(min = 112.dp)
                    .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
                    .background(Theme[colors][well])
                    .padding(horizontal = LunaSheetRowEdge, vertical = 12.dp)
                    .semantics { contentDescription = label }
                    .onPreviewKeyEvent { event ->
                        val save = event.type == KeyEventType.KeyDown && event.key == Key.S && (event.isCtrlPressed || event.isMetaPressed)
                        if (save) requestSave()
                        save
                    },
            )
            editing.error?.let { JourneyNote(it, trouble = true) }
            Row(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    stringResource(Res.string.common_cancel),
                    onClick = {
                        editing.leave {
                            editing.editing = false
                            editing.error = null
                        }
                    },
                    variant = ButtonVariant.Secondary,
                    enabled = !editing.busy && !review.busy,
                )
                Button(
                    stringResource(Res.string.af2_journey_save),
                    onClick = { requestSave() },
                    modifier = Modifier.weight(1f),
                    enabled = checked != null,
                    loading = editing.busy || review.busy,
                )
            }
        }
    } else {
        editing.error?.let { JourneyNote(it, trouble = true) }
    }

    val dismiss = { if (editing.removal === removal) editing.removal = null }
    dev.hermeskotlin.ui.memorybots.DocReviewDialog(review, node.title, onMerge = { combined ->
        editing.detail = Result.success(combined.snapshot)
        editing.start(combined.base)
        editing.draft.setTextAndPlaceCursorAtEnd(combined.draft)
    }) {
        editing.editing = false
        editing.error = null
        onChanged(savedWords)
    }
    Dialog(
        visible = removal != null,
        onDismissRequest = dismiss,
        title = if (node.isMemory) stringResource(Res.string.af2_journey_delete_memory_title) else stringResource(Res.string.af2_journey_archive_skill_title, node.title),
        message = if (node.isMemory) stringResource(Res.string.af2_journey_delete_memory_detail, node.memoryFile) else stringResource(Res.string.af2_journey_archive_skill_detail, node.id),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = dismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(
                stringResource(if (node.isMemory) Res.string.af2_journey_delete else Res.string.af2_journey_archive),
                onClick = { performDelete() },
                variant = ButtonVariant.Danger,
                size = ButtonSize.Small,
            )
        },
    )
}

/** A confirmation covers the exact text shown, not another entry that may now occupy the same slot. */
internal suspend fun JourneyEdits.deleteReviewed(
    node: JourneyNode,
    expected: String,
    owner: Pair<GatewayUrl, String?>?,
    unavailable: String,
    changed: String,
): JourneyEditOutcome {
    if (owner == null || owner != versionScope || expected.isBlank()) return JourneyEditOutcome.Failed(unavailable)
    val latest = try {
        current(node)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    currentCoroutineContext().ensureActive()
    if (owner != versionScope || latest == null) return JourneyEditOutcome.Failed(unavailable)
    if (latest.replace("\r\n", "\n") != expected.replace("\r\n", "\n")) return JourneyEditOutcome.Failed(changed)
    return delete(node)
}
