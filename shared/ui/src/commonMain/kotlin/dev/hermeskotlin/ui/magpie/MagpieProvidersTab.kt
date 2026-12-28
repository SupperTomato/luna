package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.ProvidersItem
import dev.hermeskotlin.core.magpie.ProvidersKind
import dev.hermeskotlin.core.magpie.ProvidersProvider
import dev.hermeskotlin.core.magpie.ProvidersReply
import dev.hermeskotlin.core.magpie.ProvidersSort
import dev.hermeskotlin.core.magpie.ProvidersState
import dev.hermeskotlin.core.magpie.ProvidersStatus
import dev.hermeskotlin.core.magpie.ProvidersTotals
import dev.hermeskotlin.core.magpie.ProvidersVendor
import dev.hermeskotlin.core.magpie.ProvidersWorst
import dev.hermeskotlin.core.magpie.QUOTAS_WARN
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.providersFailPct
import dev.hermeskotlin.core.magpie.providersFiltered
import dev.hermeskotlin.core.magpie.providersItem
import dev.hermeskotlin.core.magpie.providersShare
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListFilter
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.admin.LunaHermesFind
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.resources.*
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.seconds
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How many providers the list brings at a time, and how many of the plugins nobody set up it names at first. */
private const val PROVIDERS_PAGE = 24
private const val PLUGINS_FIRST = 4

/** The Providers tab: every provider and account Magpie can route to, what is wrong with any of them first. */
@Composable
internal fun MagpieProvidersTab() {
    val providers = rememberMagpie("providers", every = 60.seconds) { it.decodeMagpie<ProvidersReply>() }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val magpie = LocalMagpie.current
    MagpieLoaded(providers, skeleton = { ListSkeleton() }) { reply ->
        MagpieProvidersView(reply, notes = providers.notes, fetchedAt = providers.fetchedAt, onOpen = { open = it }, onTab = { magpie?.select(it) })
        MagpieProvidersSheet(reply.providers.firstOrNull { it.id == open }, reply.dashboardUrl, onDismiss = { open = null })
    }
}

/** The Providers tab drawn from its reply; [onOpen] opens a provider's page. */
@Composable
internal fun MagpieProvidersView(
    reply: ProvidersReply,
    notes: List<String> = emptyList(),
    fetchedAt: String? = null,
    onOpen: (String) -> Unit = {},
    onTab: (MagpieTab) -> Unit = {},
) {
    val down = reply.vendors.filter { it.down }
    val reported: @Composable ColumnScope.() -> Unit = {
        MagpieNotes(notes)
        if (down.isNotEmpty()) MagpieNotice(stringResource(Res.string.magpie_providers_vendor_down, down.joinToString(", ") { it.name }))
    }
    if (reply.providers.isEmpty()) {
        val magpie = handbookMagpie(reply.dashboardUrl, "providers")
        HandbookNothing(
            MagpieTab.Providers,
            stringResource(if (notes.isNotEmpty()) Res.string.magpie_providers_unreadable else Res.string.magpie_providers_none),
            over = reported,
            broken = notes.isNotEmpty(),
            action = if (magpie == null) null else ({
                Button(stringResource(Res.string.magpie_providers_open_magpie), onClick = magpie, variant = ButtonVariant.Secondary, trailingIcon = Glyphs.ExternalLink)
            }),
        )
        return
    }
    val quotaWords = providersQuotaWords()
    val list = remember(reply, quotaWords) { reply.providers.map { it.providersItem(quotaWords) } }
    MagpieTabScroll {
        reported()
        ProvidersLead(list, reply.totals)
        ProvidersList(list, reply.totals, onOpen)
        ProvidersMonth(reply.totals, reply.providers)
        if (reply.available.isNotEmpty()) ProvidersPlugins(reply)
        if (reply.vendors.isNotEmpty()) ProvidersVendors(reply.vendors)
        Column(Modifier.padding(top = 10.dp)) {
            MagpieLink(stringResource(Res.string.magpie_providers_see_quotas), { onTab(MagpieTab.Quotas) }, Modifier.padding(horizontal = HandbookInset))
            MagpieLink(stringResource(Res.string.magpie_providers_see_routing), { onTab(MagpieTab.Routing) }, Modifier.padding(horizontal = HandbookInset))
            HandbookOut(reply.dashboardUrl, "providers")
            MagpieUpdated(fetchedAt, Modifier.padding(horizontal = HandbookInset, vertical = 6.dp))
        }
    }
}

/** How the page opens: how many providers need a look, or that none does; then the accounts, and what goes through them right now. */
@Composable
private fun ProvidersLead(list: List<ProvidersItem>, t: ProvidersTotals) {
    val look = list.count { it.matches(ProvidersStatus.Attention) }
    val busiest = list.filter { it.p.serving && !it.p.off }.maxByOrNull { it.p.live }
    val flight = if (t.inFlight > 0) {
        listOfNotNull(
            stringResource(Res.string.magpie_providers_in_flight, t.inFlight),
            if (t.waiting > 0) stringResource(Res.string.magpie_providers_waiting, t.waiting) else null,
            busiest?.let { stringResource(Res.string.magpie_providers_most_on, it.p.name) },
        ).joinToString(", ")
    } else {
        stringResource(Res.string.magpie_providers_nothing_in_flight)
    }
    HandbookLead(
        when {
            look > 0 -> pluralStringResource(Res.plurals.moon_magpieb_providers_look, look, look)
            t.on > 0 -> pluralStringResource(Res.plurals.moon_magpieb_providers_well, t.on, t.on)
            else -> stringResource(Res.string.moon_magpieb_providers_all_off)
        },
        line = listOfNotNull(
            if (t.accounts > 0) pluralStringResource(Res.plurals.moon_magpieb_providers_accounts, t.accounts, t.accountsOn, t.accounts, t.signIns, t.keys) else null,
            flight,
        ).joinToString("\n"),
    )
}

/** The words for a provider's fullest window when it's nearly used up, as a problem line. */
@Composable
internal fun providersQuotaWords(): (ProvidersWorst) -> String {
    val quota = stringResource(Res.string.magpie_providers_quota)
    val template = stringResource(Res.string.magpie_providers_quota_used, "\u0001", "\u0002")
    return remember(quota, template) {
        { w ->
            val name = w.name.ifBlank { quota } + (w.account?.takeIf { it.isNotBlank() }?.let { " (${it.removeSuffix("…")}…)" } ?: "")
            template.replace("\u0001", name).replace("\u0002", "${(w.used ?: 0.0).roundToLong()}%")
        }
    }
}

@Composable
private fun providersKindLabel(k: ProvidersKind, one: Boolean = false): String = stringResource(
    when (k) {
        ProvidersKind.All -> Res.string.magpie_providers_kind_all
        ProvidersKind.Subscription -> if (one) Res.string.magpie_providers_kind_subscription else Res.string.magpie_providers_kind_subscriptions
        ProvidersKind.Key -> if (one) Res.string.magpie_providers_kind_key else Res.string.magpie_providers_kind_keys
        ProvidersKind.Local -> Res.string.magpie_providers_kind_local
        ProvidersKind.Free -> Res.string.magpie_providers_kind_free
    },
)

@Composable
private fun providersStatusLabel(s: ProvidersStatus): String = stringResource(
    when (s) {
        ProvidersStatus.All -> Res.string.magpie_providers_status_all
        ProvidersStatus.Attention -> Res.string.magpie_providers_status_attention
        ProvidersStatus.Serving -> Res.string.magpie_providers_status_serving
        ProvidersStatus.Hermes -> Res.string.magpie_providers_status_hermes
        ProvidersStatus.Off -> Res.string.magpie_providers_status_off
    },
)

@Composable
private fun providersSortLabel(s: ProvidersSort): String = stringResource(
    when (s) {
        ProvidersSort.Hermes -> Res.string.magpie_providers_sort_hermes
        ProvidersSort.Gateway -> Res.string.magpie_providers_sort_gateway
        ProvidersSort.Name -> Res.string.magpie_providers_sort_name
        ProvidersSort.Models -> Res.string.magpie_providers_sort_models
        ProvidersSort.Problems -> Res.string.magpie_providers_sort_problems
    },
)

// The list.

/** The parts the list falls into, in the order it's in already: what has a problem, what has none, what is switched off. */
private enum class ProvidersPart(val holds: (ProvidersItem) -> Boolean) {
    Look({ !it.p.off && it.problems.isNotEmpty() }),
    Well({ !it.p.off && it.problems.isEmpty() }),
    Off({ it.p.off }),
}

/** Every provider, to search, narrow and order; those with a problem stand first whatever the order. */
@Composable
private fun ProvidersList(list: List<ProvidersItem>, t: ProvidersTotals, onOpen: (String) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(ProvidersKind.All) }
    var status by rememberSaveable { mutableStateOf(ProvidersStatus.All) }
    var sort by rememberSaveable { mutableStateOf(ProvidersSort.Hermes) }
    var shown by rememberSaveable { mutableIntStateOf(PROVIDERS_PAGE) }
    val search = rememberTextFieldState()
    val needle = search.text.toString()
    val found = remember(list, kind, status, sort, needle) { list.providersFiltered(kind, status, sort, needle) }
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LunaHermesFind(search, stringResource(Res.string.magpie_providers_search), Modifier.padding(bottom = 4.dp))
        MagpieChoices(
            ProvidersKind.entries.filter { k -> k == ProvidersKind.All || k == kind || list.any { it.p.kind == k.id } },
            kind,
            { kind = it },
            { k -> "${providersKindLabel(k)} ${if (k == ProvidersKind.All) list.size else list.count { it.p.kind == k.id }}" },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = HandbookInset), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                HandbookPick(
                    ProvidersStatus.entries, status, { status = it }, { providersStatusLabel(it) },
                    spoken = providersStatusLabel(status),
                    icon = Glyphs.ListFilter,
                    atStart = true,
                    count = { s -> list.count { it.matches(s) } },
                )
            }
            Box(Modifier.widthIn(max = 180.dp)) { HandbookOrder(ProvidersSort.entries, sort, { sort = it }, { providersSortLabel(it) }) }
        }
    }
    if (found.isEmpty()) {
        Column {
            HandbookWords(
                if (needle.isNotBlank()) stringResource(Res.string.magpie_providers_no_match, needle.trim())
                else stringResource(Res.string.magpie_providers_no_fit),
            )
            MagpieLink(
                stringResource(Res.string.magpie_providers_clear),
                {
                    kind = ProvidersKind.All
                    status = ProvidersStatus.All
                    search.clearText()
                },
                Modifier.padding(horizontal = HandbookInset),
            )
        }
        return
    }
    val page = found.take(shown)
    Column {
        ProvidersPart.entries.forEach { part ->
            val here = page.filter(part.holds)
            if (here.isNotEmpty()) {
                val name = when (part) {
                    ProvidersPart.Look -> Res.string.magpie_live_needs_look
                    ProvidersPart.Well -> if (ProvidersPart.Look.holds(found.first())) Res.string.moon_magpieb_the_others else Res.string.magpie_providers_all
                    ProvidersPart.Off -> Res.string.magpie_providers_state_off
                }
                HandbookPart(stringResource(name), count = found.count(part.holds)) {
                    TrafficGrid(here, minWidth = 340.dp, maxPerRow = 2, rowSpacing = 0.dp) { x, each -> ProvidersRow(x, sort, t, each) { onOpen(x.p.id) } }
                }
            }
        }
        HandbookNext(page.size, found.size, PROVIDERS_PAGE) { shown += PROVIDERS_PAGE }
    }
}

/** What a provider's world wears: copper for what waits for the user, half and cool while it answers, full when it could, dark when it doesn't. */
internal fun providersMark(s: ProvidersState): WorldMark = when (s) {
    ProvidersState.Bad -> WorldMark(1f, PhaseTone.NeedsYou)
    ProvidersState.Warn -> WorldMark(0.5f, PhaseTone.NeedsYou)
    ProvidersState.Serving -> WorldMark(0.5f, PhaseTone.Working)
    ProvidersState.Ready -> WorldMark(1f, PhaseTone.Lit)
    ProvidersState.Idle, ProvidersState.Off -> WorldMark(0f, PhaseTone.Quiet)
}

/** Whether a provider answers, in words; null where its trouble says it. */
@Composable
internal fun providersAnswers(x: ProvidersItem): String? = when {
    x.p.off -> stringResource(Res.string.moon_magpieb_switched_off)
    x.p.live > 0 -> pluralStringResource(Res.plurals.moon_magpieb_answering, x.p.live, x.p.live)
    x.p.serving -> stringResource(Res.string.moon_magpieb_answering_now)
    x.state == ProvidersState.Ready -> stringResource(Res.string.st3_setup_ready)
    x.state == ProvidersState.Idle -> stringResource(Res.string.moon_magpieb_unused)
    else -> null
}

/** "Subscription, Pro": the kind, how it bills and the plan. */
@Composable
internal fun providersSub(p: ProvidersProvider): List<String> {
    val kind = ProvidersKind.entries.firstOrNull { it.id == p.kind && it != ProvidersKind.All }?.let { providersKindLabel(it, one = true) }
    val billing = p.billing.takeIf { it.isNotBlank() && !(p.kind == "subscription" && it == "Plan") }
    return listOfNotNull(kind, billing, p.plan.ifBlank { null })
}

/** Who it's signed in as, or how it's reached where it has no account. */
@Composable
internal fun providersAccount(p: ProvidersProvider): String? {
    val user = p.user.removeSuffix("…").ifBlank { null }?.let { "$it…" }
    return when {
        p.signedOut -> stringResource(Res.string.magpie_providers_signed_out, user ?: stringResource(Res.string.magpie_providers_its_account))
        user != null -> stringResource(Res.string.magpie_providers_signed_in_as, user)
        p.bridge -> stringResource(Res.string.magpie_providers_bridge)
        p.plugin -> stringResource(Res.string.magpie_providers_plugin)
        else -> null
    }
}

/** The room a provider has left: its fullest window, unless its trouble says that already, and when it resets; else its balance. */
@Composable
private fun providersRoom(p: ProvidersProvider): String? {
    val w = p.worst
    val used = w?.used
    val reset = w?.resetsAt
    val balance = p.balance
    return when {
        w != null && used != null -> listOfNotNull(
            if (p.off || used < QUOTAS_WARN) stringResource(Res.string.magpie_providers_quota_used, w.name.ifBlank { stringResource(Res.string.magpie_providers_quota) }, "${used.roundToLong()}%") else null,
            when {
                w.stale -> stringResource(Res.string.magpie_quotas_not_read)
                reset != null -> stringResource(Res.string.magpie_quotas_resets, magpieUntil(reset))
                else -> null
            },
        ).joinToString(", ").ifEmpty { null }
        !balance.isNullOrBlank() -> stringResource(Res.string.moon_magpieb_balance, balance + if (p.balanceMore > 0) " +${p.balanceMore}" else "")
        else -> null
    }
}

/** A provider's line: its world, whether it answers and what is left to use, and at the end how much it has of what the list is in the order of. */
@Composable
private fun ProvidersRow(x: ProvidersItem, sort: ProvidersSort, t: ProvidersTotals, modifier: Modifier, onClick: () -> Unit) {
    val p = x.p
    val hermes = sort == ProvidersSort.Hermes
    val use = if (hermes) p.hermes else p.gateway
    val models = p.chatModels + p.mediaModels.sumOf { it.second }
    val byHermes = p.hermes
    val gateway = p.gateway
    val facts = providersSub(p) + listOfNotNull(
        providersAnswers(x),
        if (p.signedOut) providersAccount(p) else null,
        if (!hermes && byHermes != null) stringResource(Res.string.magpie_providers_from_hermes, magpieCount(byHermes.calls)) else null,
        if ((gateway?.failRate ?: 0.0) >= FAILS_OFTEN) stringResource(Res.string.moon_magpieb_failed_share, providersFailPct(gateway)) else null,
    )
    val trouble = x.problems
    val wrong = (trouble.take(2).map { it.text } + listOfNotNull(if (trouble.size > 2) "+${trouble.size - 2}" else null)).joinToString("\n").ifEmpty { null }
    HandbookRow(
        p.name,
        modifier,
        // What is wrong with one that is switched off waits for nobody.
        line = listOfNotNull(facts.joinToString(", ").ifEmpty { null }, providersRoom(p), wrong.takeIf { p.off }).joinToString("\n"),
        lines = 5,
        figure = if (sort == ProvidersSort.Models) pluralStringResource(Res.plurals.magpie_providers_model_count, models, models) else use?.let { magpieCount(it.calls) },
        under = if (sort == ProvidersSort.Models) null else use?.let { providersShare(it.calls.toDouble(), (if (hermes) t.hermesCalls else t.gatewayCalls).toDouble()) },
        trouble = wrong.takeIf { !p.off },
        waits = trouble.none { it.tone == "bad" },
        dim = p.off,
        onClick = onClick,
        mark = { World(p.id, Modifier.alpha(if (p.off) 0.5f else 1f), size = 42.dp, mark = providersMark(x.state)) },
    )
}

/** From which share of failed requests on a line says so. */
private const val FAILS_OFTEN = 0.05

// What the providers did, and what else there is.

/** The last 30 days in two lines: Hermes's requests as a part of every app's. */
@Composable
private fun ProvidersMonth(t: ProvidersTotals, providers: List<ProvidersProvider>) {
    val byHermes = providers.count { it.hermes != null }
    val byAll = providers.count { it.gateway != null }
    val used: @Composable (Int) -> String = { n -> pluralStringResource(Res.plurals.moon_magpieb_providers_used, t.on, n, t.on) }
    HandbookPart(stringResource(Res.string.magpie_providers_last30)) {
        if (t.hermesCalls > 0) {
            HandbookRow(
                stringResource(Res.string.magpie_providers_hermes),
                figure = magpieCount(t.hermesCalls),
                share = if (t.gatewayCalls > 0) t.hermesCalls.toDouble() / t.gatewayCalls else null,
                under = if (t.gatewayCalls > 0) stringResource(Res.string.moon_magpieb_of_all, providersShare(t.hermesCalls.toDouble(), t.gatewayCalls.toDouble())) else null,
                line = listOfNotNull(
                    magpieUsd(t.hermesCost),
                    if (t.gatewayCost > 0) stringResource(Res.string.moon_magpieb_of_the_cost, providersShare(t.hermesCost, t.gatewayCost)) else null,
                    used(byHermes),
                ).joinToString(", "),
            )
        } else {
            HandbookWords(stringResource(Res.string.magpie_providers_use_hermes_none))
        }
        if (t.gatewayCalls > 0) {
            HandbookRow(
                stringResource(Res.string.magpie_providers_every_app),
                figure = magpieCount(t.gatewayCalls),
                line = listOf(
                    magpieUsd(t.gatewayCost),
                    stringResource(Res.string.moon_magpieb_failed_share, providersShare(t.gatewayErrors.toDouble(), t.gatewayCalls.toDouble())),
                    used(byAll),
                ).joinToString(", "),
            )
        } else {
            HandbookWords(stringResource(Res.string.magpie_providers_use_all_none))
        }
        HandbookWords(stringResource(Res.string.moon_magpieb_providers_models, magpieCount(t.models), magpieCount(t.media)), ink = Theme[colors][textTertiary])
    }
}

/** Plugins that are installed in Magpie and serve nothing yet. */
@Composable
private fun ProvidersPlugins(reply: ProvidersReply) {
    var all by rememberSaveable { mutableStateOf(false) }
    val plugins = reply.available
    HandbookPart(stringResource(Res.string.moon_magpieb_providers_plugins), count = plugins.size, line = stringResource(Res.string.magpie_providers_available_hint)) {
        TrafficGrid(if (all) plugins else plugins.take(PLUGINS_FIRST), minWidth = 340.dp, maxPerRow = 2, rowSpacing = 0.dp) { a, each ->
            HandbookRow(
                a.name,
                each,
                line = listOfNotNull(
                    stringResource(if (a.signedIn) Res.string.magpie_providers_is_signed_in else Res.string.magpie_providers_not_signed_in),
                    if (a.models > 0) pluralStringResource(Res.plurals.magpie_providers_model_count, a.models, a.models) else null,
                ).joinToString(", "),
                mark = { World(a.id, Modifier.alpha(if (a.signedIn) 1f else 0.5f), size = 42.dp) },
            )
        }
        if (plugins.size > PLUGINS_FIRST) HandbookMore(all, plugins.size) { all = !all }
    }
}

/** What the vendors' own status pages say. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProvidersVendors(vendors: List<ProvidersVendor>) {
    HandbookPart(stringResource(Res.string.magpie_gateway_status_pages)) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = HandbookInset, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            vendors.forEach { v ->
                val status = when {
                    v.down -> Status.Warning
                    v.level == "ok" -> Status.Ok
                    else -> Status.Neutral
                }
                StatusDot(status, providersVendorWords(v))
            }
        }
    }
}

/** "Acme status: operational", or what the page says instead. */
@Composable
internal fun providersVendorWords(v: ProvidersVendor): String =
    stringResource(Res.string.magpie_providers_vendor_status, v.name, if (v.level == "ok") stringResource(Res.string.magpie_providers_operational) else v.level)

@Composable
internal fun providersMediaLabel(kind: String): String = stringResource(
    when (kind) {
        "image" -> Res.string.magpie_providers_media_image
        "video" -> Res.string.magpie_providers_media_video
        "embedding" -> Res.string.magpie_providers_media_embedding
        "speech" -> Res.string.magpie_providers_media_speech
        else -> Res.string.magpie_providers_media_transcription
    },
)
