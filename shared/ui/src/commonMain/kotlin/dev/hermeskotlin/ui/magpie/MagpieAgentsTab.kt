package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.AgentsApp
import dev.hermeskotlin.core.magpie.AgentsAppReply
import dev.hermeskotlin.core.magpie.AgentsCodingAgent
import dev.hermeskotlin.core.magpie.AgentsCount
import dev.hermeskotlin.core.magpie.AgentsDay
import dev.hermeskotlin.core.magpie.AgentsKey
import dev.hermeskotlin.core.magpie.AgentsKeyOrder
import dev.hermeskotlin.core.magpie.AgentsMetric
import dev.hermeskotlin.core.magpie.AgentsPart
import dev.hermeskotlin.core.magpie.AgentsReply
import dev.hermeskotlin.core.magpie.AgentsSession
import dev.hermeskotlin.core.magpie.AgentsSessionInfo
import dev.hermeskotlin.core.magpie.AgentsSessionSort
import dev.hermeskotlin.core.magpie.AgentsTranscript
import dev.hermeskotlin.core.magpie.activeApps
import dev.hermeskotlin.core.magpie.agentsDuplicateTitles
import dev.hermeskotlin.core.magpie.agentsFilterSessions
import dev.hermeskotlin.core.magpie.agentsModelMix
import dev.hermeskotlin.core.magpie.agentsSessionApps
import dev.hermeskotlin.core.magpie.agentsSortKeys
import dev.hermeskotlin.core.magpie.codingAgents
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.hermesApp
import dev.hermeskotlin.core.magpie.hermesShare
import dev.hermeskotlin.core.magpie.magpieErrors
import dev.hermeskotlin.core.magpie.metric
import dev.hermeskotlin.core.magpie.rankedApps
import dev.hermeskotlin.core.magpie.requestsOf
import dev.hermeskotlin.core.magpie.updatesAvailable
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.CopyButton
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.LunaHermesFind
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Duration.Companion.seconds
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The Agents tab: every app that calls Magpie, the sessions it captured (a conversation is read only when it's asked
// for), the coding agents where Magpie runs, and every caller key with what it spent.

private val RANGES = listOf(1, 7, 30)

/** How many apps, and how many sessions or keys, a list opens with; the rest come with a tap. */
private const val APPS_FIRST = 8
private const val ROWS_FIRST = 10

/** How many apps the sessions can be narrowed to: those with the most of them. */
private const val SESSION_APPS = 5

/** From which share of failed requests on an app's line says so. */
private const val APP_FAILS = 0.02

/** How many days with failed requests are named before the rest are counted. */
private const val DAYS_NAMED = 5

/** The Agents tab, read again every minute as the desktop page is. */
@Composable
internal fun MagpieAgentsTab() {
    var days by rememberSaveable { mutableStateOf(7) }
    val load = handbookKeep(rememberMagpie("agents", mapOf("days" to days.toString()), every = 60.seconds) { it.decodeMagpie<AgentsReply>() })
    MagpieLoaded(load, skeleton = { ListSkeleton() }) { reply ->
        MagpieAgentsView(reply, days = days, onDays = { days = it }, notes = load.notes, fetchedAt = load.fetchedAt)
    }
}

/** The Agents tab drawn from its reply, with the pages of an app and of a session that it opens. */
@Composable
internal fun MagpieAgentsView(
    reply: AgentsReply,
    days: Int = reply.days,
    onDays: (Int) -> Unit = {},
    notes: List<String> = emptyList(),
    fetchedAt: String? = null,
) {
    var app by rememberSaveable { mutableStateOf<String?>(null) }
    var session by rememberSaveable { mutableStateOf<String?>(null) }
    val period: @Composable ColumnScope.() -> Unit = {
        MagpieChoices(RANGES, days, onDays, { agentsRangeLabel(it) })
        MagpieNotes(notes)
    }
    if (reply.apps.isEmpty() && reply.sessions.isEmpty() && reply.agents.isEmpty() && reply.keys.isEmpty()) {
        HandbookNothing(MagpieTab.Agents, stringResource(Res.string.magpie_agents_apps_empty, agentsRangePhrase(reply.days)), over = period)
        return
    }
    MagpieTabScroll {
        period()
        AgentsLead(reply)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = Arrangement.spacedBy(MagpieGap)
            if (maxWidth >= 760.dp) {
                // The two columns come out about as tall: apps over keys, sessions over the coding agents.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gap) {
                    Column(Modifier.weight(1f), verticalArrangement = gap) {
                        AgentsApps(reply) { app = it }
                        AgentsKeys(reply)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = gap) {
                        AgentsSessions(reply) { session = it }
                        AgentsCoding(reply)
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = gap) {
                    AgentsApps(reply) { app = it }
                    AgentsSessions(reply) { session = it }
                    AgentsCoding(reply)
                    AgentsKeys(reply)
                }
            }
        }
        MagpieUpdated(fetchedAt, Modifier.padding(horizontal = HandbookInset, vertical = 6.dp))
    }
    HandbookSheet(reply.apps.firstOrNull { it.id == app }, onDismiss = { app = null }) { shown ->
        val load = rememberMagpie("agents/app", mapOf("id" to shown.id, "days" to reply.days.toString())) { it.decodeMagpie<AgentsAppReply>() }
        MagpieAgentsAppPage(shown, load, reply.days, reply.dashboardUrl)
    }
    AgentsSessionSheet(reply.sessions.firstOrNull { it.key == session }, onDismiss = { session = null })
}

/** How the page opens: what the apps' requests cost in the period, how many they were, and how many of them were Hermes's. */
@Composable
private fun AgentsLead(reply: AgentsReply) {
    val t = reply.totals
    val hermes = reply.hermesApp
    val share = reply.hermesShare
    if (t.calls <= 0) {
        HandbookLead(stringResource(Res.string.magpie_agents_apps_empty, agentsRangePhrase(reply.days)))
        return
    }
    HandbookBig(
        magpieUsd(t.cost),
        listOf(
            pluralStringResource(Res.plurals.moon_magpieb_agents_cost, handbookMany(t.calls), magpieCount(t.calls), magpieCount(t.tokens), agentsRangePhrase(reply.days)),
            pluralStringResource(Res.plurals.moon_magpieb_agents_sent, reply.activeApps, reply.activeApps),
            if (hermes == null || share == null || hermes.calls <= 0) {
                stringResource(Res.string.moon_magpieb_agents_hermes_none)
            } else {
                pluralStringResource(
                    if (hermes.hermesExact) Res.plurals.moon_magpieb_agents_hermes else Res.plurals.moon_magpieb_agents_hermes_shared,
                    handbookMany(hermes.calls),
                    if (share < 0.001) "<0.1%" else magpiePercent(share, if (share < 0.1) 1 else 0),
                    magpieCount(hermes.calls),
                    magpieUsd(hermes.cost),
                )
            },
        ).joinToString(" "),
    )
}

// Apps.

/** The apps that sent requests, by how many, how many tokens or what they cost. */
@Composable
private fun AgentsApps(reply: AgentsReply, onOpen: (String) -> Unit) {
    var metric by rememberSaveable { mutableStateOf(AgentsMetric.Calls) }
    var all by rememberSaveable { mutableStateOf(false) }
    val apps = remember(reply.apps, metric) { reply.rankedApps(metric) }
    val whole = apps.sumOf { it.metric(metric) }
    if (apps.isEmpty()) return
    HandbookPart(
        stringResource(Res.string.magpie_agents_apps_title),
        count = apps.size,
        end = { HandbookOrder(AgentsMetric.entries, metric, { metric = it }, { agentsMetricLabel(it) }) },
    ) {
        (if (all) apps else apps.take(APPS_FIRST)).forEach { AgentsAppRow(it, metric, whole) { onOpen(it.id) } }
        if (apps.size > APPS_FIRST) HandbookMore(all, apps.size) { all = !all }
        if (reply.hermesNote.isNotBlank()) HandbookWords(reply.hermesNote, ink = Theme[colors][textTertiary])
    }
}

/** An app's line: at its end how much it has of what the list is in the order of, and in the line what else it used and when. */
@Composable
private fun AgentsAppRow(app: AgentsApp, metric: AgentsMetric, whole: Double, onClick: () -> Unit) {
    val part = if (whole > 0) app.metric(metric) / whole else null
    val sessions = app.sessions ?: 0
    HandbookRow(
        app.displayName,
        line = listOfNotNull(
            when {
                !app.hermes -> null
                app.hermesExact -> stringResource(Res.string.magpie_agents_pill_hermes)
                else -> stringResource(Res.string.moon_magpieb_agents_shared)
            },
            if (metric == AgentsMetric.Calls) null else handbookRequests(app.calls),
            if (metric == AgentsMetric.Tokens) null else stringResource(Res.string.magpie_agents_tokens_n, magpieCount(app.tokens)),
            if (metric == AgentsMetric.Cost) null else magpieUsd(app.cost),
            if (sessions > 0) pluralStringResource(Res.plurals.magpie_agents_sessions, sessions, sessions) else null,
            if (app.last.isBlank()) null else magpieAgo(app.last),
        ).joinToString(", "),
        lines = 3,
        figure = when (metric) {
            AgentsMetric.Calls -> magpieCount(app.calls)
            AgentsMetric.Tokens -> magpieCount(app.tokens)
            AgentsMetric.Cost -> magpieUsd(app.cost)
        },
        share = part,
        under = part?.let(::agentsShare),
        trouble = if (app.errorRate >= APP_FAILS) stringResource(Res.string.moon_magpieb_failed_share, magpiePercent(app.errorRate, 1)) else null,
        onClick = onClick,
        mark = { World(app.id, size = 42.dp) },
    )
}

private fun agentsShare(fraction: Double): String = when {
    fraction <= 0 -> "0%"
    fraction < 0.01 -> "<1%"
    else -> magpiePercent(fraction)
}

// One app's page.

/** One app's page: what it used in the period, then, once they're read ([load]), its days, models, keys, providers and costliest sessions. */
@Composable
internal fun MagpieAgentsAppPage(app: AgentsApp, load: MagpieLoad<AgentsAppReply>, days: Int, dashboardUrl: String) {
    val detail = load.value
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(
            app.displayName,
            subtitle = listOfNotNull(
                agentsRangePhrase(days),
                if (app.last.isBlank()) null else stringResource(Res.string.moon_magpieb_last_request, magpieAgo(app.last)),
            ).joinToString(", ").replaceFirstChar { it.uppercase() },
            leading = { World(app.id, size = 44.dp) },
        )
        HandbookLeaf {
            if (load.error != null) {
                MagpieNotice(load.error, MagpieTone.Bad, icon = Glyphs.CloudOff) { MagpieLink(stringResource(Res.string.magpie_retry), load.retry) }
            }
            MagpieNotes(load.notes)
            if (detail != null) {
                AgentsAppFigures(detail)
                AgentsAppDays(detail)
                AgentsAppModels(detail.models)
                AgentsAppCounts(stringResource(Res.string.magpie_agents_app_keys), detail.keys)
                AgentsAppCounts(stringResource(Res.string.magpie_agents_app_providers), detail.providers)
                AgentsAppSessions(app, detail)
            } else if (load.error == null) {
                HandbookWaiting(4)
            }
            HandbookOut(dashboardUrl, "gateway", Modifier.padding(top = 10.dp))
        }
    }
}

/** What the app comes to in the period, and how much of it failed. */
@Composable
private fun AgentsAppFigures(detail: AgentsAppReply) {
    val t = detail.totals ?: return
    val hit = t.cacheHit
    HandbookFigures(
        listOfNotNull(
            magpieCount(t.calls) to stringResource(Res.string.magpie_agents_stat_requests),
            magpieCount(t.tokens) to stringResource(Res.string.magpie_agents_stat_tokens),
            magpieUsd(t.cost) to stringResource(Res.string.magpie_agents_stat_cost),
            if (hit != null) magpiePercent(hit) to stringResource(Res.string.magpie_agents_stat_cache) else null,
        ),
    )
    if (t.errors > 0 && t.calls > 0) {
        val part = t.errors.toDouble() / t.calls
        HandbookWords(
            pluralStringResource(Res.plurals.moon_magpieb_agents_failed, handbookMany(t.errors), magpieCount(t.errors), magpiePercent(part, 1)),
            Modifier.padding(top = 8.dp),
            ink = Theme[colors][if (part >= APP_FAILS) danger else textSecondary],
        )
    }
}

/** The app's last two weeks, or its last month, as moons; under them the busiest day or the one picked, and the days that had failures. */
@Composable
private fun AgentsAppDays(detail: AgentsAppReply) {
    val span = if (detail.days >= 30) 30 else 14
    val series = remember(detail) { detail.series.takeLast(span) }
    var picked by remember(detail) { mutableStateOf<Int?>(null) }
    HandbookPart(stringResource(Res.string.magpie_models_per_day), line = pluralStringResource(Res.plurals.moon_magpieb_last_days, span, span)) {
        if (series.isEmpty()) {
            HandbookWords(stringResource(Res.string.magpie_agents_app_no_days))
        } else {
            HandbookMoons(remember(series) { series.map { it.calls.toDouble() } }, picked, { picked = it }, { agentsDayWords(series[it]) })
            val day = picked?.let { series.getOrNull(it) }
            val most = series.maxBy { it.calls }
            val failed = series.filter { it.errors > 0 }
            when {
                day != null -> HandbookWords(agentsDayWords(day))
                most.calls > 0 -> HandbookWords(pluralStringResource(Res.plurals.moon_magpieb_moons_requests, handbookMany(most.calls), agentsDay(most), magpieCount(most.calls)))
                else -> HandbookWords(stringResource(Res.string.magpie_models_no_requests))
            }
            if (day == null && failed.isNotEmpty()) {
                val days = handbookNames(failed.map { agentsDay(it) }, DAYS_NAMED)
                HandbookWords(handbookStop(stringResource(Res.string.moon_magpieb_agents_failed_on, days)), ink = Theme[colors][textTertiary])
            }
        }
    }
}

/** A day by its date, else by the name the plugin gives it. */
private fun agentsDay(d: AgentsDay): String = if (d.time.isBlank()) d.label else handbookDay(d.time.take(10))

/** "Jan 12: 73 requests, 3 errors". */
@Composable
private fun agentsDayWords(d: AgentsDay): String {
    val errors = handbookMany(d.errors)
    return listOfNotNull(
        stringResource(Res.string.magpie_models_day_requests, agentsDay(d), handbookRequests(d.calls)),
        if (errors > 0) pluralStringResource(Res.plurals.magpie_agents_errors, errors, errors) else null,
    ).joinToString(", ")
}

@Composable
private fun AgentsAppModels(models: List<AgentsCount>) {
    val others = stringResource(Res.string.magpie_agents_app_other_models)
    val mix = remember(models, others) { agentsModelMix(models, otherName = others) }
    val total = mix.sumOf { it.calls }
    HandbookPart(stringResource(Res.string.magpie_agents_app_model_mix)) {
        if (mix.isEmpty()) HandbookWords(stringResource(Res.string.magpie_agents_app_no_models))
        mix.forEach { m ->
            val part = if (total > 0) m.calls.toDouble() / total else null
            HandbookRow(m.name, figure = magpieCount(m.calls), share = part, under = part?.let(::agentsShare))
        }
    }
}

/** The keys an app called with, or the providers that answered it, each with its requests; nothing where none are known. */
@Composable
private fun AgentsAppCounts(name: String, counts: List<AgentsCount>) {
    if (counts.isEmpty()) return
    HandbookPart(name) {
        counts.forEach { MagpieKeyValue(it.name.ifBlank { it.id }, handbookRequests(it.calls), Modifier.padding(horizontal = HandbookInset)) }
    }
}

@Composable
private fun AgentsAppSessions(app: AgentsApp, detail: AgentsAppReply) {
    val count = detail.sessionCount
    HandbookPart(
        stringResource(Res.string.magpie_agents_app_sessions),
        line = if (count != null && count > 0) pluralStringResource(Res.plurals.moon_magpieb_agents_costliest, handbookMany(count), magpieCount(count)) else null,
    ) {
        if (detail.sessions.isEmpty()) HandbookWords(stringResource(Res.string.magpie_agents_app_no_sessions))
        detail.sessions.forEach { s ->
            HandbookLedger(
                s.last,
                s.title.ifBlank { stringResource(Res.string.magpie_agents_session_untitled, app.displayName, s.short) },
                line = if (s.tokens > 0) stringResource(Res.string.magpie_agents_tokens_n, magpieCount(s.tokens)) else null,
                figure = magpieUsd(s.cost),
            )
        }
    }
}

// Sessions.

/** The sessions Magpie captured, a ledger to search, narrow to an app and order. */
@Composable
private fun AgentsSessions(reply: AgentsReply, onOpen: (String) -> Unit) {
    var sort by rememberSaveable { mutableStateOf(AgentsSessionSort.Cost) }
    var app by rememberSaveable { mutableStateOf<String?>(null) }
    var more by rememberSaveable { mutableStateOf(false) }
    val search = rememberTextFieldState()
    val needle = search.text.toString()
    val info = reply.sessionInfo
    val all = reply.sessions
    val apps = remember(all) { agentsSessionApps(all) }
    val twice = remember(all) { agentsDuplicateTitles(all) }
    val only = app?.takeIf { id -> apps.any { it.id == id } }
    val list = remember(all, only, needle, sort) { agentsFilterSessions(all, only, needle, sort) }
    HandbookPart(
        stringResource(Res.string.magpie_agents_sessions_title),
        count = handbookMany(info.count).takeIf { it > 0 },
        line = stringResource(Res.string.magpie_agents_sessions_subtitle),
        end = if (all.size < 2) null else ({ HandbookOrder(AgentsSessionSort.entries, sort, { sort = it }, { agentsSortLabel(it) }) }),
    ) {
        AgentsSessionDays(info, listed = all.size)
        if (info.readsOff) MagpieNotice(stringResource(Res.string.magpie_agents_reads_off), MagpieTone.Neutral, Modifier.padding(vertical = 4.dp))
        if (info.indexing) MagpieNotice(stringResource(Res.string.magpie_agents_indexing), MagpieTone.Neutral, Modifier.padding(vertical = 4.dp))
        if (all.isEmpty()) {
            HandbookWords(stringResource(Res.string.magpie_agents_sessions_empty, agentsRangePhrase(reply.days)))
        } else {
            LunaHermesFind(search, stringResource(Res.string.magpie_agents_search_sessions), Modifier.padding(vertical = 4.dp))
            if (apps.size > 1) {
                val named = apps.take(SESSION_APPS) + apps.drop(SESSION_APPS).filter { it.id == only }
                val everyone = stringResource(Res.string.magpie_agents_filter_all)
                MagpieChoices(
                    listOf<String?>(null) + named.map { it.id },
                    only,
                    { app = if (it == only) null else it },
                    { id -> named.firstOrNull { it.id == id }?.let { "${it.name} ${it.count}" } ?: "$everyone ${all.size}" },
                )
            }
            if (list.isEmpty()) HandbookWords(stringResource(Res.string.magpie_agents_no_match))
            Column { (if (more) list else list.take(ROWS_FIRST)).forEach { AgentsSessionRow(it, sort, twice = it.title in twice) { onOpen(it.key) } } }
            if (list.size > ROWS_FIRST) HandbookMore(more, list.size) { more = !more }
        }
    }
}

/** How many sessions there were each day, then what one usually came to. */
@Composable
private fun AgentsSessionDays(info: AgentsSessionInfo, listed: Int) {
    val days = info.perDay
    var picked by remember(days) { mutableStateOf<Int?>(null) }
    if (days.size > 1 && days.any { it > 0 }) {
        val says: @Composable (Int) -> String = { i ->
            val n = handbookMany(days[i])
            stringResource(Res.string.magpie_models_day_requests, handbookBack(days.lastIndex - i), pluralStringResource(Res.plurals.magpie_agents_sessions, n, n))
        }
        HandbookMoons(remember(days) { days.map { it.toDouble() } }, picked, { picked = it }, says)
        val most = days.indices.maxBy { days[it] }
        HandbookWords(
            picked?.let { says(it) }
                ?: pluralStringResource(Res.plurals.moon_magpieb_moons_sessions, handbookMany(days[most]), handbookBack(days.lastIndex - most), handbookMany(days[most])),
        )
    }
    val median = info.medianTokens ?: 0.0
    val tenth = info.p90Tokens ?: 0.0
    val usual = listOfNotNull(
        if (median > 0) stringResource(Res.string.moon_magpieb_agents_median, magpieCount(median.toLong())) else null,
        if (tenth > 0) stringResource(Res.string.moon_magpieb_agents_tenth, magpieCount(tenth.toLong())) else null,
        if (listed > 0 && listed < info.count) pluralStringResource(Res.plurals.moon_magpieb_agents_heaviest, listed, listed) else null,
    )
    if (usual.isNotEmpty()) HandbookWords(usual.joinToString(" "))
}

@Composable
private fun agentsSessionTitle(s: AgentsSession): String =
    s.title.ifBlank { stringResource(Res.string.magpie_agents_session_untitled, s.app.ifBlank { s.agent }, s.short) }

/** A session's line of the ledger: when it was last active, whose it was and where, and its cost, or how long it ran in that order. */
@Composable
private fun AgentsSessionRow(s: AgentsSession, sort: AgentsSessionSort, twice: Boolean, onClick: () -> Unit) {
    val ran = s.minutes?.let { agentsRan(it) }
    val tokens = s.tokens
    val byLength = sort == AgentsSessionSort.Longest && ran != null
    val facts = agentsSessionPlace(s, named = s.title.isBlank()) + listOfNotNull(
        if (twice) "#${s.short}" else null,
        if (tokens != null) stringResource(Res.string.magpie_agents_tokens_n, magpieCount(tokens)) else null,
        if (byLength) magpieUsd(s.cost) else ran?.let { stringResource(Res.string.magpie_agents_ran, it) },
    )
    HandbookLedger(
        s.last,
        agentsSessionTitle(s),
        line = facts.joinToString(", "),
        lines = 3,
        figure = if (byLength) ran else magpieUsd(s.cost),
        onClick = onClick,
    )
}

/** Whose session it was and what it worked on; not the app's name where the title already gives it ([named]). */
@Composable
private fun agentsSessionPlace(s: AgentsSession, named: Boolean): List<String> = listOfNotNull(
    if (s.hermesChat) stringResource(Res.string.magpie_agents_pill_hermes_chat) else null,
    s.app.takeIf { !named && it.isNotBlank() },
    s.project.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.magpie_agents_in_project, it) },
)

/** How long a session ran, without a last part that is nothing, kept on one line. */
@Composable
private fun agentsRan(minutes: Double): String =
    if (minutes < 1) stringResource(Res.string.magpie_agents_under_minute) else magpieDuration(minutes * 60_000).replace(Regex(" 0 (s|min|h)$"), "").replace(' ', '\u00A0')

// One session's page.

/** A conversation as read for a session's page: being read, or read (with what went wrong, if anything). */
internal data class MagpieAgentsTalk(
    val loading: Boolean = false,
    val reply: AgentsTranscript? = null,
    val errors: List<String> = emptyList(),
)

/** A session's page over the list. Its conversation is read only once it's asked for, and let go of when the page closes. */
@Composable
private fun AgentsSessionSheet(session: AgentsSession?, onDismiss: () -> Unit) {
    HandbookOver(session, onDismiss) { s ->
        val magpie = LocalMagpie.current
        var shown by remember(s.key) { mutableStateOf(false) }
        var talk by remember(s.key) { mutableStateOf<MagpieAgentsTalk?>(null) }
        val failed = stringResource(Res.string.magpie_load_failed)
        LaunchedEffect(shown, s.key) {
            if (!shown || talk?.reply != null) return@LaunchedEffect
            if (magpie == null) {
                talk = MagpieAgentsTalk(errors = listOf(failed))
                return@LaunchedEffect
            }
            talk = MagpieAgentsTalk(loading = true)
            talk = when (val result = magpie.read("agents/session", mapOf("key" to s.key))) {
                is ApiResult.Success -> MagpieAgentsTalk(
                    reply = runCatching { result.value.decodeMagpie<AgentsTranscript>() }.getOrNull() ?: AgentsTranscript(),
                    errors = result.value.magpieErrors,
                )
                else -> MagpieAgentsTalk(errors = listOf(result.errorMessage ?: failed))
            }
        }
        // The facts and the conversation are two pages, each with a top of its own.
        key(shown) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(bottom = 12.dp)) {
                MagpieAgentsSessionView(s, if (shown) talk ?: MagpieAgentsTalk(loading = true) else null)
            }
        }
        if (s.transcript) {
            HandbookKey(
                stringResource(if (shown) Res.string.magpie_agents_hide_talk else Res.string.magpie_agents_read_talk),
                { shown = !shown },
                if (shown) ButtonVariant.Secondary else ButtonVariant.Primary,
            )
        }
    }
}

/** One session's page: what it came to and on which models, or its conversation once that is asked for ([talk]). */
@Composable
internal fun MagpieAgentsSessionView(session: AgentsSession, talk: MagpieAgentsTalk?) {
    val copy = stringResource(Res.string.magpie_agents_copy_id)
    val active = if (session.last.isBlank()) null else stringResource(Res.string.magpie_agents_active, magpieAgo(session.last))
    val about = agentsSessionPlace(session, named = session.title.isBlank()) + listOfNotNull(active)
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(
            agentsSessionTitle(session),
            subtitle = about.joinToString(", ").ifEmpty { null },
            trailing = { CopyButton(session.key, label = copy) },
        )
        HandbookLeaf { if (talk != null) AgentsConversation(talk) else AgentsSessionFacts(session) }
    }
}

@Composable
private fun AgentsSessionFacts(s: AgentsSession) {
    val calls = s.calls
    val tokens = s.tokens
    val ran = s.minutes
    val errors = handbookMany(s.errors ?: 0L)
    HandbookFigures(
        listOfNotNull(
            magpieUsd(s.cost) to stringResource(Res.string.magpie_agents_stat_cost),
            if (tokens != null) magpieCount(tokens) to stringResource(Res.string.magpie_agents_stat_tokens) else null,
            if (calls != null) magpieCount(calls) to stringResource(Res.string.magpie_agents_stat_requests) else null,
        ),
    )
    Column(Modifier.padding(horizontal = HandbookInset).padding(top = 14.dp)) {
        MagpieKeyValue(stringResource(Res.string.magpie_agents_started), if (s.start.isBlank()) "—" else magpieAgo(s.start))
        if (ran != null) MagpieKeyValue(stringResource(Res.string.magpie_agents_duration), agentsRan(ran))
        MagpieKeyValue(
            stringResource(Res.string.magpie_agents_requests_through),
            if (calls == null) {
                stringResource(Res.string.magpie_agents_not_counted)
            } else {
                listOfNotNull(magpieCount(calls), if (errors > 0) pluralStringResource(Res.plurals.magpie_agents_errors, errors, errors) else null).joinToString(", ")
            },
            tone = if (errors > 0) MagpieTone.Bad else MagpieTone.Neutral,
        )
        MagpieKeyValue(stringResource(Res.string.magpie_agents_cost_per_request), if (calls == null || calls <= 0) "—" else magpieUsd(s.cost / calls))
    }
    if (s.models.isNotEmpty()) {
        val whole = s.models.sumOf { it.cost }
        HandbookPart(stringResource(Res.string.magpie_agents_models)) {
            s.models.forEach { m ->
                HandbookRow(
                    m.model,
                    line = if (m.tokens > 0) stringResource(Res.string.magpie_agents_tokens_n, magpieCount(m.tokens)) else null,
                    figure = magpieUsd(m.cost),
                    share = if (whole > 0) m.cost / whole else null,
                    under = if (whole > 0) agentsShare(m.cost / whole) else null,
                )
            }
        }
    }
    if (s.via.isNotEmpty()) {
        HandbookPart(stringResource(Res.string.magpie_agents_app_providers)) {
            s.via.forEach { v ->
                MagpieKeyValue(listOf(v.provider, v.effort).filter { it.isNotBlank() }.joinToString(", "), handbookRequests(v.calls), Modifier.padding(horizontal = HandbookInset))
            }
        }
    }
    if (!s.transcript) HandbookWords(stringResource(Res.string.magpie_agents_no_text), Modifier.padding(top = 10.dp), ink = Theme[colors][textTertiary])
}

/** A session's conversation to read, or that it's on its way, can't be read or wasn't kept. */
@Composable
private fun AgentsConversation(talk: MagpieAgentsTalk) {
    val reply = talk.reply
    val parts = reply?.parts.orEmpty()
    when {
        talk.loading -> HandbookWaiting()
        parts.isNotEmpty() -> {
            CopyableOnDesktop {
                Column(Modifier.fillMaxWidth().padding(horizontal = HandbookInset), verticalArrangement = Arrangement.spacedBy(22.dp)) { parts.forEach { AgentsSaid(it) } }
            }
            val foot = listOfNotNull(reply?.note?.ifBlank { null }, if (reply?.cut == true) stringResource(Res.string.magpie_agents_talk_cut) else null)
            if (foot.isNotEmpty()) HandbookWords(foot.joinToString(" "), Modifier.padding(top = 16.dp), ink = Theme[colors][textTertiary])
        }
        talk.errors.isNotEmpty() -> MagpieNotice(talk.errors.joinToString(", "))
        else -> HandbookWords(reply?.empty?.ifBlank { null } ?: stringResource(Res.string.magpie_agents_talk_empty))
    }
}

/** What one side said: whose words they are, then the words, a person's in the serif as in a chat. */
@Composable
private fun AgentsSaid(part: AgentsPart) {
    val quiet = Theme[typography][bodySmall]
    val faint = Theme[colors][textTertiary]
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(part.role.ifBlank { stringResource(Res.string.magpie_agents_role_message) }.replaceFirstChar { it.uppercase() }, style = quiet, color = faint)
        val words = part.text.ifBlank { "…" }
        if (part.fromUser) HandbookAsked(words) else Text(words, style = Theme[typography][body], color = Theme[colors][text])
        if (part.clipped) Text(stringResource(Res.string.magpie_agents_shortened).replaceFirstChar { it.uppercase() }, style = quiet, color = faint)
    }
}

// Coding agents.

/** The coding agents Magpie found where it runs: those with an update or requests, then the names of the others. */
@Composable
private fun AgentsCoding(reply: AgentsReply) {
    val (busy, idle) = remember(reply) { reply.codingAgents() }
    val updates = reply.updatesAvailable
    HandbookPart(
        stringResource(Res.string.magpie_agents_coding_title),
        count = reply.agents.size.takeIf { it > 0 },
        line = when {
            reply.agents.isEmpty() -> null
            updates > 0 -> pluralStringResource(Res.plurals.magpie_agents_updates, updates, updates)
            else -> stringResource(Res.string.magpie_agents_up_to_date).replaceFirstChar { it.uppercase() }
        },
    ) {
        if (reply.agents.isEmpty()) HandbookWords(stringResource(Res.string.magpie_agents_coding_empty))
        busy.forEach { AgentsCodingRow(it, reply.requestsOf(it.id)) }
        if (idle.isNotEmpty()) {
            HandbookWords(
                stringResource(
                    Res.string.moon_magpieb_agents_idle,
                    agentsRangePhrase(reply.days),
                    idle.joinToString(", ") { listOf(it.displayName, it.version).filter { word -> word.isNotBlank() }.joinToString(" ") },
                ),
            )
        }
        HandbookWords(stringResource(Res.string.magpie_agents_coding_subtitle), ink = Theme[colors][textTertiary])
        HandbookOut(reply.dashboardUrl, null, words = stringResource(Res.string.moon_magpieb_agents_coding_out))
    }
}

/** A coding agent's line: its version, the models Magpie gives it and how it signs in; a newer version waits for the user. */
@Composable
private fun AgentsCodingRow(agent: AgentsCodingAgent, requests: Long) {
    val providers = agent.sourceProviders
    val signed = when {
        agent.source.isBlank() -> null
        agent.source == "sub" -> stringResource(Res.string.magpie_agents_signed_sub)
        agent.source == "chatgpt" -> stringResource(Res.string.magpie_agents_signed_chatgpt)
        providers != null -> pluralStringResource(Res.plurals.magpie_agents_signed_providers, providers, providers)
        else -> stringResource(Res.string.magpie_agents_signed_other, agent.source)
    }
    val routes = agent.routes.map { if (it.role == "model") stringResource(Res.string.moon_magpieb_uses, it.model) else "${it.role}: ${it.model}" }
    HandbookRow(
        agent.displayName,
        line = listOfNotNull(
            if (agent.version.isBlank()) stringResource(Res.string.magpie_agents_version_unknown) else stringResource(Res.string.moon_magpieb_version, agent.version),
            routes.joinToString(", ").ifEmpty { null },
            signed,
        ).joinToString("\n") { fact -> fact.replaceFirstChar { it.uppercase() } },
        lines = 8,
        figure = if (requests > 0) magpieCount(requests) else null,
        under = if (requests > 0) stringResource(Res.string.magpie_agents_requests_word) else null,
        trouble = when {
            !agent.update -> null
            agent.latest.isBlank() -> stringResource(Res.string.moon_magpieb_update_out)
            else -> stringResource(Res.string.moon_magpieb_update_version, agent.latest)
        },
        waits = true,
        mark = { World(agent.id, size = 42.dp) },
    )
}

// Caller keys.

/** The keys apps call Magpie with, by their names and masked forms, each with what it spent. */
@Composable
private fun AgentsKeys(reply: AgentsReply) {
    var order by rememberSaveable { mutableStateOf(AgentsKeyOrder.Requests) }
    var all by rememberSaveable { mutableStateOf(false) }
    val keys = remember(reply.keys, order) { agentsSortKeys(reply.keys, order) }
    val t = reply.totals
    HandbookPart(
        stringResource(Res.string.magpie_agents_keys_title),
        count = keys.size.takeIf { it > 0 },
        line = listOfNotNull(
            if (t.keys > 0) pluralStringResource(Res.plurals.moon_magpieb_agents_keys_used, t.keys, t.keysUsed, t.keys, agentsRangePhrase(reply.days)) else null,
            if (keys.isNotEmpty()) stringResource(Res.string.moon_magpieb_agents_keys_masked) else null,
        ).joinToString(" ").ifEmpty { null },
        end = if (keys.size < 2) null else ({ HandbookOrder(AgentsKeyOrder.entries, order, { order = it }, { agentsKeyOrderLabel(it) }) }),
    ) {
        if (keys.isEmpty()) HandbookWords(stringResource(Res.string.magpie_agents_keys_empty))
        (if (all) keys else keys.take(ROWS_FIRST)).forEach { AgentsKeyRow(it, order) }
        if (keys.size > ROWS_FIRST) HandbookMore(all, keys.size) { all = !all }
        HandbookOut(reply.dashboardUrl, "gateway", words = stringResource(Res.string.moon_magpieb_agents_keys_out))
    }
}

/** A key's line: its masked form, whose it is and what it spent, and at the end what the list is in the order of. */
@Composable
private fun AgentsKeyRow(k: AgentsKey, order: AgentsKeyOrder) {
    val used = k.period?.takeIf { it.calls > 0 }
    val spent = k.today != null || k.month != null || k.total != null
    val requests = if (used != null) handbookRequests(used.calls) else null
    val inRange = if (used != null) stringResource(Res.string.magpie_agents_key_range, magpieUsd(used.cost)) else null
    val (figure, under) = when (order) {
        AgentsKeyOrder.Requests, AgentsKeyOrder.Name -> used?.let { magpieCount(it.calls) } to inRange
        AgentsKeyOrder.RangeCost -> used?.let { magpieUsd(it.cost) } to requests
        AgentsKeyOrder.Today -> magpieUsd(k.today) to requests
        AgentsKeyOrder.Month -> magpieUsd(k.month) to requests
        AgentsKeyOrder.AllTime -> magpieUsd(k.total) to requests
    }
    HandbookRow(
        k.name.ifBlank { k.id },
        code = k.masked.ifBlank { null },
        line = listOfNotNull(
            if (k.hermes) stringResource(Res.string.magpie_agents_pill_hermes) else null,
            if (k.lan) stringResource(Res.string.magpie_agents_pill_lan) else null,
            if (spent) stringResource(Res.string.moon_magpieb_agents_spend, magpieUsd(k.today), magpieUsd(k.month), magpieUsd(k.total)) else null,
        ).joinToString(", ").ifEmpty { null },
        lines = 4,
        figure = figure,
        stamp = if (used == null) stringResource(Res.string.magpie_agents_key_unused) else null,
        under = under,
        dim = used == null,
    )
}

// Names of the choices.

@Composable
private fun agentsRangeLabel(days: Int): String = stringResource(
    when (days) {
        1 -> Res.string.magpie_agents_range_today
        30 -> Res.string.magpie_agents_range_30
        else -> Res.string.magpie_agents_range_7
    },
)

@Composable
private fun agentsRangePhrase(days: Int): String = stringResource(
    when (days) {
        1 -> Res.string.magpie_agents_in_today
        30 -> Res.string.magpie_agents_in_30
        else -> Res.string.magpie_agents_in_7
    },
)

@Composable
private fun agentsMetricLabel(metric: AgentsMetric): String = stringResource(
    when (metric) {
        AgentsMetric.Calls -> Res.string.magpie_agents_stat_requests
        AgentsMetric.Tokens -> Res.string.magpie_agents_stat_tokens
        AgentsMetric.Cost -> Res.string.magpie_agents_stat_cost
    },
)

@Composable
private fun agentsSortLabel(sort: AgentsSessionSort): String = stringResource(
    when (sort) {
        AgentsSessionSort.Cost -> Res.string.magpie_agents_sort_cost
        AgentsSessionSort.Recent -> Res.string.magpie_agents_sort_recent
        AgentsSessionSort.Longest -> Res.string.magpie_agents_sort_long
    },
)

@Composable
private fun agentsKeyOrderLabel(order: AgentsKeyOrder): String = stringResource(
    when (order) {
        AgentsKeyOrder.Requests -> Res.string.magpie_agents_stat_requests
        AgentsKeyOrder.RangeCost -> Res.string.magpie_agents_key_range_cost
        AgentsKeyOrder.Today -> Res.string.magpie_agents_key_today
        AgentsKeyOrder.Month -> Res.string.magpie_agents_key_month
        AgentsKeyOrder.AllTime -> Res.string.magpie_agents_key_all_time
        AgentsKeyOrder.Name -> Res.string.magpie_agents_key_name
    },
)
