package dev.hermeskotlin.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource

/**
 * Notifications read aloud, kept private (R3-13-14): reading only who a notification is from, codes, sign-ins and
 * banking never read, and the user's own words and apps on top. The last of the rows under Read notifications aloud,
 * which draws them only while it is on (VoiceOutputSettings.android.kt).
 */
@Composable
internal fun ColumnScope.NoticePrivacyRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val phone = settings.voiceOutput3Phone
    Divider()
    SwitchRow(
        title = stringResource(Res.string.vo3_notice_sender_title),
        detail = stringResource(Res.string.vo3_notice_sender_detail),
        checked = phone.noticeSenderOnly,
        onCheckedChange = { on -> onUpdate { s -> s.withVoiceOutput3Phone { it.copy(noticeSenderOnly = on) } } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.vo3_notice_private_title),
        short = stringResource(Res.string.moon_device_aloud_private_short),
        full = stringResource(Res.string.vo3_notice_private_detail),
        checked = phone.noticePrivacy,
        onCheckedChange = { on -> onUpdate { s -> s.withVoiceOutput3Phone { it.copy(noticePrivacy = on) } } },
    )
    if (!phone.noticePrivacy) return
    Divider()
    NoticeWordsField(phone.noticePrivateWords) { words -> onUpdate { s -> s.withVoiceOutput3Phone { it.copy(noticePrivateWords = words) } } }
    val chosen = settings.readNotificationsApps
    if (chosen.isEmpty()) return
    val context = LocalContext.current
    val apps = remember(chosen) { chosen.map { DeviceOption(it, appLabel(context, it)) }.sortedBy { it.name.lowercase() } }
    Divider()
    DeviceMany(
        title = stringResource(Res.string.moon_device_aloud_never_apps),
        none = stringResource(Res.string.moon_device_none_picked),
        options = apps,
        picked = phone.noticePrivateApps,
        onPick = { app, on ->
            onUpdate { s -> s.withVoiceOutput3Phone { p -> p.copy(noticePrivateApps = if (on) (p.noticePrivateApps + app).distinct() else p.noticePrivateApps - app) } }
        },
    )
}

/** The user's own words, comma-separated, saved a moment after typing stops. */
@OptIn(FlowPreview::class)
@Composable
private fun NoticeWordsField(saved: List<String>, onSave: (List<String>) -> Unit) {
    val state = rememberTextFieldState(saved.joinToString(", "))
    val current by rememberUpdatedState(saved)
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.distinctUntilChanged().debounce(600).collect { typed ->
            val words = noticeWords(typed)
            if (words != current) save(words)
        }
    }
    DeviceField(stringResource(Res.string.vo3_notice_private_words), null) {
        TextField(state, Modifier.fillMaxWidth(), placeholder = stringResource(Res.string.vo3_notice_private_words_hint))
    }
}

/** "PIN, salary , " → ["PIN", "salary"]. */
internal fun noticeWords(typed: String): List<String> = typed.split(',', '\n', '，').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

private fun appLabel(context: Context, app: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(app, PackageManager.GET_META_DATA)).toString()
}.getOrDefault(app)
