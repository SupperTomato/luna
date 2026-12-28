package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.MESSAGE_AGENT_TOOL
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.chat.elapsedLabel
import dev.hermeskotlin.core.chat.tokenRate
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Tooltip
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.components.fullMessageTime
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What there is to know about a finished reply, on one quiet line under it: the model that wrote it, how long it worked and
 * its tokens. A tap adds the rest: its steps, the wait for the first word, how fast it wrote, who served it and when it
 * ended. A part is there only when it is known: a reply read back from the transcript has its length, one watched here has
 * them all. What the turn took follows Settings › Show token usage, its time the setting for times.
 */
@Composable
internal fun ReplyFacts(message: ChatMessage.Assistant, modifier: Modifier = Modifier) {
    if (message.streaming) return
    val settings = LocalAppSettings.current
    val clock = uses24HourClock()
    val ended = message.timestamp.takeIf { settings.showTimestamps && !message.silentBackground }
    val model = replyModelWords(message)
    val facts = listOfNotNull(model) + (if (settings.showUsage) turnFacts(message) else emptyList()) +
        listOfNotNull(magpieServedBy5Words(message), messageTime(ended, clock).ifEmpty { null })
    if (facts.isEmpty()) return
    val more = facts.size > FACTS_AT_A_GLANCE
    var open by rememberSaveable(message.key) { mutableStateOf(false) }
    val line = factsLine(if (open) facts else facts.take(FACTS_AT_A_GLANCE))
    val mark = if (message.answeredByFallback) Theme[colors][warning] else Color.Unspecified
    val words = remember(line, model, mark) {
        buildAnnotatedString {
            // A model's name is written as it is; other words begin the line as a sentence does.
            append(if (model == null) line.replaceFirstChar { it.uppercase() } else line)
            if (model != null) addStyle(SpanStyle(color = mark), 0, model.unbroken().length)
        }
    }
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val pressed by touch.collectIsPressedAsState()
    val state = stringResource(if (open) Res.string.sessions_expanded else Res.string.sessions_collapsed)
    val quiet: @Composable (Modifier) -> Unit = { place ->
        Row(
            place.then(
                if (!more) Modifier else Modifier
                    // Lower than a finger's target, to stand close under the keys; with nothing else near, it takes the rest.
                    .heightIn(min = 32.dp)
                    .handCursor()
                    // Words at the page's margin have no ground to light: under the pointer they are drawn a step stronger.
                    .clickable(touch, rememberHoverIndication(Color.Transparent, Theme[colors][accent]), role = Role.Button) { open = !open }
                    .semantics { stateDescription = state },
            ),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                words,
                style = Theme[typography][caption],
                color = Theme[colors][if (hovered || pressed) textSecondary else textTertiary],
                modifier = Modifier.weight(1f, fill = false),
            )
            if (more) UnstyledIcon(
                Glyphs.ChevronDown,
                contentDescription = null,
                tint = Theme[colors][textMuted],
                modifier = Modifier.size(11.dp).scale(scaleX = 1f, scaleY = if (open) -1f else 1f),
            )
        }
    }
    // The day and the hour in full while the pointer rests on them, as on a prompt's time.
    val full = if (isDesktop) remember(ended, clock) { fullMessageTime(ended, clock) } else ""
    if (full.isEmpty()) quiet(modifier) else Tooltip(full, modifier) { quiet(Modifier) }
}

/** What [message]'s turn took, the parts one asks for first in front. Steps alone repeat what the tools' own line says. */
@Composable
private fun turnFacts(message: ChatMessage.Assistant): List<String> {
    val steps = message.tools.count { it.name != MESSAGE_AGENT_TOOL }
    val timed = listOfNotNull(
        elapsedLabel(message.seconds?.takeIf { it > 0 })?.let { stringResource(Res.string.moon_chat_took, it) },
        message.usage?.let { stringResource(Res.string.chat_reply_tokens_spoken, compactCount(it.input), compactCount(it.output)) },
    )
    val pace = listOfNotNull(
        elapsedLabel(message.firstTokenSeconds)?.let { stringResource(Res.string.moon_chat_first_word, it) },
        message.usage?.let { tokenRate(it.output, message.generationSeconds) },
    )
    if (timed.isEmpty() && pace.isEmpty()) return emptyList()
    return timed + listOfNotNull(if (steps > 0) pluralStringResource(Res.plurals.chat_reply_steps, steps, steps) else null) + pace
}

/** How many facts a reply shows before a tap shows the rest: the model, the time taken and the tokens, about a phone's line. */
private const val FACTS_AT_A_GLANCE = 3

/** [parts] on one line with commas between them. It wraps after a comma, never inside a part: "took" keeps its "14.5s". */
internal fun factsLine(parts: List<String>): String = parts.joinToString(", ") { it.unbroken() }

private fun String.unbroken(): String =
    replace(' ', NO_BREAK_SPACE).replace(",$NO_BREAK_SPACE", ", ").replace("/", "/$NO_BREAK")

private const val NO_BREAK_SPACE = '\u00A0'

/** Holds the line together where it stands, as [NO_BREAK_SPACE] does, and takes no room. */
private const val NO_BREAK = '\uFEFF'
