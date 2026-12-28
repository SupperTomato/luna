package dev.hermeskotlin.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * An update the system's own software source brings (a Flatpak's portal): what it is doing, how far it has come, and the
 * keys that go with that. Restarting asks first, as it closes every window.
 */
@Composable
internal fun ManagedUpdateBanner(offer: ManagedUpdateOffer, modifier: Modifier = Modifier) {
    val state = offer.state
    if (state.phase == ManagedUpdatePhase.Idle) return
    var confirming by remember { mutableStateOf(false) }
    val busy = state.phase == ManagedUpdatePhase.Updating || state.phase == ManagedUpdatePhase.Restarting
    val updatable = state.phase == ManagedUpdatePhase.Available || state.phase == ManagedUpdatePhase.Cancelled ||
        state.phase == ManagedUpdatePhase.Failed && (state.failure == ManagedUpdateFailure.Denied || state.failure == ManagedUpdateFailure.Failed)
    AppNotice(
        managedUpdateText(state),
        modifier,
        // One is in already and waits for its restart, while the next can be had.
        detail = if (state.canRestart && state.phase == ManagedUpdatePhase.Available) stringResource(Res.string.managed_update_ready) else null,
        more = { if (state.phase == ManagedUpdatePhase.Updating) state.progress?.let { DoneLine(it) } },
    ) {
        if (updatable) NoticeKey(stringResource(Res.string.common_update), offer.onUpdate)
        if (state.phase == ManagedUpdatePhase.Updating) NoticeKey(stringResource(Res.string.common_cancel), offer.onCancel, variant = ButtonVariant.Ghost)
        if (state.canRestart && !busy && state.failure != ManagedUpdateFailure.RestartFailed) {
            NoticeKey(
                stringResource(Res.string.managed_update_restart),
                onClick = { confirming = true },
                variant = if (updatable) ButtonVariant.Secondary else ButtonVariant.Primary,
            )
        }
        if (!busy) NoticeKey(stringResource(Res.string.common_not_now), offer.onDismiss, variant = ButtonVariant.Ghost)
    }
    Dialog(
        visible = confirming,
        onDismissRequest = { confirming = false },
        title = stringResource(Res.string.managed_update_restart_title),
        message = stringResource(Res.string.managed_update_restart_warning),
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                Button(stringResource(Res.string.common_cancel), onClick = { confirming = false }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.managed_update_restart_now), onClick = { confirming = false; offer.onRestart() })
            }
        },
    )
}

/** What the system's updater is doing, or why it stopped. */
@Composable
private fun managedUpdateText(state: ManagedUpdateState): String = when (state.phase) {
    ManagedUpdatePhase.Available -> stringResource(Res.string.managed_update_available)
    ManagedUpdatePhase.Ready -> stringResource(Res.string.managed_update_ready)
    ManagedUpdatePhase.NoUpdate -> stringResource(Res.string.managed_update_empty)
    ManagedUpdatePhase.Cancelled -> stringResource(Res.string.managed_update_cancelled)
    ManagedUpdatePhase.Updating -> state.progress?.let { stringResource(Res.string.managed_update_progress, it) }
        ?: stringResource(Res.string.managed_update_working)
    ManagedUpdatePhase.Failed -> stringResource(
        when (state.failure) {
            ManagedUpdateFailure.Denied -> Res.string.managed_update_denied
            ManagedUpdateFailure.SystemUpdateRequired -> Res.string.managed_update_system
            ManagedUpdateFailure.Uncertain -> Res.string.managed_update_uncertain
            ManagedUpdateFailure.RestartFailed -> Res.string.managed_update_restart_failed
            ManagedUpdateFailure.Unavailable -> Res.string.managed_update_unavailable
            else -> Res.string.managed_update_failed
        },
    )
    else -> stringResource(Res.string.managed_update_working)
}
