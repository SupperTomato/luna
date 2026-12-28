package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.LIVE_CALLS3_CAP_CHOICES
import dev.hermeskotlin.core.settings.LIVE_CALLS3_STANDBY_CHOICES
import dev.hermeskotlin.core.settings.LIVE_CALLS3_STILL_THERE_CHOICES
import dev.hermeskotlin.core.settings.LiveCalls3Settings
import dev.hermeskotlin.designsystem.icons.Coins
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Hourglass
import dev.hermeskotlin.designsystem.icons.Timer
import dev.hermeskotlin.designsystem.icons.Watch
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** Whether this device can register live calls with Android's call controls (Telecom). */
internal expect fun liveCallControlsAvailable(): Boolean

/** What Live call silence offers: off, or a few whole seconds (the setting takes 1–60). */
internal val LIVE_CALLS_SILENCE_CHOICES = listOf(0, 5, 10, 20, 30, 60)

/** A stored silence as one of [LIVE_CALLS_SILENCE_CHOICES]: the nearest at or above it, so a value set elsewhere shows. */
internal fun liveCallsSilenceChoice(seconds: Int): Int =
    if (seconds <= 0) 0 else LIVE_CALLS_SILENCE_CHOICES.firstOrNull { it >= seconds } ?: LIVE_CALLS_SILENCE_CHOICES.last()

/** The prices Settings offers for a minute of the live voice; null is the engine's own estimate. */
internal val LIVE_CALLS3_PRICE_CHOICES: List<Double?> = listOf(null, 0.0, 0.05, 0.10, 0.30)

/**
 * Settings › Voice › Voice chat, a live call as a call: Android's call controls, what ends it (silence, on the watch too,
 * and its longest length) and what it costs (the standby, and the price for the estimate). [callControls]: the device can
 * register calls with Android Telecom. [watch]: a phone, which holds the watch's calls. What happens during a call and
 * what stays of it is in [LiveCalls3SettingsRows].
 */
@Composable
internal fun LiveCallSettings(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    callControls: Boolean,
    watch: Boolean,
) {
    val s = settings.liveCalls3
    fun set(change: (LiveCalls3Settings) -> LiveCalls3Settings) = onUpdate { it.copy(liveCalls3 = change(it.liveCalls3)) }
    val seconds = secondsNames(LIVE_CALLS_SILENCE_CHOICES + LIVE_CALLS3_STANDBY_CHOICES + LIVE_CALLS3_STILL_THERE_CHOICES)

    if (callControls) {
        DeviceSwitch(
            title = stringResource(Res.string.live_calls_settings_controls),
            short = stringResource(Res.string.moon_device_call_controls_short),
            full = stringResource(Res.string.live_calls_settings_controls_detail),
            checked = settings.liveCallControls,
            onCheckedChange = { on -> onUpdate { it.copy(liveCallControls = on) } },
        )
        Divider()
    }

    DevicePart(stringResource(Res.string.moon_device_call_ends))
    DeviceChoice(
        title = stringResource(Res.string.live_calls_settings_silence),
        detail = stringResource(Res.string.moon_device_silence_short),
        options = LIVE_CALLS_SILENCE_CHOICES,
        picked = liveCallsSilenceChoice(settings.liveCallSilenceSeconds),
        name = { seconds.getValue(it) },
        icon = Glyphs.Hourglass,
        full = stringResource(Res.string.live_calls_settings_silence_detail),
    ) { value -> onUpdate { it.copy(liveCallSilenceSeconds = value) } }
    Divider()
    DeviceChoice(
        title = stringResource(Res.string.lc3_settings_still_there),
        detail = stringResource(Res.string.moon_device_still_there_short),
        options = LIVE_CALLS3_STILL_THERE_CHOICES,
        picked = s.stillThereSeconds.takeIf { it in LIVE_CALLS3_STILL_THERE_CHOICES } ?: 0,
        name = { seconds.getValue(it) },
        icon = Glyphs.Hourglass,
        full = stringResource(Res.string.lc3_settings_still_there_detail),
    ) { value -> set { it.copy(stillThereSeconds = value) } }
    if (watch) {
        Divider()
        DeviceChoice(
            title = stringResource(Res.string.live_calls_settings_watch_silence),
            detail = stringResource(Res.string.moon_device_watch_silence_short),
            options = LIVE_CALLS_SILENCE_CHOICES,
            picked = liveCallsSilenceChoice(settings.watchLiveSilenceSeconds),
            name = { seconds.getValue(it) },
            icon = Glyphs.Watch,
            full = stringResource(Res.string.live_calls_settings_watch_silence_detail),
        ) { value -> onUpdate { it.copy(watchLiveSilenceSeconds = value) } }
    }
    Divider()
    val off = stringResource(Res.string.lc3_settings_off)
    val minutes = LIVE_CALLS3_CAP_CHOICES.associateWith { if (it == 0) off else stringResource(Res.string.lc3_settings_minutes, it) }
    DeviceChoice(
        title = stringResource(Res.string.lc3_settings_cap),
        detail = stringResource(Res.string.moon_device_cap_short),
        options = LIVE_CALLS3_CAP_CHOICES,
        picked = liveCallsCapChoice(s.capMinutes),
        name = { minutes.getValue(it) },
        icon = Glyphs.Timer,
        full = stringResource(Res.string.lc3_settings_cap_detail),
    ) { value -> set { it.copy(capMinutes = value) } }

    Divider()
    DevicePart(stringResource(Res.string.moon_device_call_costs))
    DeviceChoice(
        title = stringResource(Res.string.lc3_settings_standby),
        detail = stringResource(Res.string.moon_device_standby_short),
        options = LIVE_CALLS3_STANDBY_CHOICES,
        picked = s.standbySeconds.takeIf { it in LIVE_CALLS3_STANDBY_CHOICES } ?: 0,
        name = { seconds.getValue(it) },
        icon = Glyphs.Hourglass,
        full = stringResource(Res.string.lc3_settings_standby_detail),
    ) { value -> set { it.copy(standbySeconds = value) } }
    Divider()
    val estimate = stringResource(Res.string.lc3_settings_price_engine)
    DeviceChoice(
        title = stringResource(Res.string.lc3_settings_price),
        detail = stringResource(Res.string.moon_device_price_short),
        options = LIVE_CALLS3_PRICE_CHOICES,
        picked = s.usdPerMinute.takeIf { it in LIVE_CALLS3_PRICE_CHOICES },
        name = { price -> price?.let(::usd) ?: estimate },
        icon = Glyphs.Coins,
        full = stringResource(Res.string.lc3_settings_price_detail),
    ) { value -> set { it.copy(usdPerMinute = value) } }
}

/** A stored length limit as one of [LIVE_CALLS3_CAP_CHOICES]: the nearest at or above it, else the longest. */
internal fun liveCallsCapChoice(minutes: Int): Int =
    if (minutes <= 0) 0 else LIVE_CALLS3_CAP_CHOICES.firstOrNull { it >= minutes } ?: LIVE_CALLS3_CAP_CHOICES.last()

/** Each of [choices] as its row's end and its menu say it, 0 being Off. */
@Composable
private fun secondsNames(choices: List<Int>): Map<Int, String> {
    val off = stringResource(Res.string.lc3_settings_off)
    return choices.distinct().associateWith { if (it == 0) off else stringResource(Res.string.lc3_settings_seconds, it) }
}
