package dev.hermeskotlin.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.update.AppUpdate
import dev.hermeskotlin.core.update.UpdateChannel
import dev.hermeskotlin.core.update.UpdateChecker
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** A newer release, if one was found, and a way to stop offering it. */
class UpdateOffer private constructor(val update: AppUpdate?, val onDismiss: () -> Unit, val managed: ManagedUpdateOffer?) {
    constructor(update: AppUpdate?, onDismiss: () -> Unit) : this(update, onDismiss, null)
    internal constructor(managed: ManagedUpdateOffer) : this(null, managed.onDismiss, managed)
}

val LocalUpdateOffer = compositionLocalOf { UpdateOffer(null) {} }

/**
 * A desktop's way to install a release itself: fetch the installer and run it. False when it couldn't, and the
 * banner then opens the download in the browser instead.
 */
fun interface UpdateInstaller {
    suspend fun install(update: AppUpdate): Boolean
}

/** Null on a phone, which downloads its APK through the browser. */
val LocalUpdateInstaller = staticCompositionLocalOf<UpdateInstaller?> { null }

/**
 * Checks once per launch for a newer release of [repo] than [version] (both come from the build;
 * a local build has no repo and never checks), unless [enabled] is off in Settings.
 */
@Composable
fun rememberUpdateOffer(repo: String?, version: String?, enabled: Boolean, channel: UpdateChannel = UpdateChannel.Stable): UpdateOffer {
    LocalManagedUpdateOffer.current?.let { return UpdateOffer(it) }
    val checker = koinInject<UpdateChecker>()
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    // The checker asks GitHub at most every six hours (CHECK_INTERVAL_MILLIS), launches in between reading its last answer.
    LaunchedEffect(repo, version, enabled, channel) {
        update = if (enabled && !repo.isNullOrBlank() && version != null) checker.check(repo, version, channel) else null
    }
    return UpdateOffer(update) {
        val dismissed = update ?: return@UpdateOffer
        update = null
        scope.launch { checker.dismiss(dismissed.version) }
    }
}

/**
 * Offers the new release: download the APK, install it (a desktop), or open the release page; or not now.
 */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val offer = LocalUpdateOffer.current
    offer.managed?.let { ManagedUpdateBanner(it, modifier); return }
    val update = offer.update ?: return
    val uriHandler = LocalUriHandler.current
    val installer = LocalUpdateInstaller.current?.takeIf { update.downloadUrl != null }
    val scope = rememberCoroutineScope()
    var installing by remember(update) { mutableStateOf(false) }
    // How far a download that's checked before install has got (UpdateDownload.kt).
    val download = (installer as? VerifyingUpdateInstaller)?.download?.collectAsState()?.value
    AppNotice(
        stringResource(Res.string.update_available, update.version),
        modifier,
        detail = stringResource(Res.string.update_install_hint),
        onDismiss = offer.onDismiss,
        more = { if (download != null) DownloadLine(download) },
    ) {
        NoticeKey(
            when {
                installing -> stringResource(Res.string.update_downloading)
                installer != null -> stringResource(Res.string.common_install)
                update.downloadUrl != null -> stringResource(Res.string.common_download)
                else -> stringResource(Res.string.common_open_release)
            },
            onClick = {
                if (installer == null) {
                    uriHandler.openUri(update.downloadUrl ?: update.pageUrl)
                } else if (!installing) {
                    installing = true
                    scope.launch {
                        if (!installer.install(update)) uriHandler.openUri(update.downloadUrl ?: update.pageUrl)
                        installing = false
                    }
                }
            },
            loading = installing,
        )
        if (update.downloadUrl != null) {
            NoticeKey(
                stringResource(Res.string.update_release_history),
                onClick = {
                    val history = GITHUB_RELEASE_HISTORY.find(update.pageUrl)?.value ?: update.pageUrl
                    uriHandler.openUri(history)
                },
                variant = ButtonVariant.Ghost,
            )
        }
    }
}

/** What the download is doing, in the colour of what that asks of the user, and how far it is while that's known. */
@Composable
private fun DownloadLine(download: UpdateDownload) {
    val words = updateDownloadText(download) ?: return
    val tone = when (download) {
        UpdateDownload.Mismatch, UpdateDownload.Failed -> danger
        UpdateDownload.NeedsPermission -> eclipse
        else -> textSecondary
    }
    // Figures of one width: the words don't shift as the percentage counts up.
    Text(words, style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"), color = Theme[colors][tone])
    (download as? UpdateDownload.Downloading)?.percent?.let { DoneLine(it) }
}

private val GITHUB_RELEASE_HISTORY = Regex("""^https://github\.com/[^/?#]+/[^/?#]+/releases(?=/tag/)""")
