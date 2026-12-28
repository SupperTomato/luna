package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.SpeechOutputSource
import dev.hermeskotlin.core.voice.VoiceOutput3Services
import dev.hermeskotlin.core.voice.engines.KOKORO4_ON_PHONE
import dev.hermeskotlin.core.voice.engines.KokoroPack
import dev.hermeskotlin.core.voice.engines.KokoroState
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/*
 * The voice screen's Kokoro line (round 4, kokoro4): with This phone picked and Kokoro not on the phone yet, one line
 * says the phone's own voice reads meanwhile, with the same one-tap download as Settings › Voice (its size in the
 * line), then its progress and Stop. Nothing in a live call (GPT-Live speaks there), once Kokoro is here, or where
 * there's no Kokoro (the desktop, foss, tests).
 */

/** The line, from the app's settings and Kokoro; nothing where either is missing. */
@Composable
internal fun Kokoro4VoiceHint(live: Boolean, compact: Boolean = false) {
    if (live) return
    val kokoro = remember { runCatching { VoiceOutput3Services.kokoro() }.getOrNull() } ?: return
    val store = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<SettingsStore>() }.getOrNull() } ?: return
    val settings by store.settings.collectAsState()
    if (settings?.speechOutputSource != SpeechOutputSource.OnPhone) return
    val state by kokoro.state.collectAsState()
    if (state == KokoroState.Installed || remember(kokoro) { kokoro.unsupported() } != null) return
    Kokoro4VoiceHintView(state, compact, onDownload = kokoro::download, onStop = kokoro::cancel)
}

/**
 * The line as drawn for [state] (anything but installed): what reads meanwhile, and Download, Stop or Try again; under it a
 * thin line that fills while Kokoro comes. An aside to the conversation, so its key is never the lit one. It stands in a
 * column a pane's inset in from the page, as the voice screen's asides do, and its words on the page's margin.
 */
@Composable
internal fun Kokoro4VoiceHintView(state: KokoroState, compact: Boolean = false, onDownload: () -> Unit = {}, onStop: () -> Unit = {}) {
    val size = formatBytes(KokoroPack.totalBytes)
    val downloading = state as? KokoroState.Downloading
    val failed = state is KokoroState.Failed
    val line = when {
        downloading != null -> stringResource(Res.string.kokoro4_hint_downloading, formatBytes(downloading.done), formatBytes(downloading.total))
        failed -> stringResource(Res.string.kokoro4_hint_failed)
        else -> stringResource(if (compact) Res.string.moon_voice_kokoro_short else Res.string.kokoro4_hint, size)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter - PageCardSide), verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 4.dp)) {
        LunaVoiceNotice(
            if (failed) Glyphs.TriangleAlert else Glyphs.Download,
            line,
            Modifier.fillMaxWidth(),
            tint = Theme[colors][if (failed) eclipse else textSecondary],
            maxLines = if (compact) 1 else 3,
        ) {
            Button(
                stringResource(if (downloading != null) Res.string.speng_model_stop else if (failed) Res.string.kokoro4_hint_retry else Res.string.speng_model_download),
                onClick = if (downloading != null) onStop else onDownload,
                modifier = Modifier.lunaThumbHeight(),
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Small,
            )
        }
        if (downloading != null) LunaVoiceProgress(if (downloading.total <= 0) 0f else downloading.done.toFloat() / downloading.total)
    }
}

/**
 * What a reply's failed speech says on the voice screen: with This phone picked, that nothing on the phone could read
 * it, so it stays text, and what to do; anything else as it came.
 */
internal suspend fun kokoro4Why(message: String?): String? {
    if (message != KOKORO4_ON_PHONE) return message
    return try {
        getString(Res.string.kokoro4_nothing_speaks)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        // No resources (a host test): the plain English line.
        KOKORO4_NOTHING_SPEAKS
    }
}

/** [kokoro4Why]'s line where the app's strings can't be read. */
internal const val KOKORO4_NOTHING_SPEAKS =
    "Nothing on this phone could read this reply aloud, so it stays as text. Download Kokoro in Settings › Voice, or add a voice for its language in Android’s text-to-speech settings."
