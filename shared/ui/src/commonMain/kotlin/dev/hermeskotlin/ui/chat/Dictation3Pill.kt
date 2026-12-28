package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.panelFill
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.DictationState
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource

/**
 * The app's floating dictation pill: drawn over every screen while a chat's dictation goes on (or failed) away from that
 * chat (Dictation3Carry). Tapping it goes back to the chat ([onReturn]); Done finishes the dictation, whose words go into
 * the chat's draft, Cancel throws it away, and a failure stays on it until Retry or Dismiss. [open] is the chat the app
 * shows, in front of everything when [inFront]. It stands under the line with Back and a page's own keys, which stay free.
 */
@Composable
internal fun Dictation3Host(chat: ChatViewModel, open: ChatTarget, inFront: Boolean, onReturn: (ChatTarget) -> Unit) {
    val away by chat.dictation3Carry.away.collectAsStateWithLifecycle()
    val dictation by chat.voice.dictation.collectAsStateWithLifecycle()
    if (!dictation3PillShown(away, dictation, open, inFront)) return
    val going = away ?: return
    val retryable by remember(going) { if (going == away) chat.dictation3Carry.retryable() else flowOf(false) }.collectAsState(false)
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = PageCardSide, end = PageCardSide, top = MinTouchTarget + 10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Dictation3PillView(
            dictation = dictation,
            chatName = going.title?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.dict3_pill_new_chat),
            retryable = retryable,
            onOpen = { onReturn(going.target) },
            onStop = chat.voice::finishDictation,
            onDiscard = {
                if (dictation.active) {
                    chat.voice.cancelDictation()
                } else {
                    chat.voice.dismissDictationError()
                }
                chat.dictation3Carry.dismiss()
            },
            onRetry = {
                chat.voice.dismissDictationError()
                chat.dictation3Carry.retry()
            },
        )
    }
}

/**
 * The pill itself, drawn from the dictation's state: a pure view, for the host and its tests. What the dictation is doing
 * and whose words they are, what can be done about it as plain words, and along its foot, while the microphone is open,
 * the line of light that follows the voice.
 */
@Composable
internal fun Dictation3PillView(
    dictation: DictationState,
    chatName: String,
    retryable: Boolean,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onDiscard: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val failed = !dictation.active && dictation.error != null
    val headline = when {
        failed -> dictation.error.orEmpty()
        dictation.transcribing -> stringResource(Res.string.dict3_pill_writing)
        else -> stringResource(Res.string.dict3_pill_dictating)
    }
    val openLabel = stringResource(Res.string.dict3_pill_open)
    val stopLabel = stringResource(Res.string.dict3_pill_stop)
    val discardLabel = stringResource(Res.string.dict3_pill_discard)
    val shape = RoundedCornerShape(Theme[radii][radiusLarge])
    val press = remember { MutableInteractionSource() }
    Box(
        modifier
            .widthIn(max = 480.dp)
            .glass(shape, panelFill(), floating = true)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        WordsAndKeys(
            Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            words = {
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // On the first line as a letter stands on it, whatever the text size.
                    if (dictation.transcribing) {
                        Spinner(Modifier.size(PILL_MOON).alignBy { it.measuredHeight })
                    } else {
                        PhaseMark(
                            if (failed) 1f else LISTENING,
                            Modifier.alignBy { it.measuredHeight },
                            size = PILL_MOON,
                            tone = if (failed) PhaseTone.NeedsYou else PhaseTone.Working,
                        )
                    }
                    Column(Modifier.alignByBaseline()) {
                        Text(headline, style = Theme[typography][eyebrow], color = Theme[colors][textColor], maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(Res.string.dict3_pill_into, chatName),
                            style = Theme[typography][bodySmall],
                            color = Theme[colors][textSecondary],
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            keys = {
                WordKey(
                    stringResource(if (failed) Res.string.chat_dismiss else Res.string.common_cancel),
                    onDiscard,
                    Modifier.semantics { contentDescription = discardLabel },
                    tint = Theme[colors][textSecondary],
                )
                if (dictation.recording) WordKey(stringResource(Res.string.app_done), onStop, Modifier.semantics { contentDescription = stopLabel })
                if (failed && retryable) WordKey(stringResource(Res.string.dict3_pill_retry), onRetry)
            },
        )
        if (dictation.recording) VoiceHorizon(dictation.level, Modifier.matchParentSize().padding(horizontal = 20.dp, vertical = 3.dp))
    }
}

/** [words] with their [keys] after them, or under them, at the end, once less than [WORDS_LEAST] would be left beside those. */
@Composable
private fun WordsAndKeys(modifier: Modifier, words: @Composable () -> Unit, keys: @Composable RowScope.() -> Unit) {
    val line = @Composable { Box { words() } }
    val keyRow = @Composable { Row(content = keys) }
    Layout(contents = listOf(line, keyRow), modifier = modifier) { (said, does), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val row = does.first().measure(loose)
        val beside = constraints.maxWidth - row.width
        val under = beside < WORDS_LEAST.toPx() * fontScale
        val text = said.first().measure(loose.copy(maxWidth = if (under) constraints.maxWidth else beside))
        val width = if (under) maxOf(text.width, row.width) else text.width + row.width
        val height = if (under) text.height + row.height else maxOf(text.height, row.height)
        layout(width, height) {
            text.placeRelative(0, if (under) 0 else (height - text.height) / 2)
            row.placeRelative(width - row.width, if (under) text.height else (height - row.height) / 2)
        }
    }
}

/** How much of its moon is lit while Luna listens: the crescent of the voice page. */
private const val LISTENING = 0.34f

private val PILL_MOON = 12.dp

/** The least of a line that is still worth having beside the keys, for the pill's moon and a few words. */
private val WORDS_LEAST = 132.dp

/**
 * Back that would leave the app while the chat's dictation goes on waits once: a recording finishes, so its words are
 * written down, and the next Back leaves (Orca's leave hold). Back inside the app (the chat list, a room) goes on as
 * ever, the pill carrying the dictation. Composed before the app's other Back handlers, so any of them comes first.
 */
@Composable
internal fun Dictation3LeaveHold(chat: ChatViewModel, enabled: Boolean) {
    if (isDesktop) return
    val dictation by chat.voice.dictation.collectAsStateWithLifecycle()
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(dictation.active) { if (!dictation.active) held = false }
    PlatformBackHandler(enabled = enabled && dictation.active && !held) {
        held = true
        if (dictation.recording) chat.voice.finishDictation()
    }
}
