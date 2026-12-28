package dev.hermeskotlin.ui.composer4

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.ComposerTextInput
import dev.hermeskotlin.ui.chat.READING_WIDTH
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.composer3.composer3ShortWindow
import dev.hermeskotlin.ui.fullScreenDialogProperties
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * A full-screen editor for a long draft (composer4, R4-1-8). Once the composer's field wraps past a few lines it offers
 * Expand: the same draft (the composer's own TextFieldState, so nothing is copied or lost) fills the screen to write and
 * read through, Return always starting a new line, with Back and Send under it. After karga's long-draft editor
 * (vcdsgn/karga @70ad5da, MIT), written for Luna's composer.
 */

/** The composer's long-draft state: how many lines its field wraps to, and whether the full-screen editor is open. */
@Stable
class Composer4Draft {
    // The field hands over a reader of its layout once; reading it in composition follows each new layout.
    private var layout by mutableStateOf<(() -> TextLayoutResult?)?>(null)

    /** For the composer field's `onTextLayout`. */
    val onTextLayout: Density.(getResult: () -> TextLayoutResult?) -> Unit = { layout = it }

    /** The lines the draft wraps to in the composer, all of them, scrolled out of sight or not. */
    val lines: Int get() = layout?.invoke()?.lineCount ?: 0

    /** The full-screen editor is open. */
    var open by mutableStateOf(false)

    /** Past [COMPOSER4_EXPAND_AFTER_LINES] lines the composer offers Expand. */
    val long: Boolean get() = composer4OffersExpand(lines)
}

/** The composer offers Expand once the draft wraps to more lines than this. */
const val COMPOSER4_EXPAND_AFTER_LINES = 3

fun composer4OffersExpand(lines: Int): Boolean = lines > COMPOSER4_EXPAND_AFTER_LINES

/** The words in [text], as the editor counts them under its title. */
fun composer4WordCount(text: CharSequence): Int {
    var words = 0
    var inWord = false
    for (c in text) {
        val letter = !c.isWhitespace()
        if (letter && !inWord) words++
        inWord = letter
    }
    return words
}

@Composable
fun rememberComposer4Draft(): Composer4Draft = remember { Composer4Draft() }

/** The composer's Expand, beside the model once the draft is long. */
@Composable
fun Composer4ExpandButton(draft: Composer4Draft) {
    if (!draft.long) return
    IconButton(
        Glyphs.Maximize2,
        stringResource(Res.string.composer4_expand),
        onClick = { draft.open = true },
        iconSize = 18.dp,
    )
}

/**
 * The full-screen editor over the chat while [Composer4Draft.open]: the composer's own [state], Back to the composer with
 * the draft as it stands, and Send, which sends it as the composer's Send would ([canSend], [onSend]) and closes the
 * editor.
 */
@Composable
fun Composer4DraftEditor(draft: Composer4Draft, state: TextFieldState, canSend: Boolean, onSend: () -> Unit) {
    if (!draft.open) return
    Dialog(onDismissRequest = { draft.open = false }, properties = fullScreenDialogProperties()) {
        Composer4DraftEditorPage(
            state = state,
            canSend = canSend,
            onDone = { draft.open = false },
            onSend = {
                onSend()
                draft.open = false
            },
        )
    }
}

/**
 * The editor's page, apart from its dialog so snapshots can draw it. The page is the paper: its title, how long the draft
 * has got and the draft itself all start on the page's margin, with no line or card round any of it, and its two keys
 * stand at the foot, over the keyboard, where the thumb is.
 */
@Composable
internal fun Composer4DraftEditorPage(state: TextFieldState, canSend: Boolean, onDone: () -> Unit, onSend: () -> Unit, autoFocus: Boolean = true) {
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Theme[colors][groundColor])
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Over a keyboard, on a phone's side or on its cover screen, the title leaves its room to the draft.
        val titled = !composer3ShortWindow(maxHeight, LocalDensity.current.fontScale)
        // The cap first: after fillMaxSize the full width is already settled, and a wide window's lines ran right across.
        Column(Modifier.widthIn(max = READING_WIDTH).fillMaxSize().padding(horizontal = PageGutter)) {
            EditorHead(state, titled)
            ComposerTextInput(
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .focusRequester(focus)
                    // Return is a new line here, on the desktop too; Ctrl+Enter (or ⌘+Enter) sends.
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Enter && (event.isCtrlPressed || event.isMetaPressed)) {
                            if (canSend) onSend()
                            true
                        } else false
                    },
                maxHeightInLines = Int.MAX_VALUE,
                onSend = { if (canSend) onSend() },
                placeholder = {
                    Text(
                        stringResource(Res.string.composer4_editor_placeholder),
                        style = Theme[typography][body],
                        color = Theme[colors][textTertiary],
                    )
                },
            )
            EditorKeys(canSend, onDone, onSend)
        }
    }
}

/** The page's title where there's room for it, then the draft's length and that leaving keeps it. */
@Composable
private fun EditorHead(state: TextFieldState, titled: Boolean) {
    val moves = lunaMotionAllowed()
    Column(Modifier.fillMaxWidth().clearOfWindowControls().padding(top = 12.dp, bottom = 14.dp)) {
        AnimatedVisibility(
            titled,
            enter = if (moves) fadeIn() + expandVertically() else EnterTransition.None,
            exit = if (moves) fadeOut() + shrinkVertically() else ExitTransition.None,
        ) {
            Text(
                stringResource(Res.string.composer4_editor_title),
                style = Theme[typography][titleStyle],
                color = Theme[colors][textColor],
                modifier = Modifier.padding(top = 4.dp, bottom = 3.dp).semantics { heading() },
            )
        }
        EditorCount(state)
    }
}

/** How long the draft is, and that it stays. On its own, so typing redraws this line and not the page. */
@Composable
private fun EditorCount(state: TextFieldState) {
    val words = composer4WordCount(state.text)
    val style = Theme[typography][bodySmall]
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(pluralStringResource(Res.plurals.composer4_words, words, words), style = style.copy(fontFeatureSettings = "tnum"), color = Theme[colors][textSecondary])
        Text(stringResource(Res.string.composer4_editor_kept), style = style, color = Theme[colors][textTertiary])
    }
}

/** Back to the chat in words alone, on the margin, and Send, the page's lit key, at the other end. */
@Composable
private fun EditorKeys(canSend: Boolean, onDone: () -> Unit, onSend: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // It takes what Send leaves, so in a narrow window its longer label wraps, never Send's word.
        Box(Modifier.weight(1f)) {
            Button(
                stringResource(Res.string.composer4_done),
                onClick = onDone,
                modifier = Modifier.offset(x = -ButtonSize.Medium.horizontalPadding).heightIn(min = MinTouchTarget),
                variant = ButtonVariant.Ghost,
            )
        }
        Button(
            stringResource(Res.string.composer4_send),
            onClick = onSend,
            modifier = Modifier.widthIn(min = SEND_LEAST).heightIn(min = MinTouchTarget),
            enabled = canSend,
        )
    }
}

/** A thumb finds the one lit key without looking, however short its word. */
private val SEND_LEAST = 112.dp
