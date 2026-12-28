package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ChatState
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.roomsbots.BrowserHandoff
import dev.hermeskotlin.core.roomsbots.BrowserHandoffApi
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.proactive.LocalProactiveChat
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Whether [state]'s turn is in a `browser_handoff` call right now: the bot waits for the user in its browser. */
internal fun browserHandoffWaiting(state: ChatState): Boolean =
    state.messages.any { message -> (message as? ChatMessage.Assistant)?.tools?.any { it.running && it.name == BrowserHandoffApi.TOOL } == true }

/**
 * The bot handed its browser to the user (`browser_handoff`): a card over the chat with its reason, Done (the bot
 * carries on) and Cancel. Read from the gateway's hermes-mobile plugin only while the call is running and the chat
 * is on screen; without the plugin there is no such call and nothing shows.
 */
@Composable
internal fun BrowserHandoffCard(state: ChatState) {
    val chat = LocalProactiveChat.current ?: return
    val api = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<BrowserHandoffApi>() }.getOrNull() } ?: return
    val waiting = browserHandoffWaiting(state)
    var handoffs by remember(chat.sessionId) { mutableStateOf<List<BrowserHandoff>>(emptyList()) }
    var finished by remember(chat.sessionId) { mutableStateOf<Set<String>>(emptySet()) }
    var problem by remember(chat.sessionId) { mutableStateOf<String?>(null) }
    val ids = listOfNotNull(state.storedSessionId, state.runtimeSessionId)
    LaunchedEffect(waiting, ids) {
        if (!waiting) { handoffs = emptyList(); return@LaunchedEffect }
        while (true) {
            (api.open(chat.gateway, ids) as? ApiResult.Success)?.let { handoffs = it.value }
            delay(POLL_MS)
        }
    }
    val scope = rememberCoroutineScope()
    val shown = handoffs.filter { it.id !in finished }
    if (shown.isEmpty()) return
    val failed = stringResource(Res.string.handoff_failed)
    Column(Modifier.widthIn(max = 480.dp).padding(horizontal = PageCardSide), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { handoff ->
            key(handoff.id) {
                fun finish(done: Boolean) = scope.launch {
                    when (val result = api.finish(chat.gateway, handoff.id, done)) {
                        is ApiResult.Success -> { finished = finished + handoff.id; problem = null }
                        is ApiResult.Failed -> problem = "$failed ${result.message}".trim()
                        else -> problem = failed
                    }
                }
                HandoffPane(handoff.reason, problem, onCancel = { finish(false) }, onDone = { finish(true) })
            }
        }
    }
}

/** What the bot asks for, behind a copper moon, with Done as the one lit key. */
@Composable
private fun HandoffPane(reason: String, problem: String?, onCancel: () -> Unit, onDone: () -> Unit) {
    val title = Theme[typography][section]
    Surface(Modifier.fillMaxWidth(), elevated = true) {
        Column(
            Modifier.padding(start = PageGutter - PageCardSide, end = PageGutter - PageCardSide, top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(WorkGap)) {
                // Level with the title's first line, whatever the text size.
                WorkMoon(WorkState.NeedsYou, Modifier.padding(top = ((title.lineHeightDp() - WorkMoonSize) / 2).coerceAtLeast(0.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(Res.string.handoff_title), Modifier.semantics { heading() }, style = title, color = Theme[colors][text])
                    if (reason.isNotBlank()) Text(reason, style = Theme[typography][body], color = Theme[colors][text])
                    Text(stringResource(Res.string.handoff_detail), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                    problem?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][danger]) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(stringResource(Res.string.handoff_cancel), onCancel, Modifier.weight(1f), variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.handoff_done), onDone, Modifier.weight(1f))
            }
        }
    }
}

private const val POLL_MS = 3_000L
