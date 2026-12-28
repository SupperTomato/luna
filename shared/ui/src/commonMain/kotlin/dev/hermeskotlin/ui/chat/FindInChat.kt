package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A request to open Find in chat from outside the chat: its options menu (no [query]: the bar opens as it was) or a
 * search of the chat list (the search's words, for the chat [sessionId] once it's the one open). Each request is new:
 * the same words asked again open the bar again.
 */
class FindRequest(val sessionId: String? = null, val query: String? = null)

/** Whether [request] opens the bar now: one not [taken] yet, for the chat open ([openId]) or for whichever is. */
internal fun takesFindRequest(request: FindRequest?, taken: FindRequest?, openId: String?): Boolean =
    request != null && request !== taken && (request.sessionId == null || request.sessionId == openId)

/**
 * Whether [request] still waits once [askedFor] is the chat asked for: a result's request is dropped when another chat,
 * or a new one (no id), is asked for in its place. The options menu's is for whichever chat is open.
 */
internal fun keepsFindRequest(request: FindRequest?, askedFor: String?): Boolean =
    request?.sessionId == null || request.sessionId == askedFor

/**
 * A chat the list's search found by what was said in it ([results] for [searchedFor]) opens with Find on those words;
 * null otherwise. Not one found by its id or title (no [SessionSummary.role]), or in a tool's output or a system note,
 * which Find doesn't look through: it would have nothing to show.
 */
internal fun searchFindRequest(searchedFor: String?, results: List<SessionSummary>?, sessionId: String): FindRequest? =
    searchedFor?.trim()?.takeIf { words -> words.isNotEmpty() && results.orEmpty().any { it.id == sessionId && it.role in FINDABLE_ROLES } }
        ?.let { FindRequest(sessionId, it) }

/** The roles of the search hits whose words Find can show: what the person and the agent said. */
private val FINDABLE_ROLES = setOf("user", "assistant")

/** Whether Find loads the whole chat for [query]: not for one character, which would match nearly every message. */
internal fun findLoadsWholeChat(query: String): Boolean = query.trim().length >= FIND_LOAD_MIN

/** The fewest characters Find loads the whole chat for, as the chat list's search asks. */
private const val FIND_LOAD_MIN = 2

/** Whether Find needs older pages loaded first: not on a saved copy, which can't say what came before it. */
internal fun wantsWholeChat(state: ChatState): Boolean = state.olderMessages && state.savedCopyAt == null

/** The words of [message] that Find in chat looks through; none for what isn't said (tool rows, events). */
internal fun findableText(message: ChatMessage): String = when (message) {
    is ChatMessage.User -> message.text
    is ChatMessage.Assistant -> message.transcriptText()
    is ChatMessage.Command -> "${message.command}\n${message.output}"
    is ChatMessage.Notice -> message.text
    is ChatMessage.Event -> ""
}

/**
 * The indexes of the [messages] that hold [query], ignoring case, oldest first; none for a blank query. With [everyWord]
 * (the bar opened on a search result's words), when no message holds the words together, the ones that hold every word
 * of it, as the chat list's search finds them.
 */
internal fun findMatches(messages: List<ChatMessage>, query: String, everyWord: Boolean = false): List<Int> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    val together = messages.indices.filter { findableText(messages[it]).contains(needle, ignoreCase = true) }
    val words = needle.split(WHITESPACE).filter { it.isNotEmpty() }
    if (!everyWord || together.isNotEmpty() || words.size < 2) return together
    return messages.indices.filter { i -> findableText(messages[i]).let { text -> words.all { text.contains(it, ignoreCase = true) } } }
}

/** Keeps [currentKey] when it is still in [matches], else falls back to the newest remaining match. */
internal fun resolveFoundMatch(matches: List<String>, currentKey: String?): Pair<String?, Int> {
    val index = matches.indexOf(currentKey)
    return if (index >= 0) currentKey to index else matches.lastOrNull() to matches.lastIndex
}

private val WHITESPACE = Regex("\\s+")

/**
 * Hermes Desktop's Ctrl+F: what is looked for, set like a page's title at the head of the conversation, with "3 of 12"
 * under it and the way between matches beside it. Enter goes to the next (older) match, Shift+Enter back; Escape closes.
 * On a phone the conversation passes underneath, so it stands on the page's own ground.
 */
@Composable
internal fun FindBar(
    query: TextFieldState,
    /** Which match is shown, from 0; meaningless while [total] is 0. */
    current: Int,
    total: Int,
    focus: FocusRequester,
    onStep: (older: Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Takes the keyboard as it opens; a search result's bar doesn't, so the match isn't hidden under it. */
    focusOnOpen: Boolean = true,
) {
    val words = Theme[typography][section]
    LaunchedEffect(Unit) { if (focusOnOpen) focus.requestFocus() }
    Row(
        modifier
            .fillMaxWidth()
            .dockGround()
            // The last key's glyph ends as far from the side as the words start; the key itself has more room round it.
            .reach(0.dp, ((MinTouchTarget - KEY_GLYPH) / 2 - WORDS_IN).coerceAtLeast(0.dp))
            .padding(start = WORDS_IN, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            UnstyledTextField(
                state = query,
                textStyle = words,
                textColor = Theme[colors][textColor],
                cursorBrush = SolidColor(Theme[colors][accent]),
                selectionColors = LocalTextSelectionColors.current,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Enter, Key.NumPadEnter -> true.also { onStep(!event.isShiftPressed) }
                            Key.Escape -> true.also { onClose() }
                            else -> false
                        }
                    },
            ) {
                TextInput(
                    placeholder = {
                        Text(stringResource(Res.string.chat_find_placeholder), style = words, color = Theme[colors][textMuted], maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                )
            }
            // Its line is kept while there is nothing to count, so the first letter doesn't move the words.
            Text(
                when {
                    query.text.isBlank() -> ""
                    total == 0 -> stringResource(Res.string.chat_find_none)
                    else -> stringResource(Res.string.chat_find_position, current + 1, total)
                },
                style = Theme[typography][caption],
                color = Theme[colors][textSecondary],
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        IconButton(Glyphs.ArrowUp, stringResource(Res.string.chat_find_previous), onClick = { onStep(true) }, enabled = total > 0, iconSize = KEY_GLYPH)
        IconButton(Glyphs.ArrowDown, stringResource(Res.string.chat_find_next), onClick = { onStep(false) }, enabled = total > 0, iconSize = KEY_GLYPH)
        IconButton(Glyphs.X, stringResource(Res.string.chat_find_close), onClick = onClose, iconSize = KEY_GLYPH)
    }
}

/** From the bar's side to its words: the chat gives the bar 16 dp, and a page's words start at 24. */
private val WORDS_IN = 8.dp

private val KEY_GLYPH = 20.dp
