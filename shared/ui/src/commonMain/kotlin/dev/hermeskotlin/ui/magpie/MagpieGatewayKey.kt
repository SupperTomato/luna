package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.MagpieGatewayAccessReply
import dev.hermeskotlin.core.magpie.MagpieGatewayKey
import dev.hermeskotlin.core.magpie.MagpieGatewayKeyReply
import dev.hermeskotlin.core.magpie.MagpieGatewayModelUse
import dev.hermeskotlin.core.magpie.magpieGatewayTopModels
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// Hermes's Magpie key: its name and how it's held, its use today, over 7 and 30 days, what it spent, what it may use
// (`/key-access`), its most used models and the short names on it. Never a secret: the replies carry none.

/** The parts of the Gateway tab about Hermes's key; until it's read, only the first of them. */
@Composable
internal fun GatewayKeyPages(load: MagpieLoad<MagpieGatewayKeyReply>, access: MagpieLoad<MagpieGatewayAccessReply>, open: (String) -> Unit) {
    val k = load.value?.key
    val unread = gatewayUnread(load, shown = k != null)
    val what = stringResource(Res.string.magpie_gateway_key_subtitle)
    HandbookPart(stringResource(Res.string.magpie_gateway_key_title), line = if (k == null) what else gatewayHeld(k) + "\n" + what) {
        if (unread != null) GatewayUnread(stringResource(Res.string.magpie_gateway_key_failed, unread), load.retry) else if (k != null) MagpieNotes(load.notes)
        when {
            k != null -> GatewayUse(k, open)
            load.value != null -> HandbookWords(stringResource(Res.string.magpie_gateway_not_matched).replaceFirstChar { it.uppercase() })
            unread == null -> HandbookWaiting()
        }
    }
    if (k == null) return
    GatewayAccess(access)
    GatewayTopModels(k.topModels)
    RoutingAliases(k.tiers.map { it.tier to it.model })
}

/** The key's name, and whether Hermes has it to itself. */
@Composable
private fun gatewayHeld(k: MagpieGatewayKey): String = listOfNotNull(
    k.name.ifBlank { stringResource(Res.string.magpie_gateway_unnamed) },
    stringResource(
        when {
            k.exact -> Res.string.magpie_gateway_own_key
            k.shared -> Res.string.magpie_gateway_shared_key
            else -> Res.string.magpie_gateway_not_matched
        },
    ),
    if (k.readOnly) stringResource(Res.string.magpie_gateway_read_only) else null,
).joinToString(", ")

/** What went through the key and what it cost, with what one has to know to read that right. */
@Composable
private fun GatewayUse(k: MagpieGatewayKey, open: (String) -> Unit) {
    val used = k.usage
    val spent = k.spend
    if (k.rateLimited == true) HandbookWords(stringResource(Res.string.magpie_gateway_rate_limited).replaceFirstChar { it.uppercase() }, ink = Theme[colors][danger])
    if (!k.exact) {
        HandbookWords(
            listOfNotNull(
                stringResource(Res.string.magpie_gateway_shared_note),
                k.client.ifBlank { null }?.let { stringResource(Res.string.magpie_gateway_shared_client, it) },
            ).joinToString(" "),
        )
    }
    HandbookFacts(
        listOfNotNull(
            gatewayUsed(TimeWords.current.today, used.today),
            if (k.weekSameAsOthers) null else gatewayUsed(stringResource(Res.string.magpie_traffic_last_days, 7), used.week),
            gatewayUsed(stringResource(Res.string.magpie_traffic_last_days, 30), used.month),
            spent.month?.let { HandbookFact(stringResource(Res.string.magpie_gateway_spent_month), magpieUsd(it.cost), stringResource(Res.string.magpie_gateway_spent_month_sub, magpieCount(it.calls))) },
            spent.total?.let { HandbookFact(stringResource(Res.string.magpie_gateway_spent_total), magpieUsd(it.cost), stringResource(Res.string.magpie_gateway_spent_total_sub, magpieCount(it.calls))) },
        ),
    )
    if (k.young) HandbookWords(stringResource(Res.string.magpie_gateway_young), ink = Theme[colors][textTertiary])
    k.selfServiceUrl.ifBlank { null }?.let { page ->
        MagpieLink(stringResource(Res.string.magpie_gateway_key_page), { open(page) }, Modifier.padding(horizontal = HandbookInset), icon = Glyphs.ExternalLink)
    }
}

/** What the key was used for in one [period]: its requests, then their tokens, cost and failures. */
@Composable
private fun gatewayUsed(period: String, u: MagpieGatewayModelUse?): HandbookFact = when {
    u == null -> HandbookFact(period, "—")
    u.calls <= 0 -> HandbookFact(period, stringResource(Res.string.magpie_gateway_no_requests))
    else -> HandbookFact(
        period,
        handbookRequests(u.calls),
        listOfNotNull(
            stringResource(Res.string.magpie_gateway_tokens_n, gatewayCount(u.tokens)),
            magpieUsd(u.cost),
            if (u.errors > 0) pluralStringResource(Res.plurals.magpie_gateway_errors, handbookMany(u.errors), handbookMany(u.errors)) else null,
        ).joinToString(", "),
    )
}

// What the key may use.

@Composable
private fun GatewayAccess(load: MagpieLoad<MagpieGatewayAccessReply>) {
    val a = load.value?.takeIf { it.found }
    val unread = gatewayUnread(load, shown = a != null)
    HandbookPart(stringResource(Res.string.magpie_gateway_access_title)) {
        when {
            // The reply came but knows nothing of the key.
            unread != null || (a == null && load.value != null) -> GatewayUnread(stringResource(Res.string.magpie_gateway_access_failed, unread ?: "—"), load.retry)
            a == null -> HandbookWaiting()
        }
        if (a != null) HandbookFacts(gatewayMay(a))
    }
}

/** What the key may use, a line for each kind of thing: how much of it, then which or why. */
@Composable
private fun gatewayMay(a: MagpieGatewayAccessReply): List<HandbookFact> {
    val m = a.models
    val ac = a.accounts
    val mc = a.mcp
    val limits = a.limits.map { l ->
        val amount = listOfNotNull(
            l.cost?.let { magpieUsd(it) },
            l.tokens?.takeIf { it > 0 }?.let { stringResource(Res.string.magpie_gateway_limit_tokens, magpieCount(it)) },
        ).joinToString(" + ")
        val days = l.days ?: 0
        val hours = l.hours ?: 0
        val per = when {
            days > 0 -> pluralStringResource(Res.plurals.magpie_gateway_per_days, days, days)
            hours > 0 -> stringResource(Res.string.magpie_gateway_per_hours, hours)
            else -> l.period
        }
        stringResource(Res.string.magpie_gateway_limit_per, amount.ifBlank { "—" }, per)
    }
    val bounds = listOfNotNull(
        a.concurrency?.let { stringResource(Res.string.magpie_gateway_at_a_time, it) },
        a.sessions?.let { stringResource(Res.string.magpie_gateway_sessions, it) },
        a.expires.ifBlank { null }?.let { stringResource(Res.string.magpie_gateway_expires, it.take(10)) },
        if (a.readOnly) stringResource(Res.string.magpie_gateway_read_only) else null,
    )
    return listOf(
        HandbookFact(
            stringResource(Res.string.magpie_gateway_acc_models),
            when (m.mode) {
                "none" -> stringResource(Res.string.magpie_gateway_models_none)
                "some" -> pluralStringResource(Res.plurals.magpie_gateway_models_some, m.picked.size, m.picked.size)
                else -> stringResource(Res.string.magpie_gateway_models_all, magpieCount(m.reachable))
            },
            when (m.mode) {
                "none" -> null
                "some" -> handbookNames(m.picked)
                else -> stringResource(Res.string.moon_magpieb_gateway_models_sub, magpieCount(m.groups), magpieCount(m.providers))
            },
        ),
        HandbookFact(
            stringResource(Res.string.magpie_gateway_acc_accounts),
            if (ac.mode == "some") magpieCount(ac.held.size) else stringResource(Res.string.magpie_gateway_accounts_any, magpieCount(ac.total)),
            listOfNotNull(
                if (ac.mode == "some") stringResource(Res.string.magpie_gateway_accounts_held, handbookNames(ac.held))
                else pluralStringResource(Res.plurals.magpie_gateway_accounts_across, ac.providers, ac.providers),
                if (ac.keptOut.isEmpty()) null else stringResource(Res.string.magpie_gateway_kept_out, handbookNames(ac.keptOut)),
            ).joinToString("; "),
        ),
        HandbookFact(
            stringResource(Res.string.magpie_gateway_acc_mcp),
            when (mc.mode) {
                "none" -> stringResource(Res.string.magpie_gateway_mcp_none)
                "some" -> magpieCount(mc.picked.size)
                else -> stringResource(Res.string.magpie_gateway_mcp_all, magpieCount(mc.servers))
            },
            when (mc.mode) {
                "none" -> null
                "some" -> handbookNames(mc.picked)
                else -> stringResource(Res.string.magpie_gateway_mcp_tools, magpieCount(mc.tools))
            },
        ),
        HandbookFact(
            stringResource(Res.string.magpie_gateway_acc_list),
            stringResource(if (a.kinds == "all") Res.string.magpie_gateway_kinds_all else Res.string.magpie_gateway_kinds_chat),
            if (a.kinds == "all") null else stringResource(Res.string.magpie_gateway_kinds_chat_sub),
        ),
        HandbookFact(
            stringResource(Res.string.magpie_gateway_acc_quotas),
            stringResource(if (a.quotas) Res.string.magpie_gateway_quotas_told else Res.string.magpie_gateway_quotas_not),
            stringResource(if (a.quotas) Res.string.magpie_gateway_quotas_told_sub else Res.string.magpie_gateway_quotas_not_sub),
        ),
        HandbookFact(
            stringResource(Res.string.magpie_gateway_acc_limits),
            limits.joinToString(", ").ifBlank { stringResource(Res.string.magpie_gateway_limits_none) },
            bounds.joinToString(", ").ifBlank { if (limits.isEmpty()) stringResource(Res.string.magpie_gateway_limits_none_sub) else null },
        ),
    )
}

// Its most used models.

/** The models the key was used for most in thirty days, by their part of its requests, with what each cost. */
@Composable
private fun GatewayTopModels(rows: List<MagpieGatewayModelUse>) {
    HandbookPart(stringResource(Res.string.moon_magpieb_gateway_top)) {
        if (rows.isEmpty()) {
            HandbookWords(stringResource(Res.string.magpie_gateway_top_empty))
        } else {
            val top = magpieGatewayTopModels(rows)
            val total = top.total.coerceAtLeast(1)
            top.top.forEach { GatewayTopRow(it.id, it.calls, it.cost, total) }
            if (top.rest.isNotEmpty()) {
                GatewayTopRow(pluralStringResource(Res.plurals.magpie_gateway_other_models, top.rest.size, top.rest.size), top.restCalls, top.restCost, total, dim = true)
            }
        }
    }
}

@Composable
private fun GatewayTopRow(name: String, calls: Long, cost: Double, total: Long, dim: Boolean = false) {
    val part = calls.toDouble() / total
    HandbookRow(name, figure = gatewayShare(part, 0), share = part, under = magpieUsd(cost), dim = dim)
}
