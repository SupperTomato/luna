package dev.hermeskotlin.ui.chat

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

// Web search in the chat's selection menu (upstream draft #737, MIT): the selection goes to the phone's search app.

@Composable
internal actual fun rememberWebSearch(): ((String) -> Unit)? {
    val context = LocalContext.current
    return remember(context) { { text -> context.searchTheWeb(text) } }
}

/**
 * Searches for [text] with the search app the phone uses for web searches (the one the user set or picks). Only
 * when no app takes that does it open a search page in the default browser.
 */
internal fun Context.searchTheWeb(text: String) {
    try {
        startActivity(webSearchIntent(text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        runCatching { startActivity(webSearchUrlIntent(text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** The intent the system's own Web search item sends, with [text] as its query. */
internal fun webSearchIntent(text: String): Intent =
    Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text)

/** Where a search goes when the phone has no app for [Intent.ACTION_WEB_SEARCH]: a search page in the browser. */
internal fun webSearchUrlIntent(text: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(text)))
