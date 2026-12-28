package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.ChatSwipeAction
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * What a chat shows besides its messages: routines, where long sections open, how full the context is and what a reply
 * took. Each row starts with its divider, so a pane of several features' rows reads as one list.
 */
@Composable
internal fun TranscriptPortSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    SwitchRow(
        title = stringResource(Res.string.settings_show_routines),
        detail = stringResource(Res.string.settings_show_routines_detail),
        checked = settings.showRoutines,
        onCheckedChange = { on -> onUpdate { it.copy(showRoutines = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.settings_long_sections_in_details),
        detail = stringResource(Res.string.settings_long_sections_in_details_detail),
        checked = settings.longSectionsInDetails,
        onCheckedChange = { on -> onUpdate { it.copy(longSectionsInDetails = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.settings_context_bar),
        detail = stringResource(Res.string.settings_context_bar_detail),
        checked = settings.showContextBar,
        onCheckedChange = { on -> onUpdate { it.copy(showContextBar = on) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.settings_turn_stats),
        detail = stringResource(Res.string.settings_turn_stats_detail),
        checked = settings.replyTimingsFromGateway,
        onCheckedChange = { on -> onUpdate { it.copy(replyTimingsFromGateway = on) } },
    )
}

/** Whether the keyboard goes down once a message is sent; phone only. */
@Composable
internal fun HideKeyboardRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    Divider()
    SwitchRow(
        title = stringResource(Res.string.settings_hide_keyboard_after_send),
        detail = stringResource(Res.string.settings_hide_keyboard_after_send_detail),
        checked = settings.hideKeyboardAfterSend,
        onCheckedChange = { on -> onUpdate { it.copy(hideKeyboardAfterSend = on) } },
    )
}

/** What a swipe to the left in a chat opens: the next chat with something unread, a new one, or nothing; phone only. */
@Composable
internal fun ChatSwipeLeftRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    Divider()
    Field(stringResource(Res.string.settings_chat_swipe_left), stringResource(Res.string.settings_chat_swipe_left_detail)) {
        LunaChoices(ChatSwipeAction.entries, settings.chatSwipeLeft, { action -> onUpdate { it.copy(chatSwipeLeft = action) } }) { action ->
            stringResource(
                when (action) {
                    ChatSwipeAction.NextUnread -> Res.string.settings_chat_swipe_next_unread
                    ChatSwipeAction.NewChat -> Res.string.settings_chat_swipe_new_chat
                    ChatSwipeAction.DoNothing -> Res.string.settings_chat_swipe_off
                },
            )
        }
    }
}
