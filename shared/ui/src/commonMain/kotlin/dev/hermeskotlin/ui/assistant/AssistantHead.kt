package dev.hermeskotlin.ui.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.MoonOrb
import dev.hermeskotlin.designsystem.components.MoonOrbState
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LassoSelect
import dev.hermeskotlin.designsystem.icons.Maximize2
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bots.DecodedBotAvatar
import dev.hermeskotlin.ui.chat.LocalReplySpeaker
import dev.hermeskotlin.ui.chat.LocalReplySpeakerPicture
import dev.hermeskotlin.ui.chat.StatusTone
import dev.hermeskotlin.ui.chat.chatStatus
import dev.hermeskotlin.ui.chat.currentAction
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.lunaVoiceLevel
import org.jetbrains.compose.resources.stringResource

/**
 * The panel's first line. Before anything is asked it is the question to the user, in the serif, or what a spoken command
 * has just done; from then on one quiet line that says what goes on or who answered, with a small moon that does the same.
 * [rim]: the moon stands large at the panel's foot, so none stands here. Open and Close are bare at the line's end;
 * [onOpenLuna] is null while Open stands under the answer instead, and [onCircle] is there while a question of Hermes's
 * has the place of the line that offers the screen.
 */
@Composable
internal fun AssistantHead(state: AssistantCardState, rim: Boolean, onCircle: (() -> Unit)?, onOpenLuna: (() -> Unit)?, onClose: () -> Unit) {
    val said = chatStatus(state.chat, state.connected, state.linkLabel, place = null)
    // The link down, a chat still opening, an answer waited for; "Hermes" alone is no news.
    val news = said.text.takeIf { state.phase == AssistantPhase.Ready && said.tone != StatusTone.Ok && it.isNotBlank() }
    val title = headTitle(state)
    Row(Modifier.fillMaxWidth().padding(start = SheetGutter, end = KeySide)) {
        if (title != null) {
            Column(Modifier.weight(1f).heightIn(min = MinTouchTarget).padding(end = 8.dp, bottom = 6.dp), verticalArrangement = Arrangement.Center) {
                Text(
                    title,
                    // What a command did is a sentence, and a step smaller than the question.
                    style = Theme[typography][if (title == state.instantNote) headingStyle else titleStyle].atMost(PanelSerifMost),
                    color = Theme[colors][textColor],
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (news != null) Text(news, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(top = 2.dp))
            }
        } else {
            val working = state.chat.running && !state.dictation.active && said.tone == StatusTone.Busy
            val words = when {
                state.dictation.recording -> stringResource(Res.string.luna_voice_assistant_listening)
                state.dictation.transcribing -> stringResource(Res.string.assistant_transcribing)
                working -> currentAction(state.chat)
                news != null -> news
                state.speaking -> stringResource(Res.string.moon_assist_reading)
                else -> LocalReplySpeaker.current?.name ?: "Hermes"
            }
            val more = when {
                // What is being said has nowhere to go: that can't wait until it is said.
                state.dictation.active && said.tone == StatusTone.Trouble -> news
                // How far a plan is or how many are at it; that Hermes works at all, the line above says better.
                working && said.text != stringResource(Res.string.chat_status_working) -> said.text
                else -> null
            }
            Row(
                Modifier.weight(1f).heightIn(min = MinTouchTarget).padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!rim) HeadMark(state, said.tone)
                Column {
                    Text(
                        words,
                        style = Theme[typography][eyebrow],
                        color = Theme[colors][textSecondary],
                        // Its steps change by the second: on one line they don't move what stands under them.
                        maxLines = if (working) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (more != null) Text(more, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                }
            }
        }
        onCircle?.let { IconButton(Glyphs.LassoSelect, stringResource(Res.string.assistant_circle_part), onClick = it) }
        onOpenLuna?.let { IconButton(Glyphs.Maximize2, stringResource(Res.string.assistant_open_in_app), onClick = it) }
        IconButton(Glyphs.X, stringResource(Res.string.assistant_close), onClick = onClose)
    }
}

/** What the panel's first line says in the serif; null once the microphone, a turn or a conversation has it. */
@Composable
private fun headTitle(state: AssistantCardState): String? = when {
    state.phase == AssistantPhase.SignedOut -> stringResource(Res.string.assistant_not_signed_in)
    state.dictation.active || state.chat.running || state.chat.inputRequests.isNotEmpty() -> null
    state.instantNote != null -> state.instantNote
    state.targetUnavailable || state.chat.hasConversation -> null
    else -> stringResource(Res.string.moon_assist_ask)
}

/**
 * The moon before a quiet first line, doing what the line says: at work, listening, reading aloud; copper where Hermes
 * waits for the user and dark while the link is down. At rest it is the face of the bot that answers.
 */
@Composable
private fun HeadMark(state: AssistantCardState, tone: StatusTone) {
    val speaker = LocalReplySpeaker.current
    val moon = assistantMoonState(state)
    Box(Modifier.size(HeadMoon), contentAlignment = Alignment.Center) {
        when {
            state.dictation.active -> MoonOrb(HeadMoon, moon)
            tone == StatusTone.Waiting -> PhaseMark(1f, size = 14.dp, tone = PhaseTone.NeedsYou)
            tone == StatusTone.Trouble -> PhaseMark(0f, size = 14.dp, tone = PhaseTone.Quiet)
            moon == MoonOrbState.Idle && speaker != null -> DecodedBotAvatar(speaker.face, LocalReplySpeakerPicture.current, size = HeadMoon)
            else -> MoonOrb(HeadMoon, moon)
        }
    }
}

/** The first line's moon: listening with the microphone, glowing while the answer is read, circled while Hermes works. */
internal fun assistantMoonState(state: AssistantCardState): MoonOrbState = when {
    state.dictation.recording -> MoonOrbState.Listening(lunaVoiceLevel(state.dictation.level))
    state.speaking -> MoonOrbState.Speaking(0.6f)
    state.dictation.transcribing || state.chat.running || state.phase == AssistantPhase.Loading -> MoonOrbState.Thinking
    else -> MoonOrbState.Idle
}

/** An icon button's glyph, not its touch target, ends on the panel's margin. */
internal val KeySide = SheetGutter - 14.dp

/** The panel's serif, large already, grows no further than its longest words fit beside the keys on a narrow phone. */
internal val PanelSerifMost = 34.dp

private val HeadMoon = 20.dp
