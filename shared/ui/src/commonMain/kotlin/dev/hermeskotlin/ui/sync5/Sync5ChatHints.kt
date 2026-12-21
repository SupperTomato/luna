package dev.hermeskotlin.ui.sync5

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Paperclip
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.sync5.Sync5DraftOffer
import dev.hermeskotlin.core.sync5.Sync5DraftSync
import dev.hermeskotlin.core.sync5.Sync5OpenChat
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * sync5's hook over the open chat (ChatScreen's top column): it tells the shared drafts which chat the composer holds,
 * so a draft from another device is offered there instead of written over what's typed, and draws that offer.
 * Draws nothing without the app's objects (previews, host tests).
 */
@Composable
internal fun Sync5ChatHints(composer: TextFieldState, storedSessionId: String?, profile: String?, files: Int, title: String? = null) {
    val koin = remember { KoinPlatform.getKoinOrNull() }
    val connection = remember(koin) { koin?.getOrNull<GatewayConnection>() } ?: return
    val link by connection.state.collectAsState()
    val gateway = (link as? ConnectionState.Connected)?.gateway
    // The stash (B1-9) acts on this composer, wherever its chat is.
    DisposableEffect(composer, gateway, profile, storedSessionId, title) {
        val target = Sync5StashTarget.Target(composer, gateway?.value, profile, storedSessionId, title)
        Sync5StashTarget.current = target
        onDispose { if (Sync5StashTarget.current === target) Sync5StashTarget.current = null }
    }
    // Composed only once opened: an idle sheet still counts as a modal.
    if (Sync5StashTarget.listOpen) Sync5StashSheet()
    val drafts = remember(koin) { koin?.getOrNull<Sync5DraftSync>() } ?: return
    val filesNow by rememberUpdatedState(files)
    val scope = rememberCoroutineScope()
    if (gateway != null && storedSessionId != null) {
        DisposableEffect(drafts, gateway, profile, storedSessionId) {
            val chat = Sync5OpenChat(
                gateway, profile, storedSessionId,
                typed = { composer.text.toString() },
                files = { filesNow },
                put = { words -> scope.launch { composer.setTextAndPlaceCursorAtEnd(words) } },
            )
            drafts.open = chat
            onDispose { if (drafts.open === chat) drafts.open = null }
        }
        LaunchedEffect(drafts, gateway, profile, storedSessionId) { drafts.syncSoon() }
    }
    val offer by drafts.offer.collectAsState()
    val shown = offer?.takeIf { gateway != null && storedSessionId != null && it.key == drafts.open?.key }
    if (shown != null) Sync5DraftOfferCard(shown, onUse = { drafts.accept(shown) }, onDismiss = { drafts.dismiss(shown) })
}

/** A draft from another device for this chat: its start, Use it and Keep mine; or only that its files stayed there. */
@Composable
internal fun Sync5DraftOfferCard(offer: Sync5DraftOffer, onUse: () -> Unit, onDismiss: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Column(
        Modifier
            .padding(horizontal = 14.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .background(Theme[colors][surfaceElevated], shape)
            .border(1.dp, Theme[colors][strokeStrong], shape)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val words = offer.text
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            UnstyledIcon(
                if (words != null) Lucide.MonitorSmartphone else Lucide.Paperclip,
                contentDescription = null,
                tint = Theme[colors][accentText],
                modifier = Modifier.padding(top = 2.dp).size(16.dp),
            )
            Column(Modifier.weight(1f).padding(end = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (words != null) {
                    Text(stringResource(Res.string.port5_sync5_draft_offer_title), style = Theme[typography][label], color = Theme[colors][text])
                    Text(
                        words.ifBlank { stringResource(Res.string.port5_sync5_draft_offer_empty) },
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][textSecondary],
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (offer.files > 0) {
                    Text(
                        stringResource(Res.string.port5_sync5_draft_files, offer.files),
                        style = Theme[typography][caption],
                        color = Theme[colors][textSecondary],
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (words != null) {
                Button(stringResource(Res.string.port5_sync5_draft_keep), onClick = onDismiss, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                Button(stringResource(Res.string.port5_sync5_draft_use), onClick = onUse, size = ButtonSize.Small)
            } else {
                Button(stringResource(Res.string.port5_sync5_draft_ok), onClick = onDismiss, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            }
        }
    }
}
