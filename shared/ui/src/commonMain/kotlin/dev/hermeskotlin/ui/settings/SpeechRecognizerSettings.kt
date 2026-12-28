package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.voice.dictationLanguageFor
import dev.hermeskotlin.core.voice.engines.ON_DEVICE_RECOGNIZER
import dev.hermeskotlin.core.voice.engines.OnDeviceLanguageStatus
import dev.hermeskotlin.core.voice.engines.SpeechRecognizerServices

/**
 * Settings › Voice, Android: which of the phone's speech recognizers (Google's, Samsung's, Android's on-device one)
 * dictation uses, whether it's asked to keep the audio on the phone, and the dictation language's offline pack.
 */
@Composable
internal fun SpeechRecognizerRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, recognizers: SpeechRecognizerServices) {
    val options = remember(recognizers) { runCatching { recognizers.options() }.getOrDefault(emptyList()) }
    if (options.isEmpty()) return
    val defaultLabel = stringResource(Res.string.speng_recognizer_default)
    val onDeviceLabel = stringResource(Res.string.speng_recognizer_on_device)
    fun label(id: String) = when (id) {
        "" -> defaultLabel
        ON_DEVICE_RECOGNIZER -> onDeviceLabel
        else -> options.firstOrNull { it.id == id }?.label ?: defaultLabel
    }
    DeviceChoice(
        title = stringResource(Res.string.speng_recognizer_title),
        detail = stringResource(Res.string.moon_device_recognizer_short),
        options = listOf("") + options.map { it.id },
        picked = settings.speechRecognizerService.takeIf { id -> options.any { it.id == id } }.orEmpty(),
        name = { label(it) },
        icon = Glyphs.Mic,
        full = stringResource(Res.string.speng_recognizer_detail),
    ) { id -> onUpdate { it.copy(speechRecognizerService = id) } }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.speng_offline_title),
        short = stringResource(Res.string.moon_device_offline_short),
        full = stringResource(Res.string.speng_offline_detail),
        checked = settings.speechRecognizerOffline,
        onCheckedChange = { on -> onUpdate { it.copy(speechRecognizerOffline = on) } },
    )
    Divider()
    SpeechLanguagePackRow(settings, recognizers)
}

/** The dictation language's offline pack: where it stands in a sentence, with its download while Android offers one. */
@Composable
private fun SpeechLanguagePackRow(settings: AppSettings, recognizers: SpeechRecognizerServices) {
    val language = dictationLanguageFor(settings.dictationLanguage)
    val name = language?.endonym ?: stringResource(Res.string.settings_language_system)
    var status by remember { mutableStateOf<OnDeviceLanguageStatus?>(null) }
    var asked by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf(0) }
    LaunchedEffect(language?.tag, check) {
        status = runCatching { recognizers.languageStatus(language?.tag) }.getOrDefault(OnDeviceLanguageStatus.Unknown)
    }
    val title = stringResource(Res.string.speng_pack_title)
    val (moon, words) = when (status) {
        null -> Status.Working to stringResource(Res.string.common_checking)
        OnDeviceLanguageStatus.Installed -> Status.Ok to stringResource(Res.string.speng_pack_installed, name)
        OnDeviceLanguageStatus.Downloadable -> Status.Neutral to stringResource(Res.string.speng_pack_downloadable, name)
        OnDeviceLanguageStatus.Downloading -> Status.Working to stringResource(Res.string.speng_pack_downloading, name)
        OnDeviceLanguageStatus.Unsupported -> Status.Neutral to stringResource(Res.string.speng_pack_unsupported, name)
        OnDeviceLanguageStatus.Unknown -> Status.Neutral to stringResource(Res.string.speng_pack_unknown)
    }
    val offered = status == OnDeviceLanguageStatus.Downloadable || status == OnDeviceLanguageStatus.Downloading
    // The search knows it by what its key does, too.
    if (!settingRowShown(title, words, stringResource(Res.string.speng_pack_download))) return
    Column(Modifier.fillMaxWidth().lunaSettingTarget(title).padding(horizontal = LunaRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        LunaRowTitle(title, Theme[colors][text])
        Beside(
            start = { StatusDot(moon, if (asked && offered) stringResource(Res.string.speng_pack_asked) else words) },
            end = {
                if (offered) {
                    DeviceLineKey(stringResource(Res.string.speng_model_download), onClick = {
                        asked = recognizers.downloadLanguage(language?.tag)
                        check++
                    })
                }
            },
            // A key beside the words stands a little over and under their line.
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        )
    }
}
