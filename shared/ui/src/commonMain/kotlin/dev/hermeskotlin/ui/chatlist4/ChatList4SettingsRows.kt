package dev.hermeskotlin.ui.chatlist4

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.SwitchRow
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Chats › Chat list › Across gateways (chatlist4): the other signed-in gateways' chats in the list, their bots in
 * the roster, and the relay between the gateways' bots with how it goes under its switch.
 */
@Composable
internal fun ChatList4SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val chatList4 = settings.chatList4
    SwitchRow(
        title = stringResource(Res.string.port4_chatlist4_other_chats),
        detail = stringResource(Res.string.port4_chatlist4_other_chats_detail),
        checked = chatList4.otherGatewaysChats,
        onCheckedChange = { on -> onUpdate { it.copy(chatList4 = it.chatList4.copy(otherGatewaysChats = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port4_chatlist4_other_bots),
        detail = stringResource(Res.string.port4_chatlist4_other_bots_detail),
        checked = chatList4.otherGatewaysBots,
        onCheckedChange = { on -> onUpdate { it.copy(chatList4 = it.chatList4.copy(otherGatewaysBots = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port4_chatlist4_relay),
        detail = stringResource(Res.string.port4_chatlist4_relay_detail),
        checked = settings.chatList4Relay,
        onCheckedChange = { on -> onUpdate { it.copy(chatList4Relay = on) } },
    )
    if (settings.chatList4Relay) RelayStatusLines()
}
