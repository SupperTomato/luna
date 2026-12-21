package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.wear.withWatchQuickPrompt
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.wearlink.WatchQuickPrompt
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp

/**
 * Settings › Voice › Voice chat › Talk on the watch › Quick prompts on the watch (B1-8): which of the composer's saved
 * prompts the watch offers, as chips on its tile (the first three, in the composer's order) and on its own screen (core wear/WatchQuickPrompts.kt).
 * None until picked. Starts with its own divider.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WatchQuickPromptRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val saved = settings.composer3.savedPrompts.filter { it.text.isNotBlank() }
    val picked = settings.watchQuickPrompts.filter { id -> saved.any { it.id == id } }
    Divider()
    Field(
        stringResource(Res.string.watchwake5_prompts_title),
        detail = if (saved.isEmpty()) stringResource(Res.string.watchwake5_prompts_none)
        else stringResource(Res.string.watchwake5_prompts_detail, WatchQuickPrompt.MAX, WatchQuickPrompt.TILE),
        value = if (picked.isEmpty()) null else stringResource(Res.string.watchwake5_prompts_count, picked.size),
    ) {
        if (saved.isNotEmpty()) {
            // Each chip sits in a full-height touch target, which already spaces the rows.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (prompt in saved) {
                    val on = prompt.id in picked
                    Chip(
                        text = prompt.label.ifBlank { prompt.text.take(32) },
                        selected = on,
                        onClick = { onUpdate { it.withWatchQuickPrompt(prompt.id, !on) } },
                    )
                }
            }
        }
    }
}
