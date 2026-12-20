package dev.hermeskotlin.ui.replycards

import androidx.compose.runtime.Composable

/**
 * The desktop has no sandbox for live cards yet: its browser (DesktopWeb, JCEF) draws inline widgets but offers no
 * hidden page the app can message. A live card is drawn as written, with its starting values; nothing runs.
 */
@Composable
internal actual fun rememberCardRuntime5(): CardRuntime5? = null
