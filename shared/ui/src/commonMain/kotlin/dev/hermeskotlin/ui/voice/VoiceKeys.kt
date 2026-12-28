package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.MicOff
import dev.hermeskotlin.designsystem.icons.Repeat1
import dev.hermeskotlin.designsystem.icons.SkipForward
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/*
 * The three keys at the foot of a voice: on the voice screen, on its folded panel and in a call. End is the one in the
 * middle, but where talking is a press: there the middle is the key to press, and End stands before it. What is beside them
 * depends on the moment, and a place with nothing to offer stays empty, so no key ever moves from under a finger.
 */

/**
 * One of them: its glyph and [name], what a screen reader says for it ([description]) and what it does. [toggled] makes it
 * a switch.
 */
@Immutable
internal class FootKey(
    val icon: ImageVector,
    val name: String,
    val description: String = name,
    val toggled: Boolean? = null,
    val onClick: () -> Unit,
)

/** The three places, [end] in the middle one. */
@Composable
internal fun LunaVoiceKeys(
    before: @Composable () -> Unit,
    end: @Composable () -> Unit,
    after: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.widthIn(max = 440.dp).fillMaxWidth(), verticalAlignment = Alignment.Top) {
        for (place in listOf(before, end, after)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { place() }
        }
    }
}

/**
 * The keys where talking is a press (push to talk, Talk). The one in the middle, under the thumb, is the one to press: the
 * full moon while the chat waits for it, a plain glyph while a press only cuts in or skips, a new moon while there is
 * nothing to press. End stands beside it, so that the brightest key never hangs up. [last] has the third place while the
 * moment offers nothing for it. With [ground], all of what the keys stand on is the talk key and says so to a screen
 * reader; the one drawn here is then only its look.
 */
@Composable
internal fun LunaVoicePressKeys(
    state: VoiceChatState,
    mute: FootKey?,
    moment: FootKey?,
    disc: Dp,
    onEnd: () -> Unit,
    onPress: () -> Unit,
    last: FootKey? = null,
    ground: Boolean = false,
) {
    val talk = talkButton(state)
    val key = talk?.let { FootKey(it.icon, stringResource(it.label), onClick = onPress) } ?: mute ?: moment
    LunaVoiceKeys(
        before = { LunaVoiceKey(endKey(onEnd), disc) },
        end = {
            when {
                key == null -> PhaseMark(0f, size = disc)
                ground && talk != null -> Box(Modifier.focusProperties { canFocus = false }.clearAndSetSemantics {}) { LunaVoiceKey(key, disc, lit = talkAwaited(state)) }
                else -> LunaVoiceKey(key, disc, lit = state.muted || talk != null && talkAwaited(state))
            }
        },
        after = { LunaVoiceKey(moment.takeIf { it !== key } ?: last, disc) },
    )
}

/** [key] as it's drawn, or nothing. */
@Composable
internal fun LunaVoiceKey(key: FootKey?, disc: Dp, lit: Boolean = false) {
    if (key != null) LunaVoiceKey(key.icon, key.name, key.onClick, lit = lit, disc = disc, description = key.description, toggled = key.toggled)
}

/** Hangs up. */
@Composable
internal fun endKey(onEnd: () -> Unit): FootKey =
    FootKey(Glyphs.X, stringResource(Res.string.voice_end), stringResource(Res.string.voice_end_chat), onClick = onEnd)

/**
 * The microphone's key: Mute, or Unmute while it's shut, with the glyph of what a press does. Null while there's nothing
 * to mute ([can]): before the chat is through, and in push to talk and Talk, where the microphone only opens for a press.
 */
@Composable
internal fun muteKey(state: VoiceChatState, onMute: () -> Unit, can: Boolean = canMuteVoice(state)): FootKey? {
    if (!can) return null
    return FootKey(
        if (state.muted) Glyphs.Mic else Glyphs.MicOff,
        stringResource(if (state.muted) Res.string.voice_unmute else Res.string.voice_mute),
        muteControlLabel(state),
        toggled = state.muted,
        onClick = onMute,
    )
}

/** What the moment offers: to skip the reply being read, to send what has been heard now, or to hear the last line again. */
@Composable
internal fun momentKey(state: VoiceChatState, onSkip: () -> Unit, onSendNow: () -> Unit, onRepeat: () -> Unit): FootKey? = when {
    !state.live && state.phase == VoicePhase.Speaking ->
        FootKey(Glyphs.SkipForward, stringResource(Res.string.luna_voice_skip), stringResource(Res.string.voice_skip_reply), onClick = onSkip)
    // In push to talk and Talk the talk key itself is Send by then.
    canSendNow(state) && talkButton(state) != TalkButton.Send ->
        FootKey(Glyphs.ArrowUp, stringResource(Res.string.voice_send_now), onClick = onSendNow)
    canRepeatNow(state) -> FootKey(Glyphs.Repeat1, stringResource(Res.string.port2_vo_repeat), onClick = onRepeat)
    else -> null
}

/** The chat waits for a press on its talk key: to start talking, or to send. A press at another time only cuts in. */
internal fun talkAwaited(state: VoiceChatState): Boolean = state.waitingToTalk || talkButton(state) == TalkButton.Send
