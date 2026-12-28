package dev.hermeskotlin.ui.approvals3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.approvals3.AgentCallDeclineNote
import dev.hermeskotlin.core.approvals3.AgentCallRingMe
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.phone.PhoneTool
import dev.hermeskotlin.core.phone.enabledPhoneTools
import dev.hermeskotlin.core.voice.LiveCallEndReason
import dev.hermeskotlin.core.voice.LiveCallSummary
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * On the incoming-call screen, above Decline and Answer: decline with a quick note (Busy, Outside, Let's text) or, once
 * the phone is unlocked ([typed]), a typed one-line note. The note goes to the agent, so it can carry on by text.
 */
@Composable
fun Approvals3DeclineNotes(typed: Boolean, onDecline: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (!open) {
        AskWord(stringResource(Res.string.approvals3_decline_note), onClick = { open = true })
        return
    }
    val labels = mapOf(
        "busy" to stringResource(Res.string.approvals3_decline_busy),
        "outside" to stringResource(Res.string.approvals3_decline_outside),
        "text" to stringResource(Res.string.approvals3_decline_text),
    )
    Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Said on, as each of the words under it hangs up at once.
        Text(
            stringResource(Res.string.approvals3_decline_note),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textTertiary],
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        AskWords {
            for ((key, note) in AgentCallDeclineNote.QUICK) AskWord(labels[key] ?: note, onClick = { onDecline(note) }, color = Theme[colors][text])
        }
        if (typed) {
            val field = remember { TextFieldState() }
            val note = AgentCallDeclineNote.check(field.text.toString())
            TextField(
                state = field,
                placeholder = stringResource(Res.string.approvals3_decline_typed),
                supportingText = stringResource(Res.string.approvals3_decline_left, AgentCallDeclineNote.MAX - field.text.length),
            )
            AskKey(stringResource(Res.string.approvals3_decline_send), onClick = { note?.let(onDecline) }, enabled = note != null, variant = ButtonVariant.Danger)
        }
    }
}

/**
 * Under the card that ends a live call: "Ring me when it's done", which asks the agent to carry on with what was said
 * and to call this phone back once it's finished. Only after a call that ended as the user meant (hung up, or a
 * goodbye), in a chat whose agent can ring the phone (the call tool is on).
 */
@Composable
internal fun Approvals3RingMe(summary: LiveCallSummary?) {
    summary ?: return
    val settings = LocalAppSettings.current
    val host = remember { approvals3Koin<ChatHost>() } ?: return
    val chat = host.session.value ?: return
    val endedWell = summary.reason == LiveCallEndReason.You || summary.reason == LiveCallEndReason.Goodbye
    val canRing = PhoneTool.CallMe in settings.enabledPhoneTools()
    if (!AgentCallRingMe.canAsk(connected = summary.durationMs > 0, endedNormally = endedWell, agentCanRing = canRing, hasChat = true)) return
    var asked by remember(summary) { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()
    Surface(Modifier.padding(horizontal = PageCardSide, vertical = 4.dp).fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, top = 12.dp, bottom = if (asked == true) 12.dp else 0.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(
                        when (asked) {
                            true -> Res.string.approvals3_ring_me_asked
                            false -> Res.string.approvals3_ring_me_failed
                            null -> Res.string.approvals3_ring_me_detail
                        },
                    ),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                if (asked == true) PhaseMark(0.5f, tone = PhaseTone.Working)
            }
            if (asked != true) {
                AskWord(
                    stringResource(Res.string.approvals3_ring_me),
                    onClick = {
                        // Once: a second tap before the answer doesn't send it twice.
                        asked = true
                        scope.launch {
                            asked = try {
                                chat.send(AgentCallRingMe.TEXT, queue = chat.state.value.running)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                false
                            }
                        }
                    },
                    // Its room for a press stands outside the words' margin.
                    modifier = Modifier.offset(x = (-8).dp),
                    color = Theme[colors][accentText],
                )
            }
        }
    }
}
