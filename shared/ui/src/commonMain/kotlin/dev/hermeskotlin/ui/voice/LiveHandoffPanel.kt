package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.voice.HandoffPhase
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.SheetAction
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.MonitorSmartphone
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.ui.hasSpeechPlayback
import dev.hermeskotlin.ui.hasVoice
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HandoffMenuAction(voice: VoiceController, dismiss: () -> Unit, open: () -> Unit) {
    val state by voice.chat.collectAsState()
    if (state.phase != VoicePhase.Off && !state.canOfferHandoff) return
    if (hasVoice && hasSpeechPlayback) SheetAction(stringResource(Res.string.handoff86_title), Glyphs.MonitorSmartphone, {
        dismiss()
        open()
    })
}

internal enum class TransferButton { Offer, Claim, Refresh, Confirm, Accept, Cancel, Reset }

/** One tap, one grant. Closing, rotation, expiry or a new view invalidates even a delayed grant. */
internal fun LiveHandoff.askForMicrophone(
    microphone: MicrophonePermission,
    scope: CoroutineScope,
    onResult: (granted: Boolean) -> Unit,
) {
    val consent = view.value
    if (consent.busy || consent.phase != HandoffPhase.Ready || remaining() == 0L || !visible.value) {
        onResult(false)
        return
    }
    var pending = true
    fun finish(granted: Boolean) {
        if (!pending) return
        pending = false
        if (!scope.isActive) return
        onResult(granted)
        if (granted && visible.value && view.value === consent) {
            scope.launch { if (visible.value && view.value === consent) accept() }
        }
    }
    microphone.withMicrophone(onDenied = { finish(false) }) { finish(true) }
}

/** The only path to acceptance is a fresh button press in this chat, followed by the normal mic gate. */
@Composable
internal fun LiveHandoffPanel(
    handoff: LiveHandoff,
    voice: VoiceChatState,
    microphone: MicrophonePermission,
    connected: Boolean,
) {
    val visible by handoff.visible.collectAsState()
    if (!visible) return
    val view by handoff.view.collectAsState()
    val scope = rememberCoroutineScope()
    var denied by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var expired by remember(view.expiresAt) { mutableStateOf(handoff.remaining() == 0L) }
    // Local one-shot timer, never a network poll.
    LaunchedEffect(view.expiresAt) {
        handoff.remaining()?.let { delay(it); expired = true }
    }
    LaunchedEffect(view.phase) {
        if (!view.sending && view.phase == HandoffPhase.Connected) handoff.visible.value = false
    }
    val close = { handoff.visible.value = false }
    Dialog(
        visible = true,
        title = stringResource(Res.string.handoff86_title),
        onDismissRequest = { if (!view.busy) close() },
        actions = { Button(stringResource(Res.string.port2_common_close), close, variant = ButtonVariant.Ghost, enabled = !view.busy) },
    ) {
        HandoffContent(view, voice.live, connected, expired, asking, denied, Modifier.weight(1f, fill = false),
            canOffer = voice.canOfferHandoff) { button ->
            if (button == TransferButton.Accept) {
                if (!asking) {
                    asking = true
                    denied = false
                    handoff.askForMicrophone(microphone, scope) { granted ->
                        asking = false
                        denied = !granted
                    }
                }
            } else scope.launch {
                when (button) {
                    TransferButton.Offer -> handoff.offer()
                    TransferButton.Claim -> handoff.claim()
                    TransferButton.Refresh -> handoff.refresh()
                    TransferButton.Confirm -> handoff.confirm()
                    TransferButton.Cancel -> handoff.cancel()
                    TransferButton.Reset -> handoff.reset()
                    TransferButton.Accept -> Unit
                }
            }
        }
    }
}

/**
 * A transfer as it stands: the code to compare first, in the largest figures, as it's read out or held against another
 * screen; where the call is now and what comes next; what went wrong or is being checked; then the next step as the one lit
 * key, and the quieter ones after it. What both devices need comes under the key that starts it, with its own heading. In a
 * wide and short room the steps stand beside the words.
 */
@Composable
internal fun HandoffContent(
    view: LiveHandoff.View,
    live: Boolean,
    connected: Boolean = true,
    expired: Boolean = false,
    asking: Boolean = false,
    denied: Boolean = false,
    modifier: Modifier = Modifier,
    canOffer: Boolean = false,
    onClick: (TransferButton) -> Unit,
) {
    val phase = view.phase
    val description = when (phase) {
        null -> when {
            !live -> Res.string.handoff86_receive
            canOffer -> Res.string.handoff86_send
            else -> Res.string.handoff86_unavailable
        }
        HandoffPhase.Offered -> Res.string.handoff86_wait
        HandoffPhase.Claimed, HandoffPhase.Reserved -> when {
            view.released -> Res.string.handoff86_retry
            view.sending -> Res.string.handoff86_compare
            else -> Res.string.handoff86_match
        }
        HandoffPhase.Ready -> if (view.sending) Res.string.handoff86_ready else Res.string.handoff86_consent
        HandoffPhase.Accepted, HandoffPhase.Dialing, HandoffPhase.Connecting -> Res.string.handoff86_connecting
        HandoffPhase.Connected -> Res.string.handoff86_done
        HandoffPhase.Cancelled -> Res.string.handoff86_missing
    }
    val warning = when {
        !connected -> Res.string.handoff86_offline
        denied -> Res.string.voice_error_microphone
        expired && phase != HandoffPhase.Connected -> Res.string.handoff86_missing
        else -> when (view.problem) {
            HandoffProblem.Unavailable -> Res.string.handoff86_unavailable
            HandoffProblem.Missing -> Res.string.handoff86_missing
            HandoffProblem.Offline -> Res.string.handoff86_offline
            HandoffProblem.Changed -> Res.string.handoff86_changed
            HandoffProblem.NotReleased -> Res.string.handoff86_not_released
            HandoffProblem.StartFailed -> Res.string.handoff86_failed
            null -> null
        }
    }
    val words = @Composable {
        if (view.code != null && !expired && phase != HandoffPhase.Connected) {
            val spoken = stringResource(Res.string.handoff86_code, view.code)
            Text(
                // Three at a time, as one reads them; the space between them is one that keeps their order right to left.
                view.code.chunked(3).joinToString("\u00A0"),
                style = Theme[typography][display].atMost(52.dp).copy(fontFeatureSettings = "tnum, lnum"),
                color = Theme[colors][text],
                maxLines = 1,
                modifier = Modifier.semantics { contentDescription = spoken },
            )
        }
        Text(stringResource(description), style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.padding(bottom = 8.dp))
        if (warning != null) LunaVoiceNotice(Glyphs.TriangleAlert, stringResource(warning), Modifier.padding(bottom = 8.dp), tint = Theme[colors][danger])
    }
    val keys = @Composable {
        val enabled = !view.busy && !asking && connected
        if (view.busy) LunaVoiceNotice(Glyphs.Hourglass, stringResource(Res.string.handoff86_working), Modifier.padding(bottom = 8.dp))
        when {
            phase == null && live && !canOffer -> Unit
            phase == null -> Button(
                stringResource(if (live) Res.string.handoff86_offer else Res.string.handoff86_claim),
                { onClick(if (live) TransferButton.Offer else TransferButton.Claim) }, Modifier.fillMaxWidth(), enabled = enabled,
            )
            phase == HandoffPhase.Connected || expired || view.problem == HandoffProblem.Missing -> Button(
                stringResource(Res.string.handoff86_reset), { onClick(TransferButton.Reset) }, Modifier.fillMaxWidth(),
                variant = ButtonVariant.Secondary, enabled = !view.busy,
            )
            else -> {
                if (view.sending && phase in listOf(HandoffPhase.Claimed, HandoffPhase.Reserved) && (view.released || (live && canOffer))) {
                    Button(stringResource(if (view.released) Res.string.handoff86_resend else Res.string.moon_voice_handoff_confirm),
                        { onClick(TransferButton.Confirm) }, Modifier.fillMaxWidth(), enabled = enabled)
                }
                if (phase == HandoffPhase.Ready) {
                    Button(stringResource(Res.string.handoff86_accept), { onClick(TransferButton.Accept) }, Modifier.fillMaxWidth(), enabled = enabled)
                }
                Button(stringResource(Res.string.handoff86_refresh), { onClick(TransferButton.Refresh) }, Modifier.fillMaxWidth(),
                    variant = ButtonVariant.Secondary, enabled = enabled)
                if (phase in listOf(HandoffPhase.Offered, HandoffPhase.Claimed, HandoffPhase.Reserved, HandoffPhase.Ready)) {
                    Button(stringResource(Res.string.handoff86_cancel), { onClick(TransferButton.Cancel) }, Modifier.fillMaxWidth(),
                        variant = ButtonVariant.Ghost, enabled = enabled)
                }
            }
        }
        if (phase == null) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel(stringResource(Res.string.obsidian_voice_handoff_needs))
                Text(stringResource(Res.string.handoff86_requirements), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth >= BESIDE_FROM && maxHeight < BESIDE_UNDER) {
            // A phone on its side: under the words the next step would only be found by scrolling.
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(8.dp)) { words() }
                Column(Modifier.weight(1f).verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(8.dp)) { keys() }
            }
        } else {
            Column(Modifier.fillMaxWidth().verticalScrollWithBar(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                words()
                keys()
            }
        }
    }
}

/** From how wide and under how high a room the steps of a transfer stand beside its words. */
private val BESIDE_FROM = 420.dp
private val BESIDE_UNDER = 300.dp

@Composable
internal fun HandoffPreview(receiver: Boolean = false) {
    dev.hermeskotlin.designsystem.components.DialogCard(
        title = stringResource(Res.string.handoff86_title),
        actions = { Button(stringResource(Res.string.port2_common_close), {}, variant = ButtonVariant.Ghost) },
    ) {
        HandoffContent(
            LiveHandoff.View(if (receiver) HandoffPhase.Ready else HandoffPhase.Claimed, sending = !receiver, code = "482057"),
            live = !receiver, canOffer = !receiver, modifier = Modifier.weight(1f, fill = false),
        ) {}
    }
}
