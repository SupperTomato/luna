package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.chat.BackgroundRoster
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.ui.proactive.LocalProactiveChat
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * A small half moon by the chat's More while the open chat has background processes or subagents going (Settings ›
 * Background work). Reads the tracker straight from Koin, so a screen drawn without it (a preview) shows none.
 */
@Composable
internal fun BackgroundWorkDot(modifier: Modifier = Modifier) {
    // The rendered chat, not necessarily ChatHost's current chat in another window.
    val chat = LocalProactiveChat.current ?: return
    val id = chat.sessionId ?: return
    val tracker = remember { KoinPlatform.getKoinOrNull()?.getOrNull<AttentionTracker>()?.background } ?: return
    val work = key(chat.gateway, chat.profile) {
        val feed = remember { tracker.observe(chat.gateway, chat.profile) }
        val roster by feed.collectAsStateWithLifecycle(initialValue = BackgroundRoster())
        roster.sessions[id]?.work
    } ?: return
    if (!work.any) return
    PhaseMark(0.5f, modifier, size = 9.dp, tone = PhaseTone.Working, contentDescription = stringResource(Res.string.chat_background_work, work.total))
}
