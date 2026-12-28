package dev.hermeskotlin.ui.voice

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.voice.VoiceDraftStore
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.Pause
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.rememberChangingConfigurations
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

/**
 * The voice message being recorded in parts, over the composer: how long it is, Record more or Pause, play it back,
 * Discard, and Write it down, which sends its words as one message. Shows while [draft]'s panel is open.
 */
@Composable
internal fun VoiceDraftPanel(draft: VoiceDraftController?, onWriteDown: () -> Unit, modifier: Modifier = Modifier) {
    draft ?: return
    val state = draft.state.collectAsState().value
    // Leaving the app stops the microphone and keeps what was said; a turn of the phone isn't leaving.
    val changingConfigurations = rememberChangingConfigurations()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (!changingConfigurations()) draft.pause() }
    AnimatedVisibility(state.open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        VoiceDraftView(state, draft, onWriteDown, modifier)
    }
}

/**
 * One line, what goes on and how long the message is, over a thin one: your voice while it records, and after that how much
 * of the room for a message it has taken. Under them the keys, one of them lit: what is most likely to come next.
 */
@Composable
private fun VoiceDraftView(state: VoiceDraftState, draft: VoiceDraftController, onWriteDown: () -> Unit, modifier: Modifier) {
    val (lit, tone) = voiceMark(draftSign(state))
    val millis = state.millis + recordedNow(state.recording)
    Column(modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        LunaComposerLine(
            Modifier.semantics(mergeDescendants = true) {},
            mark = { PhaseMark(lit, size = 14.dp, tone = tone) },
            keys = {
                if (millis > 0 || state.recording) {
                    Text(
                        clock(millis), style = Theme[typography][section].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textColor], maxLines = 1,
                        modifier = Modifier.padding(start = 12.dp, end = COMPOSER_END),
                    )
                }
            },
        ) {
            Text(
                when {
                    state.writing -> stringResource(Res.string.listen_draft_writing)
                    state.recording -> stringResource(Res.string.moon_voice_draft_recording)
                    state.playing -> stringResource(Res.string.moon_voice_draft_playing)
                    state.hasAudio -> pluralStringResource(Res.plurals.moon_voice_draft_parts, state.parts, state.parts)
                    else -> stringResource(Res.string.listen_draft_title)
                },
                style = lunaComposerWords,
                color = Theme[colors][textColor],
            )
        }
        if (state.recording || state.hasAudio) {
            Box(Modifier.fillMaxWidth().padding(start = MinTouchTarget + COMPOSER_WORDS, end = COMPOSER_END).height(24.dp), contentAlignment = Alignment.Center) {
                if (state.recording) {
                    val level by animateFloatAsState(lunaVoiceLevel(state.level), label = "level")
                    LunaVoiceMeter(VoiceMeter.Wave, level, time = 0f, Modifier.fillMaxSize())
                } else {
                    LunaVoiceProgress(millis.toFloat() / VoiceDraftStore.MAX_MILLIS)
                }
            }
        }
        state.error?.let { error ->
            LunaComposerLine(mark = { UnstyledIcon(Glyphs.TriangleAlert, contentDescription = null, tint = Theme[colors][danger], modifier = Modifier.size(18.dp)) }) {
                Text(briefError(error), style = Theme[typography][bodySmall], color = Theme[colors][textColor], modifier = Modifier.padding(end = COMPOSER_END))
            }
        }
        Beside(
            start = { VoiceDraftKeys(state, draft) },
            end = {
                Button(
                    stringResource(
                        when {
                            state.hasAudio -> Res.string.listen_draft_done
                            state.recording -> Res.string.listen_draft_pause
                            else -> Res.string.listen_draft_record
                        },
                    ),
                    onClick = {
                        when {
                            state.hasAudio -> onWriteDown()
                            state.recording -> draft.pause()
                            else -> draft.record()
                        }
                    },
                    modifier = Modifier.lunaThumbHeight(),
                    size = ButtonSize.Small,
                    leadingIcon = if (state.hasAudio) null else if (state.recording) Glyphs.Pause else Glyphs.Mic,
                    loading = state.writing,
                )
            },
            modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            gap = 8.dp,
            onBaseline = false,
        )
    }
}

/** What else can be done with the message, as bare keys: go on or pause, hear it, throw it away. */
@Composable
private fun VoiceDraftKeys(state: VoiceDraftState, draft: VoiceDraftController) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (state.hasAudio) {
            if (state.recording) {
                IconButton(Glyphs.Pause, stringResource(Res.string.listen_draft_pause), onClick = draft::pause, tint = Theme[colors][accentText])
            } else {
                IconButton(Glyphs.Mic, stringResource(Res.string.listen_draft_continue), onClick = draft::record, enabled = !state.writing)
            }
            IconButton(
                if (state.playing) Glyphs.Square else Glyphs.Play,
                stringResource(if (state.playing) Res.string.listen_draft_stop else Res.string.listen_draft_play),
                onClick = draft::play,
                enabled = !state.recording && !state.writing,
            )
        }
        IconButton(
            if (state.hasAudio) Glyphs.Trash2 else Glyphs.X,
            stringResource(Res.string.listen_draft_discard),
            onClick = { if (state.hasAudio) draft.discard() else draft.close() },
            enabled = !state.writing,
        )
    }
}

/** How long the part being recorded is by now: the message counts it only once it has ended, and a time that stands still would say that nothing is heard. */
@Composable
private fun recordedNow(recording: Boolean): Long {
    var millis by remember(recording) { mutableLongStateOf(0L) }
    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        val from = TimeSource.Monotonic.markNow()
        while (true) {
            // Whole seconds, so that it is drawn anew only when it reads differently.
            millis = from.elapsedNow().inWholeSeconds * 1_000
            delay(250)
        }
    }
    return millis
}

/**
 * A line over the composer's field, on the composer's own columns: its [mark] stands where the + does, its [words] where one
 * writes, and what can be done with it at the end ([keys]).
 */
@Composable
internal fun LunaComposerLine(modifier: Modifier = Modifier, mark: @Composable () -> Unit, keys: @Composable RowScope.() -> Unit = {}, words: @Composable ColumnScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = MinTouchTarget), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(MinTouchTarget), contentAlignment = Alignment.Center) { mark() }
        Column(Modifier.weight(1f).padding(start = COMPOSER_WORDS, top = 6.dp, bottom = 6.dp), content = words)
        keys()
    }
}

/** The words such a line leads with. */
internal val lunaComposerWords: TextStyle
    @Composable get() = Theme[typography][label].copy(fontSize = 15.sp, lineHeight = 20.sp)

/** From the +'s target to the words one writes, and from the composer's side to what ends a line. */
internal val COMPOSER_WORDS = 6.dp
internal val COMPOSER_END = 12.dp

/** The sign of a voice message in parts: being written down, recorded, played back, held with parts in it, or empty. */
internal fun draftSign(state: VoiceDraftState): VoiceSign = when {
    state.writing -> VoiceSign.Working
    state.recording -> VoiceSign.Listening
    state.playing -> VoiceSign.Speaking
    state.hasAudio -> VoiceSign.Paused
    else -> VoiceSign.Ready
}

/** "1:05": minutes and seconds. */
internal fun clock(millis: Long): String {
    val seconds = millis / 1_000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
