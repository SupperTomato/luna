package dev.hermeskotlin.ui.scratch

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.scratch.ScratchCopy
import dev.hermeskotlin.core.scratch.ScratchDraft
import dev.hermeskotlin.core.scratch.ScratchIssue
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.scrollbar
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Lock
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.ui.DialogStatusBarAppearance
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Notes wait until the gateway has said who is signed in: before that not even their being there is shown. */
@Composable
internal fun ScratchLocked(checking: Boolean, back: () -> Unit, verify: () -> Unit) {
    ScratchFrame(back) {
        EmptyState(Glyphs.Lock, stringResource(Res.string.scratch86_locked), body = "") {
            Button(stringResource(Res.string.scratch86_verify), verify, enabled = !checking, loading = checking)
        }
    }
}

/**
 * A chat's private note: a page with nothing on it but the line one writes on. Whether it is saved, the gateway's copy and
 * what deletes either come under the words once there are some. What replaces or sends something is asked on a page of its
 * own, so the words it is about are never beside a key that takes them away.
 */
@Composable
internal fun ScratchPage(editor: ScratchEditor, host: String, profile: String, back: () -> Unit) {
    val question = editor.question
    val draft = editor.draft
    // Kept while a question is asked, so the page is where it was when the answer comes.
    val scroll = rememberScrollState()
    val bare = question == null && draft != null && isBare(draft, editor.remote, editor.issue, editor.busy, editor.tooLarge, editor.localError)
    ScratchFrame(
        back,
        over = "$profile, $host",
        // An empty note has no room for the gateway's copy under it, but there may be one to fetch.
        actions = { if (bare) IconButton(Glyphs.RefreshCw, stringResource(Res.string.scratch86_check), onClick = editor::check) },
    ) {
        when {
            question != null -> ScratchLeaf(rememberScrollState()) { ScratchQuestion(question, editor::confirm, editor::cancel) }
            draft != null -> ScratchLeaf(scroll) {
                ScratchBody(draft, editor.remote, editor::edit, editor::check, editor::ask, editor::retryLocal,
                    editor.busy, editor.saving, editor.tooLarge, editor.localError, editor.issue)
            }
            editor.localError -> EmptyState(Glyphs.TriangleAlert, stringResource(Res.string.scratch86_load_error), body = "", error = true) {
                Button(stringResource(Res.string.scratch86_retry), editor::retryLocal, enabled = !editor.busy)
            }
            else -> Line(stringResource(Res.string.scratch86_loading))
        }
    }
}

/** Whether there is nothing to show but the line one writes on. */
private fun isBare(draft: ScratchDraft, remote: ScratchCopy?, issue: ScratchIssue?, busy: Boolean, tooLarge: Boolean, localError: Boolean) =
    draft.text.isEmpty() && !draft.synced && remote == null && issue == null && !busy && !tooLarge && !localError

/** The page round a note: whose it is over the title, and under them the note's own room, no wider than one reads well. */
@Composable
private fun ScratchFrame(
    back: () -> Unit,
    over: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val ground = Theme[colors][background]
    DialogStatusBarAppearance(ground.luminance() > 0.5f)
    Box(Modifier.fillMaxSize().background(ground).windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
            LunaPageHead(stringResource(Res.string.scratch86_title), onBack = back, over = over, large = false, actions = actions)
            content()
        }
    }
}

/** What scrolls under the head: never less than the room there is, so the blank rest of a page belongs to it. */
@Composable
private fun ScratchLeaf(scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).heightIn(min = maxHeight).padding(bottom = 32.dp),
            content = content,
        )
    }
}

/** What is asked, in the page's own voice, and its two answers. */
@Composable
private fun ScratchQuestion(question: ScratchAction, confirm: () -> Unit, cancel: () -> Unit) {
    val message = when (question) {
        ScratchAction.Upload -> Res.string.scratch86_ask_upload
        ScratchAction.Use -> Res.string.scratch86_ask_use
        ScratchAction.Delete -> Res.string.scratch86_ask_delete
        ScratchAction.Clear -> Res.string.scratch86_ask_clear
        ScratchAction.Discard -> Res.string.scratch86_ask_discard
    }
    Text(
        stringResource(message),
        style = Theme[typography][section],
        color = Theme[colors][text],
        modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 12.dp).semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
    )
    Keys {
        // Sending leaves the note as it is; every other answer takes words away.
        Button(actionLabel(question), confirm, variant = if (question == ScratchAction.Upload) ButtonVariant.Primary else ButtonVariant.Danger)
        Button(stringResource(Res.string.common_cancel), cancel, variant = ButtonVariant.Ghost)
    }
}

/** Keys on the page's margin, side by side, or one under the other where their words need the room. */
@Composable
private fun Keys(content: @Composable () -> Unit) = FlowRow(
    Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter, top = 18.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

/** A quiet line on the page's margin; a [wrong] one is in the danger colour and read out as it comes. */
@Composable
private fun Line(words: String, modifier: Modifier = Modifier, wrong: Boolean = false) = Text(
    words,
    style = Theme[typography][bodySmall],
    color = Theme[colors][if (wrong) danger else textSecondary],
    modifier = modifier.padding(horizontal = PageGutter).then(if (wrong) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier),
)

@Composable
private fun actionLabel(action: ScratchAction) = stringResource(when (action) {
    ScratchAction.Upload -> Res.string.scratch86_upload
    ScratchAction.Use -> Res.string.scratch86_use
    ScratchAction.Clear -> Res.string.scratch86_clear
    ScratchAction.Delete -> Res.string.scratch86_delete
    ScratchAction.Discard -> Res.string.scratch86_discard
})

@Composable
private fun ColumnScope.ScratchBody(
    draft: ScratchDraft, remote: ScratchCopy?, edit: (String) -> Unit, check: () -> Unit,
    ask: (ScratchAction) -> Unit, retryLocal: () -> Unit, busy: Boolean = false, saving: Boolean = false,
    tooLarge: Boolean = false, localError: Boolean = false, issue: ScratchIssue? = null,
) {
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Not in the head: in a low window with the keyboard up it scrolls away and leaves the room to the words.
    Line(stringResource(Res.string.scratch86_private), Modifier.padding(bottom = 18.dp))
    WritingLine(draft.text, edit, readOnly = busy, focus = field)
    if (isBare(draft, remote, issue, busy, tooLarge, localError)) {
        // The rest of an empty page: a tap anywhere on it writes.
        Spacer(
            Modifier.fillMaxWidth().weight(1f).pointerInput(keyboard) {
                detectTapGestures {
                    field.requestFocus()
                    keyboard?.show()
                }
            },
        )
        return
    }
    if (tooLarge) Line(stringResource(Res.string.scratch86_limit), Modifier.padding(top = 14.dp), wrong = true)
    if (localError) {
        Line(stringResource(Res.string.scratch86_local_error), Modifier.padding(top = 14.dp), wrong = true)
        Keys {
            Button(stringResource(Res.string.scratch86_retry), retryLocal)
            Button(actionLabel(ScratchAction.Discard), { ask(ScratchAction.Discard) }, variant = ButtonVariant.Ghost)
        }
        return
    }
    val status = when {
        saving -> Res.string.scratch86_saving
        remote != null && remote.text == draft.text -> Res.string.scratch86_match
        draft.synced && remote == null -> Res.string.scratch86_last_sync
        draft.text.isNotEmpty() -> Res.string.scratch86_saved
        else -> null
    }
    if (status != null) Line(stringResource(status), Modifier.padding(top = 14.dp))

    SectionLabel(stringResource(Res.string.scratch86_copy), Modifier.padding(start = PageGutter, end = PageGutter, top = 36.dp, bottom = 6.dp))
    Line(stringResource(Res.string.scratch86_server))
    if (issue != null) Line(stringResource(when (issue) {
        ScratchIssue.Access -> Res.string.scratch86_access
        ScratchIssue.Unsupported -> Res.string.scratch86_unsupported
        ScratchIssue.Offline -> Res.string.scratch86_offline
        ScratchIssue.Invalid -> Res.string.scratch86_invalid
    }), Modifier.padding(top = 10.dp), wrong = true)
    Keys {
        Button(stringResource(if (issue == null) Res.string.scratch86_check else Res.string.scratch86_retry),
            check, variant = ButtonVariant.Secondary, enabled = !busy, loading = busy)
    }
    // Nothing is offered on what may be old in a moment.
    if (busy) return
    val other = remote?.text
    if (remote != null && remote.conflict) Line(stringResource(Res.string.scratch86_conflict), Modifier.padding(top = 18.dp), wrong = true)
    if (remote != null && other == null) Line(stringResource(Res.string.scratch86_none), Modifier.padding(top = 18.dp))
    if (remote != null && draft.text != other) {
        if (other != null) {
            // Plain text, including links: never invoke the chat renderer or resolve media from a note.
            Text(
                other,
                style = Theme[typography][section],
                color = Theme[colors][textSecondary],
                modifier = Modifier
                    .padding(start = PageCardSide, end = PageCardSide, top = 18.dp)
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(Theme[radii][radiusLarge]))
                    .heightIn(max = 240.dp)
                    .verticalScrollWithBar()
                    .padding(horizontal = PageGutter - PageCardSide, vertical = 16.dp),
            )
        }
        Keys {
            if (draft.text.isNotEmpty()) Button(actionLabel(ScratchAction.Upload), { ask(ScratchAction.Upload) })
            if (other != null) Button(actionLabel(ScratchAction.Use), { ask(ScratchAction.Use) }, variant = ButtonVariant.Secondary)
        }
    }
    Spacer(Modifier.height(24.dp))
    if (other != null) SheetAction(actionLabel(ScratchAction.Delete), Glyphs.Trash2, { ask(ScratchAction.Delete) }, destructive = true)
    if (draft.text.isNotEmpty()) SheetAction(actionLabel(ScratchAction.Clear), Glyphs.Trash2, { ask(ScratchAction.Clear) }, destructive = true)
}

/** The line one writes on: the page's serif straight on the ground, as long as the words are, begun by the caret alone. */
@Composable
private fun WritingLine(words: String, edit: (String) -> Unit, readOnly: Boolean, focus: FocusRequester) {
    val label = stringResource(Res.string.scratch86_local)
    val style = Theme[typography][section]
    val caret = Theme[colors][accent]
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // Neither the composer's history and suggestions nor saved-instance state should ever see this text.
    BasicTextField(
        value = words, onValueChange = edit, readOnly = readOnly, interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().focusRequester(focus).padding(horizontal = PageGutter).heightIn(min = 48.dp).semantics { contentDescription = label },
        textStyle = style.copy(color = Theme[colors][text]),
        cursorBrush = SolidColor(caret), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        decorationBox = { written ->
            Box {
                if (words.isEmpty()) {
                    // The field's own caret shows only once it has the focus: until then this one says where to begin.
                    if (!focused) Box(Modifier.width(2.dp).height(with(LocalDensity.current) { style.lineHeight.toDp() }).background(caret))
                    Text(stringResource(Res.string.moon_lists_note_hint), style = style, color = Theme[colors][textMuted], modifier = Modifier.padding(start = 6.dp))
                }
                written()
            }
        },
    )
}

@Composable
internal fun ScratchPreview() {
    ScratchFrame(back = {}, over = "default, gateway.example") {
        ScratchLeaf(rememberScrollState()) {
            ScratchBody(ScratchDraft("Compare both layouts on a narrow screen."),
                ScratchCopy("Check the headings too.", "sample", conflict = true), {}, {}, {}, {})
        }
    }
}
