package dev.hermeskotlin.ui.approvals3

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.approvals3.AgentCallLogEntry
import dev.hermeskotlin.core.approvals3.AgentCallLogOutcome
import dev.hermeskotlin.core.approvals3.AgentCallsLog
import dev.hermeskotlin.core.approvals3.Approvals3Rule
import dev.hermeskotlin.core.approvals3.Approvals3RuleKind
import dev.hermeskotlin.core.approvals3.Approvals3RulesApi
import dev.hermeskotlin.core.approvals3.Approvals3RulesPage
import dev.hermeskotlin.core.approvals3.EmergencyStop
import dev.hermeskotlin.core.approvals3.EmergencyStopAction
import dev.hermeskotlin.core.approvals3.EmergencyStopEvent
import dev.hermeskotlin.core.approvals3.EmergencyStopLevel
import dev.hermeskotlin.core.approvals3.EmergencyStopReport
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.CircleStop
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListChecks
import dev.hermeskotlin.designsystem.icons.PhoneIncoming
import dev.hermeskotlin.designsystem.icons.Plus
import dev.hermeskotlin.designsystem.icons.Trash2
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.fullMessageTime
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Settings › Approvals and calls › Always-allow rules: what each "Always allow" let through (Hermes's
 * `command_allowlist`), with what kind of rule it is and, with the gateway plugin, a note and an expiry date. A rule is
 * removed only after a confirm; one can be added by hand.
 */
@Composable
internal fun Approvals3RulesPage(gateway: SavedGateway, profile: String?, onBack: () -> Unit) {
    val api = remember { approvals3Koin<Approvals3RulesApi>() }
    val url = remember(gateway.url) { GatewayUrl.parseOrNull(gateway.url) }
    var page by remember { mutableStateOf<Approvals3RulesPage?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var removing by remember { mutableStateOf<Approvals3Rule?>(null) }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(reload) {
        if (api == null || url == null) return@LaunchedEffect
        when (val loaded = api.load(url, profile)) {
            is ApiResult.Success -> {
                page = loaded.value
                failed = false
            }
            else -> failed = true
        }
    }
    val shown = page
    val rules = shown?.rules.orEmpty()
    Approvals3PageFrame(stringResource(Res.string.approvals3_rules), onBack, scrollable = rules.isNotEmpty()) {
        when {
            api == null || url == null -> EmptyState(
                Glyphs.ListChecks,
                stringResource(Res.string.approvals3_rules_unavailable),
                stringResource(Res.string.approvals3_rules_detail),
            )
            shown == null && failed -> EmptyState(Glyphs.ListChecks, stringResource(Res.string.approvals3_rules_failed), body = "", error = true) {
                Button(stringResource(Res.string.common_check_again), onClick = { failed = false; reload++ }, variant = ButtonVariant.Secondary)
            }
            shown == null -> ListSkeleton(rows = 5)
            rules.isEmpty() -> EmptyState(Glyphs.ListChecks, stringResource(Res.string.approvals3_rules_none), stringResource(Res.string.approvals3_rules_detail)) {
                Button(stringResource(Res.string.approvals3_rules_add), onClick = { adding = true }, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.Plus)
            }
            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(Res.string.approvals3_rules_intro),
                        style = Theme[typography][bodySmall],
                        color = Theme[colors][textSecondary],
                        modifier = Modifier.padding(horizontal = LunaRowInset),
                    )
                    Column { for (rule in rules) RuleRow(rule, onRemove = { removing = rule }) }
                }
                Column(Modifier.padding(horizontal = LunaRowInset), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (!shown.notesSupported) {
                        Text(stringResource(Res.string.approvals3_rules_no_plugin), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                    }
                    Button(stringResource(Res.string.approvals3_rules_add), onClick = { adding = true }, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.Plus)
                }
            }
        }
    }
    val target = rememberAsked(removing)
    Dialog(
        visible = removing != null,
        onDismissRequest = { removing = null },
        title = stringResource(Res.string.approvals3_rules_remove_title),
        message = target?.let { stringResource(Res.string.approvals3_rules_remove_message, it.text) },
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { removing = null }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.approvals3_rules_remove), onClick = {
                val rule = removing ?: return@Button
                removing = null
                if (api != null && url != null) scope.launch {
                    val result = api.remove(url, profile, rule.text)
                    failed = result !is ApiResult.Success
                    reload++
                }
            })
        },
    )
    val typed = remember { TextFieldState() }
    Dialog(
        visible = adding,
        onDismissRequest = { adding = false },
        title = stringResource(Res.string.approvals3_rules_add),
        message = stringResource(Res.string.approvals3_rules_add_message),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { adding = false }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.approvals3_rules_add_confirm), enabled = typed.text.isNotBlank(), onClick = {
                adding = false
                val rule = typed.text.toString()
                typed.clearText()
                if (api != null && url != null) scope.launch {
                    failed = api.add(url, profile, rule) !is ApiResult.Success
                    reload++
                }
            })
        },
    ) {
        TextField(state = typed, placeholder = stringResource(Res.string.approvals3_rules_add_hint))
    }
}

/** A rule, what it lets through said under it: in the colour of what wants a look where that is more than one command. */
@Composable
private fun RuleRow(rule: Approvals3Rule, onRemove: () -> Unit) {
    val named = rule.kind == Approvals3RuleKind.Pattern
    Row(Modifier.fillMaxWidth().padding(start = LunaRowInset), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CopyableOnDesktop {
                Text(
                    if (named) approvals3Reason(rule.text) else rule.text,
                    // A command runs left to right in every language.
                    style = if (named) lunaRowWords else Theme[typography][code].copy(textDirection = TextDirection.Ltr),
                    color = Theme[colors][text],
                )
            }
            Text(
                stringResource(
                    when (rule.kind) {
                        Approvals3RuleKind.Pattern -> Res.string.approvals3_rule_kind_pattern
                        Approvals3RuleKind.Glob -> Res.string.approvals3_rule_kind_glob
                        Approvals3RuleKind.Command -> Res.string.approvals3_rule_kind_command
                    },
                ),
                style = Theme[typography][bodySmall],
                color = Theme[colors][if (rule.kind == Approvals3RuleKind.Command) textTertiary else eclipse],
            )
            rule.note?.let { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
            rule.expiresAt?.let {
                Text(
                    stringResource(Res.string.approvals3_rule_expires, fullMessageTime(it.toDouble(), uses24HourClock())),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                )
            }
        }
        IconButton(Glyphs.Trash2, contentDescription = stringResource(Res.string.approvals3_rules_remove_spoken, rule.text), onClick = onRemove, tint = Theme[colors][textTertiary])
    }
}

/**
 * Settings › Approvals and calls › Emergency stop: engage it for phone actions only or for everything, see what it
 * stopped and what it couldn't reach, try the gateway again, resume (after a confirm), and the log of each step.
 */
@Composable
internal fun Approvals3EmergencyStopPage(onBack: () -> Unit) {
    val stop = remember { approvals3Koin<EmergencyStop>() }
    Approvals3PageFrame(stringResource(Res.string.approvals3_stop_title), onBack, scrollable = stop != null) {
        if (stop != null) Approvals3EmergencyStopControls(stop)
        else EmptyState(Glyphs.CircleStop, stringResource(Res.string.approvals3_stop_unavailable), stringResource(Res.string.approvals3_stop_intro))
    }
}

/** The stop's state, its keys and its log, one under another. */
@Composable
internal fun Approvals3EmergencyStopControls(stop: EmergencyStop) {
    val state by stop.state.collectAsState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var resumeAsked by remember { mutableStateOf(false) }
    LaunchedEffect(stop) { stop.load() }
    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }
    Text(
        stringResource(Res.string.approvals3_stop_intro),
        style = Theme[typography][bodySmall],
        color = Theme[colors][textSecondary],
        modifier = Modifier.padding(horizontal = LunaRowInset),
    )
    Column(Modifier.padding(horizontal = LunaRowInset), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Full while the agents work, in the Earth's shadow while they are held.
        AskVerdict(
            stringResource(
                when (state.level) {
                    EmergencyStopLevel.Off -> Res.string.approvals3_stop_state_off
                    EmergencyStopLevel.PhoneActions -> Res.string.approvals3_stop_on_phone
                    EmergencyStopLevel.Everything -> Res.string.approvals3_stop_on_all
                },
            ),
            lit = if (state.level == EmergencyStopLevel.Off) 1f else null,
        )
        // Its gateway half still to do: pressing again is what one is here for, not resuming.
        val unfinished = state.level == EmergencyStopLevel.Everything && state.lastReport?.gatewayUnreached == true
        AskAnswers(
            words = {
                if (!state.engaged) {
                    AskWord(stringResource(Res.string.approvals3_stop_phone), onClick = { run { stop.engage(EmergencyStopLevel.PhoneActions) } }, enabled = !busy)
                } else if (state.level != EmergencyStopLevel.Everything || unfinished) {
                    AskWord(stringResource(Res.string.approvals3_stop_resume), onClick = { resumeAsked = true }, enabled = !busy)
                }
            },
        ) {
            when {
                state.level != EmergencyStopLevel.Everything -> AskKey(
                    stringResource(Res.string.approvals3_stop_all),
                    onClick = { run { stop.engage(EmergencyStopLevel.Everything) } },
                    variant = ButtonVariant.Danger,
                    loading = busy,
                )
                unfinished -> AskKey(stringResource(Res.string.approvals3_stop_retry), onClick = { run { stop.engage(EmergencyStopLevel.Everything) } }, loading = busy)
                else -> AskKey(stringResource(Res.string.approvals3_stop_resume), onClick = { resumeAsked = true }, enabled = !busy)
            }
        }
        state.lastReport?.let { StopReport(it) }
        if (state.pausedJobs.isNotEmpty() && !state.engaged) {
            Text(
                stringResource(Res.string.approvals3_stop_still_paused, state.pausedJobs.joinToString { it.name.ifBlank { it.id } }),
                style = Theme[typography][bodySmall],
                color = Theme[colors][eclipse],
            )
        }
    }
    if (state.log.isNotEmpty()) LedgerDays(state.log.asReversed(), at = { it.at }) { event, clock -> StopLine(event, clock) }
    Dialog(
        visible = resumeAsked,
        onDismissRequest = { resumeAsked = false },
        title = stringResource(Res.string.approvals3_stop_resume_title),
        message = stringResource(Res.string.approvals3_stop_resume_message),
        actions = {
            Button(stringResource(Res.string.common_cancel), onClick = { resumeAsked = false }, variant = ButtonVariant.Ghost)
            Button(stringResource(Res.string.approvals3_stop_resume), onClick = {
                resumeAsked = false
                run { stop.resume() }
            })
        },
    )
}

/** What the last step did, a line each: what stopped, and what couldn't be reached. */
@Composable
private fun StopReport(report: EmergencyStopReport) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val done = buildList {
            add(stringResource(Res.string.approvals3_report_phone, report.phoneActionsStopped))
            if (report.turnsInterrupted > 0) add(stringResource(Res.string.approvals3_report_turns, report.turnsInterrupted))
            if (report.jobsPaused > 0) add(stringResource(Res.string.approvals3_report_paused, report.jobsPaused))
            if (report.jobsResumed > 0) add(stringResource(Res.string.approvals3_report_resumed, report.jobsResumed))
        }
        done.forEach { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary]) }
        val left = buildList {
            if (report.gatewayUnreached) add(stringResource(Res.string.approvals3_report_unreached))
            if (report.failures.isNotEmpty()) add(stringResource(Res.string.approvals3_report_failed, report.failures.joinToString()))
        }
        left.forEach { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][eclipse]) }
    }
}

/** One step of the stop; its moon shows how much was let go on after it. */
@Composable
private fun StopLine(event: EmergencyStopEvent, clock: String) {
    LedgerRow(
        time = clock,
        title = stringResource(
            when (event.action) {
                EmergencyStopAction.Engaged -> Res.string.approvals3_log_engaged
                EmergencyStopAction.Raised -> Res.string.approvals3_log_raised
                EmergencyStopAction.Resumed -> Res.string.approvals3_log_resumed
                EmergencyStopAction.GatewayRetried -> Res.string.approvals3_log_retried
            },
        ),
        detail = event.detail,
        detailLines = Int.MAX_VALUE,
        gutter = LunaRowInset,
        mark = {
            PhaseMark(
                when (event.level) {
                    EmergencyStopLevel.Off -> 1f
                    EmergencyStopLevel.PhoneActions -> 0.5f
                    EmergencyStopLevel.Everything -> 0f
                },
            )
        },
    )
}

/** [entries] as a ledger, a day at a time: each day's name over its lines, which then need the clock alone. */
@Composable
private fun <T> LedgerDays(entries: List<T>, at: (T) -> Long, line: @Composable (entry: T, clock: String) -> Unit) {
    val use24Hour = uses24HourClock()
    val days = remember(entries) { entries.groupBy { localMoment(at(it)).epochDay }.values.toList() }
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        for (day in days) {
            Column {
                SectionLabel(dayHeading(at(day.first()) / 1000), Modifier.padding(horizontal = LunaRowInset))
                for (entry in day) {
                    val moment = localMoment(at(entry))
                    line(entry, ledgerTime(moment, now = moment, use24Hour = use24Hour))
                }
            }
        }
    }
}

/** Settings › Approvals and calls › Recent calls: the calls the agent placed, how each ended, and Call back into its chat. */
@Composable
internal fun Approvals3RecentCallsPage(onBack: () -> Unit) {
    val log = remember { approvals3Koin<AgentCallsLog>() }
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(log == null) }
    LaunchedEffect(log) {
        log?.load()
        loaded = true
    }
    val entries = log?.entries?.collectAsState()?.value.orEmpty()
    Approvals3PageFrame(stringResource(Res.string.approvals3_recent_calls), onBack, scrollable = entries.isNotEmpty()) {
        if (entries.isNotEmpty()) {
            LedgerDays(entries, at = { it.at }) { entry, clock -> CallLine(entry, clock) }
            AskWord(
                stringResource(Res.string.approvals3_calls_clear),
                onClick = { scope.launch { log?.clear() } },
                // Its room for a press stands outside the words' margin.
                modifier = Modifier.padding(start = LunaRowInset - 8.dp),
                color = Theme[colors][danger],
            )
        } else if (loaded) {
            EmptyState(Glyphs.PhoneIncoming, stringResource(Res.string.approvals3_calls_none), stringResource(Res.string.approvals3_recent_calls_detail))
        }
    }
}

/** A call: who rang, how it ended and why they rang. One that was missed waits, so it stands in that colour. */
@Composable
private fun CallLine(entry: AgentCallLogEntry, clock: String) {
    val callBack = remember { approvals3Koin<Approvals3CallBack>() }
    val missed = entry.outcome == AgentCallLogOutcome.Missed
    val how = stringResource(
        when (entry.outcome) {
            AgentCallLogOutcome.Answered -> Res.string.approvals3_call_answered
            AgentCallLogOutcome.Declined -> Res.string.approvals3_call_declined
            AgentCallLogOutcome.Missed -> Res.string.approvals3_call_missed
            AgentCallLogOutcome.Busy -> Res.string.approvals3_call_busy
            AgentCallLogOutcome.Quiet -> Res.string.approvals3_call_quiet
        },
    )
    LedgerRow(
        time = clock,
        title = entry.caller,
        detail = listOf(listOfNotNull(how, entry.note).joinToString(", "), entry.reason).filter { it.isNotBlank() }.joinToString("\n"),
        detailColor = Theme[colors][if (missed) eclipse else textTertiary],
        detailLines = 4,
        gutter = LunaRowInset,
        beside = {
            when {
                missed -> PhaseMark(1f, tone = PhaseTone.NeedsYou)
                entry.outcome == AgentCallLogOutcome.Answered -> PhaseMark(1f)
                else -> PhaseMark(0f, tone = PhaseTone.Quiet)
            }
        },
        after = if (callBack != null && entry.chatId != null) ({
            AskWord(stringResource(Res.string.approvals3_call_back), onClick = { callBack.callBack(entry) }, modifier = Modifier.offset(x = 8.dp), color = Theme[colors][accentText])
        }) else null,
    )
}

/** Calls the agent back in the chat a call came from: Android's live call there. None on the desktop. */
fun interface Approvals3CallBack {
    fun callBack(entry: AgentCallLogEntry)
}
