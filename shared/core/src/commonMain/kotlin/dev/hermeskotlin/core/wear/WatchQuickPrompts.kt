package dev.hermeskotlin.core.wear

import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.wearlink.WatchQuickPrompt

/*
 * B1-8: quick-prompt chips on the watch, chosen on the phone. The watch offers some of the composer's saved prompts
 * (Composer3Settings.savedPrompts), picked by id in Settings › Voice › Voice chat › Quick prompts on the watch
 * ([AppSettings.watchQuickPrompts]): one list to keep, edited where prompts already are, and an edit or a deleted
 * prompt reaches the watch with the next status. Nothing is picked by default, so the watch shows no chips.
 */

/**
 * The prompts the watch offers: the picked ones in the composer's own order (so the phone's chips, the watch's list and
 * its tile agree, and reordering them is done where they're edited), each with its label and text, at most
 * [WatchQuickPrompt.MAX].
 */
fun watchQuickPrompts(settings: AppSettings): List<WatchQuickPrompt> {
    val picked = settings.watchQuickPrompts.toSet()
    return settings.composer3.savedPrompts
        .filter { it.id in picked && it.text.isNotBlank() }
        .take(WatchQuickPrompt.MAX)
        .map { WatchQuickPrompt(it.id, it.label.trim().ifBlank { it.text.trim().take(LABEL_FROM_TEXT) }, it.text) }
}

/** [id] picked or unpicked for the watch; a pick past [WatchQuickPrompt.MAX] changes nothing. */
fun AppSettings.withWatchQuickPrompt(id: String, on: Boolean): AppSettings = when {
    !on -> copy(watchQuickPrompts = watchQuickPrompts - id)
    id in watchQuickPrompts || watchQuickPrompts.size >= WatchQuickPrompt.MAX -> this
    else -> copy(watchQuickPrompts = watchQuickPrompts + id)
}

private const val LABEL_FROM_TEXT = 32
