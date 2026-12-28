package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Listen4Settings
import dev.hermeskotlin.core.settings.Listen4WakeEngineChoice
import dev.hermeskotlin.core.voice.handsfree.HandsFreeModelPack
import dev.hermeskotlin.core.voice.handsfree.HandsFreePackState
import dev.hermeskotlin.core.voice.listen4.Listen4Models
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.ui.chat.formatBytes
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.wearlink.Listen4KeywordSensitivity
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/*
 * Settings rows for listen4 (phone only, all off by default): what listens for the wake phrase and the keyword
 * model's pack (Voice › Wake phrase), and "send now" and "hold on" in a voice chat (Voice › Wake phrase › Hands-free).
 * Other apps' audio is in Listen4PlaybackRows.kt.
 */

/** listen4's keyword pack, when this build has one; null in a screenshot test, on the desktop, or in `foss`. */
@Composable
internal fun rememberListen4KeywordPack(): HandsFreeModelPack? = remember {
    runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<Listen4Models>()?.keywords }.getOrNull()
}

internal fun listen4Update(onUpdate: ((AppSettings) -> AppSettings) -> Unit, change: (Listen4Settings) -> Listen4Settings) =
    onUpdate { it.copy(listen4 = change(it.listen4)) }

/**
 * Under the wake phrase, while it's on: Listen with (the recognizer or the keyword model), the model's pack and how
 * readily it wakes.
 */
@Composable
internal fun Listen4WakeRows(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    pack: HandsFreeModelPack? = rememberListen4KeywordPack(),
    phone: Boolean = !isDesktop,
) {
    if (!phone || !settings.wakePhrase || pack == null) return
    val prefs = settings.listen4
    val state by pack.state.collectAsState()
    var asking by remember { mutableStateOf(false) }
    val modelName = stringResource(Res.string.listen4_model_title)
    val keyword = prefs.wakeEngine == Listen4WakeEngineChoice.KeywordModel
    Divider()
    ListenWithPicks(
        title = stringResource(Res.string.listen4_engine_title),
        picked = prefs.wakeEngine,
        recognizer = stringResource(Res.string.moon_device_listen_recognizer) to stringResource(Res.string.listen4_engine_recognizer_detail),
        keyword = stringResource(Res.string.moon_device_listen_keyword) to stringResource(Res.string.listen4_engine_keyword_detail),
    ) { picked ->
        // The model comes down only once its download is agreed to, with its size shown.
        if (picked == Listen4WakeEngineChoice.KeywordModel && state != HandsFreePackState.Installed) asking = true
        else listen4Update(onUpdate) { it.copy(wakeEngine = picked) }
    }
    if (keyword) {
        val names = mapOf(
            Listen4KeywordSensitivity.Relaxed to stringResource(Res.string.listen4_sensitivity_relaxed),
            Listen4KeywordSensitivity.Normal to stringResource(Res.string.listen4_sensitivity_normal),
            Listen4KeywordSensitivity.Strict to stringResource(Res.string.listen4_sensitivity_strict),
        )
        Divider()
        DeviceChoice(
            title = stringResource(Res.string.listen4_sensitivity_title),
            detail = stringResource(Res.string.moon_device_listen_sensitivity_short),
            options = Listen4KeywordSensitivity.entries,
            picked = prefs.keywordSensitivity,
            name = { names.getValue(it) },
            icon = Glyphs.SlidersHorizontal,
            full = stringResource(Res.string.listen4_sensitivity_detail),
        ) { picked -> listen4Update(onUpdate) { it.copy(keywordSensitivity = picked) } }
    }
    if (keyword || state != HandsFreePackState.NotInstalled) {
        Divider()
        WakeListening3PackRow(
            pack = pack,
            title = modelName,
            about = stringResource(Res.string.moon_device_model_local),
            // Without the model, the recognizer listens again (the watch's too) and the commands have nothing to hear
            // them; Delete says so first (watchwake5, WatchWake5Rows.kt).
            onDeleted = { onUpdate(::watchWake5KeywordPackDeleted) },
            deleteTitle = stringResource(Res.string.watchwake5_delete_title),
            deleteMessage = stringResource(Res.string.watchwake5_delete_message),
            full = stringResource(Res.string.listen4_model_detail, formatBytes(pack.spec.totalBytes)),
        )
    }
    WakeListening3DownloadDialog(pack, if (asking) modelName else null, onDismiss = { asking = false }) {
        pack.download()
        listen4Update(onUpdate) { it.copy(wakeEngine = Listen4WakeEngineChoice.KeywordModel) }
        asking = false
    }
}

/**
 * What listens for a wake phrase, the phone's or the watch's: a speech recognizer, or the keyword model. Each comes with
 * its short sentence and, where there is more to say, its whole text.
 */
@Composable
internal fun ListenWithPicks(
    title: String,
    picked: Listen4WakeEngineChoice,
    recognizer: Pair<String, String?>,
    keyword: Pair<String, String?>,
    onPick: (Listen4WakeEngineChoice) -> Unit,
) {
    val names = mapOf(
        Listen4WakeEngineChoice.Recognizer to stringResource(Res.string.listen4_engine_recognizer),
        Listen4WakeEngineChoice.KeywordModel to stringResource(Res.string.listen4_engine_keyword),
    )
    val texts = mapOf(Listen4WakeEngineChoice.Recognizer to recognizer, Listen4WakeEngineChoice.KeywordModel to keyword)
    DevicePicks(
        title = title,
        options = Listen4WakeEngineChoice.entries,
        picked = picked,
        name = { names.getValue(it) },
        about = { texts.getValue(it).first },
        more = { texts.getValue(it).second },
        onPick = onPick,
    )
}

/** "Send now" and "hold on" while you talk in a voice chat (off by default). Starts with its own divider. */
@Composable
internal fun Listen4CommandRow(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    pack: HandsFreeModelPack? = rememberListen4KeywordPack(),
    phone: Boolean = !isDesktop,
) {
    if (!phone || pack == null) return
    val state by pack.state.collectAsState()
    var asking by remember { mutableStateOf(false) }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.listen4_commands_title),
        short = stringResource(Res.string.moon_device_commands_short),
        full = stringResource(Res.string.listen4_commands_detail),
        checked = settings.listen4.callCommands,
        onCheckedChange = { on ->
            if (on && state != HandsFreePackState.Installed) asking = true
            else listen4Update(onUpdate) { it.copy(callCommands = on) }
        },
        cost = stringResource(Res.string.moon_device_commands_limit),
    )
    if (settings.listen4.callCommands && state != HandsFreePackState.Installed) {
        DeviceState(Status.Working, stringResource(Res.string.listen4_commands_needs_model))
    }
    WakeListening3DownloadDialog(pack, if (asking) stringResource(Res.string.listen4_model_title) else null, onDismiss = { asking = false }) {
        pack.download()
        listen4Update(onUpdate) { it.copy(callCommands = true) }
        asking = false
    }
}
