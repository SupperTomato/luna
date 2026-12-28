package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.RoutingCandidate
import dev.hermeskotlin.core.magpie.RoutingDecision
import dev.hermeskotlin.core.magpie.RoutingDecisionCounts
import dev.hermeskotlin.core.magpie.RoutingDecisionsReply
import dev.hermeskotlin.core.magpie.routingReasonGroups
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// "Why this account": how Magpie chose the account for each of Hermes's requests today (`/routing`), in its own words:
// the latest request step by step, the reasons there were, who was picked first, and every request to look up.

/** How many reasons and how many of the latest requests are named; the rest of the requests come with a tap. */
private const val REASONS_NAMED = 5
private const val RECENT_FIRST = 5

/** Why Hermes's requests went where they did today; [onOpen] opens the page of one of them. */
@Composable
internal fun RoutingWhy(load: MagpieLoad<RoutingDecisionsReply>, onOpen: (RoutingDecision) -> Unit) {
    val r = load.value
    val counts = r?.counts
    val filter = r?.filter
    HandbookPart(
        stringResource(Res.string.magpie_routing_why_title),
        line = stringResource(
            when {
                filter == null -> Res.string.magpie_routing_why_subtitle
                filter.exact -> Res.string.moon_magpieb_why_own
                else -> Res.string.moon_magpieb_why_shared
            },
        ),
    ) {
        if (r == null || counts == null) {
            when {
                load.error != null -> MagpieNotice(stringResource(Res.string.magpie_routing_why_failed, load.error))
                load.notes.isNotEmpty() -> MagpieNotice(stringResource(Res.string.magpie_routing_why_failed, load.notes.joinToString(", ")))
                r != null -> HandbookWords(stringResource(Res.string.magpie_routing_why_none))
                else -> HandbookWaiting(2)
            }
        } else {
            val latest = r.decisions.firstOrNull()
            if (latest == null) HandbookWords(stringResource(Res.string.magpie_routing_why_none)) else RoutingChain(latest)
            RoutingToday(counts)
        }
    }
    if (r == null || counts == null) return
    RoutingReasons(r.decisions)
    if (r.accounts.size > 1) RoutingPicked(r)
    if (r.decisions.isNotEmpty()) RoutingRecent(r.decisions, onOpen)
    val foot = listOfNotNull(
        filter?.how?.ifBlank { null }?.let { stringResource(Res.string.magpie_routing_counted_from, it) },
        if (r.truncated) stringResource(Res.string.magpie_routing_truncated, magpieCount(r.gatewayRows)) else null,
    ) + load.notes
    if (foot.isNotEmpty()) HandbookWords(foot.joinToString(". "), ink = Theme[colors][textTertiary])
}

/** Today's requests in a sentence, and in a second one what didn't go smoothly. */
@Composable
private fun RoutingToday(c: RoutingDecisionCounts) {
    val made = pluralStringResource(Res.plurals.moon_magpieb_why_counts, handbookMany(c.requests), magpieCount(c.requests), magpieCount(c.choices))
    val rough = if (c.rerouted + c.retries + c.errors + c.canceled > 0) {
        stringResource(Res.string.moon_magpieb_why_rough, magpieCount(c.rerouted), magpieCount(c.retries), magpieCount(c.errors), magpieCount(c.canceled))
    } else {
        null
    }
    HandbookWords(listOfNotNull(made, rough).joinToString(" "))
}

// One request, step by step.

/** Why one request went where it did: what was asked for, why Magpie chose as it did and between whom, then what came of it. */
@Composable
internal fun RoutingChain(d: RoutingDecision, modifier: Modifier = Modifier) {
    val again = listOfNotNull(
        if (d.rerouted) stringResource(Res.string.magpie_routing_c_rerouted) else null,
        if (d.retries > 0) pluralStringResource(Res.plurals.magpie_routing_retries, d.retries, d.retries) else null,
    )
    Column(modifier.fillMaxWidth().padding(horizontal = HandbookInset)) {
        HandbookStep(1f, before = false) {
            HandbookStepWords(stringResource(Res.string.moon_magpieb_asked_for, d.target), line = magpieAgo(d.time))
        }
        if (d.reason.isNotBlank() || d.candidates.isNotEmpty()) {
            HandbookStep(1f) {
                if (d.reason.isNotBlank()) Text(d.reason, style = Theme[typography][body], color = Theme[colors][text])
                d.candidates.forEach { RoutingCandidateWords(it) }
            }
        }
        if (again.isNotEmpty()) {
            HandbookStep(0.5f, tone = PhaseTone.NeedsYou) { HandbookStepWords(again.joinToString(", ").replaceFirstChar { it.uppercase() }) }
        }
        val (lit, tone) = routingMoon(d)
        HandbookStep(lit, tone = tone, after = false) {
            HandbookStepWords(
                routingOutcome(d).replaceFirstChar { it.uppercase() },
                line = listOfNotNull(
                    if (d.servedModel.isNotBlank()) stringResource(Res.string.magpie_routing_served, d.servedModel) else null,
                    if (d.ms > 0) stringResource(Res.string.magpie_routing_took, magpieDuration(d.ms)) else null,
                    if (d.ttftMs > 0) stringResource(Res.string.magpie_routing_first_token, magpieDuration(d.ttftMs)) else null,
                ).joinToString(", "),
                trouble = d.error,
            )
        }
    }
}

/** An account that was weighed for a request: how much of its allowance is used, when that renews, and what Magpie noted. */
@Composable
private fun RoutingCandidateWords(c: RoutingCandidate) {
    val used = if (c.known) (c.used / 100).coerceIn(0.0, 1.0) else null
    HandbookUsed(
        c.who,
        if (used != null) magpiePercent(used) else "—",
        used = used,
        tone = when {
            used == null -> MagpieTone.Neutral
            c.resting || c.used >= 98 -> MagpieTone.Bad
            c.used >= 90 -> MagpieTone.Warn
            else -> MagpieTone.Neutral
        },
        line = listOfNotNull(
            c.model.ifBlank { null },
            if (c.renews.isNotBlank()) stringResource(Res.string.magpie_routing_renews, magpieUntil(c.renews)) else null,
            c.note.ifBlank { null },
        ).joinToString(", "),
    )
}

/** What came of a request, in words: who answered it, or why nobody did. */
@Composable
private fun routingOutcome(d: RoutingDecision): String = when {
    d.canceled -> stringResource(Res.string.magpie_routing_c_canceled)
    d.succeeded && d.answeredBy.isNotBlank() -> stringResource(Res.string.moon_magpieb_answered, d.answeredBy)
    d.succeeded -> stringResource(Res.string.moon_magpieb_was_answered)
    d.status > 0 -> stringResource(Res.string.moon_magpieb_failed_with, d.status)
    d.answeredBy.isNotBlank() -> stringResource(Res.string.moon_magpieb_went_to, d.answeredBy)
    else -> stringResource(Res.string.moon_magpieb_nobody_answered)
}

/** The same on a moon: lit when it was answered, dark when it was stopped, copper when it failed, half while nobody knows. */
internal fun routingMoon(d: RoutingDecision): Pair<Float, PhaseTone> = when {
    d.canceled -> 0f to PhaseTone.Quiet
    d.succeeded -> 1f to PhaseTone.Lit
    d.status > 0 -> 1f to PhaseTone.NeedsYou
    else -> 0.5f to PhaseTone.Quiet
}

/** One request's page: its steps, and the way of routing it went by. */
@Composable
internal fun MagpieRoutingDecisionPage(d: RoutingDecision) {
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(d.target, subtitle = d.model.takeIf { it.isNotBlank() && it != d.target })
        HandbookLeaf {
            RoutingChain(d)
            if (d.routing.isNotBlank()) HandbookWords(stringResource(Res.string.magpie_routing_routing_mode, d.routing).replaceFirstChar { it.uppercase() }, ink = Theme[colors][textTertiary])
        }
    }
}

// Today's requests together.

/** The reasons Magpie gave, the same but for their numbers counted as one; a single reason for all of them is a sentence. */
@Composable
private fun RoutingReasons(decisions: List<RoutingDecision>) {
    val groups = remember(decisions) { routingReasonGroups(decisions) }
    if (groups.size > 1) {
        HandbookPart(stringResource(Res.string.magpie_routing_reasons, decisions.size)) {
            groups.take(REASONS_NAMED).forEach { g ->
                HandbookRow(pluralStringResource(Res.plurals.moon_magpieb_times, g.decisions.size, g.decisions.size), line = g.reason, lines = 8)
            }
        }
    } else if (decisions.size > 1) {
        HandbookWords(stringResource(Res.string.magpie_routing_same_reason, decisions.size))
    }
}

/** The accounts that were picked first today, by how often. */
@Composable
private fun RoutingPicked(r: RoutingDecisionsReply) {
    val total = r.accounts.sumOf { it.requests }
    HandbookPart(stringResource(Res.string.moon_magpieb_picked_first)) {
        r.accounts.forEach {
            HandbookRow(it.who, figure = magpieCount(it.requests), share = if (total > 0) it.requests.toDouble() / total else null, under = gatewayShare(it.requests.toDouble() / total.coerceAtLeast(1), 0))
        }
    }
}

/** The latest requests, each opening its own steps. */
@Composable
private fun RoutingRecent(decisions: List<RoutingDecision>, onOpen: (RoutingDecision) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    HandbookPart(stringResource(Res.string.moon_magpieb_recent), count = decisions.size) {
        (if (all) decisions else decisions.take(RECENT_FIRST)).forEach { d ->
            val (lit, tone) = routingMoon(d)
            val came = listOfNotNull(
                routingOutcome(d),
                if (d.rerouted) stringResource(Res.string.magpie_routing_c_rerouted) else null,
                if (d.retries > 0) pluralStringResource(Res.plurals.magpie_routing_retries, d.retries, d.retries) else null,
            ).joinToString(", ").replaceFirstChar { it.uppercase() }
            HandbookRow(
                d.target,
                line = came,
                stamp = magpieAgo(d.time),
                onClick = { onOpen(d) },
                mark = { HandbookMoon(lit, tone) },
            )
        }
        if (decisions.size > RECENT_FIRST) HandbookMore(all, decisions.size) { all = !all }
    }
}
