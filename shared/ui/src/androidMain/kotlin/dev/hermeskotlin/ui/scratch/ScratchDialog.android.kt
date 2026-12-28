package dev.hermeskotlin.ui.scratch

import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

internal actual fun scratchDialogProperties() = DialogProperties(
    usePlatformDefaultWidth = false, decorFitsSystemWindows = false, securePolicy = SecureFlagPolicy.SecureOn,
)
