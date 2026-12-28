package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.Dictation3Settings
import dev.hermeskotlin.core.voice.DictationReviewStore
import dev.hermeskotlin.core.voice.VoiceNotesInbox
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Dictation, what becomes of what one says: how a dictation is sent, voice memos held on Send, and what
 * is kept on this device to use or put right later. Starts with a divider; shown with Dictation on, as the composer's mic
 * is.
 */
@Composable
internal fun Dictation3SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, gatewayUrl: String? = null) {
    if (!settings.dictation) return
    val d3 = settings.dictation3
    fun change(block: (Dictation3Settings) -> Dictation3Settings) = onUpdate { it.copy(dictation3 = block(it.dictation3)) }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.dict3_auto_send),
        short = stringResource(Res.string.moon_device_auto_send_short),
        full = stringResource(Res.string.dict3_auto_send_detail),
        checked = d3.autoSend,
        onCheckedChange = { on -> change { it.copy(autoSend = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.dict3_carry),
        short = stringResource(Res.string.moon_device_carry_short),
        full = stringResource(Res.string.dict3_carry_detail),
        checked = d3.carryOn,
        onCheckedChange = { on -> change { it.copy(carryOn = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.dict3_oneway_setting),
        short = stringResource(Res.string.moon_device_oneway_short),
        full = stringResource(Res.string.dict3_oneway_setting_detail),
        checked = d3.oneWay,
        onCheckedChange = { on -> change { it.copy(oneWay = on) } },
        cost = stringResource(Res.string.moon_device_oneway_cost),
    )
    Divider()
    Dictation3ScriptRow(settings, onUpdate)

    Divider()
    DevicePart(stringResource(Res.string.moon_device_memos))
    DeviceSwitch(
        title = stringResource(Res.string.dict3_memo_hold),
        short = stringResource(Res.string.moon_device_memo_hold_short),
        full = stringResource(Res.string.dict3_memo_hold_detail),
        checked = d3.holdSendMemo,
        onCheckedChange = { on -> change { it.copy(holdSendMemo = on) } },
    )
    if (d3.holdSendMemo) {
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.dict3_memo_words_setting),
            short = stringResource(Res.string.moon_device_memo_words_short),
            full = stringResource(Res.string.dict3_memo_words_setting_detail),
            checked = d3.memoWords,
            onCheckedChange = { on -> change { it.copy(memoWords = on) } },
        )
        Divider()
        SwitchRow(
            title = stringResource(Res.string.dict3_memo_send_release),
            detail = stringResource(Res.string.dict3_memo_send_release_detail),
            checked = d3.memoSendOnRelease,
            onCheckedChange = { on -> change { it.copy(memoSendOnRelease = on) } },
        )
    }

    // What stays here to be used later, where the app has a place for it: never in a test without Koin.
    val inbox = remember { dictation3Koin<VoiceNotesInbox>() }
    val review = remember { dictation3Koin<DictationReviewStore>() }
    if (inbox == null && review == null) return
    Divider()
    DevicePart(stringResource(Res.string.moon_device_kept_here))
    // Notes captured now, put together into one prompt later (Dictation3NotesInbox.kt).
    if (inbox != null) Dictation3NotesRow(inbox, gatewayUrl)
    if (inbox != null && review != null) Divider()
    // Dictations kept with their audio to play back and correct (Dictation3Review.kt).
    if (review != null) Dictation3ReviewRows(review, settings, onUpdate)
}
