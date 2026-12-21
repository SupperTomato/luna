package dev.hermeskotlin.ui.agents4

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.portal4.BillingState
import dev.hermeskotlin.core.portal4.PlanUsageGauge5
import dev.hermeskotlin.core.portal4.PortalAllowances5
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.admin.AdminAsk
import dev.hermeskotlin.ui.admin.AdminConfirmDialog
import dev.hermeskotlin.ui.admin.rememberAdminConfirm
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/**
 * A usage-window plan's allowances on the Portal page: one bar per allowance with the share used and when it resets,
 * and, when the gateway reports it, the plan's "Keep going on credits" switch, changed only after a question that says
 * it can spend credits. Draws nothing for a plan without usage windows.
 */
@Composable
internal fun PortalAllowances5Rows(billing: BillingState?, busy: Boolean, onKeepGoing: (Boolean) -> Unit) {
    val gauges = PortalAllowances5.gauges(billing)
    if (gauges.isEmpty()) return
    val now = Clock.System.now().toEpochMilliseconds()
    Divider()
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.pa5_title), style = Theme[typography][body], color = Theme[colors][text])
        billing?.planUsage?.pausedReason?.takeIf { it.isNotBlank() }?.let {
            Text(stringResource(Res.string.pa5_paused, it), style = Theme[typography][bodySmall], color = Theme[colors][warning])
        }
        for (gauge in gauges) PortalAllowance5Bar(gauge, now)
    }
    if (!PortalAllowances5.canSwitch(billing)) return
    val on = billing?.keepGoingOnCredits == true
    val confirm = rememberAdminConfirm()
    val title = stringResource(Res.string.pa5_keep_going)
    val turnOn = AdminAsk(title, stringResource(Res.string.pa5_keep_going_on_ask), stringResource(Res.string.pa5_turn_on), destructive = true) { onKeepGoing(true) }
    val turnOff = AdminAsk(title, stringResource(Res.string.pa5_keep_going_off_ask), stringResource(Res.string.pa5_turn_off)) { onKeepGoing(false) }
    Divider()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(value = on, enabled = !busy, role = Role.Switch) { confirm.ask(if (on) turnOff else turnOn) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Theme[typography][body], color = Theme[colors][text])
            Text(stringResource(Res.string.pa5_keep_going_detail), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        Switch(on)
    }
    AdminConfirmDialog(confirm)
}

@Composable
private fun PortalAllowance5Bar(gauge: PlanUsageGauge5, now: Long) {
    val name = when (gauge.label) {
        "day" -> stringResource(Res.string.pa5_day)
        "week" -> stringResource(Res.string.pa5_week)
        "month" -> stringResource(Res.string.pa5_month)
        "top_tier" -> stringResource(Res.string.pa5_top_tier)
        else -> gauge.title.ifBlank { gauge.label }
    }
    val fill = when (gauge.style) {
        "red" -> Theme[colors][danger]
        "yellow" -> Theme[colors][warning]
        else -> Theme[colors][success]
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, style = Theme[typography][bodySmall], color = Theme[colors][text], modifier = Modifier.weight(1f))
            Text(stringResource(Res.string.pa5_used, gauge.usedPercent), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Theme[colors][surface3])) {
            Box(Modifier.fillMaxWidth(gauge.usedPercent / 100f).fillMaxHeight().clip(CircleShape).background(fill))
        }
        reset?.let { Text(it, style = Theme[typography][caption], color = Theme[colors][textTertiary]) }
    }
}
