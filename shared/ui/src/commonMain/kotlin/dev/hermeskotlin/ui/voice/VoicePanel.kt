package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.chrisbanes.haze.HazeState
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Takes the composer's place during a voice chat, low enough that the chat stays in view above it: a shallow piece of the
 * Moon's edge, with the voice for its light as on the voice screen ([LunaVoiceHorizon]). On it stands what's happening with
 * the words just said, which open the voice screen, and the three keys. A GPT-Live call has Mute (you talk over the voice
 * to cut in); the chained chat has Skip while it reads a reply, and Send now while it hears you. What you say sends itself
 * after a pause; saying "stop" ends it.
 */
@Composable
internal fun VoicePanel(
    /** The chat's blur, which the composer's glass is made of; the Moon's ground lets nothing through. */
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState,
    state: VoiceChatState,
    onSkip: () -> Unit,
    onMute: () -> Unit,
    onEnd: () -> Unit,
    onExpand: () -> Unit,
    onSendNow: () -> Unit = {},
    /** Plays the last spoken line again (VoiceController.repeatLast). */
    onRepeat: () -> Unit = {},
) {
    LunaVoiceHorizon(
        voiceRim(voiceSign(state)),
        state.level,
        PANEL_DROP,
        reach = PANEL_REACH,
        trouble = state.trouble != null,
        tint = moodTint(state.mood).takeUnless { state.muted },
    ) {
        Column(
            Modifier
                .navigationBarsPadding()
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(start = PageCardSide, end = PageCardSide, top = PANEL_DROP, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // A reply about to play with the volume all but off says so (VoiceOutputLine).
            SpokenVolumeNotice(Modifier.padding(start = PageGutter - PageCardSide), bare = true)
            Spoken4DecisionCard(state.spoken4Decision, listening = state.phase == VoicePhase.Listening, compact = true)
            VoicePanelHead(state, onExpand)
            VoicePanelKeys(state, onSkip, onMute, onEnd, onSendNow, onRepeat)
        }
    }
}

/** What's happening, with the tool at work, and the words just said under it: one key that opens the voice screen again. */
@Composable
private fun VoicePanelHead(state: VoiceChatState, onExpand: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val interaction = remember { MutableInteractionSource() }
    val words = state.caption?.takeIf { it.isNotBlank() }?.let { tail(it, HEAD_MOST) }
    val style = Theme[typography][section].copy(fontSize = 18.sp, lineHeight = 24.sp)
    val twoLines = with(LocalDensity.current) { style.lineHeight.toDp() * 2 }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pressFill(interaction))
            .handCursor()
            .clickable(
                interaction,
                rememberHoverIndication(Theme[colors][textColor], shape),
                role = Role.Button,
                onClickLabel = stringResource(Res.string.voice_expand),
                onClick = onExpand,
            )
            .padding(horizontal = PageGutter - PageCardSide, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LunaVoiceState(
                voiceSign(state),
                state.working?.let { stringResource(Res.string.moon_voice_pair, stateWord(state), it) } ?: stateWord(state),
                muted = state.mutedAside,
                trouble = state.trouble != null,
            )
            // Always two lines' room, so the panel stands still while words come and go. What is heard as it's said shows
            // its end, a reply read out its start; all of both is a press away.
            val running = words != null && (state.live || !state.captionIsVoice)
            Text(
                words?.let { if (state.captionIsVoice) it else stringResource(Res.string.voice_quoted, it) } ?: hintText(state),
                style = style,
                color = Theme[colors][if (words != null) textColor else textSecondary],
                minLines = 2,
                maxLines = if (running) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = if (running) Modifier.clipToBounds().height(twoLines).wrapContentHeight(Alignment.Bottom, unbounded = true) else Modifier,
            )
        }
        UnstyledIcon(Glyphs.ChevronUp, contentDescription = stringResource(Res.string.voice_chat), tint = Theme[colors][textTertiary], modifier = Modifier.size(20.dp))
    }
}

/** The microphone's key, End, and what the moment offers; in push to talk and Talk the talk key in the middle, with End beside it. */
@Composable
private fun VoicePanelKeys(state: VoiceChatState, onSkip: () -> Unit, onMute: () -> Unit, onEnd: () -> Unit, onSendNow: () -> Unit, onRepeat: () -> Unit) {
    val mute = muteKey(state, onMute)
    val moment = momentKey(state, onSkip, onSendNow, onRepeat)
    if (state.pressToTalk) {
        LunaVoicePressKeys(state, mute, moment, PANEL_DISC, onEnd, onSendNow)
    } else {
        LunaVoiceKeys(
            before = { LunaVoiceKey(mute, PANEL_DISC) },
            end = { LunaVoiceKey(endKey(onEnd), PANEL_DISC, lit = true) },
            after = { LunaVoiceKey(moment, PANEL_DISC) },
        )
    }
}

/** How much lower the panel's edge stands at the sides, and how far its light falls on the chat, of the voice screen's. */
private val PANEL_DROP = 20.dp
private const val PANEL_REACH = 0.35f
private val PANEL_DISC = 52.dp

/** How much of the words the panel keeps, far more than its two lines show. */
private const val HEAD_MOST = 400

@Composable
internal fun label(state: VoiceChatState): String = when {
    // A phone call has the audio: it isn't listening, whatever it was doing when that rang.
    voiceSign(state) == VoiceSign.Paused -> stringResource(Res.string.lc3_other_call)
    else -> talkLabel(state)?.let { stringResource(it) } ?: when (state.phase) {
        VoicePhase.Connecting -> stringResource(Res.string.voice_connecting)
        VoicePhase.Listening -> stringResource(
            if (state.muted) Res.string.voice_muted else if (state.hearing) Res.string.voice_hearing else Res.string.voice_listening,
        )
        VoicePhase.Transcribing -> stringResource(Res.string.voice_transcribing)
        VoicePhase.Thinking -> stringResource(Res.string.voice_thinking)
        VoicePhase.Speaking -> stringResource(Res.string.voice_speaking)
        VoicePhase.Off -> ""
    }
}

/** The chained chat has heard you: what's said so far can go now, without waiting for the pause. */
internal fun canSendNow(state: VoiceChatState) = !state.live && state.phase == VoicePhase.Listening && state.hearing

/** What to do now, while there are no words to show; [hintText] words it. */
internal enum class VoiceHint { Unmute, Connecting, Working, TalkOver, Skip, SendNow, JustTalk }

internal fun hint(state: VoiceChatState) = when {
    state.muted -> VoiceHint.Unmute
    state.phase == VoicePhase.Connecting -> VoiceHint.Connecting
    state.phase == VoicePhase.Thinking -> VoiceHint.Working
    (state.live || state.bargeIn) && state.phase == VoicePhase.Speaking -> VoiceHint.TalkOver
    state.phase == VoicePhase.Speaking -> VoiceHint.Skip
    canSendNow(state) -> VoiceHint.SendNow
    else -> VoiceHint.JustTalk
}

/** [hint] in words. Empty while a phone call has the audio: nobody hears you then, and there's nothing to do but wait for its end. */
@Composable
internal fun hintText(state: VoiceChatState): String {
    if (voiceSign(state) == VoiceSign.Paused) return ""
    return stringResource(
        // A system call muted (by Android, or here) says so first; then push to talk's own hint.
        muteStatus(state) ?: talkHint(state) ?: when (hint(state)) {
            VoiceHint.Unmute -> Res.string.voice_hint_unmute
            VoiceHint.Connecting -> Res.string.voice_hint_connecting
            VoiceHint.Working -> Res.string.voice_hint_working
            VoiceHint.TalkOver -> Res.string.voice_hint_talk_over
            VoiceHint.Skip -> Res.string.voice_hint_skip
            VoiceHint.SendNow -> Res.string.voice_hint_send_now
            VoiceHint.JustTalk -> Res.string.moon_voice_just_talk
        },
    )
}
