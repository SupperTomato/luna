package dev.hermeskotlin.ui

import android.content.ActivityNotFoundException
import androidx.activity.result.ActivityResultLauncher
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.wallpaper_dialog_failed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** DocumentsUI may be missing or disabled. A work profile may also forbid this particular picker. */
internal fun <I> ActivityResultLauncher<I>.launchPicker(input: I, unavailable: () -> Unit) {
    try {
        launch(input)
    } catch (_: ActivityNotFoundException) {
        unavailable()
    } catch (_: SecurityException) {
        unavailable()
    }
}

/** Report a launch failure through the same channel as a read failure, not as an empty selection. */
internal fun <I> ActivityResultLauncher<I>.launchPicker(input: I, scope: CoroutineScope, onError: (String) -> Unit) {
    launchPicker(input) { scope.launch { onError(getString(Res.string.wallpaper_dialog_failed)) } }
}
