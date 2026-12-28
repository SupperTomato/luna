package dev.hermeskotlin.ui.chat

import androidx.compose.runtime.Composable
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Navigation
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.RowMenuItem
import org.jetbrains.compose.resources.stringResource

/**
 * The queued prompt's Steer now, in its long-press menu: the running turn reads it after its current step instead of
 * waiting to end. Null when the gateway doesn't offer it for this prompt. The label is read here, in composition.
 */
@Composable
internal fun steerQueuedMenuItem(onSteerNow: (() -> Unit)?): RowMenuItem? {
    val label = stringResource(Res.string.port2_steer_queued_now)
    return onSteerNow?.let { RowMenuItem(label, Glyphs.Navigation, run = it) }
}
