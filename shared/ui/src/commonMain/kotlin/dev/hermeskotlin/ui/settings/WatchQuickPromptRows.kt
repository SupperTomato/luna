package dev.hermeskotlin.ui.settings

import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.wear.withWatchQuickPrompt
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.wearlink.WatchQuickPrompt
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Voice › Voice chat › On your watch › Quick prompts on the watch (B1-8): which of the composer's saved
 * prompts the watch offers, on its tile (the first three, in the composer's order) and on its own screen (core
 * wear/WatchQuickPrompts.kt). None until picked, in the list the row opens. Starts with its own divider.
 */
@Composable
internal fun WatchQuickPromptRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val saved = settings.composer3.savedPrompts.filter { it.text.isNotBlank() }
    Divider()
    if (saved.isEmpty()) {
        DeviceField(stringResource(Res.string.watchwake5_prompts_title), stringResource(Res.string.watchwake5_prompts_none)) {}
        return
    }
    DeviceMany(
        title = stringResource(Res.string.watchwake5_prompts_title),
        none = stringResource(Res.string.moon_device_none_picked),
        options = saved.map { prompt ->
            // A prompt without a name of its own goes by its first words.
            if (prompt.label.isBlank()) DeviceOption(prompt.id, prompt.text.take(NAME_FROM_TEXT)) else DeviceOption(prompt.id, prompt.label, prompt.text)
        },
        picked = settings.watchQuickPrompts,
        onPick = { id, on -> onUpdate { it.withWatchQuickPrompt(id, on) } },
        note = stringResource(Res.string.watchwake5_prompts_detail, WatchQuickPrompt.MAX, WatchQuickPrompt.TILE),
        most = WatchQuickPrompt.MAX,
    )
}

private const val NAME_FROM_TEXT = 32
