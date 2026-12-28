package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * One thing the gateway can be asked to do, with what that does in a line. How it goes stands under it: the run it started
 * ([action]), what that printed folded away unless it is run to be read ([readsOut]), or what the gateway said ([notice]).
 */
@Composable
internal fun AdminTask(
    icon: ImageVector,
    title: String,
    line: String,
    onClick: () -> Unit,
    enabled: Boolean,
    loading: Boolean,
    danger: Boolean = false,
    action: FollowedAction? = null,
    notice: AdminNotice? = null,
    readsOut: Boolean = false,
) {
    Column {
        AdminRow(
            title, line, icon = icon, danger = danger, enabled = enabled, onClick = onClick,
            end = if (loading || action?.running == true) { { Spinner(Modifier.size(18.dp)) } } else null,
        )
        if (action != null) AdminActionOutcome(action, readsOut = readsOut)
        if (notice != null) AdminSaid(notice)
    }
}

/** How a followed run goes or went, in a sentence under what started it, and what it printed. One that failed shows that at once: the reason is in it. */
@Composable
internal fun AdminActionOutcome(action: FollowedAction, start: Dp = AdminIconWords, readsOut: Boolean = false) {
    val status = action.status
    val failed = !action.running && status?.succeeded != true
    Column {
        AdminOutcome(
            when {
                action.lostTrack -> stringResource(Res.string.gwadmin_action_lost)
                status == null || status.running -> stringResource(Res.string.gwadmin_action_running)
                status.exitCode == 0 -> stringResource(Res.string.gwadmin_action_done)
                else -> stringResource(Res.string.gwadmin_action_failed, status.exitCode?.toString() ?: "?")
            },
            running = action.running,
            failed = failed,
            modifier = Modifier.padding(start = start, end = LunaHermesInset, top = 2.dp, bottom = 6.dp),
        )
        key(failed) { AdminPrinted(status?.lines.orEmpty().takeLast(PRINTED_LINES), start = start, openAtFirst = readsOut || failed) }
    }
}

/** The end of a long log is where it says how it went. */
private const val PRINTED_LINES = 120
