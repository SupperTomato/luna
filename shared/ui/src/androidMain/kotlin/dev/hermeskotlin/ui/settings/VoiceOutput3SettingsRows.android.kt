package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.voice.AndroidDeviceSpeechSetup
import dev.hermeskotlin.core.voice.DeviceVoiceInfo
import dev.hermeskotlin.core.voice.DeviceVoiceList
import dev.hermeskotlin.core.voice.PhrasedDeviceSpeech
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Languages
import dev.hermeskotlin.designsystem.icons.Play
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.voiceOutput3SampleText
import dev.hermeskotlin.wearlink.SpokenLanguageMode
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

@Composable
internal actual fun ColumnScope.VoiceOutput3PlatformRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, gateway: GatewayUrl?) {
    // Settings' screen tests and previews run without Koin: no phone voice, no rows that need one.
    val player = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<SpeechPlayer>() }.getOrNull() }
    ReplyLanguageRows(settings, onUpdate, player)
    // Kokoro's offline voices, where the app has them (KokoroSettingsRows.android.kt).
    remember { dev.hermeskotlin.core.voice.VoiceOutput3Services.kokoro() }?.let { KokoroRows(settings, onUpdate, it, player) }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.vo3_cushion_title),
        short = stringResource(Res.string.moon_device_cushion_short),
        full = stringResource(Res.string.vo3_cushion_detail),
        checked = settings.voiceOutput3Phone.streamCushion,
        onCheckedChange = { on -> onUpdate { s -> s.withVoiceOutput3Phone { it.copy(streamCushion = on) } } },
    )
}

/** How a reply's language picks the phone's voice, whether that voice also stands in for Hermes's, and the voice for each language. */
@Composable
private fun ReplyLanguageRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, player: SpeechPlayer?) {
    val names = mapOf(
        SpokenLanguageMode.Off to stringResource(Res.string.vo3_lang_off),
        SpokenLanguageMode.Reply to stringResource(Res.string.vo3_lang_reply),
        SpokenLanguageMode.Sentence to stringResource(Res.string.vo3_lang_sentence),
    )
    Divider()
    DeviceChoice(
        title = stringResource(Res.string.vo3_lang_title),
        detail = stringResource(Res.string.moon_device_lang_short),
        options = SpokenLanguageMode.entries,
        picked = settings.voiceOutput3.languageMode,
        name = { names.getValue(it) },
        icon = Glyphs.Languages,
        full = stringResource(Res.string.vo3_lang_detail),
    ) { mode -> onUpdate { s -> s.withVoiceOutput3 { it.copy(languageMode = mode) } } }
    if (settings.voiceOutput3.languageMode == SpokenLanguageMode.Off) return
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.vo3_fallback_title),
        short = stringResource(Res.string.moon_device_fallback_short),
        full = stringResource(Res.string.vo3_fallback_detail),
        checked = settings.voiceOutput3.gatewayLanguageFallback,
        onCheckedChange = { on -> onUpdate { s -> s.withVoiceOutput3 { it.copy(gatewayLanguageFallback = on) } } },
    )
    val list = player as? DeviceVoiceList ?: return
    LanguageVoiceRows(settings, onUpdate, list, (player as? PhrasedDeviceSpeech)?.spokenLanguages().orEmpty())
}

/** One row per language the phone uses (and English and Chinese), each with the voice that reads it. */
@Composable
private fun LanguageVoiceRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, list: DeviceVoiceList, phoneLanguages: List<String>) {
    Divider()
    DevicePart(
        stringResource(Res.string.vo3_lang_voices),
        stringResource(Res.string.moon_device_lang_voices_short),
        stringResource(Res.string.vo3_lang_voices_detail),
    )
    // The search finds them by the name over them.
    if (LocalLunaSettingsRecorder.current != null) return
    val engine = settings.deviceSpeechEngine.takeIf { it.isNotBlank() }
    val chosen = settings.voiceOutput3Phone.languageVoices
    for (language in (phoneLanguages + "en" + "zh" + chosen.keys).distinct()) {
        LanguageVoiceRow(
            language = language,
            picked = chosen[language],
            list = list,
            engine = engine,
            onPick = { name ->
                onUpdate { s -> s.withVoiceOutput3Phone { p -> p.copy(languageVoices = if (name == null) p.languageVoices - language else p.languageVoices + (language to name)) } }
            },
        )
    }
}

/** A language and the voice that reads it. A tap opens the installed ones, each with a key to hear it. */
@Composable
private fun LanguageVoiceRow(language: String, picked: String?, list: DeviceVoiceList, engine: String?, onPick: (String?) -> Unit) {
    val name = remember(language) { Locale.forLanguageTag(language).let { it.getDisplayLanguage(it).replaceFirstChar { c -> c.titlecase(it) } }.ifBlank { language } }
    var open by remember { mutableStateOf(false) }
    LunaValueRow(name, null, picked ?: stringResource(Res.string.vo3_voice_auto), onClick = { open = true })
    BottomSheet(visible = open, onDismiss = { open = false }) {
        // Asked for only while the list is open: it starts the phone's speech engine.
        val installed by produceState<List<DeviceVoiceInfo>?>(null, language, engine) {
            value = runCatching { list.voices(engine) }.getOrDefault(emptyList()).filter { it.language == language }
        }
        val voices = installed
        SheetHeader(name)
        when {
            voices == null -> LunaSheetSkeleton(rows = 4, modifier = Modifier.padding(bottom = 20.dp))
            voices.isEmpty() -> NoVoices(engine)
            else -> {
                val scope = rememberCoroutineScope()
                var hearing by remember { mutableStateOf<Job?>(null) }
                // The rows' own inset and this one bring their words to the sheet's margin.
                val place = Modifier.padding(horizontal = SheetGutter - LunaRowInset)
                FadingColumn(Modifier.weight(1f, fill = false).selectableGroup(), contentPadding = PaddingValues(bottom = 20.dp)) {
                    item { DevicePick(stringResource(Res.string.vo3_voice_auto), null, voices.none { it.name == picked }, onPick = { onPick(null) }, modifier = place) }
                    items(voices) { voice ->
                        DevicePick(
                            voice.name,
                            if (voice.network) stringResource(Res.string.moon_device_voice_online) else null,
                            picked = picked == voice.name,
                            onPick = { onPick(voice.name) },
                            modifier = place,
                            beside = {
                                IconButton(Glyphs.Play, contentDescription = stringResource(Res.string.vo3_voice_preview, voice.name), onClick = {
                                    hearing?.cancel()
                                    hearing = scope.launch { runCatching { list.preview(voiceOutput3SampleText(language), voice.name, engine) } }
                                })
                            },
                        )
                    }
                }
            }
        }
    }
}

/** The phone has no voice for the language: what that means for a reply in it, and the way to install one. */
@Composable
private fun NoVoices(engine: String?) {
    val context = LocalContext.current
    LunaSheetEmpty(Glyphs.AudioLines, stringResource(Res.string.vo3_voice_none), stringResource(Res.string.vo3_lang_voices_detail)) {
        Button(
            stringResource(Res.string.port2_vo_tts_install),
            onClick = { AndroidDeviceSpeechSetup(context.applicationContext).installVoiceData(engine) },
            variant = ButtonVariant.Secondary,
        )
    }
}
