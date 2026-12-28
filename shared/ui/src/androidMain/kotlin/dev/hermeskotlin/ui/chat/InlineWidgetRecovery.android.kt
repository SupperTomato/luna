package dev.hermeskotlin.ui.chat

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.ui.replycards.CardKeys
import dev.hermeskotlin.ui.replycards.CardProse
import dev.hermeskotlin.ui.replycards.CardQuiet
import dev.hermeskotlin.ui.replycards.ReplyCardPadding
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Shown in place of a widget when the phone's Android System WebView is too old to isolate it: an Update WebView
 * button that opens the provider's store listing (or the system's update settings for the built-in provider) and a
 * Retry that checks the provider again without fetching the widget again.
 */
@Composable
internal fun WidgetWebViewRecovery(openUpdate: () -> Boolean, onRetry: () -> Unit) {
    var updateFailed by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ReplyCardPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CardProse(stringResource(Res.string.portmedia_widget_needs_webview))
        if (updateFailed) CardQuiet(stringResource(Res.string.portmedia_widget_update_unavailable))
        CardKeys(Modifier.padding(top = 10.dp)) {
            val key = Modifier.heightIn(min = 48.dp)
            Button(
                stringResource(Res.string.portmedia_widget_update_action),
                onClick = { updateFailed = !openUpdate() },
                modifier = key,
            )
            Button(
                stringResource(Res.string.chat_retry),
                onClick = {
                    updateFailed = false
                    onRetry()
                },
                modifier = key,
                variant = ButtonVariant.Secondary,
            )
        }
    }
}

/** The intents to try, in order, to update the WebView provider [providerPackage]. */
internal fun webViewUpdateIntents(providerPackage: String?): List<Intent> {
    // The Android Open Source Project provider comes with the system image: only a system update changes it.
    if (providerPackage == "com.android.webview") {
        return listOf(Intent("android.settings.SYSTEM_UPDATE_SETTINGS"), Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
    }
    val packageId = Uri.encode(providerPackage ?: "com.google.android.webview")
    return listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageId")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageId")),
    )
}

/** Opens the first of [webViewUpdateIntents] something handles; false when nothing does. */
internal fun openWebViewUpdate(context: Context, providerPackage: String?): Boolean =
    webViewUpdateIntents(providerPackage).any { intent ->
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
