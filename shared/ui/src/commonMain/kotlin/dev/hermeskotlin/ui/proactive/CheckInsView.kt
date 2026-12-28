package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.cron.CronApi
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.proactive.ProactiveAutonomy
import dev.hermeskotlin.core.proactive.ProactiveCheckInPlan
import dev.hermeskotlin.core.proactive.ProactiveCheckInTrouble
import dev.hermeskotlin.core.proactive.ProactiveCheckIns
import dev.hermeskotlin.core.proactive.ProactiveModel
import dev.hermeskotlin.core.proactive.ProactivePace
import dev.hermeskotlin.core.proactive.ProactivePreferences
import dev.hermeskotlin.core.proactive.ProactiveSlot
import dev.hermeskotlin.core.proactive.ProactiveStore
import dev.hermeskotlin.core.proactive.proactiveCheckInTrouble
import dev.hermeskotlin.core.proactive.proactiveGatewayClock
import dev.hermeskotlin.core.proactive.proactiveNextCheckIn
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.LunaFeedLabel
import dev.hermeskotlin.ui.inbox.LunaFeedLine
import dev.hermeskotlin.ui.inbox.LunaFeedSkeleton
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.readableScheduleText
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.Field
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What saving the check-ins will do on the gateway: jobs to make, change and delete. */
internal data class CheckInChanges(
    val create: List<ProactiveSlot>,
    val update: List<ProactiveSlot>,
    val delete: List<ProactiveSlot>,
    /** Slots switched on that can't run: their time is in quiet hours. */
    val blocked: List<ProactiveSlot>,
) {
    val none: Boolean get() = create.isEmpty() && update.isEmpty() && delete.isEmpty()
}

/** What [plan] (the slots switched on in it) changes about the gateway's [jobs]. */
internal fun checkInChanges(plan: ProactiveCheckInPlan, jobs: Map<ProactiveSlot, CronJob>): CheckInChanges {
    val on = plan.slots.keys
    val runnable = on.filter { ProactiveCheckIns.schedule(it, plan) != null }
    return CheckInChanges(
        create = runnable.filter { it !in jobs },
        update = runnable.filter { it in jobs },
        delete = jobs.keys.filter { it !in runnable },
        blocked = on.filter { it !in runnable },
    )
}

/**
 * The check-ins: morning, midday and evening, and a radar that looks in through the active hours; on which days,
 * quiet hours, whether they may act or only prepare, and the user's preferences in four parts. Saved as ordinary
 * cron jobs after a confirmation (each run is a paid model turn); a check-in stays silent unless something needs the
 * user. The line under the page's name says when the next one is, on the gateway's clock; what went wrong with any
 * lately comes first on the page.
 */
@Composable
internal fun CheckInsView(gateway: GatewayUrl, onBack: () -> Unit) {
    val cron = remember { proactiveKoin<CronApi>() } ?: return TodayUnavailable(TodayTab.CheckIns, onBack)
    val store = remember { proactiveKoin<ProactiveStore>() }
    val appSettings = rememberProactiveSettingsStore()?.settings?.value ?: AppSettings()
    val scope = rememberCoroutineScope()
    var jobs by remember(gateway) { mutableStateOf<Map<ProactiveSlot, CronJob>?>(null) }
    var offline by remember { mutableStateOf(false) }
    var loads by remember { mutableIntStateOf(0) }
    var plan by remember(gateway) { mutableStateOf(ProactiveCheckInPlan(quietFrom = appSettings.quietFrom, quietUntil = appSettings.quietUntil)) }
    var confirm by remember { mutableStateOf<CheckInChanges?>(null) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var pausedUntil by remember(gateway) { mutableStateOf(0L) }
    val tell = remember { TextFieldState() }
    val never = remember { TextFieldState() }
    val whenField = remember { TextFieldState() }
    val how = remember { TextFieldState() }

    LaunchedEffect(gateway, loads) {
        when (val listed = cron.jobs(gateway)) {
            is ApiResult.Success -> {
                val found = ProactiveCheckIns.find(listed.value)
                jobs = found
                offline = false
                pausedUntil = store?.checkInsPausedUntil(gateway.value) ?: 0
                // Paused from here until tomorrow, and tomorrow has come: they go on again.
                if (pausedUntil in 1..proactiveNow()) {
                    found.values.filter { it.paused }.forEach { cron.resume(gateway, it.id, it.profile) }
                    store?.setCheckInsPausedUntil(gateway.value, 0)
                    pausedUntil = 0
                    loads++
                }
                if (loads == 0 || found.isNotEmpty()) {
                    plan = ProactiveCheckIns.planOf(found, plan)
                    tell.setTextAndPlaceCursorAtEnd(plan.preferences.tellMe)
                    never.setTextAndPlaceCursorAtEnd(plan.preferences.never)
                    whenField.setTextAndPlaceCursorAtEnd(plan.preferences.`when`)
                    how.setTextAndPlaceCursorAtEnd(plan.preferences.how)
                }
            }
            else -> offline = true
        }
    }
    val current = jobs
    if (offline) return TodaySubpage(TodayTab.CheckIns, onBack, scrolls = false) { TodayOffline(onRetry = { loads++ }) }
    TodaySubpage(TodayTab.CheckIns, onBack, subtitle = if (current == null) stringResource(Res.string.luna_today_checkins_detail) else checkInsStanding(current)) {
        if (current == null) LunaFeedSkeleton(cards = 2, rows = 3, inset = false) else {
            CheckInTroubles(current)
            TodayNote(stringResource(Res.string.proactive_checkins_where))
            if (current.isNotEmpty()) CheckInPause(current, pausedUntil, busy, onPause = {
                scope.launch {
                    busy = true
                    current.values.filter { !it.paused }.forEach { cron.pause(gateway, it.id, it.profile) }
                    store?.setCheckInsPausedUntil(gateway.value, nextMidnight())
                    busy = false
                    loads++
                }
            }, onResume = {
                scope.launch {
                    busy = true
                    current.values.filter { it.paused }.forEach { cron.resume(gateway, it.id, it.profile) }
                    store?.setCheckInsPausedUntil(gateway.value, 0)
                    busy = false
                    loads++
                }
            })
            CheckInTimes(plan, onPlan = { plan = it })
            LunaFeedLabel(stringResource(Res.string.proactive_checkins_prefs), Modifier.padding(top = 18.dp))
            TodayNote(stringResource(Res.string.proactive_checkins_prefs_detail))
            Column(Modifier.fillMaxWidth().padding(horizontal = LunaFeedInset, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TextField(tell, label = stringResource(Res.string.proactive_prefs_tell), singleLine = false, maxLines = 6)
                TextField(never, label = stringResource(Res.string.proactive_prefs_never), singleLine = false, maxLines = 6)
                TextField(whenField, label = stringResource(Res.string.proactive_prefs_when), singleLine = false, maxLines = 4)
                TextField(how, label = stringResource(Res.string.proactive_prefs_how), singleLine = false, maxLines = 4)
            }
            TodayNote(stringResource(Res.string.proactive_checkins_paid), Modifier.padding(top = 6.dp))
            TodayProblem(problem)
            Button(
                stringResource(Res.string.proactive_checkins_save),
                loading = busy,
                enabled = !busy,
                modifier = Modifier.padding(horizontal = LunaFeedInset, vertical = 8.dp).widthIn(max = 480.dp).fillMaxWidth(),
                onClick = {
                    plan = plan.copy(preferences = ProactivePreferences(tell.text.toString(), never.text.toString(), whenField.text.toString(), how.text.toString()))
                    confirm = checkInChanges(plan, current)
                },
            )
        }
    }
    val changes = confirm
    if (changes != null) {
        Dialog(
            visible = true,
            onDismissRequest = { confirm = null },
            title = stringResource(Res.string.proactive_checkins_confirm_title),
            message = checkInChangesWords(changes, plan),
            actions = {
                Button(stringResource(Res.string.proactive_cancel), onClick = { confirm = null }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.proactive_save), onClick = {
                    confirm = null
                    scope.launch {
                        val held = current ?: return@launch
                        busy = true
                        problem = applyCheckIns(cron, gateway, plan, held, changes)
                        busy = false
                        loads++
                    }
                })
            },
        )
    }
}

/** Makes, changes and deletes the check-in jobs; the first failure's words, or null when all went. */
private suspend fun applyCheckIns(
    cron: CronApi,
    gateway: GatewayUrl,
    plan: ProactiveCheckInPlan,
    jobs: Map<ProactiveSlot, CronJob>,
    changes: CheckInChanges,
): String? {
    // A check-in runs on the bot's own model, with its tools: the faster summary model is for summaries.
    val model = ProactiveModel(null, null)
    for (slot in changes.create) {
        val draft = ProactiveCheckIns.draft(slot, plan, model) ?: continue
        val made = cron.create(gateway, draft)
        if (made !is ApiResult.Success) return failure(made)
        proactiveFollow(gateway, made.value.id)
    }
    for (slot in changes.update) {
        val job = jobs.getValue(slot)
        val draft = ProactiveCheckIns.draft(slot, plan, model) ?: continue
        val changed = cron.update(gateway, job.id, mapOf("prompt" to draft.prompt, "schedule" to draft.schedule), job.profile)
        if (changed !is ApiResult.Success) return failure(changed)
    }
    for (slot in changes.delete) {
        val job = jobs.getValue(slot)
        val gone = cron.delete(gateway, job.id, job.profile)
        if (gone !is ApiResult.Success) return failure(gone)
    }
    return null
}

private fun failure(result: ApiResult<*>): String = when (result) {
    is ApiResult.Failed -> result.message
    is ApiResult.Unavailable -> result.message
    else -> result.toString()
}

@Composable
private fun checkInChangesWords(changes: CheckInChanges, plan: ProactiveCheckInPlan): String {
    val parts = ArrayList<String>()
    val names = ProactiveSlot.entries.associateWith { slotName(it) }
    val lines = ProactiveSlot.entries.associateWith { slot -> ProactiveCheckIns.schedule(slot, plan)?.let { "${names.getValue(slot)} (${readableScheduleText(it)})" } ?: names.getValue(slot) }
    if (changes.create.isNotEmpty()) parts += stringResource(Res.string.proactive_checkins_will_create, changes.create.joinToString(", ") { lines.getValue(it) })
    if (changes.update.isNotEmpty()) parts += stringResource(Res.string.proactive_checkins_will_update, changes.update.joinToString(", ") { lines.getValue(it) })
    if (changes.delete.isNotEmpty()) parts += stringResource(Res.string.proactive_checkins_will_delete, changes.delete.joinToString(", ") { names.getValue(it) })
    if (changes.blocked.isNotEmpty()) parts += stringResource(Res.string.proactive_checkins_blocked, changes.blocked.joinToString(", ") { names.getValue(it) })
    if (changes.none) parts += stringResource(Res.string.proactive_checkins_nothing)
    parts += stringResource(Res.string.proactive_checkins_paid)
    return parts.joinToString("\n\n")
}

@Composable
private fun slotName(slot: ProactiveSlot): String = stringResource(
    when (slot) {
        ProactiveSlot.Morning -> Res.string.proactive_slot_morning
        ProactiveSlot.Midday -> Res.string.proactive_slot_midday
        ProactiveSlot.Evening -> Res.string.proactive_slot_evening
        ProactiveSlot.Radar -> Res.string.proactive_slot_radar
    },
)

/** Where the check-ins stand: when the next one is, that none is planned, or that there are none yet. */
@Composable
private fun checkInsStanding(jobs: Map<ProactiveSlot, CronJob>): String {
    if (jobs.isEmpty()) return stringResource(Res.string.proactive_checkins_none)
    val next = proactiveNextCheckIn(jobs.values)
    val slot = next?.let { ProactiveCheckIns.slotOf(it) }
    val clock = proactiveGatewayClock(next?.nextRunAt)
    return if (slot != null && clock != null) stringResource(Res.string.proactive_checkins_next, slotName(slot), clock.first, clock.second)
    else stringResource(Res.string.proactive_checkins_no_next)
}

/** The check-ins something went wrong with lately, each with the gateway's reason under it. */
@Composable
private fun CheckInTroubles(jobs: Map<ProactiveSlot, CronJob>) {
    for ((slot, job) in jobs) {
        val trouble = proactiveCheckInTrouble(job) ?: continue
        val reason = job.lastError ?: job.lastDeliveryError ?: job.pausedReason
        LunaFeedLine(time = null, title = stringResource(troubleWords(trouble), slotName(slot)), mark = { PhaseMark(1f, tone = PhaseTone.NeedsYou) }) {
            if (reason != null) CopyableOnDesktop { Text(reason, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
        }
    }
}

/** Stops the check-ins until tomorrow while any runs, else has them go on. */
@Composable
private fun CheckInPause(jobs: Map<ProactiveSlot, CronJob>, pausedUntil: Long, busy: Boolean, onPause: () -> Unit, onResume: () -> Unit) {
    val running = jobs.values.any { !it.paused }
    Button(
        stringResource(if (running) Res.string.proactive_checkins_pause else Res.string.proactive_checkins_resume),
        onClick = if (running) onPause else onResume,
        variant = ButtonVariant.Secondary,
        size = ButtonSize.Small,
        enabled = !busy,
        modifier = Modifier.padding(start = LunaFeedInset, top = 6.dp).heightIn(min = MinTouchTarget),
    )
    if (pausedUntil > 0) TodayNote(stringResource(Res.string.proactive_checkins_paused_until))
}

/** When the check-ins look in and what they may do, changed together on one pane. */
@Composable
private fun CheckInTimes(plan: ProactiveCheckInPlan, onPlan: (ProactiveCheckInPlan) -> Unit) {
    val none = stringResource(Res.string.proactive_none)
    val prepare = stringResource(Res.string.proactive_checkins_prepare)
    val act = stringResource(Res.string.proactive_checkins_act)
    fun hours(of: Pair<Int, Int>) = if (of.first == of.second) none else "${hm(of.first)}–${hm(of.second)}"
    LunaGroup(stringResource(Res.string.proactive_checkins_when), Modifier.padding(top = 20.dp)) {
        for (slot in ProactiveSlot.entries) {
            SlotSetting(slot, plan, onPlan)
            Divider()
        }
        Field(stringResource(Res.string.proactive_checkins_days)) { DayPicks(plan.days, onDays = { onPlan(plan.copy(days = it)) }) }
        Divider()
        val quiet = plan.quietFrom to plan.quietUntil
        // Hours that aren't among the choices, set in the app's settings, are said in words.
        Field(stringResource(Res.string.proactive_checkins_quiet), hours(quiet).takeIf { quiet !in QUIET_CHOICES }) {
            SegmentedControl(QUIET_CHOICES, quiet, { (from, until) -> onPlan(plan.copy(quietFrom = from, quietUntil = until)) }, optionLabel = { hours(it) })
        }
        Divider()
        Field(stringResource(Res.string.proactive_checkins_autonomy)) {
            SegmentedControl(ProactiveAutonomy.entries, plan.autonomy, { onPlan(plan.copy(autonomy = it)) }, optionLabel = { if (it == ProactiveAutonomy.Prepare) prepare else act })
        }
    }
}

/** One check-in, on or off; on, with the times it can have under it, or how often the radar looks in. */
@Composable
private fun SlotSetting(slot: ProactiveSlot, plan: ProactiveCheckInPlan, onPlan: (ProactiveCheckInPlan) -> Unit) {
    val minute = plan.slots[slot]
    val choices = slotChoices(slot)
    SwitchRow(
        slotName(slot),
        // A time that isn't among the choices is said in words.
        minute?.takeIf { choices.isNotEmpty() && it !in choices }?.let { hm(it) },
        checked = minute != null,
        onCheckedChange = { on -> onPlan(plan.copy(slots = if (on) plan.slots + (slot to slot.defaultMinute) else plan.slots - slot)) },
    )
    if (minute == null) return
    val under = Modifier.fillMaxWidth().padding(start = LunaFeedInset, end = LunaFeedInset, bottom = 12.dp)
    if (slot == ProactiveSlot.Radar) FlowRow(under, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (pace in ProactivePace.entries) Chip(stringResource(paceName(pace)), selected = plan.pace == pace, onClick = { onPlan(plan.copy(pace = pace)) })
    } else {
        SegmentedControl(choices, minute, { onPlan(plan.copy(slots = plan.slots + (slot to it))) }, optionLabel = { hm(it) }, modifier = under)
    }
}

/** The week as seven moons, full on the [days] the check-ins run; a tap turns one. */
@Composable
private fun DayPicks(days: Set<Int>, onDays: (Set<Int>) -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val light = rememberHoverIndication(Theme[colors][text], shape)
    Row(Modifier.fillMaxWidth()) {
        DAY_NAMES.forEachIndexed { i, name ->
            val day = i + 1
            val on = day in days
            Column(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .handCursor()
                    .toggleable(on, interactionSource = null, indication = light, role = Role.Checkbox) { onDays(if (on) days - day else days + day) }
                    .heightIn(min = 60.dp)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PhaseMark(if (on) 1f else 0f, size = 18.dp)
                Text(stringResource(name), style = Theme[typography][caption], color = Theme[colors][if (on) text else textTertiary], singleLine = true)
            }
        }
    }
}

private fun troubleWords(trouble: ProactiveCheckInTrouble): StringResource = when (trouble) {
    ProactiveCheckInTrouble.Missed -> Res.string.proactive_trouble_missed
    ProactiveCheckInTrouble.Failed -> Res.string.proactive_trouble_failed
    ProactiveCheckInTrouble.Undelivered -> Res.string.proactive_trouble_undelivered
    ProactiveCheckInTrouble.PausedByGateway -> Res.string.proactive_trouble_paused
}

private fun paceName(pace: ProactivePace): StringResource = when (pace) {
    ProactivePace.Calm -> Res.string.proactive_pace_calm
    ProactivePace.Steady -> Res.string.proactive_pace_steady
    ProactivePace.Brisk -> Res.string.proactive_pace_brisk
    ProactivePace.Close -> Res.string.proactive_pace_close
}

private fun slotChoices(slot: ProactiveSlot): List<Int> = when (slot) {
    ProactiveSlot.Morning -> listOf(6 * 60 + 30, 7 * 60, 7 * 60 + 30, 8 * 60, 9 * 60)
    ProactiveSlot.Midday -> listOf(12 * 60, 12 * 60 + 30, 13 * 60, 14 * 60)
    ProactiveSlot.Evening -> listOf(17 * 60, 18 * 60, 19 * 60, 20 * 60, 21 * 60)
    ProactiveSlot.Radar -> emptyList()
}

private val QUIET_CHOICES = listOf(22 * 60 to 7 * 60, 23 * 60 to 8 * 60, 21 * 60 to 6 * 60, 0 to 0)

private val DAY_NAMES = listOf(
    Res.string.proactive_day_mon, Res.string.proactive_day_tue, Res.string.proactive_day_wed, Res.string.proactive_day_thu,
    Res.string.proactive_day_fri, Res.string.proactive_day_sat, Res.string.proactive_day_sun,
)

/** A minute of the day on the gateway's clock, as the gateway writes it. */
internal fun hm(minute: Int) = "${(minute / 60).toString().padStart(2, '0')}:${(minute % 60).toString().padStart(2, '0')}"

/** The start of tomorrow on this device's clock, epoch ms. */
private fun nextMidnight(): Long {
    val now = proactiveNow()
    val at = localMoment(now)
    val sinceMidnight = (at.hour * 60 + at.minute) * 60_000L
    return now - sinceMidnight + 86_400_000L
}
