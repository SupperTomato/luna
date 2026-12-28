package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.rpc.SpendBlock
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.core.settings.budgetsAt
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaValueRow
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.stringResource

/** Only a deliberate tap takes a snapshot. Never round a warning up into more spending permission. */
internal fun AppSettings.spendCandidate(key: String?, account: String?): Long? {
    if (key.isNullOrBlank() || account == null || !account.matches(Regex("[0-9a-f]{64}"))) return null
    val amount = budgetsAt(key).monthlyBudgetUsd ?: return null
    if (amount !in 0.01..1_000_000.0) return null
    val cents = (amount * 100).roundToLong()
    if (cents / 100.0 != amount) return null
    return (cents * 10_000).takeUnless { it == ops4Device.spendLimits[key]?.get(account) }
}

/**
 * The limit the gateway itself holds to: a row with what it stands at. The sheet it opens says what the limit covers and
 * how it works, and has the keys that set it to the month's budget and turn it off, which is asked again.
 */
@Composable
internal fun SpendControls86(host: InsightsExtrasHost) {
    val key = host.state.budgetKey
    val account = host.spendAccount
    val settings = LocalAppSettings.current
    val active = if (key == null || account == null) null else settings.ops4Device.spendLimits[key]?.get(account)
    val title = stringResource(Res.string.spend86_title)
    var open by remember(key) { mutableStateOf(false) }
    LunaValueRow(
        title,
        detail = null,
        value = when {
            key == null || account == null -> stringResource(Res.string.chat_usage_subscription_unavailable)
            active == null -> stringResource(Res.string.config_off)
            else -> usd(active / 1_000_000.0)
        },
        onClick = { open = true },
    )
    BottomSheet(open, onDismiss = { open = false }) {
        SheetHeader(title)
        val candidate = settings.spendCandidate(key, account)
        val scroll = rememberScrollState()
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().fadeWhereMore(scroll).verticalScroll(scroll).padding(horizontal = SheetGutter),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (key == null || account == null) {
                Text(stringResource(Res.string.spend86_unavailable), style = Theme[typography][body], color = Theme[colors][textColor])
            } else {
                Text(
                    if (active == null) stringResource(Res.string.spend86_off) else stringResource(Res.string.spend86_active, usd(active / 1_000_000.0)),
                    style = Theme[typography][body],
                    color = Theme[colors][textColor],
                )
                Text(stringResource(Res.string.spend86_scope), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                Text(stringResource(Res.string.spend86_mode), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                // No budget it could be set to.
                if (candidate == null && (active == null || settings.budgetsAt(key).monthlyBudgetUsd != active / 1_000_000.0)) {
                    Text(stringResource(Res.string.spend86_edit), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                }
            }
        }
        var disabling by remember(account, key, active) { mutableStateOf(false) }
        if (candidate != null || active != null) {
            Column(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (disabling) {
                    Text(stringResource(Res.string.spend86_confirm), style = Theme[typography][bodySmall], color = Theme[colors][warning])
                    Button(stringResource(Res.string.spend86_disable), onClick = { host.changeSpend(active, null) }, modifier = Modifier.fillMaxWidth(), variant = ButtonVariant.Danger)
                    // Last, where the key that asked stood: a second tap on that one goes back, not through.
                    Button(stringResource(Res.string.models_usage_cancel), onClick = { disabling = false }, modifier = Modifier.fillMaxWidth(), variant = ButtonVariant.Secondary)
                } else {
                    if (candidate != null) {
                        Button(stringResource(Res.string.spend86_set, usd(candidate / 1_000_000.0)), onClick = { host.changeSpend(active, candidate) }, modifier = Modifier.fillMaxWidth())
                    }
                    if (active != null) {
                        Button(stringResource(Res.string.spend86_disable), onClick = { disabling = true }, modifier = Modifier.fillMaxWidth(), variant = ButtonVariant.Secondary)
                    }
                }
            }
        }
    }
}

/** An admission refusal is local; a price change after queuing arrives via message.complete. */
@Composable
internal fun spendMessage(raw: String): String {
    val block = SpendBlock.entries.firstOrNull { raw == it.message || raw == "SPEND_${it.name.uppercase()}" } ?: return raw
    return stringResource(when (block) {
        SpendBlock.Limit -> Res.string.spend86_limit
        SpendBlock.Pricing -> Res.string.spend86_pricing
        SpendBlock.Usage -> Res.string.spend86_usage
        SpendBlock.Update -> Res.string.spend86_update
        SpendBlock.Unsupported -> Res.string.spend86_unsupported
        SpendBlock.Changed -> Res.string.spend86_changed
    })
}
