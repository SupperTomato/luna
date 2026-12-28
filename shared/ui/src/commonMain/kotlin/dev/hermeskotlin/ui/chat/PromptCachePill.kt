package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.PromptCacheStatus
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * The open chat's prompt cache under the context window's numbers, as Hermes's own status bars show it: live, with a full
 * moon and the minutes left, or cold, with a dark one, and what that means for the next message. Judged on this device's
 * clock and kept current while shown; nothing while it's unknown.
 */
@Composable
internal fun PromptCachePill(warmUntil: Double?) {
    if (warmUntil == null) return
    val now by produceState(Clock.System.now().toEpochMilliseconds() / 1000.0, warmUntil) {
        while (true) {
            value = Clock.System.now().toEpochMilliseconds() / 1000.0
            delay(PROMPT_CACHE_TICK_MS)
        }
    }
    val status = PromptCacheStatus.at(warmUntil, now) ?: return
    val live = status is PromptCacheStatus.Live
    val label = when (status) {
        is PromptCacheStatus.Live -> stringResource(Res.string.moon_chat_cache_live, promptCacheLeft(status.minutesLeft))
        PromptCacheStatus.Cold -> stringResource(Res.string.port2_prompt_cache_cold)
    }
    val detail = stringResource(if (live) Res.string.port2_prompt_cache_live_detail else Res.string.port2_prompt_cache_cold_detail)
    // The sheet's column starts where its panes do; words out of a pane stand where a pane's words would.
    Column(Modifier.padding(horizontal = LunaSheetEdge - LunaSheetCardEdge), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhaseMark(if (live) 1f else 0f, tone = if (live) PhaseTone.Lit else PhaseTone.Quiet)
            Text(label, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        Text(detail, style = Theme[typography][caption], color = Theme[colors][textTertiary])
    }
}

/** Whole minutes left, as Hermes words them: 4 min, 1 h 5 min, and under a minute in the last one. */
@Composable
private fun promptCacheLeft(minutes: Long): String = when {
    minutes < 1 -> stringResource(Res.string.port2_prompt_cache_under_minute)
    minutes < 60 -> stringResource(Res.string.port2_prompt_cache_minutes, minutes.toInt())
    else -> stringResource(Res.string.port2_prompt_cache_hours, (minutes / 60).toInt(), (minutes % 60).toInt())
}

private const val PROMPT_CACHE_TICK_MS = 15_000L
