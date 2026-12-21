package dev.hermeskotlin.ui.sync5

import androidx.compose.runtime.Composable
import com.composables.icons.lucide.BellMinus
import com.composables.icons.lucide.Lucide
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.SwitchRow
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Notifications: "Clear notifications read on another device" (sync5, B2-1). Off by default until it has run
 * on a phone: a wrong clear would hide a reply the user hasn't seen.
 */
@Composable
internal fun Sync5NotificationRows(on: Boolean, onChange: (Boolean) -> Unit) {
    Divider()
    SwitchRow(
        title = stringResource(Res.string.port5_sync5_clear_title),
        detail = stringResource(Res.string.port5_sync5_clear_detail),
        checked = on,
        onCheckedChange = onChange,
        icon = Lucide.BellMinus,
    )
}

