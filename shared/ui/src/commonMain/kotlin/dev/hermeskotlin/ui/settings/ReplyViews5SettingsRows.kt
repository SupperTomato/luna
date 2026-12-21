package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import com.composables.icons.lucide.Images
import com.composables.icons.lucide.LayoutList
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Map
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.ReplyViews5Settings
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Chats › Replies, round 5 (replyviews5): tool results drawn by kind, pictures on tool rows, and the
 * places card's tap-to-load map. Each row starts with its divider.
 */
@Composable
internal fun ReplyViews5SettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val r = settings.replyViews5
    fun set(change: (ReplyViews5Settings) -> ReplyViews5Settings) = onUpdate { it.copy(replyViews5 = change(it.replyViews5)) }
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rv5_settings_tool_views),
        detail = stringResource(Res.string.rv5_settings_tool_views_detail),
        checked = r.toolViews,
        onCheckedChange = { on -> set { it.copy(toolViews = on) } },
        icon = Lucide.LayoutList,
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rv5_settings_tool_pictures),
        detail = stringResource(Res.string.rv5_settings_tool_pictures_detail),
        checked = r.toolPictures,
        onCheckedChange = { on -> set { it.copy(toolPictures = on) } },
        icon = Lucide.Images,
    )
    Divider()
    SwitchRow(
        title = stringResource(Res.string.rv5_settings_places_map),
        detail = stringResource(Res.string.rv5_settings_places_map_detail),
        checked = r.placesMap,
        onCheckedChange = { on -> set { it.copy(placesMap = on) } },
        icon = Lucide.Map,
    )
}
