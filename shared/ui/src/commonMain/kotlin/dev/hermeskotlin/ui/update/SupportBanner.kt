package dev.hermeskotlin.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import dev.hermeskotlin.core.update.SupportNotice
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.REPO_URL
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Whether to ask for a star, and a way to stop asking. */
class SupportOffer(val show: Boolean, val onDismiss: () -> Unit)

val LocalSupportOffer = compositionLocalOf { SupportOffer(false) {} }

/** Asks once per launch whether the support card is due (see [SupportNotice]). */
@Composable
fun rememberSupportOffer(): SupportOffer {
    val notice = koinInject<SupportNotice>()
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = notice.pending() }
    return SupportOffer(show) {
        show = false
        scope.launch { notice.dismiss() }
    }
}

/**
 * Asks, once, for a star on GitHub. The link or the close button ends it. Its key isn't lit: it's a request, and the
 * page under it has its own.
 */
@Composable
fun SupportBanner(modifier: Modifier = Modifier) {
    val offer = LocalSupportOffer.current
    if (!offer.show) return
    val uriHandler = LocalUriHandler.current
    AppNotice(
        stringResource(Res.string.support_card_title),
        modifier,
        detail = stringResource(Res.string.support_card_detail),
        onDismiss = offer.onDismiss,
    ) {
        NoticeKey(
            stringResource(Res.string.support_card_star),
            onClick = {
                uriHandler.openUri(REPO_URL)
                offer.onDismiss()
            },
            variant = ButtonVariant.Secondary,
            accessibleLabel = stringResource(Res.string.settings_support_star),
        )
    }
}
