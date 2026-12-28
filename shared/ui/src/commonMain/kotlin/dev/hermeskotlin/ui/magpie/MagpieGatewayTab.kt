package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.MagpieGatewayAccessReply
import dev.hermeskotlin.core.magpie.MagpieGatewayCheck
import dev.hermeskotlin.core.magpie.MagpieGatewayKeyReply
import dev.hermeskotlin.core.magpie.MagpieGatewayStatusReply
import dev.hermeskotlin.core.magpie.MagpieGatewayTotalsReply
import dev.hermeskotlin.core.magpie.MagpieGatewayVendor
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.magpieGatewayDashLink
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The Gateway tab: whether Magpie answers and what around it needs a look, each with its fix; Hermes's key (what it used
// and spent, what it may use, its most used models and short names, in MagpieGatewayKey.kt); the server, its addresses
// and settings; and the whole gateway's month. Read-only; changes are made in Magpie.

/** The Gateway tab. */
@Composable
internal fun MagpieGatewayTab() {
    val status = rememberMagpie("gateway-status", every = 60.seconds) { it.decodeMagpie<MagpieGatewayStatusReply>() }
    val totals = rememberMagpie("gateway", every = 5.minutes) { it.decodeMagpie<MagpieGatewayTotalsReply>() }
    val key = rememberMagpie("key", every = 5.minutes) { it.decodeMagpie<MagpieGatewayKeyReply>() }
    val access = rememberMagpie("key-access") { it.decodeMagpie<MagpieGatewayAccessReply>() }
    val magpie = LocalMagpie.current
    MagpieGatewayView(
        status = status,
        totals = totals,
        key = key,
        access = access,
        onOpenAgents = { magpie?.select(MagpieTab.Agents) },
    )
}

/** The tab drawn from its four reads, each shown (or waited for) on its own. */
@Composable
internal fun MagpieGatewayView(
    status: MagpieLoad<MagpieGatewayStatusReply>,
    totals: MagpieLoad<MagpieGatewayTotalsReply>,
    key: MagpieLoad<MagpieGatewayKeyReply>,
    access: MagpieLoad<MagpieGatewayAccessReply>,
    onOpenAgents: () -> Unit = {},
) {
    val uri = LocalUriHandler.current
    val open: (String) -> Unit = { url -> runCatching { uri.openUri(url) } }
    val s = status.value?.takeIf { it.hasStatus }
    MagpieTabScroll {
        val unread = gatewayUnread(status, shown = s != null)
        if (unread != null) GatewayUnread(stringResource(Res.string.magpie_gateway_server_failed, unread), status.retry) else MagpieNotes(status.notes)
        if (s != null) {
            GatewayLead(s)
            MagpieColumns(
                left = {
                    if (s.checks.isNotEmpty()) GatewayChecks(s, open)
                    GatewayKeyPages(key, access, open)
                },
                right = {
                    GatewayServer(s, status)
                    if (s.vendors.isNotEmpty()) GatewayVendors(s.vendors, open)
                    GatewayDetails(s)
                },
            )
        } else {
            if (unread == null) HandbookWaiting(2)
            GatewayKeyPages(key, access, open)
        }
        GatewayMonth(totals, onOpenAgents)
    }
}

/** Why the last read of something failed; where nothing of it is [shown] also what the reply itself says it couldn't read. */
internal fun gatewayUnread(load: MagpieLoad<*>, shown: Boolean): String? =
    load.error ?: if (shown || load.notes.isEmpty()) null else load.notes.joinToString("\n")

/** What couldn't be read, with a way to ask again. */
@Composable
internal fun GatewayUnread(words: String, onRetry: () -> Unit) =
    MagpieNotice(words, MagpieTone.Bad, icon = Glyphs.CloudOff) { MagpieLink(stringResource(Res.string.magpie_retry), onRetry) }

/** A count, compact, with billions as "B" (token totals run that high). */
internal fun gatewayCount(n: Long): String = if (n >= 1_000_000_000L) magpieFixed(n / 1e9, 1) + "B" else magpieCount(n)

/** A share where small ones matter: "<0.1%" rather than "0.0%". */
internal fun gatewayShare(fraction: Double?, digits: Int = 1): String = when {
    fraction == null -> "—"
    fraction > 0 && fraction < 0.001 -> "<0.1%"
    else -> magpiePercent(fraction, digits)
}

// How Magpie is.

/** How the page opens: whether Magpie answers and how much around it needs a look, then which one it is and how fast it was. */
@Composable
private fun GatewayLead(s: MagpieGatewayStatusReply) {
    val failing = s.failing
    val update = s.update
    HandbookLead(
        when {
            !s.up -> stringResource(Res.string.moon_magpieb_gateway_down)
            failing > 0 -> pluralStringResource(Res.plurals.moon_magpieb_gateway_look, failing, failing)
            else -> stringResource(Res.string.moon_magpieb_gateway_well)
        },
        line = listOfNotNull(
            if (s.version.isBlank()) null else stringResource(Res.string.magpie_gateway_magpie_version, s.version),
            if (s.up) stringResource(Res.string.moon_magpieb_gateway_in, magpieFixed(s.latencyMs, 0)) else null,
        ).joinToString(", "),
    )
    if (update.available && update.latest.isNotBlank()) {
        HandbookWords(stringResource(Res.string.magpie_gateway_update_available, update.latest, update.current.ifBlank { s.version }), ink = Theme[colors][eclipse])
    }
}

/** What the checks around Magpie found: what needs a look first, each with the one thing to do, then in a sentence all that is fine. */
@Composable
private fun GatewayChecks(s: MagpieGatewayStatusReply, open: (String) -> Unit) {
    val (fine, others) = s.sortedChecks.partition { it.fine }
    HandbookPart(stringResource(Res.string.magpie_gateway_checks_title), line = stringResource(Res.string.magpie_gateway_checks_subtitle)) {
        others.forEach { GatewayCheck(it, s.dashboardUrl, open) }
        if (fine.isNotEmpty()) HandbookWords(stringResource(Res.string.moon_magpieb_gateway_fine, fine.joinToString(", ") { it.title }))
    }
}

@Composable
private fun GatewayCheck(c: MagpieGatewayCheck, dashboard: String, open: (String) -> Unit) {
    val link = c.url.ifBlank { null } ?: c.view.ifBlank { null }?.let { magpieGatewayDashLink(dashboard, it) }
    val bad = c.tone == "bad"
    val wrong = bad || c.tone == "warn"
    HandbookRow(
        c.title,
        line = if (wrong) null else c.detail,
        lines = 5,
        trouble = if (wrong) c.detail.ifBlank { null } else null,
        waits = !bad,
        mark = { HandbookMoon(if (bad) 1f else 0.5f, if (wrong) PhaseTone.NeedsYou else PhaseTone.Quiet) },
        foot = if (link == null) null else ({
            MagpieLink(
                stringResource(
                    when {
                        c.url.isNotBlank() -> Res.string.magpie_gateway_status_page
                        wrong -> Res.string.magpie_gateway_fix_magpie
                        else -> Res.string.magpie_gateway_open_magpie
                    },
                ),
                { open(link) },
                icon = Glyphs.ExternalLink,
            )
        }),
    )
}

// The server.

/** The server itself: what it runs and offers, what goes through it now and today, and the tools behind it. */
@Composable
private fun GatewayServer(s: MagpieGatewayStatusReply, status: MagpieLoad<MagpieGatewayStatusReply>) {
    val load = s.load
    val today = s.today
    val srv = s.server
    val hub = s.hub
    val served = s.gateway.served
    val offered = srv?.models ?: 0
    val every = s.settings?.updateEveryMin ?: 0
    val channel = s.update.channel
    val runs = listOfNotNull(
        if (s.gateway.mode) stringResource(Res.string.magpie_gateway_over_network) else null,
        when {
            channel.isBlank() -> null
            every > 0 -> stringResource(Res.string.magpie_gateway_updates_every, channel, magpieFixed(every / 60.0, if (every % 60 == 0) 0 else 1))
            else -> stringResource(Res.string.magpie_gateway_updates, channel)
        },
    ).joinToString(", ").replaceFirstChar { it.uppercase() }
    HandbookPart(
        stringResource(Res.string.magpie_gateway_server_title),
        line = stringResource(Res.string.magpie_gateway_server_subtitle),
        end = { IconButton(Glyphs.RefreshCw, stringResource(Res.string.magpie_gateway_ask_again), status.retry, enabled = !status.loading) },
    ) {
        HandbookFacts(
            listOf(
                HandbookFact(stringResource(Res.string.magpie_overview_version), s.version.ifBlank { "—" }, runs),
                HandbookFact(
                    stringResource(Res.string.magpie_gateway_models_ready),
                    magpieCount(if (served > 0) served else offered),
                    if (offered > 0 && served > 0 && offered != served) stringResource(Res.string.magpie_gateway_in_catalogue, magpieCount(offered))
                    else stringResource(Res.string.magpie_gateway_across_providers),
                ),
                HandbookFact(
                    stringResource(Res.string.magpie_gateway_in_flight),
                    magpieCount(load.inFlight),
                    listOfNotNull(
                        if (load.tools > 0) stringResource(Res.string.magpie_gateway_using_tool, magpieCount(load.tools)) else null,
                        stringResource(Res.string.magpie_gateway_queued, magpieCount(load.waiting)),
                    ).joinToString(", "),
                    if (load.waiting > 0) MagpieTone.Warn else MagpieTone.Neutral,
                ),
                HandbookFact(
                    stringResource(Res.string.moon_magpieb_gateway_today),
                    handbookRequests(today.calls),
                    listOfNotNull(
                        today.cost?.let { magpieUsd(it) },
                        if (today.tokens > 0) stringResource(Res.string.magpie_gateway_tokens_n, gatewayCount(today.tokens)) else null,
                        today.failedShare?.let { stringResource(Res.string.magpie_gateway_failed, gatewayShare(it)) },
                    ).joinToString(", "),
                    if ((today.failedShare ?: 0.0) > 0.05) MagpieTone.Warn else MagpieTone.Neutral,
                ),
                HandbookFact(
                    stringResource(Res.string.magpie_gateway_hub),
                    when {
                        hub != null -> pluralStringResource(Res.plurals.magpie_gateway_hub_servers, hub.servers, hub.servers)
                        else -> gatewayOnOff(srv?.hub == true)
                    },
                    hub?.names?.ifEmpty { null }?.let { handbookNames(it, HUB_NAMED) } ?: stringResource(Res.string.magpie_gateway_hub_sub),
                ),
                HandbookFact(stringResource(Res.string.magpie_gateway_apis), srv?.let { stringResource(Res.string.magpie_gateway_apis_n, magpieCount(it.apis)) } ?: "—"),
            ),
        )
        MagpieUpdated(status.fetchedAt, Modifier.padding(horizontal = HandbookInset, vertical = 6.dp))
    }
}

/** How many of the tool servers are named. */
private const val HUB_NAMED = 12

@Composable
private fun gatewayOnOff(on: Boolean): String = stringResource(if (on) Res.string.magpie_gateway_hub_on else Res.string.magpie_gateway_hub_off).replaceFirstChar { it.uppercase() }

/** What the providers' own status pages say; a tap opens the page itself. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GatewayVendors(vendors: List<MagpieGatewayVendor>, open: (String) -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    HandbookPart(stringResource(Res.string.magpie_gateway_status_pages)) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = HandbookInset), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            vendors.forEach { v ->
                val status = when (v.level) {
                    "ok", "none" -> Status.Ok
                    "partial", "major" -> Status.Error
                    "minor", "degraded" -> Status.Warning
                    else -> Status.Neutral
                }
                val says = if (status == Status.Ok) stringResource(Res.string.magpie_providers_operational) else v.level.ifBlank { "—" }
                StatusDot(
                    status,
                    stringResource(Res.string.magpie_providers_vendor_status, v.name.ifBlank { v.vendor }, says),
                    if (v.page.isBlank()) {
                        Modifier.heightIn(min = MinTouchTarget).wrapContentHeight()
                    } else {
                        Modifier.clip(shape).handCursor().clickable(role = Role.Button) { open(v.page) }.heightIn(min = MinTouchTarget).wrapContentHeight()
                    },
                )
            }
        }
    }
}

/** Where Magpie answers, each address to copy, and a few of its settings, which are changed in Magpie itself. */
@Composable
private fun GatewayDetails(s: MagpieGatewayStatusReply) {
    val set = s.settings
    val agents = s.gateway.agents
    val addresses = listOf(
        stringResource(Res.string.magpie_gateway_api) to s.api?.text,
        stringResource(Res.string.magpie_gateway_own_computer) to s.gateway.address?.text,
        stringResource(Res.string.magpie_gateway_dashboard) to s.dashboard?.text,
    )
    HandbookPart(stringResource(Res.string.magpie_gateway_details_title), line = stringResource(Res.string.magpie_gateway_details_subtitle)) {
        HandbookLines {
            addresses.forEachIndexed { i, (name, at) ->
                if (i > 0) MagpieDivider()
                if (at == null) MagpieKeyValue(name, "—", Modifier.padding(vertical = 4.dp)) else HandbookCode(name, at)
            }
        }
        HandbookOut(s.dashboardUrl, view = null, words = stringResource(Res.string.magpie_gateway_open_magpie))
        if (set != null) {
            HandbookFacts(
                listOf(
                    stringResource(Res.string.magpie_gateway_flag_masking) to set.masking,
                    stringResource(Res.string.magpie_gateway_flag_masking_personal) to set.maskingPersonal,
                    stringResource(Res.string.magpie_gateway_flag_masking_model) to set.maskingModel,
                    stringResource(Res.string.magpie_gateway_flag_session_reads) to set.sessionReads,
                    stringResource(Res.string.magpie_gateway_flag_lan) to set.lan,
                    stringResource(Res.string.magpie_gateway_flag_keep_awake) to set.keepAwake,
                    stringResource(Res.string.magpie_gateway_flag_auto_restart) to set.autoRestart,
                ).map { (name, on) -> HandbookFact(name, gatewayOnOff(on)) },
            )
        }
        val more = listOfNotNull(
            set?.currency?.ifBlank { null }?.let { stringResource(Res.string.magpie_gateway_prices_in, it.uppercase()) },
            if (agents > 0) pluralStringResource(Res.plurals.magpie_gateway_agents_found, agents, agents) else null,
        ).joinToString(", ")
        Column {
            if (more.isNotEmpty()) HandbookWords(more, ink = Theme[colors][textTertiary])
            HandbookOut(s.dashboardUrl, "settings", words = stringResource(Res.string.magpie_gateway_change_in_magpie).replaceFirstChar { it.uppercase() })
        }
    }
}

// The whole gateway.

/** What every app together sent through Magpie in the last thirty days, and Hermes's part in it. */
@Composable
private fun GatewayMonth(load: MagpieLoad<MagpieGatewayTotalsReply>, onOpenAgents: () -> Unit) {
    val hermes = load.value?.hermes
    val t = load.value?.totals
    val unread = gatewayUnread(load, shown = t != null)
    // A reply without totals and without a word of why has nothing to say.
    if (load.value != null && t == null && unread == null) return
    HandbookPart(stringResource(Res.string.magpie_providers_last30), line = stringResource(Res.string.magpie_gateway_whole_subtitle)) {
        if (unread != null) GatewayUnread(stringResource(Res.string.magpie_gateway_whole_failed, unread), load.retry)
        when {
            t != null -> {
                HandbookFigures(
                    listOf(
                        magpieCount(t.calls) to stringResource(Res.string.magpie_gateway_requests),
                        magpieUsd(t.cost) to stringResource(Res.string.magpie_gateway_at_prices),
                        gatewayCount(t.tokens) to stringResource(Res.string.magpie_gateway_tokens),
                    ),
                    Modifier.padding(top = 6.dp, bottom = 6.dp),
                )
                HandbookWords(
                    listOfNotNull(
                        if (hermes == null || t.calls <= 0) {
                            stringResource(Res.string.moon_magpieb_agents_hermes_none)
                        } else {
                            stringResource(Res.string.moon_magpieb_gateway_hermes, gatewayShare(hermes.calls.toDouble() / t.calls), if (t.cost > 0) magpiePercent(hermes.cost / t.cost, 1) else "—")
                        },
                        when {
                            t.calls <= 0 -> null
                            t.errors > 0 -> stringResource(Res.string.moon_magpieb_models_failed, gatewayShare(t.errors.toDouble() / t.calls, 2))
                            else -> stringResource(Res.string.moon_magpieb_models_none_failed)
                        },
                        stringResource(Res.string.moon_magpieb_gateway_in_use, magpieCount(t.clients), magpieCount(t.keys), magpieCount(t.providers), magpieCount(t.models)),
                        stringResource(Res.string.moon_magpieb_gateway_tokens),
                    ).joinToString(" "),
                )
                MagpieLink(stringResource(Res.string.magpie_gateway_to_agents), onOpenAgents, Modifier.padding(horizontal = HandbookInset))
            }
            unread == null -> HandbookWaiting(2)
        }
    }
}
