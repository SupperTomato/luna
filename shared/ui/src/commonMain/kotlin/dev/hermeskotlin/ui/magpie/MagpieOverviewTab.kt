package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.LiveHealthBlock
import dev.hermeskotlin.core.magpie.LiveHealthKind
import dev.hermeskotlin.core.magpie.LiveHealthReply
import dev.hermeskotlin.core.magpie.LiveReply
import dev.hermeskotlin.core.magpie.OVERVIEW_CRITICAL
import dev.hermeskotlin.core.magpie.OVERVIEW_WARN
import dev.hermeskotlin.core.magpie.OverviewAccount
import dev.hermeskotlin.core.magpie.OverviewAlertKind
import dev.hermeskotlin.core.magpie.OverviewAlertTone
import dev.hermeskotlin.core.magpie.OverviewKey
import dev.hermeskotlin.core.magpie.OverviewKeyReply
import dev.hermeskotlin.core.magpie.OverviewKeyUsage
import dev.hermeskotlin.core.magpie.OverviewMetric
import dev.hermeskotlin.core.magpie.OverviewModel
import dev.hermeskotlin.core.magpie.OverviewReply
import dev.hermeskotlin.core.magpie.OverviewRequest
import dev.hermeskotlin.core.magpie.OverviewTraffic
import dev.hermeskotlin.core.magpie.OverviewTrend
import dev.hermeskotlin.core.magpie.OverviewWindow
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.liveDrift
import dev.hermeskotlin.core.magpie.magpieErrors
import dev.hermeskotlin.core.magpie.overviewActiveCount
import dev.hermeskotlin.core.magpie.overviewAlerts
import dev.hermeskotlin.core.magpie.overviewChange
import dev.hermeskotlin.core.magpie.overviewEpochMs
import dev.hermeskotlin.core.magpie.overviewTopModels
import dev.hermeskotlin.core.magpie.overviewTrend
import dev.hermeskotlin.core.magpie.overviewWatchlist
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The Overview tab: Magpie for Hermes at a glance, read again every minute while shown. */
@Composable
internal fun MagpieOverviewTab() {
    val magpie = LocalMagpie.current
    val summary = rememberMagpie("summary", every = 60.seconds) { it.decodeMagpie<OverviewReply>().copy(errors = it.magpieErrors) }
    // The same reads as the Live tab's, shared through the page's cache.
    val health = rememberMagpie("health", mapOf("days" to "7"), every = 120.seconds) { it.decodeMagpie<LiveHealthReply>() }
    val live = rememberMagpie("live", every = 10.seconds) { it.decodeMagpie<LiveReply>() }
    val key = rememberMagpie("key", every = 300.seconds) { it.decodeMagpie<OverviewKeyReply>() }
    MagpieLoaded(summary, Modifier.fillMaxSize()) { reply ->
        MagpieOverviewView(reply, health.value, live.value, key.value?.key, onTab = { magpie?.select(it) })
    }
}

/**
 * The Overview drawn from a `/summary` [reply], with the 7-day [health], the [live] reading and Hermes's [key] when
 * read. What needs a look comes first, then today, the quotas running low and what was asked last; how the month went
 * and who answers stand under them, or beside them in a wide window. [nowMs] fixes the clock (tests); null runs it.
 */
@Composable
internal fun MagpieOverviewView(
    reply: OverviewReply,
    health: LiveHealthReply? = null,
    live: LiveReply? = null,
    key: OverviewKey? = null,
    nowMs: Long? = null,
    onTab: (MagpieTab) -> Unit = {},
) {
    val now = Instant.fromEpochMilliseconds(nowMs ?: rememberLiveClock(30_000))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 792.dp
        MagpieTabScroll {
            OverviewTrouble(reply, live, now, onTab)
            if (live != null) OverviewUnderWay(live, nowMs ?: rememberLiveClock(1000), onTab)
            val traffic = reply.hermes
            if (traffic == null) OverviewNoTraffic(reply)
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                    Column(Modifier.weight(1.5f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        if (traffic != null) {
                            OverviewToday(traffic, onTab)
                            OverviewLatest(traffic, now, onTab)
                            OverviewMonth(traffic)
                            OverviewModels(traffic, onTab)
                        } else {
                            OverviewQuotas(reply, now, onTab)
                            OverviewServing(reply, now)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        if (traffic != null) {
                            OverviewQuotas(reply, now, onTab)
                            OverviewServing(reply, now)
                        }
                        OverviewHealth(health, onTab)
                        OverviewKeyPart(reply, key)
                        OverviewRouter(reply)
                    }
                }
            } else {
                if (traffic != null) OverviewToday(traffic, onTab)
                OverviewQuotas(reply, now, onTab)
                if (traffic != null) {
                    OverviewLatest(traffic, now, onTab)
                    OverviewMonth(traffic)
                    OverviewModels(traffic, onTab)
                }
                OverviewServing(reply, now)
                OverviewHealth(health, onTab)
                OverviewKeyPart(reply, key)
                OverviewRouter(reply)
            }
            MagpieUpdated(reply.fetchedAt)
        }
    }
}

// ── small parts ─────────────────────────────────────────────────────────────────────────────

/** A part's link to the tab that has more of it: "Open Traffic", or [words] of its own. */
@Composable
private fun OpenLink(tab: MagpieTab, onTab: (MagpieTab) -> Unit, words: String? = null) {
    MagpieLink(words ?: stringResource(Res.string.magpie_overview_open, stringResource(tab.label)), { onTab(tab) })
}

@Composable
private fun Faint(words: String) = Text(words, style = Theme[typography][caption], color = Theme[colors][textTertiary])

/** A price per million tokens with two decimals: "$4.00"; a tiny one with up to four: "$0.0025". */
private fun dollarsPerMillion(v: Double?): String = when {
    v == null || v.isNaN() -> "—"
    v > 0 && v < 0.01 -> "$" + magpieFixed(v, 4).trimEnd('0')
    else -> "$" + magpieFixed(v, 2)
}

/** A metric's value as its headline shows it. */
private fun metricValue(metric: OverviewMetric, v: Double?): String = when (metric) {
    OverviewMetric.Cost -> magpieUsd(v)
    OverviewMetric.Cache -> magpiePercent(v, 1)
    OverviewMetric.FirstToken -> liveSeconds(v)
    OverviewMetric.Speed -> v?.let { "${it.roundToLong()} tok/s" } ?: "—"
    else -> v?.let { magpieCount(it.roundToLong()) } ?: "—"
}

@Composable
private fun metricName(metric: OverviewMetric): String = stringResource(
    when (metric) {
        OverviewMetric.Requests -> Res.string.magpie_overview_kpi_requests
        OverviewMetric.Tokens -> Res.string.magpie_overview_kpi_tokens
        OverviewMetric.Cost -> Res.string.magpie_overview_kpi_cost
        OverviewMetric.Cache -> Res.string.magpie_overview_kpi_cache
        OverviewMetric.FirstToken -> Res.string.magpie_overview_kpi_ttft
        OverviewMetric.Speed -> Res.string.magpie_overview_kpi_speed
        OverviewMetric.Errors -> Res.string.magpie_overview_kpi_errors
        OverviewMetric.Output -> Res.string.magpie_overview_kpi_output
    },
)

/** An account's name with its plan and the start of who it belongs to: "Acme Pro (sam…)". */
private fun accountWords(account: OverviewAccount): String =
    magpieAccountName(listOf(account.name, account.plan).filter { it.isNotBlank() }.joinToString(" "), account.user)

// ── what needs a look, and what is under way ────────────────────────────────────────────────

/** Something that needs a look: the [headline], what comes of it ([detail]) and the [tab] that shows it. */
private class OverviewIssue(val id: String, val tone: OverviewAlertTone, val headline: String, val detail: String, val tab: MagpieTab?) {
    /** What is put away with it: once it says something else, it is back. */
    val key: String get() = "$id|$headline"
}

/** How many troubles stand open; the rest are a tap away. */
private const val TROUBLES = 3

@Composable
private fun overviewTroubles(reply: OverviewReply, live: LiveReply?, now: Instant): List<OverviewIssue> {
    val out = mutableListOf<OverviewIssue>()
    if (live != null && live.loops.now && live.loops.chats.isNotEmpty()) {
        val chats = live.loops.chats
        val name = liveChatName(chats.first().title, chats.first().chat)
        val caught = chats.sumOf { it.loops + it.caught }
        out += OverviewIssue(
            "live-loop",
            OverviewAlertTone.Bad,
            if (chats.size > 1) stringResource(Res.string.magpie_overview_alert_looping_more, name, chats.size - 1) else stringResource(Res.string.magpie_overview_alert_looping, name),
            pluralStringResource(Res.plurals.magpie_overview_alert_looping_detail, caught, caught, live.loops.windowMin),
            MagpieTab.Live,
        )
    }
    if (live != null && live.limit.limited) {
        out += OverviewIssue(
            "live-limited",
            OverviewAlertTone.Warn,
            stringResource(Res.string.magpie_overview_alert_limited),
            stringResource(Res.string.magpie_overview_alert_limited_detail),
            MagpieTab.Live,
        )
    }
    for (a in overviewAlerts(reply)) {
        val tab = when (a.tab) {
            "quotas" -> MagpieTab.Quotas
            "requests" -> MagpieTab.Requests
            else -> null
        }
        val n = a.count.toInt()
        out += when (a.kind) {
            OverviewAlertKind.Offline -> OverviewIssue("offline", a.tone, stringResource(Res.string.magpie_overview_alert_offline), "", tab)
            OverviewAlertKind.Partial -> OverviewIssue("partial", a.tone, stringResource(Res.string.magpie_overview_alert_partial), reply.errors.joinToString("\n"), tab)
            OverviewAlertKind.Quota, OverviewAlertKind.QuotaFull -> {
                val account = a.account ?: continue
                val window = a.window ?: continue
                val full = a.kind == OverviewAlertKind.QuotaFull
                val who = accountWords(account)
                OverviewIssue(
                    "q-${account.id}-${window.name}",
                    a.tone,
                    if (full) {
                        stringResource(Res.string.magpie_overview_alert_quota_full, who, window.name)
                    } else {
                        stringResource(Res.string.magpie_overview_alert_quota, who, window.name, "${(window.used ?: 0.0).roundToLong()}%")
                    },
                    listOfNotNull(
                        when {
                            account.hermes -> stringResource(Res.string.magpie_overview_alert_serving_this)
                            account.serving -> stringResource(Res.string.magpie_overview_alert_serving_now)
                            full -> stringResource(Res.string.magpie_overview_alert_routed_around)
                            else -> null
                        },
                        window.resetsAt?.let { stringResource(Res.string.magpie_overview_resets, magpieUntil(it, now)) },
                    ).joinToString(", ").replaceFirstChar { it.uppercase() },
                    tab,
                )
            }
            OverviewAlertKind.QuotaMore ->
                OverviewIssue("q-more", a.tone, pluralStringResource(Res.plurals.magpie_overview_alert_quota_more, n, n, "${OVERVIEW_WARN.roundToLong()}%"), "", tab)
            OverviewAlertKind.AccountErrors -> OverviewIssue("q-errors", a.tone, pluralStringResource(Res.plurals.magpie_overview_alert_account_errors, n, n), "", tab)
            OverviewAlertKind.FailingToday -> OverviewIssue(
                "err-today",
                a.tone,
                stringResource(Res.string.magpie_overview_alert_failing_today, magpiePercent(a.count.toDouble() / a.total.coerceAtLeast(1)), a.count, a.total),
                "",
                tab,
            )
            OverviewAlertKind.Stale -> OverviewIssue("stale", a.tone, pluralStringResource(Res.plurals.magpie_overview_alert_stale, n, n), "", tab)
        }
    }
    return out
}

/** What needs a look, worst first, on the tab's one pane: a tap goes where it can be seen to, the cross puts it away until it changes. */
@Composable
private fun OverviewTrouble(reply: OverviewReply, live: LiveReply?, now: Instant, onTab: (MagpieTab) -> Unit) {
    val dismissed = remember { mutableStateListOf<String>() }
    var all by remember { mutableStateOf(false) }
    val troubles = overviewTroubles(reply, live, now).filter { it.key !in dismissed }.sortedBy { it.tone.ordinal }
    if (troubles.isEmpty()) return
    val more = troubles.size - TROUBLES
    MagpiePane(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
        (if (all) troubles else troubles.take(TROUBLES)).forEachIndexed { i, trouble ->
            if (i > 0) MagpieDivider(Modifier.padding(start = MagpieStateWords))
            TroubleRow(trouble, onTab, onDismiss = { dismissed += trouble.key })
        }
        if (more > 0) {
            MagpieDivider(Modifier.padding(start = MagpieStateWords))
            MagpieLink(
                if (all) stringResource(Res.string.magpie_overview_alerts_fewer) else pluralStringResource(Res.plurals.magpie_overview_alerts_more, more, more),
                { all = !all },
                Modifier.padding(start = MagpieStateWords),
            )
        }
    }
}

@Composable
private fun TroubleRow(trouble: OverviewIssue, onTab: (MagpieTab) -> Unit, onDismiss: () -> Unit) {
    val tab = trouble.tab
    val open = tab?.let { stringResource(Res.string.magpie_overview_open, stringResource(it.label)) }
    MagpieState(
        trouble.headline,
        // The key at its end brings room of its own, so only the start is padded back to the margin.
        (if (tab != null) Modifier.magpieKey(label = open) { onTab(tab) } else Modifier.magpieReach()).padding(start = LunaRowInset),
        line = trouble.detail,
        tone = when (trouble.tone) {
            OverviewAlertTone.Bad -> MagpieTone.Bad
            OverviewAlertTone.Warn -> MagpieTone.Warn
            OverviewAlertTone.Info -> MagpieTone.Neutral
        },
    ) {
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.magpie_overview_dismiss), onClick = onDismiss, tint = Theme[colors][textTertiary], iconSize = 16.dp)
    }
}

/** Hermes's requests under way, in a line that opens the Live tab; nothing while nothing is. */
@Composable
private fun OverviewUnderWay(live: LiveReply, nowMs: Long, onTab: (MagpieTab) -> Unit) {
    val count = live.hermes.count
    val looping = live.loops.now
    val limited = live.limit.limited
    val waiting = live.gateway.waiting ?: 0
    if (count == 0 && !looping && !limited && waiting == 0) return
    val drift = liveDrift(overviewEpochMs(live.fetchedAt), nowMs)
    val items = live.hermes.inflight
    val longest = items.maxOfOrNull { it.elapsedMs + drift } ?: 0
    val fastest = items.maxOfOrNull { r -> r.speed?.takeIf { it.live }?.now ?: 0.0 } ?: 0.0
    val facts = listOfNotNull(
        if (looping) stringResource(Res.string.magpie_overview_looping) else null,
        if (limited) stringResource(Res.string.magpie_overview_rate_limited) else null,
        if (waiting > 0) stringResource(Res.string.magpie_overview_queued, waiting) else null,
    ) + livePhaseSummary(items) + listOfNotNull(
        if (count > 0) stringResource(Res.string.magpie_overview_longest, liveElapsed(longest)) else null,
        if (fastest > 0) stringResource(Res.string.magpie_overview_fastest, liveTps(fastest)) else null,
    )
    MagpieState(
        if (count > 0) pluralStringResource(Res.plurals.magpie_live_requests_in_flight, count, count) else stringResource(Res.string.magpie_overview_nothing_in_flight),
        Modifier
            .magpieKey(label = stringResource(Res.string.magpie_overview_open, stringResource(MagpieTab.Live.label))) { onTab(MagpieTab.Live) }
            .padding(horizontal = LunaRowInset),
        line = facts.joinToString(", "),
        tone = if (looping) MagpieTone.Bad else MagpieTone.Warn,
        busy = !looping && !limited && waiting == 0,
    )
}

/** Why there is nothing of Hermes's requests to show, in Magpie's words when it gave any. */
@Composable
private fun OverviewNoTraffic(reply: OverviewReply) {
    val scope = reply.scope.label.ifBlank { stringResource(Res.string.magpie_overview_this_view) }
    val why = reply.sectionError("requests")?.let { stringResource(Res.string.magpie_overview_magpie_said, it) }
    MagpieNotice(listOfNotNull(stringResource(Res.string.moon_magpiea_no_traffic, scope), why).joinToString("\n"))
}

// ── today ───────────────────────────────────────────────────────────────────────────────────

/** What the page's one large figure can count. */
private val TODAY = listOf(OverviewMetric.Requests, OverviewMetric.Tokens, OverviewMetric.Cost)

/** How many days stand under it, today the last. */
private const val DAYS = 14

/** Today in the page's one large figure, the last fourteen days as moons under it, and how they compare with those before. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewToday(traffic: OverviewTraffic, onTab: (MagpieTab) -> Unit) {
    val today = traffic.series.lastOrNull() ?: return
    var metric by rememberSaveable { mutableStateOf(OverviewMetric.Requests) }
    val trend = remember(traffic, metric) { overviewTrend(traffic, metric, DAYS) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        LunaHermesStat(
            metricValue(metric, metric.of(today) ?: 0.0),
            stringResource(
                when (metric) {
                    OverviewMetric.Tokens -> Res.string.moon_magpiea_tokens_today
                    OverviewMetric.Cost -> Res.string.moon_magpiea_cost_today
                    else -> Res.string.moon_magpiea_requests_today
                },
            ),
            big = true,
        )
        when {
            trend.activeDays == 0 -> MagpieEmpty(stringResource(Res.string.moon_magpiea_days_none))
            // One or two moons in a dark row say little; what those days went to says more.
            trend.activeDays <= 2 && trend.keys.isNotEmpty() -> {
                DaysByModel(trend, metric)
                DaysWords(daysSentence(trend, metric))
            }
            else -> {
                DayMoons(trend.totals, trend.labels, stringResource(Res.string.moon_magpiea_days_chart, metricName(metric)))
                DaysWords(daysSentence(trend, metric) + "\n" + stringResource(Res.string.moon_magpiea_days_moons))
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            MagpieChoices(TODAY, metric, { metric = it }, { metricName(it) })
            // Clear of the choices, or on a line of its own.
            Box(Modifier.padding(start = 16.dp)) { OpenLink(MagpieTab.Traffic, onTab) }
        }
    }
}

@Composable
private fun DaysWords(words: String) = Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])

/** The fourteen days in a sentence: their sum, and how it compares with the fourteen before, or the days it all fell on. */
@Composable
private fun daysSentence(trend: OverviewTrend, metric: OverviewMetric): String {
    val sum = metricValue(metric, trend.now)
    val on = trend.labels.filterIndexed { i, _ -> trend.totals.getOrElse(i) { 0.0 } > 0 }
    val change = trend.change
    return when {
        on.size == 1 -> stringResource(Res.string.moon_magpiea_days_on, sum, on[0])
        on.size == 2 -> stringResource(Res.string.moon_magpiea_days_on_two, sum, on[0], on[1])
        change == null -> stringResource(if ((trend.now ?: 0.0) > 0) Res.string.moon_magpiea_days_first else Res.string.moon_magpiea_days_sum, sum)
        abs(change) < 0.02 -> stringResource(Res.string.moon_magpiea_days_same, sum)
        // Many times as much is easier to take in from the two sums.
        change >= 3 -> stringResource(Res.string.moon_magpiea_days_from, sum, metricValue(metric, trend.before))
        change > 0 -> stringResource(Res.string.moon_magpiea_days_more, sum, magpieChangeSize(change))
        else -> stringResource(Res.string.moon_magpiea_days_less, sum, magpieChangeSize(change))
    }
}

/** The days as moons from the oldest to today, each as full as its value is against the highest, over the first and the last of their [labels]. */
@Composable
private fun DayMoons(values: List<Double>, labels: List<String>, description: String) {
    val peak = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Never so far apart on a wide page that they stop being one line.
        val across = maxWidth.coerceAtMost(520.dp)
        val moon = (across / values.size.coerceAtLeast(1) * 0.72f).coerceAtMost(26.dp)
        MagpiePlot(Modifier.width(across), spacing = 8.dp) {
            Row(Modifier.fillMaxWidth().semantics { contentDescription = description }, horizontalArrangement = Arrangement.SpaceBetween) {
                values.forEach { PhaseMark((it / peak).toFloat(), size = moon) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Faint(labels.firstOrNull().orEmpty())
                Faint(labels.lastOrNull().orEmpty())
            }
        }
    }
}

/** What the one or two days with requests went to, by model. */
@Composable
private fun DaysByModel(trend: OverviewTrend, metric: OverviewMetric) {
    val parts = trend.split()
    val total = parts.sumOf { it.second }.coerceAtLeast(1e-9)
    Column {
        parts.forEach { (key, value) ->
            val name = key.name.ifBlank { if (key.other) stringResource(Res.string.magpie_overview_other) else key.id }
            MagpieShareRow(name, metricValue(metric, value), value / total, detail = magpiePercent(value / total))
        }
    }
}

// ── quotas ──────────────────────────────────────────────────────────────────────────────────

/** One allowance: whose or which it is ([name]), what is left of it, a thin line lit as far as it is used, and when it starts over. */
@Composable
private fun WindowRow(name: String, window: OverviewWindow, now: Instant, also: String? = null) {
    val used = window.used
    val next = when {
        window.resetsAt != null -> stringResource(Res.string.magpie_overview_resets, magpieUntil(window.resetsAt, now))
        window.runsOutAt != null -> stringResource(Res.string.magpie_overview_ends, magpieUntil(window.runsOutAt, now))
        window.stale -> stringResource(Res.string.magpie_overview_not_read_lately)
        else -> null
    }
    MagpieShareRow(
        name,
        magpieLeft(used, window.unlimited),
        if (window.unlimited || used == null) null else used / 100,
        detail = listOfNotNull(also, next).joinToString(", "),
        tone = if (!window.unlimited && used != null && used >= OVERVIEW_WARN) magpieUsedTone(used / 100, OVERVIEW_WARN / 100, OVERVIEW_CRITICAL / 100) else MagpieTone.Neutral,
    )
}

@Composable
private fun OverviewQuotas(reply: OverviewReply, now: Instant, onTab: (MagpieTab) -> Unit) {
    val list = overviewWatchlist(reply.accounts)
    val warn = "${OVERVIEW_WARN.roundToLong()}%"
    MagpieCard(
        title = stringResource(Res.string.magpie_overview_watchlist),
        subtitle = when {
            list.inUse == 0 -> null
            list.over > 0 -> pluralStringResource(Res.plurals.moon_magpiea_windows_low, list.inUse, list.inUse, list.over, warn)
            else -> pluralStringResource(Res.plurals.moon_magpiea_windows_fine, list.inUse, list.inUse, warn)
        },
        trailing = { OpenLink(MagpieTab.Quotas, onTab, stringResource(Res.string.magpie_overview_all_quotas)) },
    ) {
        if (list.rows.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_overview_watch_empty))
        } else {
            Column { list.rows.forEach { (account, window) -> WindowRow(accountWords(account), window, now, also = window.name) } }
        }
    }
}

// ── the latest requests ─────────────────────────────────────────────────────────────────────

@Composable
private fun OverviewLatest(traffic: OverviewTraffic, now: Instant, onTab: (MagpieTab) -> Unit) {
    val rows = traffic.recent.take(6)
    MagpieCard(
        title = stringResource(Res.string.magpie_overview_latest),
        trailing = { OpenLink(MagpieTab.Requests, onTab, stringResource(Res.string.magpie_overview_request_log)) },
    ) {
        if (rows.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_overview_latest_empty))
        } else {
            Column { rows.forEach { LatestRow(it, now) } }
        }
    }
}

/** One request in the ledger: when, which model, who served it with how much and how long, and what it cost. A failed one says so. */
@Composable
private fun LatestRow(r: OverviewRequest, now: Instant) {
    val who = r.servedBy.ifBlank { r.provider }.ifBlank { "—" }
    LedgerRow(
        time = ledgerTime(overviewEpochMs(r.t)?.let { it / 1000.0 }, now.toEpochMilliseconds()),
        title = r.name,
        modifier = Modifier.semantics(mergeDescendants = true) {},
        detail = if (r.ok) {
            stringResource(Res.string.moon_magpiea_request_line, who, magpieCount(r.prompt), magpieCount(r.out), liveSeconds(r.ms))
        } else {
            stringResource(Res.string.moon_magpiea_request_failed, who, r.status?.toString() ?: "—", liveSeconds(r.ms))
        },
        detailLines = 2,
        gutter = 0.dp,
        // What failed says so beside its name: at the end of the row the mark would push its cost out of line with the others.
        beside = if (r.effort.isBlank() && r.ok) null else ({
            if (r.effort.isNotBlank()) MagpiePill(r.effort)
            if (!r.ok) MagpieDot(MagpieTone.Bad)
        }),
        after = { Text(magpieUsd(r.cost), style = Theme[typography][bodySmall].magpieFigures(), color = Theme[colors][textSecondary], maxLines = 1) },
    )
}

// ── the last thirty days ────────────────────────────────────────────────────────────────────

/** One of the thirty days' numbers: its [value], what it counts ([line]), how the last week moved and its last two weeks. */
private class OverviewMonthLine(val metric: OverviewMetric, val value: String, val line: String, val change: Double?, val spark: List<Double>?, val tone: MagpieTone)

@Composable
private fun OverviewMonth(traffic: OverviewTraffic) {
    val t = traffic.totals
    val series = traffic.series
    val span = series.takeLast(DAYS)
    val trends = overviewActiveCount(span.map { it.calls.toDouble() }) >= 5
    val last = series.takeLast(7)
    val before = series.dropLast(7).takeLast(7)
    val compare = before.any { it.calls > 0 }
    val first = series.indexOfFirst { it.calls > 0 }
    val since = if (first > 6) series[first].label.takeIf { it.isNotBlank() } else null
    val activeDays = overviewActiveCount(series.map { it.calls.toDouble() })
    val today = series.lastOrNull()
    val lines = OverviewMetric.entries.map { m ->
        OverviewMonthLine(
            metric = m,
            value = when (m) {
                OverviewMetric.Requests -> magpieCount(t.calls)
                OverviewMetric.Tokens -> magpieCount(t.allTokens)
                OverviewMetric.Cost -> magpieUsd(t.cost)
                OverviewMetric.Cache -> magpiePercent(t.cacheShare, 1)
                OverviewMetric.FirstToken -> liveSeconds(t.ttftMs)
                OverviewMetric.Speed -> metricValue(m, t.tps)
                OverviewMetric.Errors -> livePercent(t.failShare)
                OverviewMetric.Output -> magpieCount(t.output)
            },
            line = when (m) {
                OverviewMetric.Requests -> if (today != null && today.calls > 0) {
                    stringResource(Res.string.magpie_overview_today, magpieCount(today.calls))
                } else {
                    pluralStringResource(Res.plurals.magpie_overview_active_days, activeDays, activeDays)
                }
                OverviewMetric.Tokens -> stringResource(Res.string.moon_magpiea_tokens_line, magpieCount(t.output), magpieCount(t.reasoning))
                OverviewMetric.Cost -> if (t.calls > 0) stringResource(Res.string.magpie_overview_cost_sub, magpieUsd(t.perRequest)) else stringResource(Res.string.magpie_overview_cost_sub_none)
                OverviewMetric.Cache -> stringResource(Res.string.magpie_overview_cache_sub, magpieCount(t.cacheRead))
                OverviewMetric.FirstToken -> stringResource(Res.string.magpie_overview_ttft_sub)
                OverviewMetric.Speed -> stringResource(Res.string.magpie_overview_speed_sub)
                OverviewMetric.Errors -> stringResource(Res.string.moon_magpiea_errors_line, magpieCount(t.errors), magpieCount(t.retried))
                OverviewMetric.Output -> stringResource(Res.string.magpie_overview_output_sub, magpieCount(t.reasoning))
            },
            change = if (compare) overviewChange(m.aggregate(last), m.aggregate(before)) else null,
            spark = if (trends) span.map { m.of(it) }.let { v -> if (m.additive) v.map { it ?: 0.0 } else v.filterNotNull() } else null,
            tone = if (m == OverviewMetric.Errors && (t.failShare ?: 0.0) >= 0.05) MagpieTone.Bad else MagpieTone.Neutral,
        )
    }
    MagpieCard(
        title = if (since != null) stringResource(Res.string.magpie_overview_since, since) else stringResource(Res.string.magpie_overview_last_30),
        subtitle = when {
            compare -> stringResource(Res.string.magpie_overview_change_note)
            since != null -> pluralStringResource(Res.plurals.magpie_overview_active_days_so_far, activeDays, activeDays)
            else -> null
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // A small phone, or large text, needs the room for the words.
            val roomy = maxWidth >= 300.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            Column { lines.forEach { MonthRow(it, roomy) } }
        }
    }
}

@Composable
private fun MonthRow(line: OverviewMonthLine, roomy: Boolean) {
    val change = line.change
    val spark = line.spark
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(metricName(line.metric), style = lunaRowWords, color = Theme[colors][text])
            Text(line.line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        if (roomy && spark != null && spark.size > 1) MagpieSparkline(spark, Modifier.width(52.dp), height = 18.dp)
        // Wide enough for every number, so the lines before them stand under each other.
        Column(Modifier.widthIn(min = 88.dp, max = 132.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(line.value, style = lunaRowWords.copy(fontWeight = FontWeight.Normal).magpieFigures(), color = line.tone.textColor(), maxLines = 1)
            if (change != null) {
                // Only failing more often is bad news; how much one asks isn't.
                MagpieChange(magpieChange(change), if (line.metric == OverviewMetric.Errors && change >= 0.02) MagpieTone.Bad else MagpieTone.Neutral)
            }
        }
    }
}

// ── top models ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun OverviewModels(traffic: OverviewTraffic, onTab: (MagpieTab) -> Unit) {
    val (models, total) = overviewTopModels(traffic)
    val used = traffic.byModel.count { it.calls > 0 }
    MagpieCard(
        title = stringResource(Res.string.magpie_overview_top_models),
        subtitle = if (used > 0) pluralStringResource(Res.plurals.moon_magpiea_models_share, used, used) else null,
        trailing = { OpenLink(MagpieTab.Models, onTab, stringResource(Res.string.magpie_overview_details)) },
    ) {
        if (models.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_overview_models_empty))
        } else {
            Column {
                models.forEach { m ->
                    val share = m.calls.toDouble() / total.coerceAtLeast(1)
                    MagpieShareRow(
                        m.modelName,
                        if (share > 0 && share < 0.005) "<1%" else magpiePercent(share),
                        share,
                        detail = pluralStringResource(Res.plurals.moon_magpiea_model_line, m.calls.toInt(), magpieCount(m.calls), magpieUsd(m.cost), magpieCount(m.allTokens)),
                    )
                }
            }
        }
    }
}

// ── who answers ─────────────────────────────────────────────────────────────────────────────

/** The account Hermes's requests go to, what is left of it, and the model they ask for. */
@Composable
private fun OverviewServing(reply: OverviewReply, now: Instant) {
    val account = reply.servingAccount
    val scope = reply.scope.label.ifBlank { stringResource(Res.string.magpie_live_hermes) }
    MagpieCard(
        title = stringResource(Res.string.magpie_overview_serving_now),
        subtitle = if (account != null) stringResource(Res.string.magpie_overview_serving_detail, scope) else null,
    ) {
        if (account == null) MagpieEmpty(stringResource(Res.string.magpie_overview_serving_unknown)) else ServingAccount(account, reply.hermes?.recent?.firstOrNull(), now)
        val model = reply.model
        if (model != null) {
            ServingModel(model)
        } else if (reply.settings.model.isNotBlank()) {
            MagpieKeyValue(stringResource(Res.string.magpie_overview_model), reply.settings.model)
        }
    }
}

@Composable
private fun ServingAccount(account: OverviewAccount, newest: OverviewRequest?, now: Instant) {
    val windows = account.mainWindows
    val about = listOfNotNull(
        account.plan.takeIf { it.isNotBlank() },
        account.user.takeIf { it.isNotBlank() }?.let { it.removeSuffix("…") + "…" },
        if (account.serving) stringResource(Res.string.magpie_overview_live) else null,
    )
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        World(account.name, size = 42.dp, mark = if (account.serving) WorldMark(1f, PhaseTone.Lit) else null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(account.name, style = lunaRowWords, color = Theme[colors][text])
            if (about.isNotEmpty()) Text(about.joinToString(", "), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
    if (windows.isNotEmpty()) {
        Column { windows.forEach { WindowRow(it.name, it, now) } }
    } else {
        MagpieEmpty(stringResource(if (account.balance.isNotBlank()) Res.string.magpie_overview_no_windows_balance else Res.string.magpie_overview_no_windows))
    }
    val routed = windows.mapNotNull { it.routedCalls }.maxOrNull() ?: 0L
    Column {
        account.lastServedAt?.let { MagpieKeyValue(stringResource(Res.string.magpie_overview_last_served), magpieAgo(it, now)) }
        account.readAt?.let { MagpieKeyValue(stringResource(Res.string.magpie_overview_quota_read), magpieAgo(it, now)) }
        if (newest != null && newest.servedBy.isNotBlank()) {
            MagpieKeyValue(stringResource(Res.string.magpie_overview_served_via), listOf(newest.servedBy, newest.access).filter { it.isNotBlank() }.joinToString(", "))
        }
        if (routed > 0) MagpieKeyValue(stringResource(Res.string.magpie_overview_routed_here), pluralStringResource(Res.plurals.magpie_overview_routed_count, routed.toInt(), magpieCount(routed)))
        if (account.balance.isNotBlank()) MagpieKeyValue(stringResource(Res.string.magpie_overview_balance), account.balance)
    }
}

/** Hermes's model as the catalogue has it: how much it takes in and gives out, and what that costs. */
@Composable
private fun ServingModel(model: OverviewModel) {
    val lines = listOfNotNull(
        listOfNotNull(
            model.context?.let { stringResource(Res.string.magpie_overview_context, magpieCount(it)) },
            model.maxOutput?.let { stringResource(Res.string.magpie_overview_max_out, magpieCount(it)) },
        ).joinToString(", ").takeIf { it.isNotEmpty() },
        model.price?.let { p ->
            val prices = listOfNotNull(
                stringResource(Res.string.magpie_overview_price_in, dollarsPerMillion(p.prompt)),
                stringResource(Res.string.magpie_overview_price_out, dollarsPerMillion(p.completion)),
                p.cacheRead?.let { stringResource(Res.string.magpie_overview_price_cache_read, dollarsPerMillion(it)) },
                p.cacheWrite?.let { stringResource(Res.string.magpie_overview_price_cache_write, dollarsPerMillion(it)) },
            )
            stringResource(Res.string.magpie_overview_per_million, prices.joinToString(", "))
        },
    )
    Column(Modifier.fillMaxWidth().padding(top = 4.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        MagpieLabel(stringResource(Res.string.magpie_overview_model))
        Text(model.name.ifBlank { model.id }, style = lunaRowWords, color = Theme[colors][text])
        lines.forEach { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
    }
}

// ── health ──────────────────────────────────────────────────────────────────────────────────

@Composable
private fun OverviewHealth(health: LiveHealthReply?, onTab: (MagpieTab) -> Unit) {
    val me = health?.hermes
    val everyone = health?.gateway
    val days = health?.days ?: 7
    MagpieCard(
        title = stringResource(Res.string.moon_magpiea_health),
        subtitle = if (days == 1) stringResource(Res.string.magpie_chats_span_today) else stringResource(Res.string.magpie_chats_span_days, days),
        trailing = { OpenLink(MagpieTab.Live, onTab, stringResource(Res.string.magpie_overview_details)) },
    ) {
        when {
            health == null -> Faint(stringResource(Res.string.magpie_overview_health_reading))
            me == null -> MagpieEmpty(stringResource(Res.string.magpie_live_health_none_data))
            me.healthy -> HealthyDays(me, days)
            else -> UnhealthyDays(me, days)
        }
        if (everyone != null) {
            Text(
                stringResource(
                    Res.string.moon_magpiea_gateway_line, livePercent(everyone.rate(LiveHealthKind.Errors)), magpieCount(everyone.retried), magpieCount(everyone.loops), magpieCount(everyone.calls),
                ),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textTertiary],
            )
        }
    }
}

@Composable
private fun HealthyDays(me: LiveHealthBlock, days: Int) {
    MagpieState(
        stringResource(Res.string.magpie_overview_all_healthy),
        line = if (me.calls > 0) {
            pluralStringResource(Res.plurals.magpie_overview_healthy_in, me.calls.toInt(), magpieCount(me.calls))
        } else {
            stringResource(Res.string.magpie_overview_healthy)
        },
    )
    if (me.series.size > 1) {
        val perSpan = stringResource(if (days == 1) Res.string.magpie_overview_requests_per_hour else Res.string.magpie_overview_requests_per_day)
        MagpiePlot {
            MagpieBars(me.series.map { it.calls.toDouble() }, height = 36.dp)
            Faint(perSpan)
        }
    }
}

@Composable
private fun UnhealthyDays(me: LiveHealthBlock, days: Int) {
    val failing = me.rate(LiveHealthKind.Errors) ?: 0.0
    Column {
        HealthLine(
            stringResource(Res.string.magpie_live_health_failed), me, LiveHealthKind.Errors,
            when {
                failing >= 0.05 -> MagpieTone.Bad
                failing >= 0.01 -> MagpieTone.Warn
                else -> MagpieTone.Neutral
            },
        )
        HealthLine(stringResource(Res.string.magpie_live_health_retried), me, LiveHealthKind.Retried)
        HealthLine(stringResource(Res.string.magpie_live_health_canceled), me, LiveHealthKind.Canceled)
        MagpieKeyValue(
            stringResource(Res.string.magpie_live_health_loops),
            if (me.loops > 0) magpieCount(me.loops) + ", " + stringResource(Res.string.magpie_overview_stopped_by_magpie) else stringResource(Res.string.magpie_overview_none),
            tone = if (me.loops > 0) MagpieTone.Bad else MagpieTone.Neutral,
        )
    }
    val problems = me.series.map { it.problems.toDouble() }
    if (overviewActiveCount(problems) > 1) {
        MagpiePlot {
            MagpieBars(problems, height = 36.dp)
            MagpieAxis(
                listOf(
                    me.series.first().label,
                    stringResource(if (days == 1) Res.string.magpie_overview_problems_per_hour else Res.string.magpie_overview_problems_per_day),
                    me.series.last().label,
                ),
            )
        }
    }
}

/** How many requests met a [kind] of trouble, and what share of all that is. */
@Composable
private fun HealthLine(name: String, me: LiveHealthBlock, kind: LiveHealthKind, tone: MagpieTone = MagpieTone.Neutral) {
    val n = me.count(kind)
    val requests = pluralStringResource(Res.plurals.magpie_live_requests, n.toInt(), magpieCount(n))
    MagpieKeyValue(name, if (n > 0) requests + ", " + livePercent(me.rate(kind)) else requests, tone = tone)
}

// ── Hermes's key and Magpie ─────────────────────────────────────────────────────────────────

@Composable
private fun OverviewKeyPart(reply: OverviewReply, key: OverviewKey?) {
    val id = reply.identity
    val name = key?.name?.ifBlank { null } ?: id.keyName.ifBlank { stringResource(Res.string.magpie_overview_unnamed_key) }
    val exact = key?.exact ?: id.exact
    val shared = key?.shared ?: id.shared
    val limited = key?.rateLimited == true
    MagpieCard(title = stringResource(Res.string.magpie_overview_key), subtitle = stringResource(Res.string.magpie_overview_key_detail)) {
        MagpieState(
            name,
            line = listOfNotNull(
                stringResource(
                    when {
                        exact -> Res.string.magpie_overview_key_own
                        shared -> Res.string.magpie_overview_key_shared
                        else -> Res.string.magpie_overview_key_unmatched
                    },
                ),
                if (limited) stringResource(Res.string.magpie_overview_key_limited) else null,
            ).joinToString(", ").replaceFirstChar { it.uppercase() },
            tone = if (limited) MagpieTone.Warn else if (exact) MagpieTone.Good else MagpieTone.Neutral,
        )
        if (key != null) {
            Column {
                MagpieKeyValue(stringResource(if (exact) Res.string.magpie_overview_key_today else Res.string.magpie_overview_key_today_whole), usageLine(key.usage["today"]))
                MagpieKeyValue(stringResource(Res.string.magpie_overview_key_30d), usageLine(key.usage["30d"]))
            }
            if (key.tiers.isNotEmpty()) {
                Column {
                    MagpieLabel(stringResource(Res.string.magpie_overview_routing))
                    key.tiers.forEach { tier ->
                        MagpieKeyValue(tier.tier.ifBlank { "—" }, listOf(tier.model, tier.provider).filter { it.isNotBlank() }.joinToString(", "))
                    }
                }
            }
        }
        if (reply.settings.model.isNotBlank()) MagpieKeyValue(stringResource(Res.string.magpie_overview_hermes_model), reply.settings.model)
    }
}

/** What went over the key in a period: "214 requests, 9.1M tokens, $18.40, 1 error". */
@Composable
private fun usageLine(u: OverviewKeyUsage?): String = when {
    u == null -> "—"
    u.calls == 0L -> stringResource(Res.string.magpie_overview_no_requests)
    else -> listOfNotNull(
        pluralStringResource(Res.plurals.magpie_live_requests, u.calls.toInt(), magpieCount(u.calls)),
        stringResource(Res.string.magpie_overview_n_tokens, magpieCount(u.tokens)),
        u.cost?.let { magpieUsd(it) },
        u.errors.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.magpie_overview_errors_count, it.toInt(), magpieCount(it)) },
    ).joinToString(", ")
}

/** Magpie itself: whether it answers, and what it has to offer. */
@Composable
private fun OverviewRouter(reply: OverviewReply) {
    val m = reply.magpie
    MagpieCard(title = stringResource(Res.string.magpie_overview_magpie)) {
        MagpieState(
            stringResource(if (m.answering) Res.string.magpie_overview_online else Res.string.magpie_overview_offline),
            tone = if (m.answering) MagpieTone.Good else MagpieTone.Bad,
        )
        Column {
            if (m.version.isNotBlank()) MagpieKeyValue(stringResource(Res.string.magpie_overview_version), m.version)
            // Zero here means Magpie didn't say.
            if (m.models > 0) MagpieKeyValue(stringResource(Res.string.magpie_overview_models), magpieCount(m.models))
            if (m.apis > 0) MagpieKeyValue(stringResource(Res.string.magpie_overview_apis), magpieCount(m.apis))
            if (m.mcpServers.isNotEmpty()) MagpieKeyValue(stringResource(Res.string.magpie_overview_mcp), magpieCount(m.mcpServers.size))
            if (reply.inventory.total > 0) {
                MagpieKeyValue(stringResource(Res.string.magpie_overview_accounts), stringResource(Res.string.magpie_overview_accounts_on, reply.inventory.on, reply.inventory.total))
            }
        }
    }
}
