package dev.hermeskotlin.ui.chatnav4

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.ChatNav4SmartFolder
import dev.hermeskotlin.designsystem.icons.FolderClosed
import dev.hermeskotlin.designsystem.icons.FolderPlus
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.NavRow
import dev.hermeskotlin.ui.settings.SwitchRow
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Chats › Chat list › Getting around chats (chatnav4): what is on or off, then the smart folders, which open.
 * Each row starts with its divider but the first.
 */
@Composable
internal fun ChatNav4SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val nav = settings.chatNav4
    SwitchRow(
        title = stringResource(Res.string.port4_chatnav4_recents_setting),
        detail = stringResource(Res.string.moon_lists_recents_setting_detail),
        checked = nav.recentsGestures,
        onCheckedChange = { on -> onUpdate { it.copy(chatNav4 = it.chatNav4.copy(recentsGestures = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port4_chatnav4_sticky_setting),
        detail = stringResource(Res.string.port4_chatnav4_sticky_setting_detail),
        checked = nav.stickyPrompt,
        onCheckedChange = { on -> onUpdate { it.copy(chatNav4 = it.chatNav4.copy(stickyPrompt = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port4_chatnav4_rail_setting),
        detail = stringResource(Res.string.port4_chatnav4_rail_setting_detail),
        checked = nav.timelineRail,
        onCheckedChange = { on -> onUpdate { it.copy(chatNav4 = it.chatNav4.copy(timelineRail = on)) } },
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port4_chatnav4_emoji_setting),
        detail = stringResource(Res.string.moon_lists_emoji_setting_detail),
        checked = nav.chatEmoji,
        onCheckedChange = { on -> onUpdate { it.copy(chatNav4 = it.chatNav4.copy(chatEmoji = on)) } },
    )
    SmartFolderRows(nav.smartFolders) { folders -> onUpdate { it.copy(chatNav4 = it.chatNav4.copy(smartFolders = folders)) } }
}

/** The smart folders made so far, each opening its editor, and a row to add one. */
@Composable
private fun SmartFolderRows(folders: List<ChatNav4SmartFolder>, onChange: (List<ChatNav4SmartFolder>) -> Unit) {
    // Which folder the sheet edits: -1 for a new one, null while it's closed.
    var editing by remember { mutableStateOf<Int?>(null) }
    Divider()
    folders.forEachIndexed { i, folder ->
        NavRow(
            title = folder.name,
            detail = stringResource(if (folder.alsoInList) Res.string.port4_chatnav4_folders_row_both else Res.string.port4_chatnav4_folders_row, folder.prefix),
            icon = Glyphs.FolderClosed,
            onClick = { editing = i },
        )
        Divider()
    }
    NavRow(
        title = stringResource(Res.string.port4_chatnav4_folders_add),
        detail = stringResource(Res.string.port4_chatnav4_folders_setting_detail),
        icon = Glyphs.FolderPlus,
        onClick = { editing = -1 },
    )
    val at = editing
    SmartFolderSheet(
        visible = at != null,
        folder = at?.let(folders::getOrNull),
        onDismiss = { editing = null },
        onSave = { edited ->
            onChange(smartFoldersEdited(folders, at?.takeIf { it >= 0 }, edited))
            editing = null
        },
        onDelete = {
            if (at != null && at >= 0) onChange(smartFoldersEdited(folders, at, null))
            editing = null
        },
    )
}
