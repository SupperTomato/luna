package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable

/** A desktop's text menu is the app's own and offers no Web search item (as upstream's draft #737); none is added. */
@Composable
internal actual fun rememberWebSearch(): ((String) -> Unit)? = null
