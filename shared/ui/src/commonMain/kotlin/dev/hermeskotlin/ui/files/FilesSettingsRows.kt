package dev.hermeskotlin.ui.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.FILES_LONG_PASTE_CHOICES
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.ui.settings.Field
import dev.hermeskotlin.designsystem.icons.Film
import dev.hermeskotlin.designsystem.icons.Link
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.SwitchRow
import org.jetbrains.compose.resources.stringResource

/** Settings › Chat rows of the files-attachments port: pasted links, long pastes, video frames. */
@Composable
internal fun FilesAttachmentsSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val files = settings.filesAttachments
    Divider()
    SwitchRow(
        title = stringResource(Res.string.files3_settings_url),
        detail = stringResource(Res.string.files3_settings_url_detail),
        checked = files.urlPasteOffer,
        onCheckedChange = { on -> onUpdate { it.copy(filesAttachments = it.filesAttachments.copy(urlPasteOffer = on)) } },
        icon = Glyphs.Link,
    )
    Divider()
    Field(stringResource(Res.string.files3_settings_paste), stringResource(Res.string.files3_settings_paste_detail)) {
        val labels = FILES_LONG_PASTE_CHOICES.associateWith { chars ->
            if (chars == 0) stringResource(Res.string.files3_settings_paste_off) else stringResource(Res.string.files3_settings_paste_chars, chars.toString())
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FILES_LONG_PASTE_CHOICES.forEach { chars ->
                Chip(
                    text = labels.getValue(chars),
                    selected = files.longPasteChars == chars,
                    onClick = { onUpdate { it.copy(filesAttachments = it.filesAttachments.copy(longPasteChars = chars)) } },
                )
            }
        }
    }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.files3_settings_frames),
        detail = stringResource(Res.string.files3_settings_frames_detail),
        checked = files.videoFrames,
        onCheckedChange = { on -> onUpdate { it.copy(filesAttachments = it.filesAttachments.copy(videoFrames = on)) } },
        icon = Glyphs.Film,
    )
}
