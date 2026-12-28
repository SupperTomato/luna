package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.crash.crashCollectorEndpoint
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.sync.SettingsSync
import dev.hermeskotlin.core.sync.SettingsSyncPhase
import dev.hermeskotlin.core.sync.SettingsSyncStatus
import dev.hermeskotlin.core.sync.syncSettingLabel
import dev.hermeskotlin.core.update.UpdateChannel
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Package
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.resetTo
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Whether this desktop is Linux, where the PRIMARY selection is. False on a phone. */
internal expect val appDesktopOnLinux: Boolean

/**
 * The Desktop page's rows for the count on the app's icon and, on Linux, middle-click paste with the PRIMARY selection.
 * A divider follows each, as the page goes on under them.
 */
@Composable
internal fun AppDesktopDesktopRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!isDesktop) return
    SwitchRow(
        title = stringResource(Res.string.appdesk_dock_badge),
        detail = stringResource(Res.string.appdesk_dock_badge_detail),
        checked = settings.dockBadge,
        onCheckedChange = { on -> onUpdate { it.copy(dockBadge = on) } },
    )
    Divider()
    if (appDesktopOnLinux) {
        DeviceSwitch(
            title = stringResource(Res.string.appdesk_primary),
            short = stringResource(Res.string.moon_device_paste_short),
            full = stringResource(Res.string.appdesk_primary_detail),
            checked = settings.primarySelection,
            onCheckedChange = { on -> onUpdate { it.copy(primarySelection = on) } },
            cost = stringResource(Res.string.moon_device_paste_limit),
        )
        Divider()
    }
}

/**
 * The About page's rows under Check for updates: which releases count, Wi-Fi only (a phone), the notes shown after an
 * update, and where a crash report may be sent.
 */
@Composable
internal fun AppDesktopUpdateRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (settings.checkForUpdates) {
        val channels = mapOf(
            UpdateChannel.Stable to stringResource(Res.string.appdesk_channel_stable),
            UpdateChannel.PreRelease to stringResource(Res.string.appdesk_channel_pre),
        )
        Divider()
        DeviceChoice(
            title = stringResource(Res.string.appdesk_update_channel),
            detail = stringResource(Res.string.appdesk_update_channel_detail),
            options = UpdateChannel.entries,
            picked = settings.updateChannel,
            name = { channels.getValue(it) },
            icon = Glyphs.Package,
            onPick = { channel -> onUpdate { it.copy(updateChannel = channel) } },
        )
        if (!isDesktop) {
            Divider()
            SwitchRow(
                title = stringResource(Res.string.appdesk_update_wifi),
                detail = stringResource(Res.string.appdesk_update_wifi_detail),
                checked = settings.updateWifiOnly,
                onCheckedChange = { on -> onUpdate { it.copy(updateWifiOnly = on) } },
            )
        }
        Divider()
        DeviceSwitch(
            title = stringResource(Res.string.appdesk_whats_new),
            short = stringResource(Res.string.moon_device_whats_new_short),
            full = stringResource(Res.string.appdesk_whats_new_detail),
            checked = settings.whatsNew,
            onCheckedChange = { on -> onUpdate { it.copy(whatsNew = on) } },
        )
    }
    Divider()
    CrashCollectorRow(settings.crashCollector) { address -> onUpdate { it.copy(crashCollector = address) } }
}

/** Where crash reports may go: this device alone, or the host of the collector set in the dialog it opens. */
@Composable
private fun CrashCollectorRow(address: String, onSave: (String) -> Unit) {
    val name = stringResource(Res.string.appdesk_collector)
    val host = crashCollectorEndpoint(address)?.substringAfter("://")?.substringBefore('/')
    val detail = stringResource(if (host == null) Res.string.moon_device_collector_here else Res.string.moon_device_collector_set)
    if (!settingRowShown(name, detail, host, stringResource(Res.string.appdesk_collector_detail))) return
    var open by remember { mutableStateOf(false) }
    LunaValueRow(name, detail, host ?: stringResource(Res.string.moon_device_collector_none), onClick = { open = true }, modifier = Modifier.lunaSettingTarget(name))
    CrashCollectorDialog(
        visible = open,
        current = address,
        onDismiss = { open = false },
        onSave = {
            open = false
            onSave(it)
        },
    )
}

/** The collector's address typed in: blank for none; only an `http(s)://` address is taken. */
@Composable
private fun CrashCollectorDialog(visible: Boolean, current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val field = rememberTextFieldState(current)
    val inputMode = LocalInputModeManager.current
    var invalid by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            field.resetTo(current, inputMode)
            invalid = false
        }
    }
    val submit = {
        val typed = field.text.toString().trim()
        if (typed.isNotEmpty() && crashCollectorEndpoint(typed) == null) invalid = true else onSave(typed)
    }
    Dialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.appdesk_collector),
        message = stringResource(Res.string.moon_device_collector_about),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.app_save), onClick = submit, size = ButtonSize.Small)
        },
    ) {
        TextField(
            state = field,
            label = stringResource(Res.string.moon_device_collector_address),
            placeholder = "http://collector.lan:4318",
            supportingText = stringResource(Res.string.moon_device_collector_empty),
            error = if (invalid) stringResource(Res.string.appdesk_collector_invalid) else null,
            autofocus = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            onKeyboardAction = { submit() },
        )
    }
}

/**
 * The Backup page's switch for settings sync through the gateway, and where it stands while it's on. Turning it on
 * first lists the settings it would share; it's only on once the user says so there. Hidden where the app's graph
 * has no [SettingsSync] (tests, previews).
 */
@Composable
internal fun SettingsSyncRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val sync = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<SettingsSync>() }.getOrNull() } ?: return
    val status by sync.status.collectAsState()
    var previewing by remember { mutableStateOf(false) }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.appdesk_sync_title),
        short = stringResource(Res.string.moon_device_sync_short),
        full = null,
        checked = settings.settingsSync,
        // On shows what it would share first; off is at once.
        onCheckedChange = { on -> if (on) previewing = true else onUpdate { it.copy(settingsSync = false) } },
        cost = stringResource(Res.string.moon_device_sync_limit),
    )
    if (settings.settingsSync) DeviceState(settingsSyncMoon(status.phase), settingsSyncStatusText(status))
    if (previewing) {
        SettingsSyncPreviewDialog(
            names = remember(settings) { sync.preview(settings) },
            onDismiss = { previewing = false },
            onConfirm = {
                previewing = false
                onUpdate { it.copy(settingsSync = true) }
            },
        )
    }
}

/** How the sync stands, in a sentence. Only shown while it's on: one that says it's off is just starting. */
@Composable
private fun settingsSyncStatusText(status: SettingsSyncStatus): String = when (status.phase) {
    SettingsSyncPhase.Synced -> stringResource(Res.string.moon_device_sync_last, messageTime(status.atMillis?.let { it / 1000.0 }, uses24HourClock()))
    SettingsSyncPhase.Pending -> stringResource(Res.string.appdesk_sync_pending)
    SettingsSyncPhase.Syncing, SettingsSyncPhase.Off -> stringResource(Res.string.appdesk_sync_syncing)
    SettingsSyncPhase.Offline -> stringResource(Res.string.appdesk_sync_offline)
    SettingsSyncPhase.Refused -> stringResource(Res.string.appdesk_sync_refused)
    SettingsSyncPhase.Unsupported -> stringResource(Res.string.appdesk_sync_unsupported)
}

/** The moon beside those words: dark while the gateway is away, as nothing is wrong and nothing goes on. */
private fun settingsSyncMoon(phase: SettingsSyncPhase): Status = when (phase) {
    SettingsSyncPhase.Synced -> Status.Ok
    SettingsSyncPhase.Pending, SettingsSyncPhase.Syncing, SettingsSyncPhase.Off -> Status.Working
    SettingsSyncPhase.Offline -> Status.Neutral
    SettingsSyncPhase.Refused, SettingsSyncPhase.Unsupported -> Status.Warning
}

/** What turning sync on would share, by name, and what it replaces and never takes, before anything is uploaded. */
@Composable
internal fun SettingsSyncPreviewDialog(names: List<String>, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Dialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.appdesk_sync_preview_title),
        message = pluralStringResource(Res.plurals.moon_device_sync_preview, names.size, names.size),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
            Button(stringResource(Res.string.appdesk_sync_turn_on), onClick = onConfirm, size = ButtonSize.Small)
        },
    ) {
        // What never goes stands before the names: at the end of so long a list it would go unread.
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 280.dp).verticalScrollWithBar(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DeviceWords(stringResource(Res.string.moon_device_sync_limit), stringResource(Res.string.appdesk_sync_preview_message, names.size))
            for (name in names) Text(syncSettingLabel(name), style = Theme[typography][bodySmall], color = Theme[colors][text])
        }
    }
}
