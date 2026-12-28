package dev.hermeskotlin.ui.backup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import dev.hermeskotlin.core.backup.GatewayBackupEntry
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.update.AppNotice
import dev.hermeskotlin.ui.update.NoticeKey
import org.jetbrains.compose.resources.stringResource

/** The backup found on the gateway just signed in to, with what its card's two answers do; [entry] null: none. */
class BackupOfferCard(val entry: GatewayBackupEntry?, val onRestore: () -> Unit = {}, val onDismiss: () -> Unit = {})

val LocalBackupOffer = compositionLocalOf { BackupOfferCard(null) }

/**
 * Says, once after a sign-in, that the gateway holds a backup from another device, with that device's world as the
 * gateway's list of backups shows it: Restore opens its preview, Not now leaves it.
 */
@Composable
fun BackupOfferBanner(modifier: Modifier = Modifier) {
    val offer = LocalBackupOffer.current
    val entry = offer.entry ?: return
    val device = entry.deviceLabel()
    val day = backupDay(entry.madeAtMillis())
    AppNotice(
        if (day.isEmpty()) stringResource(Res.string.backup_offer_undated, device) else stringResource(Res.string.backup_offer, device, day),
        modifier,
        world = device,
    ) {
        NoticeKey(stringResource(Res.string.backup_restore), onClick = offer.onRestore)
        NoticeKey(stringResource(Res.string.common_not_now), onClick = offer.onDismiss, variant = ButtonVariant.Ghost)
    }
}
