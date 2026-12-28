package dev.hermeskotlin.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import kotlinx.coroutines.CancellationException

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

@Composable
actual fun PlatformBackSwipe(enabled: Boolean, onProgress: (Float) -> Unit, onBack: () -> Unit) = PredictiveBackHandler(enabled) { swipe ->
    try {
        swipe.collect { onProgress(it.progress) }
    } catch (e: CancellationException) {
        onProgress(0f)
        throw e
    }
    onBack()
}
