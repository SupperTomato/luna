package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The voice screen's note (voice4): Whisper heard only noise, so nothing was sent, or the earphones' microphone sent
 * only silence and the phone's took over. It stands between the words and the Moon's edge until the next words are heard;
 * the chat's banner says the same when the voice chat is folded. Nothing while there's none.
 */
@Composable
internal fun Voice4VoiceNote(note: String?, modifier: Modifier = Modifier, compact: Boolean = false) {
    if (note.isNullOrBlank()) return
    val micSwitch = note == stringResource(Res.string.port4_voice4_phone_mic) || note == VOICE4_PHONE_MIC_FALLBACK
    LunaVoiceNotice(
        if (micSwitch) Glyphs.Mic else Glyphs.AudioLines,
        note,
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        // On the cover screen it takes one line and no more room, so the captions keep theirs.
        maxLines = if (compact) 1 else 2,
    )
}
