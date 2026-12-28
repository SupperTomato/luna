package dev.hermeskotlin.ui.agents4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.portal4.BillingState
import dev.hermeskotlin.core.portal4.PlanUsageGauge5
import dev.hermeskotlin.core.portal4.PortalAllowances5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmDialog
import dev.hermeskotlin.ui.admin.LunaHermesInset
import dev.hermeskotlin.ui.admin.LunaHermesLabel
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.chat.ShareLine
import dev.hermeskotlin.ui.chat.tabular
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.SwitchRow
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * A usage-window plan's allowances on the Portal page: how much of each is used and when it starts again, and, when the
 * gateway reports it, the plan's "Keep going on credits" switch, changed only after a question that says it can spend
 * credits. Draws nothing for a plan without usage windows.
 */
@Composable
internal fun PortalAllowances5Rows(billing: BillingState?, busy: Boolean, onKeepGoing: (Boolean) -> Unit) {
    val gauges = PortalAllowances5.gauges(billing)
    if (gauges.isEmpty()) return
    val now = Clock.System.now().toEpochMilliseconds()
    LunaHermesLabel(stringResource(Res.string.pa5_title), Modifier.padding(top = 22.dp))
    Column(
        Modifier.fillMaxWidth().padding(start = LunaHermesInset, end = LunaHermesInset, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        billing?.planUsage?.pausedReason?.takeIf { it.isNotBlank() }?.let {
            Text(stringResource(Res.string.pa5_paused, it), style = Theme[typography][bodySmall], color = Theme[colors][warning])
        }
        for (gauge in gauges) Allowance(gauge, now)
    }
    if (!PortalAllowances5.canSwitch(billing)) return
    val on = billing?.keepGoingOnCredits == true
    val confirm = rememberAdminConfirm()
    val title = stringResource(Res.string.pa5_keep_going)
    val turnOn = AdminAsk(title, stringResource(Res.string.pa5_keep_going_on_ask), stringResource(Res.string.pa5_turn_on), destructive = true) { onKeepGoing(true) }
    val turnOff = AdminAsk(title, stringResource(Res.string.pa5_keep_going_off_ask), stringResource(Res.string.pa5_turn_off)) { onKeepGoing(false) }
    SwitchRow(title, stringResource(Res.string.pa5_keep_going_detail), checked = on, onCheckedChange = { confirm.ask(if (on) turnOff else turnOn) }, enabled = !busy)
    AdminConfirmDialog(confirm)
}

/** One allowance: its name with the share used at the line's end, that share as a thin line, and when it starts again. One node for a screen reader. */
@Composable
private fun Allowance(gauge: PlanUsageGauge5, now: Long) {
    val name = when (gauge.label) {
        "day" -> stringResource(Res.string.pa5_day)
        "week" -> stringResource(Res.string.pa5_week)
        "month" -> stringResource(Res.string.pa5_month)
        "top_tier" -> stringResource(Res.string.pa5_top_tier)
        else -> gauge.title.ifBlank { gauge.label }
    }
    val ink = when (gauge.style) {
        "red" -> Theme[colors][danger]
        "yellow" -> Theme[colors][warning]
        else -> Theme[colors][accent]
    }
    val reset = PortalAllowances5.resetIn(gauge.resetsAtMs, now)?.let { (count, unit) ->
        stringResource(
            when (unit) {
                PortalAllowances5.ResetUnit.Minutes -> Res.string.pa5_resets_minutes
                PortalAllowances5.ResetUnit.Hours -> Res.string.pa5_resets_hours
                PortalAllowances5.ResetUnit.Days -> Res.string.pa5_resets_days
            },
            count.toInt(),
        )
    }
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Beside(
            start = { Text(name, style = lunaRowWords, color = Theme[colors][text]) },
            end = { Text(stringResource(Res.string.pa5_used, gauge.usedPercent), style = Theme[typography][bodySmall].tabular(), color = Theme[colors][textSecondary]) },
            modifier = Modifier.fillMaxWidth(),
        )
        ShareLine(gauge.usedPercent / 100f, ink)
        reset?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
    }
}
