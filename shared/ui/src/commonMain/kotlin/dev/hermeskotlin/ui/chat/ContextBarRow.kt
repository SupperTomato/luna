package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.chat.ContextBar
import dev.hermeskotlin.core.chat.ContextLevel
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.chat.contextBarOf
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The context line under the chat's head, while Settings › Context bar is on and the chat has begun. */
@Composable
internal fun ChatContextBar(state: ChatState, onOpenUsage: () -> Unit) {
    if (!LocalAppSettings.current.showContextBar || state.messages.isEmpty()) return
    val bar = remember(state.usage, state.model, state.reasoningEffort, state.fast, state.yolo, state.todos, state.subagents) {
        contextBarOf(state)
    }
    ContextBarRow(bar, onClick = onOpenUsage)
}

/**
 * The line under a chat's head that answers "how full is this chat?" without asking: a short stroke as far lit as the
 * context window is full, the figures, and what else goes on in the chat. The model and how it is set are left out: the
 * head and the composer name them. A tap opens the usage sheet for the cost and the split of what fills the window. Shows
 * what the chat holds; nothing is fetched, and there is no line until the gateway has said how full the window is.
 */
@Composable
internal fun ContextBarRow(bar: ContextBar, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val percent = bar.percent ?: return
    val words = contextWords(bar, percent).joinToString(", ")
    val spoken = stringResource(Res.string.chat_context_bar_spoken, words)
    val near = bar.level == ContextLevel.Warm || bar.level == ContextLevel.Hot
    // On the words' margin, also where a wide window centres them.
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(horizontal = PageGutter - CONTEXT_AIR)) {
            Row(
                Modifier
                    // It takes a line's height under the head, and a finger still has all of its own.
                    .lunaReachOver((MinTouchTarget - CONTEXT_LINE).coerceAtLeast(0.dp) / 2)
                    .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
                    .handCursor()
                    .clickable(
                        interactionSource = null,
                        indication = rememberHoverIndication(Theme[colors][textColor]),
                        onClickLabel = stringResource(Res.string.chat_context_bar_open),
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .semantics { contentDescription = spoken }
                    .heightIn(min = MinTouchTarget)
                    .padding(horizontal = CONTEXT_AIR),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(44.dp).height(2.dp).clip(CircleShape).background(Theme[colors][surface3])) {
                    Box(Modifier.fillMaxWidth((percent / 100f).coerceIn(0f, 1f)).fillMaxHeight().background(levelColor(bar.level)))
                }
                Text(
                    words,
                    style = Theme[typography][caption],
                    color = Theme[colors][if (near) textSecondary else textTertiary],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

/** How tall the line stands under the head, and the room beside its words that lights with them under a mouse. */
private val CONTEXT_LINE = 28.dp
private val CONTEXT_AIR = 8.dp

@Composable
private fun levelColor(level: ContextLevel): Color = when (level) {
    ContextLevel.Hot -> Theme[colors][danger]
    ContextLevel.Warm -> Theme[colors][warning]
    else -> Theme[colors][textTertiary]
}

/** The line's facts, in the order they matter: a narrow screen cuts the last ones, which the usage sheet has too. */
@Composable
private fun contextWords(bar: ContextBar, percent: Int): List<String> {
    val used = bar.used
    val max = bar.max
    return listOfNotNull(
        if (used != null && max != null && max > 0) stringResource(Res.string.moon_chat_context, "$percent%", compactCount(used), compactCount(max))
        else stringResource(Res.string.magpie_context_full, "$percent%"),
        if (bar.yolo) stringResource(Res.string.moon_chat_never_asks) else null,
        bar.stepsDone?.let { done -> bar.stepsTotal?.let { total -> stringResource(Res.string.chat_context_bar_steps, done, total) } },
        bar.agentsRunning.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.chat_context_bar_agents, it, it) },
        bar.cacheHitPercent?.let { stringResource(Res.string.chat_context_bar_cache, "$it%") },
        bar.calls?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.chat_context_bar_calls, it.toInt(), it.toInt()) },
    )
}
