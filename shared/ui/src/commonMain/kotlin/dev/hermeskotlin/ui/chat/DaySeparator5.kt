package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.localMoment

/** When [message] was written, in epoch seconds; null for rows that carry no time (notices, command cards, a reply still streaming). */
internal fun daySeparator5Time(message: ChatMessage): Double? = when (message) {
    is ChatMessage.User -> message.timestamp
    is ChatMessage.Assistant -> message.timestamp
    is ChatMessage.Event -> message.timestamp
    else -> null
}?.takeIf { it > 0 && it.isFinite() }

/**
 * Whether a day heading goes above row [index] of [messages], and for which local day ([dayOf] turns epoch seconds into
 * a day number): above the first dated row of each day, but only in a chat whose dated rows span more than one day, so
 * a chat of one day shows nothing extra. Looks only at the row's neighbours and the list's two ends, so a long chat
 * redrawing as a reply streams doesn't scan the whole list per row. Null when there's no heading.
 */
internal fun daySeparator5Day(messages: List<ChatMessage>, index: Int, dayOf: (Double) -> Long): Long? {
    val at = messages.getOrNull(index)?.let(::daySeparator5Time) ?: return null
    val day = dayOf(at)
    val first = messages.firstNotNullOfOrNull(::daySeparator5Time)?.let(dayOf) ?: return null
    val last = messages.asReversed().firstNotNullOfOrNull(::daySeparator5Time)?.let(dayOf) ?: return null
    if (first == last) return null
    for (i in index - 1 downTo 0) {
        val before = daySeparator5Time(messages[i]) ?: continue
        return day.takeIf { dayOf(before) != it }
    }
    return day
}

/** The heading above the first message of each day in a chat that spans several ("Today", "Yesterday", "Sep 3"). */
@Composable
internal fun DaySeparator5(messages: List<ChatMessage>, index: Int) {
    val at = messages.getOrNull(index)?.let(::daySeparator5Time) ?: return
    val shown = remember(messages, index) {
        runCatching { daySeparator5Day(messages, index) { localMoment((it * 1000).toLong()).epochDay } }.getOrNull()
    } ?: return
    val label = remember(shown, at) { runCatching { dayHeading(at.toLong()) }.getOrNull() } ?: return
    DaySeparator5View(label, Modifier.padding(bottom = 16.dp))
}

/** The heading itself, from its words (snapshots draw it alone). Screen readers announce it as a heading. */
@Composable
internal fun DaySeparator5View(label: String, modifier: Modifier = Modifier) {
    val line = Theme[colors][stroke]
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(line))
        Text(label, style = Theme[typography][caption], color = Theme[colors][textMuted])
        Box(Modifier.weight(1f).height(1.dp).background(line))
    }
}
