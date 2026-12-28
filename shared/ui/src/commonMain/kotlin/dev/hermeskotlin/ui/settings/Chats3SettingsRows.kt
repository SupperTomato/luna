package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.CHATS3_PAUSE_CHOICES
import dev.hermeskotlin.core.settings.Chats3Prefetch
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource

/** Moving between chats: a fresh one after a pause, the tabs over the chat and the rail beside it. Each row starts with its divider. */
@Composable
internal fun Chats3SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val chats3 = settings.chats3
    Divider()
    Field(stringResource(Res.string.chats3_settings_pause), stringResource(Res.string.chats3_settings_pause_detail)) {
        LunaChoices(
            CHATS3_PAUSE_CHOICES,
            chats3.freshAfterPauseMinutes,
            onSelect = { minutes -> onUpdate { it.copy(chats3 = it.chats3.copy(freshAfterPauseMinutes = minutes)) } },
        ) { minutes ->
            when {
                minutes <= 0 -> stringResource(Res.string.chats3_off)
                minutes < 60 -> stringResource(Res.string.chats3_minutes, minutes)
                else -> stringResource(Res.string.chats3_hours, minutes / 60)
            }
        }
    }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.chats3_settings_tabs),
        detail = stringResource(Res.string.chats3_settings_tabs_detail),
        checked = chats3.chatTabs,
        onCheckedChange = { on -> onUpdate { it.copy(chats3 = it.chats3.copy(chatTabs = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.chats3_settings_rail),
        detail = stringResource(Res.string.chats3_settings_rail_detail),
        checked = chats3.sessionRail,
        onCheckedChange = { on -> onUpdate { it.copy(chats3 = it.chats3.copy(sessionRail = on)) } },
    )
}

/**
 * Which chats are on this device: those a phone refreshes in the background to open offline, on Wi-Fi and on mobile data,
 * and the profiles whose chats are never kept here. Each row starts with its divider.
 */
@Composable
internal fun Chats3KeptRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (!isDesktop) {
        Divider()
        Field(stringResource(Res.string.chats3_settings_prefetch_wifi), stringResource(Res.string.chats3_settings_prefetch_detail)) {
            PrefetchChoices(settings.chats3Prefetch.wifi) { p -> onUpdate { it.copy(chats3Prefetch = it.chats3Prefetch.copy(wifi = p)) } }
        }
        Divider()
        Field(stringResource(Res.string.chats3_settings_prefetch_mobile)) {
            PrefetchChoices(settings.chats3Prefetch.mobile) { p -> onUpdate { it.copy(chats3Prefetch = it.chats3Prefetch.copy(mobile = p)) } }
        }
    }
    Divider()
    Field(stringResource(Res.string.chats3_settings_private), stringResource(Res.string.chats3_settings_private_detail)) {
        val typed = remember { TextFieldState(settings.chats3.privateProfiles.joinToString(", ")) }
        LaunchedEffect(typed) {
            @OptIn(kotlinx.coroutines.FlowPreview::class)
            snapshotFlow { typed.text.toString() }.drop(1).debounce(600).collect { text ->
                val names = text.split(',', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                onUpdate { it.copy(chats3 = it.chats3.copy(privateProfiles = names)) }
            }
        }
        TextField(state = typed, placeholder = stringResource(Res.string.chats3_settings_private_placeholder))
    }
}

@Composable
private fun PrefetchChoices(selected: Chats3Prefetch, onSelect: (Chats3Prefetch) -> Unit) {
    LunaChoices(Chats3Prefetch.entries, selected, onSelect) { policy ->
        stringResource(
            when (policy) {
                Chats3Prefetch.Off -> Res.string.chats3_off
                Chats3Prefetch.Pinned -> Res.string.chats3_prefetch_pinned
                Chats3Prefetch.PinnedAndRecent -> Res.string.chats3_prefetch_pinned_recent
            },
        )
    }
}
