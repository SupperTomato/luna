package dev.hermeskotlin.ui.chatextras4

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.hermeskotlin.core.chat.ToolReceipt
import dev.hermeskotlin.core.chatextras4.ForMeFiledCalls
import dev.hermeskotlin.core.chatextras4.ForMeTask
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chatfinish5.ChatFinish5ForMeRows
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Steps Hermes asked the user to do (`request_human_task`), listed as a receipt. With Settings › Chats › Replies ›
 * "Hermes can add to For me" on, they go on this chat's For me list by themselves (once per call); off (the default),
 * Add puts them there on a tap. Once they are there, the same place under the steps opens the list.
 */
@Composable
internal fun ForMeReceipt(callId: String, receipt: ToolReceipt.ForMe) {
    val chat = LocalChatExtras4Chat.current
    val auto = LocalAppSettings.current.forMeFromHermes
    val filedCalls = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<ForMeFiledCalls>() }.getOrNull() }
    var filed by remember(callId) { mutableStateOf(false) }
    val key = chat?.forMeKey
    val store = chat?.forMe
    LaunchedEffect(callId, key, auto) {
        if (filedCalls == null || key == null || store == null) return@LaunchedEffect
        filed = filedCalls.filed(callId)
        if (!filed && auto && filedCalls.claim(callId)) {
            store.addAll(key, receipt.items, ForMeTask.BY_AGENT)
            filed = true
        }
    }
    Column {
        ReceiptCard(receipt)
        if (key != null && store != null && filedCalls != null) {
            val words = LunaMarkColumn + LunaMarkGap
            if (filed) {
                Button(
                    stringResource(Res.string.cx4_forme_added),
                    onClick = { chat.forMeOpen = true },
                    // Words alone: they start where the steps do, not where the key would.
                    modifier = Modifier.padding(start = words - ButtonSize.Small.horizontalPadding).heightIn(min = MinTouchTarget),
                    variant = ButtonVariant.Ghost,
                    size = ButtonSize.Small,
                )
            } else {
                Button(
                    pluralStringResource(Res.plurals.cx4_forme_add_steps, receipt.items.size, receipt.items.size),
                    onClick = {
                        chat.scope.launch {
                            if (filedCalls.claim(callId)) store.addAll(key, receipt.items, ForMeTask.BY_AGENT)
                            filed = true
                        }
                    },
                    modifier = Modifier.padding(start = words).heightIn(min = MinTouchTarget),
                    variant = ButtonVariant.Secondary,
                    size = ButtonSize.Small,
                )
            }
        }
    }
}

/** Settings › Chats › Replies: whether Hermes may add to For me by itself, in plain words. */
@Composable
fun ChatExtras4SettingsGroup(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    LunaGroup(stringResource(Res.string.cx4_forme_title)) {
        SwitchRow(
            title = stringResource(Res.string.cx4_forme_setting),
            detail = stringResource(Res.string.cx4_forme_setting_detail),
            checked = settings.forMeFromHermes,
            onCheckedChange = { on -> onUpdate { it.copy(forMeFromHermes = on) } },
            icon = Glyphs.ListChecks,
        )
        ChatFinish5ForMeRows(settings, onUpdate) // For me on the app icon (chatfinish5)
    }
}
