package dev.hermeskotlin.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TalkMoonButton
import dev.hermeskotlin.designsystem.components.commitComposingOnEnter
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LassoSelect
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.prompt
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.ContinueLists
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the panel's one lit key does ([assistantKey]). */
internal enum class AssistantKey {
    /** Opens the microphone, or asks to be allowed it. */
    Dictate,

    /** Ends the dictation, which sends what was said. */
    Finish,

    /** What was said is being written down: nothing to press. */
    Writing,

    Send,

    /** Stops the turn under way. */
    Stop,
}

/**
 * What comes next in the panel, and so what its lit key does: with nothing to ask with it is the microphone, with words
 * ([hasText]) or something shown it sends. Words typed while Hermes works go out too: they correct the turn under way.
 */
internal fun assistantKey(state: AssistantCardState, hasText: Boolean): AssistantKey = when {
    state.dictation.recording -> AssistantKey.Finish
    state.dictation.transcribing -> AssistantKey.Writing
    state.chat.running && !hasText -> AssistantKey.Stop
    // Something shown is sendable alone: it asks "What's this?" or about the screen.
    hasText || state.circled != null || state.takesScreen -> AssistantKey.Send
    else -> AssistantKey.Dictate
}

/** The whole screen goes along with the next question, which only the call-up's first can have (in a picked chat too). */
internal val AssistantCardState.takesScreen: Boolean get() = includeScreen && screenOffered

/** Circling a part works from a screenshot, before the first question or after it. */
private val AssistantCardState.canCircle: Boolean get() = screen.screenshot != null && circled == null

/** What the keys at the panel's foot do, shared by the line to ask on and the key that stands under the rim. */
internal class AssistantKeys(
    val state: AssistantCardState,
    val actions: AssistantActions,
    private val microphoneAllowed: Boolean,
    private val onAllowMicrophone: () -> Unit,
    /** Hides the keyboard once a question was accepted (Settings › Hide the keyboard after sending). */
    private val hideKeyboard: () -> Unit,
) {
    val next: AssistantKey get() = assistantKey(state, hasText = actions.composer.text.isNotBlank())
    val ready: Boolean get() = state.phase == AssistantPhase.Ready

    /** Circling has a key of its own only where no line above offers the screen, which has one. */
    val circles: Boolean get() = state.canCircle && !state.screenOffered

    val dictate: () -> Unit = { if (microphoneAllowed) actions.toggleDictation(hideKeyboard) else onAllowMicrophone() }
    val send: () -> Unit = { actions.send(hideKeyboard) }
}

/**
 * The line to ask on, on the panel's bare ground: words, and at its end the lit key. While the panel listens over the rim
 * ([rim]) the same field holds what is being said, in the serif, and the key stands under the rim ([AssistantRimKey]).
 * Without the panel's first line ([headed] is false) the field says itself what goes on. It shows up to [lines] of words,
 * then scrolls.
 */
@Composable
internal fun AssistantAskLine(keys: AssistantKeys, rim: Boolean, headed: Boolean, lines: Int, onFocus: (Boolean) -> Unit) {
    val circles = keys.circles && !rim
    Row(
        Modifier.fillMaxWidth().padding(start = if (circles) KeySide else SheetGutter, end = if (rim) SheetGutter else 18.dp, bottom = if (rim) 8.dp else 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (circles) CircleKey(keys, Modifier.padding(vertical = BareKeyRise))
        AskField(keys, rim, headed, lines, onFocus, Modifier.weight(1f))
        if (!rim) {
            // With words or a picture waiting the lit key sends, and the microphone stands bare before it.
            if (keys.next == AssistantKey.Send) {
                IconButton(
                    Glyphs.Mic, contentDescription = stringResource(Res.string.chat_dictate), onClick = keys.dictate,
                    modifier = Modifier.padding(vertical = BareKeyRise), enabled = keys.ready && !keys.state.chat.running,
                )
            }
            AssistantLitKey(keys, LineHeight)
        }
    }
}

/** The key under the rim while the panel listens. */
@Composable
internal fun AssistantRimKey(keys: AssistantKeys) {
    Box(Modifier.fillMaxWidth().height(RimFoot).padding(bottom = 14.dp)) {
        Box(Modifier.align(Alignment.BottomCenter)) { AssistantLitKey(keys, RimKey) }
        if (keys.circles) CircleKey(keys, Modifier.align(Alignment.BottomStart).padding(start = KeySide, bottom = (RimKey - 48.dp) / 2))
    }
}

@Composable
private fun CircleKey(keys: AssistantKeys, modifier: Modifier) =
    IconButton(Glyphs.LassoSelect, contentDescription = stringResource(Res.string.assistant_circle_part), onClick = keys.actions::startCircling, modifier = modifier)

@Composable
private fun AskField(keys: AssistantKeys, rim: Boolean, headed: Boolean, lines: Int, onFocus: (Boolean) -> Unit, modifier: Modifier) {
    val composer = keys.actions.composer
    val style = if (rim) Theme[typography][prompt].atMost(PanelSerifMost) else Theme[typography][body].copy(fontSize = 17.sp)
    val hint = askHint(keys.state, headed)
    // Taken off the panel while in use (a question of Hermes's has its place), the field can't say that it lost the focus.
    DisposableEffect(Unit) { onDispose { onFocus(false) } }
    UnstyledTextField(
        state = composer,
        textStyle = style,
        textColor = Theme[colors][textColor],
        cursorBrush = SolidColor(Theme[colors][accent]),
        selectionColors = LocalTextSelectionColors.current,
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = lines),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        // Lists go on as in the chat's composer.
        inputTransformation = ContinueLists,
        modifier = modifier.onFocusChanged { onFocus(it.hasFocus) }.commitComposingOnEnter(composer, ContinueLists),
    ) {
        // The line's whole height takes the tap that starts typing, not only its words.
        Box(Modifier.fillMaxWidth().heightIn(min = if (rim) 48.dp else LineHeight).padding(vertical = 4.dp), contentAlignment = Alignment.CenterStart) {
            TextInput(
                modifier = Modifier.fillMaxWidth(),
                placeholder = { if (hint != null) Text(stringResource(hint), style = style, color = Theme[colors][textTertiary]) },
            )
        }
    }
}

/**
 * What the empty field says: what can be asked, or why that has to wait. The first line ([headed]) says already that the
 * panel listens, writes down or has no gateway, so it is said here only without one.
 */
private fun askHint(state: AssistantCardState, headed: Boolean): StringResource? = when {
    state.dictation.recording && !headed -> Res.string.assistant_listening
    state.dictation.recording -> if (state.offersScreen) Res.string.luna_voice_assistant_hint else Res.string.moon_assist_ask
    state.dictation.transcribing -> if (headed) null else Res.string.assistant_transcribing
    !state.connected && !(headed && state.phase == AssistantPhase.Ready && state.linkLabel.isNotBlank()) -> Res.string.assistant_connecting
    state.circled != null -> Res.string.assistant_ask_circled
    state.takesScreen -> Res.string.assistant_ask_screen
    state.chat.hasConversation -> Res.string.assistant_ask_follow_up
    else -> Res.string.assistant_ask_hermes
}

/** The panel's one lit key, [size] across, for what comes next. */
@Composable
private fun AssistantLitKey(keys: AssistantKeys, size: Dp) {
    val state = keys.state
    // A call-up reads the saved pick, which takes a moment: the loader only for a wait long enough to see.
    val slow by produceState(false, state.phase) {
        value = false
        if (state.phase == AssistantPhase.Loading) {
            delay(SPINNER_DELAY_MS)
            value = true
        }
    }
    val next = keys.next
    when {
        next == AssistantKey.Writing || slow -> Box(Modifier.size(size), contentAlignment = Alignment.Center) { Spinner(Modifier.size(24.dp)) }
        next == AssistantKey.Finish -> LitKey(Glyphs.Square, stringResource(Res.string.chat_finish_dictating), size, onClick = keys.dictate)
        next == AssistantKey.Stop -> LitKey(Glyphs.Square, stringResource(Res.string.chat_stop_task), size, enabled = state.connected, onClick = keys.actions::stop)
        next == AssistantKey.Send -> LitKey(Glyphs.ArrowUp, stringResource(Res.string.chat_send), size, enabled = keys.ready && state.connected, onClick = keys.send)
        else -> LitKey(Glyphs.Mic, stringResource(Res.string.chat_dictate), size, enabled = keys.ready, onClick = keys.dictate)
    }
}

/** A key with the Moon's light on it ([TalkMoonButton]), [size] across; while it can't be pressed the same disc, dark. */
@Composable
internal fun LitKey(icon: ImageVector, words: String, size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    val disc = size - 4.dp
    if (enabled) return TalkMoonButton(onClick, words, icon, size = size, disc = disc)
    Box(
        Modifier.size(size).clickable(enabled = false, role = Role.Button, onClick = onClick).semantics { contentDescription = words },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(disc).background(Theme[colors][surface3], CircleShape), contentAlignment = Alignment.Center) {
            UnstyledIcon(icon, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(disc * 0.46f))
        }
    }
}

/** The line to ask on, and the lit key at its end; under the rim the key is a little larger. */
private val LineHeight = 56.dp
private val RimKey = 60.dp

/** A bare key beside the lit one stands in the middle of a line's height. */
private val BareKeyRise = (LineHeight - 48.dp) / 2

/** How long Loading waits before it shows its loader: a call-up's read of the saved pick is usually done by then. */
private const val SPINNER_DELAY_MS = 400L
