package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Radio
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** A UnifiedPush distributor app installed on this device: its package and its name. */
data class PushDistributorChoice(val packageName: String, val label: String)

/** The UnifiedPush distributors installed here; none where there are none (the desktop). */
@Composable
internal expect fun rememberPushDistributors(): List<PushDistributorChoice>

/**
 * Which app holds the Notifications anywhere connection: Luna's own ntfy stream, or a UnifiedPush distributor
 * installed on the phone (the ntfy app, say), which keeps one connection for every app. Shown only where one is
 * installed, or one was picked before.
 */
@Composable
internal fun PushDistributorRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val installed = rememberPushDistributors()
    val picked = settings.pushDistributor
    if (installed.isEmpty() && picked.isBlank()) return
    val own = stringResource(Res.string.settings_push_distributor_own)
    val names = buildMap {
        put("", own)
        for (choice in installed) put(choice.packageName, choice.label)
        // Picked before and no longer installed: still the choice, by its package, until another is made.
        if (picked.isNotBlank() && picked !in this) put(picked, picked)
    }
    Divider()
    DeviceChoice(
        title = stringResource(Res.string.settings_push_distributor),
        detail = stringResource(Res.string.moon_device_push_distributor_short),
        full = stringResource(Res.string.settings_push_distributor_detail),
        options = names.keys.toList(),
        picked = if (picked.isBlank()) "" else picked,
        name = { names.getValue(it) },
        icon = Glyphs.Radio,
        onPick = { packageName -> onUpdate { it.copy(pushDistributor = packageName) } },
    )
}
