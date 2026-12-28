package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat, the part on the watch (round 4, talkwatch4): replies read where the earphones are, the
 * watch's wake phrase and what listens for it, holding requests through short gaps, and its quick prompts. All off until
 * turned on; phone only (the desktop has no watch).
 */
@Composable
internal fun ColumnScope.TalkWatch4SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!isDesktop) TalkWatch4SettingsRowsBody(settings, onUpdate)
}

/** The rows themselves, wherever they're drawn (a snapshot on the desktop's test JVM too). */
@Composable
internal fun ColumnScope.TalkWatch4SettingsRowsBody(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    DevicePart(stringResource(Res.string.moon_device_chat_watch))
    DeviceSwitch(
        title = stringResource(Res.string.port4_talkwatch4_by_earphones),
        short = stringResource(Res.string.moon_device_by_earphones_short),
        full = stringResource(Res.string.port4_talkwatch4_by_earphones_detail),
        checked = settings.readRepliesByEarphones,
        onCheckedChange = { on -> onUpdate { it.copy(readRepliesByEarphones = on) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.port4_talkwatch4_watch_wake),
        short = stringResource(Res.string.moon_device_watch_wake_short),
        full = stringResource(Res.string.port4_talkwatch4_watch_wake_detail),
        checked = settings.watchWakePhrase,
        onCheckedChange = { on -> onUpdate { it.copy(watchWakePhrase = on) } },
        cost = stringResource(Res.string.moon_device_watch_wake_cost),
    )
    // What listens on the watch: its recognizer or the keyword model (watchwake5, WatchWake5Rows.kt).
    WatchWake5ListenWithRow(settings, onUpdate)
    // Holding what's said through short gaps in the link (B3-1, WatchTalk5Rows.kt).
    WatchTalk5HoldRow(settings, onUpdate)
    // Quick prompts on the watch's tile and screen (B1-8, WatchQuickPromptRows.kt).
    WatchQuickPromptRow(settings, onUpdate)
}
