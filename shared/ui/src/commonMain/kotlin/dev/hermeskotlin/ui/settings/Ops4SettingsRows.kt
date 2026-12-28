package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.gateway.GatewayList
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.ops4.Ops4DeviceSettings
import dev.hermeskotlin.core.ops4.Ops4HostAlert
import dev.hermeskotlin.core.ops4.Ops4HostAlertState
import dev.hermeskotlin.core.ops4.Ops4HostAlertStore
import dev.hermeskotlin.core.ops4.Ops4HostMetric
import dev.hermeskotlin.core.ops4.Ops4HostRule
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Minus
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.SlidersHorizontal
import dev.hermeskotlin.ui.backup.rememberNotificationAccess
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Settings › Chats › Models and usage: the iteration meter and the scheduled-jobs chip (round 4, ops4). */
@Composable
internal fun Ops4ChatSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    SwitchRow(
        title = stringResource(Res.string.ops4_settings_meter),
        detail = stringResource(Res.string.moon_device_steps_short),
        checked = settings.ops4.iterationMeter,
        onCheckedChange = { on -> onUpdate { it.copy(ops4 = it.ops4.copy(iterationMeter = on)) } },
    )
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ops4_settings_jobs_chip),
        short = stringResource(Res.string.moon_device_jobs_short),
        full = stringResource(Res.string.ops4_settings_jobs_chip_detail),
        checked = settings.ops4.chatJobsChip,
        onCheckedChange = { on -> onUpdate { it.copy(ops4 = it.ops4.copy(chatJobsChip = on)) } },
    )
}

/**
 * Settings › Notifications: host health alerts (phone only; off by default). On, it asks for notifications if the
 * app may not post them, and shows the open alerts with Acknowledge, Snooze and Undo, the gateways to watch and the
 * rules.
 */
@Composable
internal fun Ops4HostAlertsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    if (isDesktop) return
    val koin = remember { runCatching { KoinPlatform.getKoinOrNull() }.getOrNull() }
    val gateways by remember { koin?.getOrNull<GatewayRepository>()?.list ?: MutableStateFlow(GatewayList()) }.collectAsState()
    val store = remember { koin?.getOrNull<Ops4HostAlertStore>() }
    val alerts by remember { store?.state ?: MutableStateFlow(Ops4HostAlertState()) }.collectAsState()
    Ops4HostAlertsContent(settings, onUpdate, gateways, alerts, store)
}

/** The rows themselves, from what they show: drawn alone by the snapshots. */
@Composable
internal fun Ops4HostAlertsContent(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    gateways: GatewayList,
    alerts: Ops4HostAlertState,
    store: Ops4HostAlertStore?,
) {
    val device = settings.ops4Device
    val access = rememberNotificationAccess()
    fun change(transform: (Ops4DeviceSettings) -> Ops4DeviceSettings) = onUpdate { it.copy(ops4Device = transform(it.ops4Device)) }
    Divider()
    DeviceSwitch(
        title = stringResource(Res.string.ops4_host_alerts),
        short = stringResource(Res.string.moon_device_host_short),
        full = stringResource(Res.string.ops4_host_alerts_detail),
        checked = device.hostAlerts,
        onCheckedChange = { on ->
            if (on && !access.allowed) access.ask()
            change { it.copy(hostAlerts = on) }
        },
        cost = stringResource(Res.string.moon_device_host_cost),
    )
    if (!device.hostAlerts) return
    if (!access.allowed) DeviceNeed(stringResource(Res.string.moon_device_needs_android), stringResource(Res.string.phone_allow), onClick = access.openSettings)
    val scope = rememberCoroutineScope()
    for (alert in alerts.open) {
        Divider()
        OpenAlert(
            alert,
            where = gateways.gateways.firstOrNull { it.url == alert.gateway }?.label ?: alert.gateway.substringAfter("://"),
            onAcknowledge = { scope.launch { store?.acknowledge(alert.gateway, alert.metric) } },
            onSnooze = { scope.launch { store?.snooze(alert.gateway, alert.metric, kotlin.time.Clock.System.now().toEpochMilliseconds() + SNOOZE_MS) } },
            onUndo = { scope.launch { store?.undo(alert.gateway, alert.metric) } },
        )
    }
    if (gateways.ordered.isNotEmpty() && gateways.ordered.none { it.url in device.hostAlertGateways }) {
        DeviceNeed(stringResource(Res.string.moon_device_host_pick))
    }
    for (gateway in gateways.ordered) {
        Divider()
        DeviceWorldSwitch(
            name = gateway.label,
            detail = stringResource(Res.string.ops4_host_gateway_detail),
            checked = gateway.url in device.hostAlertGateways,
            onCheckedChange = { on ->
                change { it.copy(hostAlertGateways = if (on) (it.hostAlertGateways + gateway.url).distinct() else it.hostAlertGateways - gateway.url) }
            },
        )
    }
    for (metric in Ops4HostMetric.entries) {
        val rule = ruleOf(device, metric)
        Divider()
        SwitchRow(
            title = stringResource(metric.nameRes),
            detail = if (metric == Ops4HostMetric.Unreachable) {
                stringResource(Res.string.ops4_host_rule_unreachable, rule.alertMinutes)
            } else {
                stringResource(Res.string.ops4_host_rule, rule.threshold, rule.alertMinutes, rule.clearMinutes)
            },
            checked = rule.on,
            onCheckedChange = { on -> change { withRule(it, metric, rule.copy(on = on)) } },
        )
    }
    if (Ops4HostMetric.entries.any { ruleOf(device, it).on }) {
        var changing by remember { mutableStateOf(false) }
        Divider()
        ActionRow(stringResource(Res.string.moon_device_host_limits), Glyphs.SlidersHorizontal) { changing = true }
        LimitsSheet(changing, device, onDismiss = { changing = false }) { metric, rule -> change { withRule(it, metric, rule) } }
    }
}

private fun ruleOf(device: Ops4DeviceSettings, metric: Ops4HostMetric): Ops4HostRule = when (metric) {
    Ops4HostMetric.Cpu -> device.hostCpu
    Ops4HostMetric.Memory -> device.hostMemory
    Ops4HostMetric.Disk -> device.hostDisk
    Ops4HostMetric.Unreachable -> device.hostUnreachable
}

private fun withRule(device: Ops4DeviceSettings, metric: Ops4HostMetric, rule: Ops4HostRule): Ops4DeviceSettings = when (metric) {
    Ops4HostMetric.Cpu -> device.copy(hostCpu = rule)
    Ops4HostMetric.Memory -> device.copy(hostMemory = rule)
    Ops4HostMetric.Disk -> device.copy(hostDisk = rule)
    Ops4HostMetric.Unreachable -> device.copy(hostUnreachable = rule)
}

private val Ops4HostMetric.nameRes: StringResource
    get() = when (this) {
        Ops4HostMetric.Cpu -> Res.string.ops4_host_metric_cpu
        Ops4HostMetric.Memory -> Res.string.ops4_host_metric_memory
        Ops4HostMetric.Disk -> Res.string.ops4_host_metric_disk
        Ops4HostMetric.Unreachable -> Res.string.ops4_host_metric_unreachable
    }

/** The figures of every rule that is on, each with its steps: how high, for how long, and how long until it clears. */
@Composable
private fun LimitsSheet(visible: Boolean, device: Ops4DeviceSettings, onDismiss: () -> Unit, onRule: (Ops4HostMetric, Ops4HostRule) -> Unit) {
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        SheetHeader(stringResource(Res.string.moon_device_host_limits))
        Column(Modifier.weight(1f, fill = false).verticalScrollWithBar().padding(bottom = 20.dp)) {
            for (metric in Ops4HostMetric.entries) {
                val rule = ruleOf(device, metric)
                if (rule.on) SheetSection(stringResource(metric.nameRes)) { RuleSteps(metric, rule) { onRule(metric, it) } }
            }
        }
    }
}

@Composable
private fun RuleSteps(metric: Ops4HostMetric, rule: Ops4HostRule, onChange: (Ops4HostRule) -> Unit) {
    val unreachable = metric == Ops4HostMetric.Unreachable
    if (!unreachable) {
        StepRow(
            stringResource(Res.string.ops4_host_step_threshold, rule.threshold),
            onLess = { onChange(rule.copy(threshold = (rule.threshold - 5).coerceAtLeast(50))) },
            onMore = { onChange(rule.copy(threshold = (rule.threshold + 5).coerceAtMost(99))) },
        )
    }
    StepRow(
        stringResource(Res.string.ops4_host_step_after, rule.alertMinutes),
        onLess = { onChange(rule.copy(alertMinutes = stepMinutes(rule.alertMinutes, -1))) },
        onMore = { onChange(rule.copy(alertMinutes = stepMinutes(rule.alertMinutes, 1))) },
    )
    if (!unreachable) {
        StepRow(
            stringResource(Res.string.ops4_host_step_clear, rule.clearMinutes),
            onLess = { onChange(rule.copy(clearMinutes = stepMinutes(rule.clearMinutes, -1))) },
            onMore = { onChange(rule.copy(clearMinutes = stepMinutes(rule.clearMinutes, 1))) },
        )
    }
}

/** The minutes a rule waits, in the steps a 15-minute check can tell apart. */
internal val OPS4_MINUTE_STEPS = listOf(0, 15, 30, 45, 60, 90, 120, 180, 240)

internal fun stepMinutes(current: Int, direction: Int): Int {
    val at = OPS4_MINUTE_STEPS.indexOfFirst { it >= current }.let { if (it < 0) OPS4_MINUTE_STEPS.lastIndex else it }
    return OPS4_MINUTE_STEPS[(at + direction).coerceIn(0, OPS4_MINUTE_STEPS.lastIndex)]
}

/** One figure in its words, and the two keys that move it: every rule's keys line up in one column. */
@Composable
private fun StepRow(words: String, onLess: () -> Unit, onMore: () -> Unit) {
    // The last key's glyph, not its touch target, ends on the sheet's margin.
    Row(Modifier.fillMaxWidth().padding(start = SheetGutter, end = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(words, style = Theme[typography][body], color = Theme[colors][text], modifier = Modifier.weight(1f))
        IconButton(Glyphs.Minus, contentDescription = stringResource(Res.string.ops4_host_less, words), onClick = onLess)
        IconButton(Glyphs.Plus, contentDescription = stringResource(Res.string.ops4_host_more, words), onClick = onMore)
    }
}

/** An alert open now: what runs high and [where], with the keys that quieten it, or Undo once one of them was tapped. */
@Composable
private fun OpenAlert(alert: Ops4HostAlert, where: String, onAcknowledge: () -> Unit, onSnooze: () -> Unit, onUndo: () -> Unit) {
    val answered = alert.track.acknowledged || alert.track.snoozedUntil != null
    val state = when {
        alert.track.acknowledged -> stringResource(Res.string.ops4_host_acknowledged)
        alert.track.snoozedUntil != null -> stringResource(Res.string.ops4_host_snoozed)
        alert.metric == Ops4HostMetric.Unreachable -> stringResource(Res.string.ops4_host_unreachable_now)
        else -> stringResource(Res.string.ops4_host_value_now, alert.track.value?.toInt() ?: 0)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhaseMark(if (answered) 0f else 1f, Modifier.padding(top = 5.dp), tone = if (answered) PhaseTone.Quiet else PhaseTone.NeedsYou)
            Text(stringResource(Res.string.ops4_host_open, stringResource(alert.metric.nameRes), where), style = lunaRowWords, color = Theme[colors][text])
        }
        Text(state, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(start = StatusWordsStart))
        FlowRow(
            Modifier.padding(start = StatusWordsStart, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (answered) {
                Button(stringResource(Res.string.ops4_host_undo), onClick = onUndo, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            } else {
                Button(stringResource(Res.string.ops4_host_ack), onClick = onAcknowledge, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                Button(stringResource(Res.string.ops4_host_snooze), onClick = onSnooze, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
            }
        }
    }
}

/** How long Snooze keeps an alert quiet. */
private const val SNOOZE_MS = 60 * 60_000L
