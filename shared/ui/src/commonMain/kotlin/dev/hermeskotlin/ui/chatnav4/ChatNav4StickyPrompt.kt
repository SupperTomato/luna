package dev.hermeskotlin.ui.chatnav4

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.READING_WIDTH
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/*
 * The sticky prompt (chatnav4, R4-2-5): while a long reply is read, the prompt that started it stays at the top of the
 * transcript like the running head of a book's page, until the next prompt takes its place.
 */

/** The user's prompt [text] as the running head has it: one line of words. */
internal fun stickyPromptWords(text: String): String = text.replace(Regex("""\s+"""), " ").trim()

/**
 * The prompt the reply at the top of the list answers, by its index in [messages], when that prompt is scrolled off
 * above ([firstVisible] is the first row on screen); null when the prompt is on screen, there is none, or the row on
 * top is a prompt itself (the next prompt takes over).
 */
internal fun stickyPromptIndex(messages: List<ChatMessage>, firstVisible: Int): Int? {
    if (firstVisible <= 0 || firstVisible > messages.lastIndex) return null
    if (messages[firstVisible] is ChatMessage.User) return null
    for (i in firstVisible - 1 downTo 0) {
        val m = messages[i]
        if (m is ChatMessage.User) {
            return i.takeIf { !m.hidden && stickyPromptWords(m.text).isNotEmpty() && !dev.hermeskotlin.core.voice.isLiveCallRecord(m.text) }
        }
    }
    return null
}

/**
 * The prompt over the top of the transcript while its reply is read, in the serif the page's own words have; a tap goes
 * back to it ([onJump] first, so the list stops following the end). Draws nothing while the prompt is on screen.
 */
@Composable
internal fun StickyPrompt(messages: List<ChatMessage>, listState: LazyListState, top: Dp, onJump: () -> Unit) {
    val index by remember(messages) { derivedStateOf { stickyPromptIndex(messages, listState.firstVisibleItemIndex) } }
    val scope = rememberCoroutineScope()
    val prompt = index?.let { messages.getOrNull(it) as? ChatMessage.User }
    // The last one shown stays drawn while it fades out.
    var last by remember { mutableStateOf<ChatMessage.User?>(null) }
    if (prompt != null) last = prompt
    AnimatedVisibility(prompt != null, enter = fadeIn(), exit = fadeOut()) {
        val shown = last ?: return@AnimatedVisibility
        val goBack = stringResource(Res.string.port4_chatnav4_sticky_jump)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = top)
                .overTranscript()
                .handCursor()
                .clickable(null, indication = rememberHoverIndication(Theme[colors][textColor]), onClickLabel = goBack) {
                    onJump()
                    val at = messages.indexOfFirst { it.key == shown.key }
                    if (at >= 0) scope.launch { listState.animateScrollToItem(at) }
                }
                .heightIn(min = MinTouchTarget),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stickyPromptWords(shown.text),
                // Over the reading column, on the margin of the words it stands above.
                modifier = Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(horizontal = PageGutter),
                style = Theme[typography][section],
                color = Theme[colors][textSecondary],
                // One line: a reminder of what was asked, covering as little of the reply as it can; a tap shows it all.
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
