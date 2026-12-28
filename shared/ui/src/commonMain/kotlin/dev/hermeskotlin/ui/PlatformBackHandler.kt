package dev.hermeskotlin.ui

import androidx.compose.runtime.Composable

/** System back gesture/button. No-op on platforms without one. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/**
 * [PlatformBackHandler] for a screen that follows the finger: [onProgress] says how far a back swipe has come, 0 to 1, and
 * 0 again when it is let go without going back. Where back is a key or a button there is no progress, only [onBack].
 */
@Composable
expect fun PlatformBackSwipe(enabled: Boolean, onProgress: (Float) -> Unit, onBack: () -> Unit)
