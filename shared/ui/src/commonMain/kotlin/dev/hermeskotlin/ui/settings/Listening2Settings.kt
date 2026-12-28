@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.VoicePause
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.voice.Listening2
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Settings › Voice › Pause before sending: how long a pause ends a spoken turn, from 1.25 s to 8 s. */
@Composable
internal fun Listening2PauseRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val labels = VoicePause.entries.associateWith { stringResource(listening2PauseLabel(it)) }
    DeviceChoice(
        title = stringResource(Res.string.settings_voice_pause),
        detail = stringResource(Res.string.moon_device_pause_short),
        options = VoicePause.entries,
        picked = settings.voicePause,
        name = { labels.getValue(it) },
        icon = Glyphs.Hourglass,
        full = stringResource(Res.string.settings_voice_pause_detail),
    ) { pause -> onUpdate { it.copy(voicePause = pause) } }
}

/** How a pause is named in the menu, with its seconds. */
internal fun listening2PauseLabel(pause: VoicePause): StringResource = when (pause) {
    VoicePause.Short -> Res.string.listen2_pause_short
    VoicePause.Normal -> Res.string.listen2_pause_normal
    VoicePause.Long -> Res.string.listen2_pause_long
    VoicePause.Patient -> Res.string.listen2_pause_patient
    VoicePause.VeryPatient -> Res.string.listen2_pause_very_patient
}

/**
 * Settings › Voice › Dictation, how what one says is written: the clean-up rules with what was heard before them, learned
 * and known words, then the composer's mic gestures and following the profile's submit mode. Starts with a divider. Rows
 * reading the app's stores (learned words, dictations as heard) show only where the app has them, never in a test without
 * Koin.
 */
@Composable
internal fun Listening2Settings(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!settings.dictation) return
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.listen2_cleanup),
        short = stringResource(Res.string.moon_device_cleanup_short),
        full = stringResource(Res.string.listen2_cleanup_detail),
        checked = settings.listen2CleanUp,
        onCheckedChange = { on -> onUpdate { it.copy(listen2CleanUp = on) } },
        cost = stringResource(Res.string.moon_device_cleanup_limit),
    )
    HeardRow()
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.listen2_learn),
        short = stringResource(Res.string.moon_device_learn_short),
        full = stringResource(Res.string.listen2_learn_detail),
        checked = settings.listen2LearnWords,
        onCheckedChange = { on -> onUpdate { it.copy(listen2LearnWords = on) } },
    )
    LearnedWords()
    Divider()
    KnownWordsRow(settings, onUpdate)
    Divider()
    DevicePart(stringResource(Res.string.moon_device_dictation_mic))
    DeviceSwitch(
        title = stringResource(Res.string.listen2_gestures),
        short = stringResource(Res.string.moon_device_gestures_short),
        full = stringResource(Res.string.listen2_gestures_detail),
        checked = settings.listen2MicGestures,
        onCheckedChange = { on -> onUpdate { it.copy(listen2MicGestures = on) } },
        cost = stringResource(Res.string.moon_device_gestures_cost),
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.listen2_submit_mode),
        short = stringResource(Res.string.moon_device_submit_short),
        full = stringResource(Res.string.listen2_submit_mode_detail),
        checked = settings.listen2FollowSubmitMode,
        onCheckedChange = { on -> onUpdate { it.copy(listen2FollowSubmitMode = on) } },
    )
}

/** How many words were learned, and Forget learned words; nothing before any are, or without the app's store. */
@Composable
private fun LearnedWords() {
    val vocabulary = remember { Listening2.vocabulary() } ?: return
    LaunchedEffect(vocabulary) { vocabulary.load() }
    val learned by vocabulary.learned.collectAsState()
    if (learned.isEmpty()) return
    val scope = rememberCoroutineScope()
    DeviceState(Status.Ok, pluralStringResource(Res.plurals.moon_device_learned, learned.size, learned.size)) {
        DeviceLineKey(stringResource(Res.string.listen2_forget), onClick = { scope.launch { vocabulary.forget() } })
    }
}

/** Names and terms to know, typed comma-separated; saved once typing rests. */
@Composable
private fun KnownWordsRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val words = rememberTextFieldState(settings.listen2KnownWords)
    val saved by rememberUpdatedState(settings.listen2KnownWords)
    LaunchedEffect(words) {
        snapshotFlow { words.text.toString() }.distinctUntilChanged().debounce(LISTEN2_SETTLE_MS).collect { typed ->
            if (typed != saved) onUpdate { it.copy(listen2KnownWords = typed) }
        }
    }
    DeviceField(
        stringResource(Res.string.listen2_known),
        stringResource(Res.string.moon_device_known_short),
        stringResource(Res.string.listen2_known_detail),
    ) {
        TextField(words, Modifier.fillMaxWidth(), placeholder = stringResource(Res.string.listen2_known_placeholder))
    }
}

/**
 * The last dictations the rules or learned words changed: how many, and in a sheet each as it was said and as it was
 * written, to copy. Clear forgets them all.
 */
@Composable
private fun HeardRow() {
    val log = remember { Listening2.heardLog() } ?: return
    LaunchedEffect(log) { log.load() }
    val entries by log.entries.collectAsState()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    // Kept while the sheet goes down, so clearing doesn't empty it first.
    var shown by remember { mutableStateOf(entries) }
    if (entries.isNotEmpty()) shown = entries
    val name = stringResource(Res.string.listen2_heard)
    val about = stringResource(Res.string.moon_device_heard_short)
    if (entries.isNotEmpty()) {
        Divider()
        if (settingRowShown(name, about)) {
            LunaValueRow(name, about, entries.size.toString(), onClick = { open = true }, modifier = Modifier.lunaSettingTarget(name))
        }
    }
    BottomSheet(visible = open, onDismiss = { open = false }) {
        SheetHeader(name, about)
        FadingColumn(Modifier.weight(1f, fill = false)) {
            items(shown) { entry ->
                DeviceEntry(ledgerTime(entry.at / 1000.0), Modifier.padding(horizontal = SheetGutter - LunaRowInset)) {
                    Text(entry.heard, style = Theme[typography][body], color = Theme[colors][text])
                    DeviceEntryFoot(stringResource(Res.string.moon_device_heard_written, entry.written)) {
                        IconButton(
                            Glyphs.Copy,
                            stringResource(Res.string.listen2_heard_copy),
                            onClick = { scope.launch { clipboard.setClipEntry(plainTextClipEntry(entry.heard)) } },
                        )
                    }
                }
            }
        }
        SheetAction(
            stringResource(Res.string.listen2_heard_clear),
            Glyphs.Trash2,
            onClick = {
                open = false
                scope.launch { log.clear() }
            },
            destructive = true,
        )
    }
}

/** How long typing rests before the known words are saved. */
private const val LISTEN2_SETTLE_MS = 400L
