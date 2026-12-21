package dev.hermeskotlin.android.wear

import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.voice.listen4.Listen4Models
import dev.hermeskotlin.core.wear.WatchOutbox
import dev.hermeskotlin.core.wear.WatchWake5ModelSender
import kotlinx.coroutines.CoroutineScope
import org.koin.core.context.GlobalContext

/**
 * The keyword model's sender for the watch (watchwake5): this phone's listen4 pack (`full` only, which alone talks to
 * the watch), served while the keyword model is picked for the watch. Null without the app's Koin graph.
 */
internal fun watchWake5ModelSender(outbox: WatchOutbox, scope: CoroutineScope): WatchWake5ModelSender? {
    val koin = GlobalContext.getOrNull() ?: return null
    val settings = koin.getOrNull<SettingsStore>() ?: return null
    return WatchWake5ModelSender({ settings.settings.value }, { koin.getOrNull<Listen4Models>()?.keywords }, outbox, scope)
}
