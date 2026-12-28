package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.SpeechOutputSource
import dev.hermeskotlin.core.voice.VoiceOutput3Services
import dev.hermeskotlin.core.voice.engines.KokoroPack
import dev.hermeskotlin.core.voice.engines.KokoroState
import dev.hermeskotlin.core.voice.engines.SpeechModelProblem
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/*
 * Settings › Voice › Voice replies with (kokoro4): the voices as a list, each with a line that says where it runs and
 * what it costs, and right under This phone where Kokoro stands, with its download while it isn't here. Kokoro on this
 * phone is what Android's full build voices replies with (Kokoro4PhoneVoice.kt).
 */

/** One choice under Voice replies with: the source, its name, and where it runs and what it costs in a line. */
internal data class Kokoro4VoiceOption(val source: SpeechOutputSource, val label: String, val caption: String)

/** The choices offered, in the order shown: This phone first where Kokoro can be had, since it's the default there. */
@Composable
internal fun kokoro4VoiceOptions(sources: List<SpeechOutputSource>): List<Kokoro4VoiceOption> {
    val ordered = sources.sortedBy { if (it == SpeechOutputSource.OnPhone) -1 else it.ordinal }
    return ordered.map { source ->
        val (label, caption) = when (source) {
            SpeechOutputSource.OnPhone -> Res.string.kokoro4_label_phone to Res.string.moon_device_engine_kokoro
            SpeechOutputSource.Hermes -> Res.string.kokoro4_label_hermes to Res.string.moon_device_engine_hermes
            SpeechOutputSource.Wyoming -> Res.string.kokoro4_label_wyoming to Res.string.moon_device_engine_piper
            SpeechOutputSource.SpeechServer -> Res.string.kokoro4_label_server to Res.string.moon_device_engine_server
        }
        Kokoro4VoiceOption(source, stringResource(label), stringResource(caption))
    }
}

/** The list of voices. The picked one keeps its longer text, [detail], behind More. */
@Composable
internal fun Kokoro4VoiceChoice(
    title: String,
    detail: String?,
    /** What uses the voice, under the title. */
    caption: String? = null,
    options: List<Kokoro4VoiceOption>,
    selected: SpeechOutputSource,
    onSelect: (SpeechOutputSource) -> Unit,
    /** Drawn right under the picked voice's row (This phone: where Kokoro stands). */
    under: @Composable (SpeechOutputSource) -> Unit = {},
) {
    val by = options.associateBy { it.source }
    DevicePicks(
        title = title,
        options = options.map { it.source },
        picked = selected,
        name = { by.getValue(it).label },
        about = { by.getValue(it).caption },
        short = caption,
        more = { source -> if (source == selected) detail else null },
        under = under,
        onPick = onSelect,
    )
}

/** Kokoro can be had on this device (Android's `full` flavour): Settings offers This phone as the voice of replies. */
internal fun engines4PhoneVoiceOffered(): Boolean = !dev.hermeskotlin.ui.isDesktop && runCatching { VoiceOutput3Services.kokoro() }.getOrNull() != null

/** Where Kokoro is, as the line under This phone says it. */
internal sealed interface Kokoro4Pack {
    data object Ready : Kokoro4Pack
    data object Missing : Kokoro4Pack
    data class Downloading(val done: Long, val total: Long) : Kokoro4Pack
    data class Failed(val problem: SpeechModelProblem) : Kokoro4Pack
    data object Unsupported : Kokoro4Pack
}

/** [state] of a Kokoro that can ([unsupported] false) or can't run here. */
internal fun kokoro4Pack(state: KokoroState, unsupported: Boolean): Kokoro4Pack = when {
    unsupported -> Kokoro4Pack.Unsupported
    else -> when (state) {
        KokoroState.Installed -> Kokoro4Pack.Ready
        KokoroState.NotInstalled -> Kokoro4Pack.Missing
        is KokoroState.Downloading -> Kokoro4Pack.Downloading(state.done, state.total)
        is KokoroState.Failed -> Kokoro4Pack.Failed(state.problem)
    }
}

/** Under This phone: whether Kokoro is here, its download while it isn't. Nothing where there's no Kokoro (tests). */
@Composable
internal fun Engines4PhoneVoiceRow() {
    val kokoro = remember { runCatching { VoiceOutput3Services.kokoro() }.getOrNull() } ?: return
    val state by kokoro.state.collectAsState()
    val unsupported = remember(kokoro) { kokoro.unsupported() != null }
    val metered = remember(state) { runCatching { kokoro.metered() }.getOrDefault(false) }
    Engines4PhoneVoiceView(kokoro4Pack(state, unsupported), metered = metered, onDownload = kokoro::download, onStop = kokoro::cancel)
}

/**
 * Where Kokoro stands, as drawn: what its state means for replies in a sentence, and the one key it needs, the page's lit
 * one while Kokoro is missing, with its size on it; Stop while it comes.
 */
@Composable
internal fun Engines4PhoneVoiceView(pack: Kokoro4Pack, metered: Boolean = false, onDownload: () -> Unit = {}, onStop: () -> Unit = {}) {
    val onMobileData = if (metered) " " + stringResource(Res.string.speng_download_metered) else ""
    val (status, words) = when (pack) {
        Kokoro4Pack.Ready -> Status.Ok to stringResource(Res.string.moon_device_kokoro_ready)
        Kokoro4Pack.Missing -> Status.Neutral to stringResource(Res.string.moon_device_kokoro_missing) + onMobileData
        is Kokoro4Pack.Downloading -> Status.Working to
            stringResource(Res.string.kokoro4_downloading_title) + " " + stringResource(Res.string.kokoro4_downloading_detail, formatBytes(pack.done), formatBytes(pack.total))
        is Kokoro4Pack.Failed -> Status.Warning to
            stringResource(kokoro4FailureText(pack.problem)) + " " + stringResource(Res.string.kokoro4_meanwhile) + onMobileData
        Kokoro4Pack.Unsupported -> Status.Warning to stringResource(Res.string.moon_device_kokoro_never)
    }
    // Close under the picked row it belongs to; the next voice stands farther off.
    Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, top = 4.dp, bottom = 14.dp)) {
        Beside(
            start = { StatusDot(status, words) },
            end = {
                when (pack) {
                    Kokoro4Pack.Missing, is Kokoro4Pack.Failed ->
                        DeviceLineKey(stringResource(Res.string.moon_device_pack_get, formatBytes(KokoroPack.totalBytes)), onDownload, lead = true)
                    is Kokoro4Pack.Downloading -> DeviceLineKey(stringResource(Res.string.speng_model_stop), onStop)
                    Kokoro4Pack.Ready, Kokoro4Pack.Unsupported -> Unit
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (pack is Kokoro4Pack.Downloading) Kokoro4Progress(pack.done, pack.total, Modifier.padding(top = 12.dp))
    }
}

/** How much of [total] is [done], as a fine line in the colour of what is under way. */
@Composable
internal fun Kokoro4Progress(done: Long, total: Long, modifier: Modifier = Modifier) {
    val fraction = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(2.dp).background(Theme[colors][stroke], CircleShape)) {
        if (fraction > 0f) Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Theme[colors][earthshine], CircleShape))
    }
}

/** What a failed download says. */
internal fun kokoro4FailureText(problem: SpeechModelProblem): StringResource = when (problem) {
    SpeechModelProblem.NoSpace -> Res.string.speng_model_failed_space
    SpeechModelProblem.Network -> Res.string.speng_model_failed_network
    SpeechModelProblem.Checksum -> Res.string.speng_model_failed_checksum
    SpeechModelProblem.Unsupported, SpeechModelProblem.Other -> Res.string.speng_model_failed_other
}
