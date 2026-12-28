package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.RoutingFilter
import dev.hermeskotlin.core.magpie.RoutingGroup
import dev.hermeskotlin.core.magpie.RoutingGroupsReply
import dev.hermeskotlin.core.magpie.RoutingMember
import dev.hermeskotlin.core.magpie.RoutingScope
import dev.hermeskotlin.core.magpie.RoutingSort
import dev.hermeskotlin.core.magpie.routingFilterCounts
import dev.hermeskotlin.core.magpie.routingGroupList
import dev.hermeskotlin.core.magpie.routingRoleSummary
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.admin.LunaHermesFind
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The routing groups: each a model that apps ask for by the group's name and that one of its members answers. In the
// list a group is its rule, read as a sentence; on its page the members stand in their order, joined by a hairline.

/** How many groups the list opens with, and how many more a tap brings. */
private const val GROUPS_FIRST = 12
private const val GROUPS_NEXT = 24

/** How many members a rule names before it counts the rest. */
private const val RULE_NAMES = 3

/** Every group, to search, narrow and order. Ordered by Hermes's use, the groups it uses stand in a part of their own. */
@Composable
internal fun RoutingGroups(reply: RoutingGroupsReply, onOpen: (String) -> Unit) {
    var filter by rememberSaveable { mutableStateOf(RoutingFilter.Used) }
    var sort by rememberSaveable { mutableStateOf(RoutingSort.Hermes) }
    val search = rememberTextFieldState()
    val needle = search.text.toString()
    // Another filter or another search starts at the top again.
    var shown by remember(filter, needle) { mutableIntStateOf(GROUPS_FIRST) }
    val counts = remember(reply.groups) { routingFilterCounts(reply.groups) }
    val list = remember(reply.groups, reply.names, filter, sort, needle) { routingGroupList(reply.groups, filter, sort, needle, reply.names) }
    val total = remember(reply.groups) { reply.groups.sumOf { it.hermesCalls } }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LunaHermesFind(search, stringResource(Res.string.magpie_routing_search))
        MagpieChoices(RoutingFilter.entries, filter, { filter = it }, { "${filterLabel(it)} ${counts[it] ?: 0}" })
    }
    val order: @Composable () -> Unit = { HandbookOrder(RoutingSort.entries, sort, { sort = it }, { sortLabel(it) }) }
    val rows: @Composable (List<RoutingGroup>) -> Unit = { groups ->
        TrafficGrid(groups, minWidth = 340.dp, maxPerRow = 2, rowSpacing = 0.dp) { g, each -> RoutingGroupRow(g, reply, sort, total, each) { onOpen(g.id) } }
    }
    Column {
        if (list.isEmpty()) {
            HandbookWords(
                when {
                    needle.isNotBlank() -> stringResource(Res.string.magpie_routing_empty_search, needle.trim())
                    filter == RoutingFilter.Attention -> stringResource(Res.string.magpie_routing_empty_attention)
                    filter == RoutingFilter.Hermes -> stringResource(Res.string.magpie_routing_hermes_empty)
                    else -> stringResource(Res.string.magpie_routing_empty_used)
                },
            )
        } else if (sort == RoutingSort.Hermes) {
            // This order has them first already.
            val (hers, others) = list.take(shown).partition { it.hermes != null }
            val own = list.count { it.hermes != null }
            if (hers.isNotEmpty()) {
                HandbookPart(stringResource(Res.string.magpie_routing_hermes_title), count = own, line = routingScope(reply.scope), end = order) { rows(hers) }
            }
            if (others.isNotEmpty()) {
                HandbookPart(
                    stringResource(if (own > 0) Res.string.moon_magpieb_other_groups else Res.string.magpie_routing_section_groups),
                    count = list.size - own,
                    end = if (own > 0) null else order,
                ) { rows(others) }
            }
        } else {
            HandbookPart(stringResource(Res.string.magpie_routing_section_groups), count = list.size, end = order) { rows(list.take(shown)) }
        }
        HandbookNext(minOf(shown, list.size), list.size, GROUPS_NEXT) { shown += GROUPS_NEXT }
        val c = reply.counts
        val facts = listOfNotNull(
            if (c.groups > 0) pluralStringResource(Res.plurals.moon_magpieb_groups_ready, c.groups, c.ready, c.groups) else null,
            if (c.found > 0) pluralStringResource(Res.plurals.moon_magpieb_groups_found, c.found, c.found) else null,
        )
        if (facts.isNotEmpty()) HandbookWords(facts.joinToString(" "), ink = Theme[colors][textTertiary])
    }
}

/** Whose requests Hermes's numbers are counted from, and how many. */
@Composable
private fun routingScope(scope: RoutingScope): String {
    val who = when {
        scope.kind == "hermes" && scope.exact -> stringResource(Res.string.magpie_routing_who_own)
        scope.kind == "hermes" -> stringResource(Res.string.magpie_routing_who_shared)
        scope.kind == "hermes-before" -> stringResource(Res.string.magpie_routing_who_before)
        else -> stringResource(Res.string.magpie_routing_who_view)
    }.replaceFirstChar { it.uppercase() }
    return if (scope.capped) {
        stringResource(Res.string.moon_magpieb_scope_capped, who, magpieCount(scope.rows), magpieCount(scope.rowsTotal))
    } else {
        pluralStringResource(Res.plurals.moon_magpieb_scope_rows, handbookMany(scope.rows), who, magpieCount(scope.rows))
    }
}

/** The members of [group] as its rule names them: by their [provider], and by the model too where one provider answers with several. */
internal fun routingNames(group: RoutingGroup, provider: (String) -> String): List<String> {
    val names = group.members.map { provider(it.providerId).ifBlank { it.id } }
    return group.members.mapIndexed { i, m -> if (names.count { it == names[i] } > 1) "${names[i]} ${m.modelName}" else names[i] }
}

/** A group's rule as a sentence: "Goes to Acme, then Beta" where the members have an order, "Goes to Acme, Beta or Delta" where one of them is picked each time. */
@Composable
internal fun routingRule(group: RoutingGroup, reply: RoutingGroupsReply): String {
    val names = remember(group, reply.names) { routingNames(group, reply::providerName).take(RULE_NAMES) }
    if (names.isEmpty()) return stringResource(Res.string.moon_magpieb_goes_nowhere)
    val more = group.memberCount - names.size
    var said = names.first()
    names.drop(1).forEachIndexed { i, name ->
        said = when {
            group.ordered -> stringResource(Res.string.moon_magpieb_then, said, name)
            more <= 0 && i == names.size - 2 -> stringResource(Res.string.moon_magpieb_or, said, name)
            else -> "$said, $name"
        }
    }
    if (more > 0) said = pluralStringResource(Res.plurals.moon_magpieb_and_more, more, said, more)
    return stringResource(Res.string.moon_magpieb_goes_to, said)
}

/** What else sets a group apart from the others: that Hermes used it without naming it, that apps don't see it, that Magpie found it itself. */
@Composable
private fun routingAsides(group: RoutingGroup): List<String> = listOfNotNull(
    if (group.hermes != null && !group.namedByHermes) stringResource(Res.string.moon_magpieb_not_in_settings) else null,
    if (group.hidden) stringResource(Res.string.magpie_routing_badge_hidden) else null,
    if (group.auto) stringResource(Res.string.magpie_routing_found_by_magpie) else null,
)

/** A group's line: how it stands on its moon, its rule, what Hermes uses it for, and at the end how much it has of what the list is in the order of. */
@Composable
private fun RoutingGroupRow(group: RoutingGroup, reply: RoutingGroupsReply, sort: RoutingSort, total: Long, modifier: Modifier, onClick: () -> Unit) {
    val h = group.hermes
    val u = group.gateway
    val calls = group.hermesCalls
    val roles = remember(group.roles) { routingRoleSummary(group.roles) }
    val out = group.members.filter { it.off.isNotBlank() }
    val outWords = out.take(2).map { "${reply.providerName(it.providerId).ifBlank { it.id }}: ${it.off}" } + listOfNotNull(if (out.size > 2) "+${out.size - 2}" else null)
    val facts = roles.roles +
        listOfNotNull(if (roles.helpers > 1) stringResource(Res.string.magpie_routing_helper_tasks, roles.helpers) else null) +
        routingAsides(group) +
        listOfNotNull(
            if (h != null && calls > 0) magpieUsd(h.cost) else null,
            if (h != null && h.last.isNotBlank()) magpieAgo(h.last) else null,
            if (h != null && h.errors > 0) pluralStringResource(Res.plurals.magpie_routing_errors, handbookMany(h.errors), handbookMany(h.errors)) else null,
        )
    HandbookRow(
        group.name.ifBlank { group.id },
        modifier,
        line = listOf(routingRule(group, reply), facts.joinToString(", ")).filter { it.isNotEmpty() }.joinToString("\n"),
        lines = 6,
        figure = when (sort) {
            RoutingSort.Hermes -> if (h != null) magpieCount(calls) else null
            RoutingSort.Gateway -> magpieCount(u.calls)
            RoutingSort.Saved -> magpieUsd(u.saved)
            RoutingSort.Members -> pluralStringResource(Res.plurals.moon_magpieb_members, group.memberCount, group.memberCount)
            RoutingSort.Name -> null
        },
        under = when (sort) {
            RoutingSort.Hermes -> if (total > 0 && calls > 0) gatewayShare(calls.toDouble() / total, 0) else null
            RoutingSort.Gateway -> if (u.calls > 0) magpieUsd(u.cost) else null
            else -> null
        },
        // Nobody asks for a hidden group by its name, so nothing of it waits for the user.
        trouble = when {
            group.hidden -> null
            group.down -> stringResource(Res.string.magpie_routing_down_desc)
            else -> outWords.joinToString("\n").ifEmpty { null }
        },
        waits = !group.down,
        dim = group.hidden,
        onClick = onClick,
        mark = {
            when {
                group.hidden -> HandbookMoon(0f, PhaseTone.Quiet)
                group.down -> HandbookMoon(1f, PhaseTone.NeedsYou)
                out.isNotEmpty() -> HandbookMoon(0.5f, PhaseTone.NeedsYou)
                else -> HandbookMoon(1f)
            }
        },
    )
}

// One group's page.

/** A group's page: its rule and how it picks, its members, what went through it, and what it is set to. */
@Composable
internal fun MagpieRoutingGroupPage(group: RoutingGroup, reply: RoutingGroupsReply) {
    val mode = reply.modeOf(group)
    val roles = group.roles.joinToString(", ") { it.replace(" · ", ": ") }
    val ready = stringResource(Res.string.magpie_routing_members_ready, group.readyMembers, group.members.size)
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(group.name.ifBlank { group.id }, subtitle = (listOf(ready) + routingAsides(group)).joinToString(", "))
        HandbookLeaf {
            if (group.down) StatusDot(Status.Error, stringResource(Res.string.magpie_routing_down_desc), Modifier.padding(horizontal = HandbookInset).padding(bottom = 8.dp))
            HandbookSays(routingRule(group, reply))
            HandbookWords(listOf(mode.label.ifBlank { group.routing }, mode.line).filter { it.isNotBlank() }.joinToString(": "))
            if (roles.isNotEmpty()) HandbookWords(stringResource(Res.string.moon_magpieb_hermes_uses_as, roles))
            RoutingMembers(group, reply)
            RoutingUse(group, reply)
            RoutingDetails(group, reply)
            HandbookOut(reply.dashboardUrl, "groups", Modifier.padding(top = 6.dp))
        }
    }
}

/** The members one under another, each on a moon that is dark while it can't answer. Where they're tried in order a hairline joins them. */
@Composable
private fun RoutingMembers(group: RoutingGroup, reply: RoutingGroupsReply) {
    val more = group.memberCount - group.members.size
    HandbookPart(stringResource(Res.string.roomsbots_members), count = group.memberCount) {
        Column(Modifier.padding(horizontal = HandbookInset)) {
            group.members.forEachIndexed { i, m ->
                val off = m.off.isNotBlank()
                HandbookStep(
                    if (off) 0f else 1f,
                    tone = if (off) PhaseTone.Quiet else PhaseTone.Lit,
                    before = group.ordered && i > 0,
                    after = group.ordered && i < group.members.lastIndex,
                ) { RoutingMemberWords(m, reply.providerName(m.providerId), group.hermesCalls) }
            }
        }
        if (more > 0) HandbookOut(reply.dashboardUrl, "groups", words = stringResource(Res.string.magpie_routing_more_in_magpie, more))
        HandbookWords(stringResource(Res.string.moon_magpieb_order_in_magpie), ink = Theme[colors][textTertiary])
    }
}

/** A member: whose model it is and which, how it's paid for, and how much of Hermes's requests to the group it answered. */
@Composable
private fun RoutingMemberWords(m: RoutingMember, provider: String, total: Long) {
    val use = m.used?.takeIf { it.calls > 0 }
    val off = m.off.isNotBlank()
    HandbookStepWords(
        provider.ifBlank { m.id },
        line = listOfNotNull(
            m.modelName,
            if (m.accounts > 1) stringResource(Res.string.magpie_routing_accounts_n, m.accounts) else null,
            when {
                m.payAsYouGo -> stringResource(Res.string.magpie_routing_payg)
                m.billing.isNotBlank() && m.billing != "plan" -> m.billing
                else -> null
            },
            if (use != null) handbookRequests(use.calls) else null,
            if (use != null && use.cost > 0) magpieUsd(use.cost) else null,
        ).joinToString(", "),
        figure = if (total > 0) magpiePercent((use?.calls ?: 0L).toDouble() / total) else null,
        trouble = m.off,
        dim = off,
    )
}

/** What went through a group in the period: Hermes's requests, every app's, and the tokens of the last two weeks. */
@Composable
private fun RoutingUse(group: RoutingGroup, reply: RoutingGroupsReply) {
    val h = group.hermes
    val u = group.gateway
    val calls = group.hermesCalls
    val former = h?.otherMembers.orEmpty().sumOf { it.calls }
    val none = stringResource(Res.string.magpie_routing_no_requests)
    HandbookPart(stringResource(Res.string.moon_magpieb_use_head)) {
        HandbookRow(
            stringResource(if (reply.scope.isHermes) Res.string.magpie_routing_stat_hermes else Res.string.magpie_routing_stat_view),
            figure = magpieCount(calls),
            line = if (h == null || calls <= 0) none else listOfNotNull(
                magpieUsd(h.cost),
                if (h.last.isNotBlank()) magpieAgo(h.last) else null,
            ).joinToString(", "),
            trouble = if (h != null && h.errors > 0) pluralStringResource(Res.plurals.magpie_routing_errors, handbookMany(h.errors), handbookMany(h.errors)) else null,
        )
        HandbookRow(
            stringResource(Res.string.magpie_routing_stat_all_apps),
            figure = magpieCount(u.calls),
            line = if (u.calls <= 0) none else listOfNotNull(
                magpieUsd(u.cost),
                if (u.saved >= 0.01) stringResource(Res.string.magpie_routing_saved_pill, magpieUsd(u.saved)) else null,
            ).joinToString(", "),
        )
        if (former > 0 && calls > 0) HandbookWords(stringResource(Res.string.moon_magpieb_former_share, magpiePercent(former.toDouble() / calls)))
        if (u.tokensDays.any { it > 0 }) RoutingTokens(u.tokensDays)
    }
}

/** The tokens of the last days as moons, the newest last. */
@Composable
private fun RoutingTokens(tokens: List<Long>) {
    var day by remember(tokens) { mutableStateOf<Int?>(null) }
    val says: @Composable (Int) -> String = { i ->
        stringResource(
            Res.string.magpie_models_day_requests,
            handbookBack(tokens.lastIndex - i),
            stringResource(Res.string.magpie_routing_tokens_n, gatewayCount(tokens[i])),
        )
    }
    HandbookMoons(remember(tokens) { tokens.map { it.toDouble() } }, day, { day = it }, says)
    HandbookWords(day?.let { says(it) } ?: pluralStringResource(Res.plurals.moon_magpieb_moons_lately, tokens.size, gatewayCount(tokens.sum()), tokens.size))
}

/** What a group is set to, a line each, then the model id that apps ask for it by. */
@Composable
private fun RoutingDetails(group: RoutingGroup, reply: RoutingGroupsReply) {
    val stay = reply.stayOf(group).label
    val wait = group.firstTokenS
    HandbookPart(stringResource(Res.string.magpie_routing_details)) {
        Column(Modifier.padding(horizontal = HandbookInset)) {
            HandbookCode(stringResource(Res.string.moon_magpieb_model_id), group.modelRef, copy = stringResource(Res.string.magpie_routing_copy_ref))
            if (stay.isNotBlank()) MagpieKeyValue(stringResource(Res.string.moon_magpieb_detail_stays), stay)
            if (wait > 0) MagpieKeyValue(stringResource(Res.string.moon_magpieb_detail_next), magpieFixed(wait, if (wait % 1.0 == 0.0) 0 else 1) + " s")
            if (group.rules > 0) MagpieKeyValue(stringResource(Res.string.moon_magpieb_detail_rules), "${group.rules}")
            if (group.context > 0) MagpieKeyValue(stringResource(Res.string.magpie_routing_detail_context), stringResource(Res.string.magpie_routing_context_tokens, magpieCount(group.context)))
            if (group.levels.isNotEmpty()) MagpieKeyValue(stringResource(Res.string.magpie_routing_detail_levels), group.levels.joinToString(", "))
            if (group.patterns > 0) MagpieKeyValue(stringResource(Res.string.magpie_routing_detail_patterns), pluralStringResource(Res.plurals.magpie_routing_patterns, group.patterns, group.patterns))
            if (group.former.isNotEmpty()) MagpieKeyValue(stringResource(Res.string.magpie_routing_detail_former), group.former.joinToString(", "))
        }
    }
}

@Composable
private fun filterLabel(filter: RoutingFilter): String = when (filter) {
    RoutingFilter.Hermes -> stringResource(Res.string.magpie_routing_filter_hermes)
    RoutingFilter.Used -> stringResource(Res.string.magpie_routing_filter_used)
    RoutingFilter.Attention -> stringResource(Res.string.magpie_routing_filter_attention)
    RoutingFilter.All -> stringResource(Res.string.magpie_routing_filter_all)
}

@Composable
private fun sortLabel(sort: RoutingSort): String = when (sort) {
    RoutingSort.Hermes -> stringResource(Res.string.magpie_routing_sort_hermes)
    RoutingSort.Gateway -> stringResource(Res.string.magpie_routing_sort_gateway)
    RoutingSort.Saved -> stringResource(Res.string.magpie_routing_sort_saved)
    RoutingSort.Members -> stringResource(Res.string.magpie_routing_sort_members)
    RoutingSort.Name -> stringResource(Res.string.magpie_routing_sort_name)
}
