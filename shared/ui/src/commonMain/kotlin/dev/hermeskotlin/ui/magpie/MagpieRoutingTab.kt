package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.magpie.RoutingDecision
import dev.hermeskotlin.core.magpie.RoutingDecisionsReply
import dev.hermeskotlin.core.magpie.RoutingGroupsReply
import dev.hermeskotlin.core.magpie.RoutingSavings
import dev.hermeskotlin.core.magpie.RoutingSpeed
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.routingRenamed
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Duration.Companion.seconds
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The Routing tab: what routing saved, every group with the rule it answers by, why Magpie sent today's requests where
// it did, how the groups pick, how fast their members are and what was renamed. It only reads: a group, its members and
// their order are changed in Magpie, which "Open in Magpie" opens.

private val PERIODS = listOf("7d", "30d", "all")

/** From more days than these on they stand as a fine chart: as moons they would fill the page. */
private const val MOONS_MOST = 35

/** How many members' speeds are listed at first. */
private const val SPEEDS_FIRST = 6

/** The Routing tab. */
@Composable
internal fun MagpieRoutingTab() {
    var period by rememberSaveable { mutableStateOf("30d") }
    val query = remember(period) { mapOf("period" to period) }
    val groups = handbookKeep(rememberMagpie("groups", query, every = 60.seconds) { it.decodeMagpie<RoutingGroupsReply>() })
    val decisions = rememberMagpie("routing", every = 30.seconds) { it.decodeMagpie<RoutingDecisionsReply>() }
    MagpieLoaded(groups, skeleton = { ListSkeleton() }) { reply ->
        MagpieRoutingView(reply, decisions, period = period, onPeriod = { period = it }, notes = groups.notes, fetchedAt = groups.fetchedAt)
    }
}

/** The tab drawn from [reply] (`/groups`) and [decisions] (`/routing`, read on its own). */
@Composable
internal fun MagpieRoutingView(
    reply: RoutingGroupsReply,
    decisions: MagpieLoad<RoutingDecisionsReply>,
    period: String = reply.period,
    onPeriod: (String) -> Unit = {},
    notes: List<String> = emptyList(),
    fetchedAt: String? = null,
) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Kept as it was when it was tapped: the list moves on every half minute.
    var asked by remember { mutableStateOf<RoutingDecision?>(null) }
    val onOpen: (String) -> Unit = { open = it }
    val onAsk: (RoutingDecision) -> Unit = { asked = it }
    MagpieTabScroll {
        if (reply.groups.isEmpty() && notes.isNotEmpty()) {
            MagpieNotice(stringResource(Res.string.magpie_routing_unreadable, notes.joinToString(", ")))
            RoutingWhy(decisions, onAsk)
        } else {
            MagpieChoices(PERIODS, period, onPeriod, { periodLabel(it) })
            if (notes.isNotEmpty()) MagpieNotice(stringResource(Res.string.magpie_routing_part_missing, notes.joinToString(", ")))
            RoutingLead(reply.savings, reply.period)
            val missing = reply.hermes.missing.filter { it.group.isNotBlank() }
            if (missing.isNotEmpty()) MagpieNotice(stringResource(Res.string.magpie_routing_missing, missing.joinToString(", ") { "group/${it.group}" }))
            if (isDesktop) {
                MagpieColumns(left = { RoutingWhy(decisions, onAsk) }, right = { RoutingSaved(reply, onOpen) })
                RoutingGroups(reply, onOpen)
                MagpieColumns(
                    left = {
                        RoutingModes(reply)
                        RoutingAliases(reply.hermes.tiers.map { it.tier to it.model })
                        RoutingRenames(reply, onOpen)
                    },
                    right = { RoutingSpeeds(reply) },
                )
            } else {
                RoutingGroups(reply, onOpen)
                RoutingWhy(decisions, onAsk)
                RoutingSaved(reply, onOpen)
                RoutingModes(reply)
                RoutingSpeeds(reply)
                RoutingAliases(reply.hermes.tiers.map { it.tier to it.model })
                RoutingRenames(reply, onOpen)
            }
        }
        Column(Modifier.padding(top = 10.dp)) {
            HandbookOut(reply.dashboardUrl, "groups")
            MagpieUpdated(fetchedAt, Modifier.padding(horizontal = HandbookInset, vertical = 6.dp))
        }
    }
    HandbookSheet(reply.groups.firstOrNull { it.id == open }, onDismiss = { open = null }) { MagpieRoutingGroupPage(it, reply) }
    HandbookSheet(asked, onDismiss = { asked = null }) { MagpieRoutingDecisionPage(it) }
}

/** How the page opens: what routing saved in the period and against what, or that it saved nothing. */
@Composable
private fun RoutingLead(s: RoutingSavings, period: String) {
    val words = periodWords(period)
    when {
        !s.available -> HandbookWords(stringResource(Res.string.magpie_routing_saved_unknown))
        s.saved < 0.01 -> HandbookLead(stringResource(Res.string.moon_magpieb_saved_nothing, words), line = stringResource(Res.string.moon_magpieb_saved_nothing_why))
        s.pct > 0 -> HandbookBig(magpieUsd(s.saved), stringResource(Res.string.moon_magpieb_saved_pct, words, magpiePercent(s.pct, 1), magpieUsd(s.cost), magpieUsd(s.alone)))
        else -> HandbookBig(magpieUsd(s.saved), stringResource(Res.string.moon_magpieb_saved_cost, words, magpieUsd(s.cost), magpieUsd(s.alone)))
    }
}

/** Where the saving comes from: its days, the groups that saved most, and what subscriptions covered besides. */
@Composable
private fun RoutingSaved(reply: RoutingGroupsReply, onOpen: (String) -> Unit) {
    val s = reply.savings
    val sub = reply.hermes.subscription
    if (!s.available && sub.calls <= 0) return
    HandbookPart(stringResource(Res.string.magpie_routing_saved_title), line = stringResource(Res.string.moon_magpieb_saved_against)) {
        if (s.available) {
            if (s.days.size > 1 && s.days.any { it.saved > 0 }) RoutingSavedDays(s)
            val most = s.top.maxOfOrNull { it.saved } ?: 0.0
            s.top.forEach { t ->
                HandbookRow(
                    t.name.ifBlank { t.id },
                    figure = magpieUsd(t.saved),
                    share = if (most > 0) t.saved / most else null,
                    line = stringResource(Res.string.magpie_routing_saved_instead, magpieUsd(t.cost), magpieUsd(t.alone)),
                    onClick = if (reply.groups.any { it.id == t.id }) ({ onOpen(t.id) }) else null,
                )
            }
            if (most > s.saved) HandbookWords(stringResource(Res.string.magpie_routing_saved_top_note))
            HandbookWords(
                listOfNotNull(
                    stringResource(Res.string.magpie_routing_saved_calls, magpieCount(s.calls)),
                    if (s.unpriced > 0) stringResource(Res.string.magpie_routing_saved_unpriced, magpieCount(s.unpriced)) else null,
                ).joinToString(", "),
            )
        }
        if (sub.calls > 0) {
            HandbookWords(
                if (reply.scope.capped) {
                    stringResource(Res.string.magpie_routing_subscription_capped, magpieUsd(sub.listCost), magpieCount(sub.calls), magpieCount(reply.scope.rows))
                } else {
                    stringResource(Res.string.magpie_routing_subscription, magpieUsd(sub.listCost), magpieCount(sub.calls))
                },
            )
        }
    }
}

/** What was saved day by day, and in words the best day or the one that is picked. */
@Composable
private fun RoutingSavedDays(s: RoutingSavings) {
    var day by remember(s) { mutableStateOf<Int?>(null) }
    val values = remember(s) { s.days.map { it.saved } }
    val moons = values.size <= MOONS_MOST
    if (moons) {
        HandbookMoons(values, day, { day = it }, { i -> stringResource(Res.string.magpie_models_day_requests, handbookDay(s.days[i].day), magpieUsd(values[i])) })
    } else {
        MagpieBars(
            values,
            Modifier.padding(horizontal = HandbookInset),
            height = 84.dp,
            selected = day,
            onSelect = { day = it },
            description = stringResource(Res.string.moon_magpieb_saved_per_day),
        )
    }
    val picked = day?.let { s.days.getOrNull(it) }
    val best = s.days.maxBy { it.saved }
    HandbookWords(
        when {
            picked != null -> stringResource(Res.string.moon_magpieb_saved_that_day, handbookDay(picked.day), magpieUsd(picked.saved), magpieUsd(picked.cost), magpieUsd(picked.alone))
            moons -> stringResource(Res.string.moon_magpieb_moons_saved, handbookDay(best.day), magpieUsd(best.saved))
            else -> stringResource(Res.string.moon_magpieb_saved_best_day, handbookDay(best.day), magpieUsd(best.saved))
        },
    )
}

/** The ways the groups pick a member: what Magpie says of each and how many groups go by it. */
@Composable
private fun RoutingModes(reply: RoutingGroupsReply) {
    val modes = reply.counts.modes.entries.sortedByDescending { it.value }
    if (modes.isEmpty()) return
    HandbookPart(stringResource(Res.string.moon_magpieb_how_they_pick)) {
        modes.forEach { (label, groups) ->
            HandbookRow(
                label,
                line = reply.routings.values.firstOrNull { it.label == label }?.line,
                lines = 5,
                stamp = pluralStringResource(Res.plurals.moon_magpieb_groups, groups, groups),
            )
        }
    }
}

/** Short names on a key that go straight to a model, each with the model it stands for; nothing where there are none. */
@Composable
internal fun RoutingAliases(aliases: List<Pair<String, String>>) {
    val named = aliases.filter { (name, _) -> name.isNotBlank() }
    if (named.isEmpty()) return
    HandbookPart(stringResource(Res.string.magpie_routing_key_aliases), line = stringResource(Res.string.moon_magpieb_aliases_line)) {
        named.forEach { (name, model) -> MagpieKeyValue(name, model, Modifier.padding(horizontal = HandbookInset)) }
    }
}

// Member speeds.

/** How long the members take to their first token, the time measured here before the one Magpie knows of every app. */
@Composable
private fun RoutingSpeeds(reply: RoutingGroupsReply) {
    var all by rememberSaveable { mutableStateOf(false) }
    val rows = reply.speeds
    val names = remember(reply.groups) { reply.groups.associate { it.id to it.name.ifBlank { it.id } } }
    val slowest = rows.maxOfOrNull { it.firstToken } ?: 0.0
    HandbookPart(stringResource(Res.string.magpie_routing_speeds_title), line = stringResource(Res.string.moon_magpieb_speeds_line)) {
        if (rows.isEmpty()) HandbookWords(stringResource(Res.string.magpie_routing_speeds_empty))
        (if (all) rows else rows.take(SPEEDS_FIRST)).forEach { RoutingSpeedRow(it, reply.providerName(it.providerId), it.groups.joinToString(", ") { id -> names[id] ?: id }, slowest) }
        if (rows.size > SPEEDS_FIRST) HandbookMore(all, rows.size) { all = !all }
    }
}

/** The median time to a first token here, else Magpie's typical one; 0 where neither is known. */
private val RoutingSpeed.firstToken: Double get() = if (p50Ms > 0) p50Ms else ttftMs

@Composable
private fun RoutingSpeedRow(row: RoutingSpeed, provider: String, groups: String, slowest: Double) {
    val first = row.firstToken
    val facts = listOfNotNull(
        if (row.p90Ms > 0) stringResource(Res.string.moon_magpieb_ninety, magpieDuration(row.p90Ms)) else null,
        if (row.p50Ms > 0 && row.ttftMs > 0) stringResource(Res.string.moon_magpieb_typical, magpieDuration(row.ttftMs)) else null,
        row.tokensPerSecond?.let(::trafficTps),
        when {
            row.rowN > 0 -> pluralStringResource(Res.plurals.moon_magpieb_measured_here, handbookMany(row.rowN), magpieCount(row.rowN))
            row.n > 0 -> pluralStringResource(Res.plurals.moon_magpieb_measured_all, handbookMany(row.n), magpieCount(row.n))
            else -> null
        },
    ).joinToString(", ")
    val used = listOfNotNull(
        if (groups.isNotBlank()) stringResource(Res.string.moon_magpieb_in_groups, groups) else null,
        if (row.hermes) stringResource(Res.string.moon_magpieb_used_by_hermes) else null,
    ).joinToString(", ")
    HandbookRow(
        listOf(provider.ifBlank { row.member }, row.modelName).filter { it.isNotBlank() }.distinct().joinToString(" "),
        line = listOf(facts, used).filter { it.isNotEmpty() }.joinToString("\n"),
        lines = 6,
        figure = if (first > 0) magpieDuration(first) else "—",
        share = if (first > 0 && slowest > 0) first / slowest else null,
    )
}

// Renames.

/** The groups that go by another name than before, and where Magpie keeps every version of them. */
@Composable
private fun RoutingRenames(reply: RoutingGroupsReply, onOpen: (String) -> Unit) {
    val renamed = remember(reply.groups) { routingRenamed(reply.groups) }
    HandbookPart(stringResource(Res.string.magpie_routing_changes_title), line = stringResource(Res.string.magpie_routing_changes_subtitle)) {
        if (renamed.isEmpty()) HandbookWords(stringResource(Res.string.magpie_routing_changes_empty))
        renamed.forEach { g ->
            HandbookRow(
                g.name.ifBlank { g.id },
                line = stringResource(Res.string.magpie_routing_was, g.former.joinToString(", ")),
                lines = 3,
                onClick = { onOpen(g.id) },
            )
        }
        HandbookOut(reply.dashboardUrl, "groups", words = stringResource(Res.string.magpie_routing_versions))
        HandbookOut(reply.dashboardUrl, "routing", words = stringResource(Res.string.magpie_routing_routing_log))
    }
}

@Composable
private fun periodLabel(period: String): String = when (period) {
    "7d" -> stringResource(Res.string.magpie_routing_period_7d)
    "all" -> stringResource(Res.string.magpie_routing_period_all)
    else -> stringResource(Res.string.magpie_routing_period_30d)
}

@Composable
private fun periodWords(period: String): String = when (period) {
    "7d" -> stringResource(Res.string.magpie_routing_in_7d)
    "all" -> stringResource(Res.string.magpie_routing_in_all)
    else -> stringResource(Res.string.magpie_routing_in_30d)
}
