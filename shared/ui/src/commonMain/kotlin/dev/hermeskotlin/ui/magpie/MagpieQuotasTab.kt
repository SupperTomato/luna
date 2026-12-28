package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.QUOTAS_CRITICAL
import dev.hermeskotlin.core.magpie.QUOTAS_WARN
import dev.hermeskotlin.core.magpie.QuotasAccount
import dev.hermeskotlin.core.magpie.QuotasCards
import dev.hermeskotlin.core.magpie.QuotasCardsReply
import dev.hermeskotlin.core.magpie.QuotasFilter
import dev.hermeskotlin.core.magpie.QuotasGroup
import dev.hermeskotlin.core.magpie.QuotasHistoryReply
import dev.hermeskotlin.core.magpie.QuotasResetCard
import dev.hermeskotlin.core.magpie.QuotasResets
import dev.hermeskotlin.core.magpie.QuotasSort
import dev.hermeskotlin.core.magpie.QuotasSummary
import dev.hermeskotlin.core.magpie.QuotasUpcoming
import dev.hermeskotlin.core.magpie.QuotasUseResetReply
import dev.hermeskotlin.core.magpie.QuotasWindow
import dev.hermeskotlin.core.magpie.QuotasWindowExtra
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.quotasGroups
import dev.hermeskotlin.core.magpie.quotasHorizonDays
import dev.hermeskotlin.core.magpie.quotasMatches
import dev.hermeskotlin.core.magpie.quotasPaired
import dev.hermeskotlin.core.magpie.quotasPct
import dev.hermeskotlin.core.magpie.quotasUpcoming
import dev.hermeskotlin.core.magpie.quotasUseResetBody
import dev.hermeskotlin.core.magpie.quotasWorstUsed
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.icons.ArrowUpDown
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.AdminFold
import dev.hermeskotlin.ui.admin.LunaHermesActions
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The Quotas tab: what is left of every account's allowances, when each starts over, and whether it lasts until then. */
@Composable
internal fun MagpieQuotasTab() {
    val summary = rememberMagpie("summary", every = 60.seconds) { it.decodeMagpie<QuotasSummary>() }
    val cards = rememberMagpie("cards", every = 60.seconds) { it.decodeMagpie<QuotasCardsReply>() }
    var days by rememberSaveable { mutableStateOf(7) }
    val history = rememberMagpie("quota-history", mapOf("days" to days.toString()), every = 5.minutes) { it.decodeMagpie<QuotasHistoryReply>() }
    val magpie = LocalMagpie.current
    val now by produceState(Clock.System.now().toEpochMilliseconds()) {
        while (true) {
            delay(60_000)
            value = Clock.System.now().toEpochMilliseconds()
        }
    }
    MagpieLoaded(summary, Modifier.fillMaxSize()) { reply ->
        MagpieQuotasView(
            summary = reply,
            cards = cards.value,
            history = history.value,
            historyDays = days,
            onHistoryDays = { days = it },
            nowMs = now,
            notes = (summary.notes + cards.notes + listOfNotNull(cards.error)).distinct(),
            historyError = history.error,
            fetchedAt = summary.fetchedAt,
            onUseReset = { account, resets, card ->
                val result = magpie?.post("cards/use-reset", quotasUseResetBody(account.id, resets, card))
                val answer = when (result) {
                    is ApiResult.Success -> runCatching { result.value.decodeMagpie<QuotasUseResetReply>() }
                        .getOrElse { QuotasUseResetReply(false, "", it.message.orEmpty()) }
                    null -> QuotasUseResetReply()
                    else -> QuotasUseResetReply(false, "", result.errorMessage.orEmpty())
                }
                // The plugin reads its cards afresh after a reset; the summary is read afresh too.
                magpie?.refresh("cards")
                magpie?.read("summary", mapOf("refresh" to "true"))
                magpie?.refresh("summary")
                answer
            },
        )
    }
}

/** Spends a reset card: the account, its cards, the card picked (null: the one that runs out first). */
internal typealias MagpieQuotasUseReset = suspend (QuotasAccount, QuotasResets, String?) -> QuotasUseResetReply

/**
 * The Quotas tab drawn from its replies; [cards] and [history] may still be on their way (null). What is left where requests
 * go now leads, then how every window stands together, then the accounts by provider, what starts over next and how the
 * windows filled; a wide window has the accounts on the left and the rest beside them.
 */
@Composable
internal fun MagpieQuotasView(
    summary: QuotasSummary,
    cards: QuotasCardsReply?,
    history: QuotasHistoryReply?,
    historyDays: Int,
    onHistoryDays: (Int) -> Unit,
    nowMs: Long,
    notes: List<String> = emptyList(),
    historyError: String? = null,
    fetchedAt: String? = null,
    onUseReset: MagpieQuotasUseReset? = null,
) {
    val accounts = summary.accounts
    val extras = remember(cards) { cards?.accounts.orEmpty().associateBy { it.id } }
    val lead = remember(accounts) { quotasLead(accounts) }
    val list = rememberQuotasList()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 792.dp
        MagpieTabScroll {
            MagpieNotes(notes)
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                    Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        if (lead != null) QuotasLead(lead.first, lead.second, extras, nowMs)
                        QuotasAccounts(summary, list, extras, history, nowMs, onUseReset)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                        QuotasStanding(accounts, lead?.first, cards)
                        QuotasNextResets(accounts, nowMs)
                        QuotasHistoryPart(history, historyError, historyDays, onHistoryDays, accounts, nowMs)
                    }
                }
            } else {
                if (lead != null) QuotasLead(lead.first, lead.second, extras, nowMs)
                QuotasStanding(accounts, lead?.first, cards)
                QuotasAccounts(summary, list, extras, history, nowMs, onUseReset)
                QuotasNextResets(accounts, nowMs)
                QuotasHistoryPart(history, historyError, historyDays, onHistoryDays, accounts, nowMs)
            }
            MagpieUpdated(fetchedAt)
        }
    }
}

// ── words ──

/** An account by its provider's name, its plan and the start of whose it is: "Acme Pro (sam…)". */
private fun quotasAccountWords(a: QuotasAccount): String =
    magpieAccountName(listOf(a.groupName, a.plan).filter { it.isNotBlank() }.joinToString(" "), a.user)

/** An account among its provider's others: its plan, or what kind it is, and the start of whose it is. */
@Composable
private fun quotasPlanWords(a: QuotasAccount): String =
    magpieAccountName(a.plan.ifBlank { if (a.kind == "balance") stringResource(Res.string.magpie_overview_balance) else a.kind }, a.user)

/** When a window starts over, or ends for good; null when nobody knows. */
@Composable
private fun quotasNext(w: QuotasWindow, now: Instant): String? = when {
    w.resetsAt != null -> stringResource(Res.string.magpie_quotas_resets, magpieUntil(w.resetsAt, now))
    w.runsOutAt != null -> stringResource(Res.string.magpie_quotas_ends, magpieUntil(w.runsOutAt, now))
    else -> null
}

/** Facts written in lower case, joined to one line that starts as a sentence does. */
private fun quotasLine(facts: List<String>): String = facts.joinToString(", ").replaceFirstChar { it.uppercase() }

/** What is left of an allowance of which [used] percent are gone, as a figure: "14%", never nothing while there is something. */
internal fun quotasLeft(used: Double): String = if (used >= 99.5) "0%" else "${(100 - used).roundToLong().coerceIn(1, 100)}%"

/** Words for a window's forecast from `/cards`, with its tone; null when there's none. */
@Composable
private fun quotasForecast(w: QuotasWindow, x: QuotasWindowExtra?, nowMs: Long): Pair<MagpieTone, String>? {
    val f = x?.forecast ?: return null
    if (x.aside) return null
    return when (f.kind) {
        "runs_out" -> {
            val at = quotasMs(f.runsOutAt) ?: return null
            val reset = quotasMs(w.resetsAt) ?: at
            val early = magpieDuration(maxOf(60_000L, reset - at).toDouble())
            MagpieTone.Warn to stringResource(Res.string.magpie_quotas_forecast_runs_out, early, magpieUntil(f.runsOutAt, quotasInstant(nowMs)))
        }
        "lasts" -> MagpieTone.Good to stringResource(Res.string.magpie_quotas_forecast_lasts)
        "used_up" -> MagpieTone.Bad to stringResource(Res.string.magpie_quotas_forecast_used_up)
        else -> null
    }
}

/** How much a window's use matters: nothing in particular until [QUOTAS_WARN], a warning from it, a problem from [QUOTAS_CRITICAL]. */
internal fun quotasTone(used: Double): MagpieTone = magpieUsedTone(used / 100, QUOTAS_WARN / 100, QUOTAS_CRITICAL / 100)

internal const val QUOTAS_DAY_MS = 86_400_000L

// ── what is left, and how it all stands ──

/** The fullest main window of [accounts] and whose it is; null when none of them reports one. */
internal fun quotasFullest(accounts: List<QuotasAccount>): Pair<QuotasAccount, QuotasWindow>? =
    accounts.flatMap { a -> a.windows.filter { it.counted }.map { a to it } }.maxByOrNull { (_, w) -> w.used ?: 0.0 }

/** The window the page leads with, the one a request meets first: the fullest of who is serving, else of Hermes's own account, else of all. */
internal fun quotasLead(accounts: List<QuotasAccount>): Pair<QuotasAccount, QuotasWindow>? =
    quotasFullest(accounts.filter { it.serving }) ?: quotasFullest(accounts.filter { it.hermes }) ?: quotasFullest(accounts)

/**
 * What is left of [window] as the page's one large figure, a thin line as far as it is used with a tick where an even pace
 * would be by now, when it starts over, and a warning where it won't last until then.
 */
@Composable
private fun QuotasLead(account: QuotasAccount, window: QuotasWindow, extras: Map<String, QuotasCards>, nowMs: Long) {
    val used = window.used ?: return
    val extra = account.quotasPaired(extras[account.id]).firstOrNull { it.first === window }?.second
    val facts = listOfNotNull(
        if (account.serving) stringResource(Res.string.magpie_quotas_tile_serving) else null,
        quotasNext(window, quotasInstant(nowMs)),
    )
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LunaHermesStat(quotasLeft(used), stringResource(Res.string.moon_magpiea_quotas_left_at, quotasAccountWords(account), window.name), big = true)
        MagpieMeter(used / 100, Modifier.widthIn(max = 520.dp), tone = quotasTone(used), mark = extra?.elapsed?.let { it / 100 })
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (facts.isNotEmpty()) Text(quotasLine(facts), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            QuotasRunsOut(window, extra, nowMs)
        }
    }
}

/** That a window won't last until it starts over, in the warning's ink; nothing while it does. */
@Composable
private fun QuotasRunsOut(w: QuotasWindow, x: QuotasWindowExtra?, nowMs: Long, modifier: Modifier = Modifier) {
    val (tone, words) = quotasForecast(w, x, nowMs) ?: return
    if (tone == MagpieTone.Warn) Text(words, style = Theme[typography][bodySmall], color = tone.color(), modifier = modifier)
}

/**
 * How the windows stand together, a fact to a line and first the one that matters most: what runs out early, which accounts
 * are nearly used up, or that nothing is. Who is serving stands by itself where the [lead]ing figure isn't theirs.
 */
@Composable
private fun QuotasStanding(accounts: List<QuotasAccount>, lead: QuotasAccount?, cards: QuotasCardsReply?) {
    if (accounts.isEmpty()) return
    val totals = cards?.totals
    val early = totals?.runsOut ?: 0
    val over = totals?.overPace ?: 0
    val used = accounts.mapNotNull { it.quotasWorstUsed() }
    val low = used.count { it >= QUOTAS_WARN }
    val warn = quotasPct(QUOTAS_WARN)
    val serving = accounts.firstOrNull { it.serving }
    val lasts = when {
        totals == null -> null
        early > 0 -> pluralStringResource(Res.plurals.moon_magpiea_quotas_early, early, early)
        else -> stringResource(Res.string.moon_magpiea_quotas_none_early)
    }
    val full = when {
        used.isEmpty() -> null
        low > 0 -> pluralStringResource(Res.plurals.moon_magpiea_quotas_low, used.size, low, used.size, warn)
        else -> pluralStringResource(Res.plurals.moon_magpiea_quotas_none_low, used.size, used.size, warn)
    }
    val pace = when {
        totals == null -> stringResource(Res.string.magpie_quotas_tile_pace_unread)
        early > 0 -> if (over > 0) stringResource(Res.string.moon_magpiea_quotas_over, over) else null
        over > 0 -> stringResource(Res.string.magpie_quotas_tile_ahead, over)
        else -> stringResource(Res.string.magpie_quotas_tile_on_pace)
    }
    val nobody = if (serving == null) stringResource(Res.string.magpie_quotas_tile_serving_none) else null
    val facts = (if (early == 0 && low > 0) listOf(full, lasts, pace, nobody) else listOf(lasts, full, pace, nobody))
        .filterNotNull().map { fact -> fact.replaceFirstChar { it.uppercase() } }
    MagpieState(
        facts.first(),
        line = facts.drop(1).joinToString("\n"),
        tone = when {
            early > 0 || low > 0 -> MagpieTone.Warn
            totals == null -> MagpieTone.Neutral
            else -> MagpieTone.Good
        },
    )
    if (serving != null && serving.id != lead?.id) {
        MagpieState(
            quotasAccountWords(serving),
            line = listOfNotNull(stringResource(Res.string.magpie_quotas_tile_serving), serving.balance?.ifBlank { null }).joinToString(", "),
        )
    }
}

// ── the accounts ──

/** How the list of accounts stands: what it is narrowed to, in which order, and which providers the reader opened or closed. */
private class QuotasList(filter: MutableState<QuotasFilter>, sort: MutableState<QuotasSort>, val search: TextFieldState) {
    var filter by filter
    var sort by sort
    val opened = mutableStateMapOf<String, Boolean>()
}

@Composable
private fun rememberQuotasList(): QuotasList {
    val filter = rememberSaveable { mutableStateOf(QuotasFilter.All) }
    val sort = rememberSaveable { mutableStateOf(QuotasSort.Usage) }
    val search = rememberTextFieldState()
    return remember(filter, sort, search) { QuotasList(filter, sort, search) }
}

@Composable
private fun quotasFilterLabel(f: QuotasFilter): String = stringResource(
    when (f) {
        QuotasFilter.All -> Res.string.magpie_quotas_filter_all
        QuotasFilter.Subscriptions -> Res.string.magpie_quotas_filter_subs
        QuotasFilter.Balances -> Res.string.magpie_quotas_filter_balances
        QuotasFilter.Attention -> Res.string.magpie_quotas_filter_attention
    },
)

@Composable
private fun quotasSortLabel(s: QuotasSort): String = stringResource(
    when (s) {
        QuotasSort.Usage -> Res.string.magpie_quotas_sort_usage
        QuotasSort.Reset -> Res.string.magpie_quotas_sort_reset
        QuotasSort.Served -> Res.string.magpie_quotas_sort_served
        QuotasSort.Name -> Res.string.magpie_quotas_sort_name
    },
)

/** How many accounts there are, over how many providers, and how many of them serve. */
@Composable
private fun quotasHeadline(summary: QuotasSummary): String {
    val inventory = summary.inventory
    val serving = summary.accounts.count { it.serving }
    return listOfNotNull(
        pluralStringResource(Res.plurals.magpie_quotas_accounts_report, summary.accounts.size, summary.accounts.size),
        if (inventory != null && inventory.total > 0) stringResource(Res.string.magpie_quotas_connected, inventory.total, inventory.providers.size) else null,
        if (serving > 0) stringResource(Res.string.magpie_quotas_serving_count, serving) else null,
    ).joinToString(", ")
}

/** Every account under its provider, Hermes's own first: a field and four filters to find one, and the order they stand in. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuotasAccounts(
    summary: QuotasSummary,
    list: QuotasList,
    extras: Map<String, QuotasCards>,
    history: QuotasHistoryReply?,
    nowMs: Long,
    onUseReset: MagpieQuotasUseReset?,
) {
    val accounts = summary.accounts
    val needle = list.search.text.toString().trim()
    val shown = accounts.filter { list.filter.test(it) && it.quotasMatches(needle) }
    val groups = remember(shown, list.sort, nowMs) { quotasGroups(shown, list.sort, nowMs, ::quotasMs) }

    // A few stand open; of many, only what was looked for, what is in use and what needs a look.
    fun isOpen(g: QuotasGroup) = list.opened[g.name]
        ?: (needle.isNotEmpty() || list.filter != QuotasFilter.All || groups.size <= 6 || g.hermes || g.serving || (g.worst ?: 0.0) >= QUOTAS_WARN || g.problems > 0)

    val order = stringResource(Res.string.magpie_quotas_sort, quotasSortLabel(list.sort))
    MagpieCard(
        title = stringResource(Res.string.magpie_quotas_accounts_title),
        subtitle = quotasHeadline(summary),
        trailing = {
            MagpiePick(QuotasSort.entries, list.sort, { list.sort = it }, { quotasSortLabel(it) }, Glyphs.ArrowUpDown, Modifier.semantics { contentDescription = order })
        },
    ) {
        if (accounts.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_quotas_no_data))
        } else {
            TextField(
                state = list.search,
                modifier = Modifier.widthIn(max = 560.dp).magpieReach().fillMaxWidth(),
                placeholder = stringResource(Res.string.magpie_quotas_search),
                leadingIcon = Glyphs.Search,
                clearable = true,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(magpieChipRows)) {
                QuotasFilter.entries.forEach { f ->
                    Chip(quotasFilterLabel(f), selected = f == list.filter, onClick = { list.filter = f }, count = accounts.count { f.test(it) })
                }
            }
            if (groups.isEmpty()) {
                MagpieEmpty(stringResource(Res.string.magpie_quotas_no_match))
            } else {
                Column {
                    groups.forEach { g ->
                        key(g.name) {
                            val open = isOpen(g)
                            QuotasProvider(g, open, { list.opened[g.name] = !open }, extras, history, nowMs, onUseReset)
                        }
                    }
                }
                if (groups.size > 1) {
                    val all = groups.all { isOpen(it) }
                    MagpieLink(
                        stringResource(if (all) Res.string.magpie_quotas_collapse_all else Res.string.magpie_quotas_expand_all),
                        { groups.forEach { list.opened[it.name] = !all } },
                    )
                }
            }
            MagpieQuiet(stringResource(Res.string.magpie_quotas_foot))
        }
    }
}

/** A provider's world, and the air after it: what is said of the provider stands in the column behind them. */
private val QUOTAS_WORLD = 42.dp
private val QUOTAS_WORLD_AIR = 14.dp

/**
 * One provider: its world, its name and how it stands, on a key that opens and closes what is under it. Closed, its fullest
 * window is all it shows; open, every window of each of its accounts.
 */
@Composable
private fun QuotasProvider(
    g: QuotasGroup,
    open: Boolean,
    onToggle: () -> Unit,
    extras: Map<String, QuotasCards>,
    history: QuotasHistoryReply?,
    nowMs: Long,
    onUseReset: MagpieQuotasUseReset?,
) {
    val now = quotasInstant(nowMs)
    val single = g.accounts.singleOrNull()
    val cards = g.accounts.sumOf { extras[it.id]?.resets?.count ?: 0 }
    val facts = listOfNotNull(
        if (single == null) pluralStringResource(Res.plurals.magpie_quotas_accounts, g.accounts.size, g.accounts.size) else quotasPlanWords(single).ifBlank { null },
        if (g.hermes) stringResource(Res.string.moon_magpiea_quotas_hermes) else null,
        if (g.serving) stringResource(Res.string.magpie_quotas_flag_serving) else null,
        when (g.problems) {
            0 -> null
            1 -> stringResource(Res.string.magpie_quotas_flag_error)
            else -> stringResource(Res.string.magpie_quotas_flag_errors, g.problems)
        },
        if (cards > 0) pluralStringResource(Res.plurals.magpie_quotas_reset_cards, cards, cards) else null,
        g.lastServed?.let { stringResource(Res.string.magpie_quotas_served, magpieAgo(it.toString(), now)) },
    )
    val state = stringResource(if (open) Res.string.app_expanded else Res.string.app_collapsed)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.magpieKey(onClick = onToggle).semantics { stateDescription = state }.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(QUOTAS_WORLD_AIR),
        ) {
            World(
                g.name,
                size = QUOTAS_WORLD,
                mark = when {
                    g.problems > 0 -> WorldMark(1f, PhaseTone.NeedsYou)
                    g.serving -> WorldMark(1f, PhaseTone.Lit)
                    else -> null
                },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(g.name, style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.weight(1f))
                    UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp).rotate(if (open) 180f else 0f))
                }
                if (facts.isNotEmpty()) Text(quotasLine(facts), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                if (!open) QuotasClosed(g, now)
            }
        }
        if (open) {
            Column(Modifier.fillMaxWidth().padding(start = QUOTAS_WORLD + QUOTAS_WORLD_AIR, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                g.accounts.forEach { a -> key(a.id) { QuotasAccountPart(a, single == null, extras[a.id], history, nowMs, onUseReset) } }
            }
        }
    }
}

/** What a closed provider still says: its fullest window, whose it is where there are several, and when it starts over. */
@Composable
private fun QuotasClosed(g: QuotasGroup, now: Instant) {
    val (account, window) = quotasFullest(g.accounts) ?: return
    val used = window.used ?: return
    Column(Modifier.padding(top = 6.dp)) {
        MagpieShareLines(
            window.name,
            magpieLeft(used),
            used / 100,
            detail = listOfNotNull(if (g.accounts.size > 1) quotasPlanWords(account).ifBlank { null } else null, quotasNext(window, now)).joinToString(", "),
            tone = quotasTone(used),
        )
    }
}

/** One account: who it is where its provider has several ([named]), each of its windows, its reset cards, and when all that was read. */
@Composable
private fun QuotasAccountPart(a: QuotasAccount, named: Boolean, cards: QuotasCards?, history: QuotasHistoryReply?, nowMs: Long, onUseReset: MagpieQuotasUseReset?) {
    val now = quotasInstant(nowMs)
    val windows = a.quotasPaired(cards)
    val course = history?.accounts?.firstOrNull { it.id == a.id }?.windows.orEmpty()
    val resets = cards?.resets
    val total = a.resets
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (named) {
            MagpieLabel(
                quotasLine(
                    listOfNotNull(
                        quotasPlanWords(a).ifBlank { a.id },
                        if (a.hermes) stringResource(Res.string.moon_magpiea_quotas_hermes) else null,
                        if (a.serving) stringResource(Res.string.magpie_quotas_flag_serving) else null,
                    ),
                ),
                maxLines = 2,
            )
        }
        a.error?.takeIf { it.isNotBlank() }?.let { MagpieNotice(it, MagpieTone.Bad) }
        a.balance?.takeIf { it.isNotBlank() }?.let { MagpieKeyValue(stringResource(Res.string.magpie_overview_balance), it) }
        if (windows.isEmpty() && a.balance.isNullOrBlank() && a.error.isNullOrBlank()) MagpieQuiet(stringResource(Res.string.magpie_quotas_no_windows))
        windows.forEach { (w, x) -> QuotasWindowPart(w, x, nowMs) }
        if (resets != null && resets.count > 0) QuotasResetCards(a, resets, nowMs, onUseReset)
        QuotasUseFold(windows.mapNotNull { (w, x) -> quotasUse(w, x, course.firstOrNull { it.name == w.name }?.readings?.map { it.second }, nowMs) })
        val foot = listOfNotNull(
            // The provider's own line says it where there is only this one.
            if (named) a.lastServedAt?.let { stringResource(Res.string.magpie_quotas_served, magpieAgo(it, now)) } else null,
            a.readAt?.let { stringResource(Res.string.magpie_quotas_read, magpieAgo(it, now)) },
            quotasMs(a.until)?.let { stringResource(Res.string.magpie_quotas_plan_until, quotasWhen(it, nowMs)) },
            if (resets == null && total != null) stringResource(Res.string.magpie_quotas_resets_left, (total - (a.resetsUsed ?: 0)).coerceAtLeast(0), total) else null,
        )
        if (foot.isNotEmpty()) MagpieQuiet(quotasLine(foot))
    }
}

/**
 * One allowance: what is left of it in words, a thin line as far as it is used, with a tick where an even pace would be by
 * now, and when it starts over; where it won't last until then, that. One beside the plan's own is quieter.
 */
@Composable
private fun QuotasWindowPart(w: QuotasWindow, x: QuotasWindowExtra?, nowMs: Long) {
    if (w.text) {
        MagpieKeyValue(w.name, w.display)
        return
    }
    val used = w.used.takeIf { !w.unlimited }
    MagpieShareRow(
        w.name,
        magpieLeft(used, w.unlimited),
        used?.let { it / 100 },
        detail = listOfNotNull(
            w.display.ifBlank { null },
            quotasNext(w, quotasInstant(nowMs)),
            if (w.stale) stringResource(Res.string.magpie_quotas_not_read) else null,
        ).joinToString(", "),
        color = Theme[colors][if (w.aside) textMuted else accent],
        tone = if (used == null) MagpieTone.Neutral else quotasTone(used),
        mark = if (w.aside) null else x?.elapsed?.let { it / 100 },
    )
    QuotasRunsOut(w, x, nowMs, Modifier.padding(bottom = 4.dp))
}

/** How one window is used, beyond what is left of it: its pace, where that leads, what it holds and what Magpie sent there ([lines]), and its course over the days. */
private class QuotasUse(val window: String, val lines: List<String>, val trend: List<Double>?)

@Composable
private fun quotasUse(w: QuotasWindow, x: QuotasWindowExtra?, readings: List<Double>?, nowMs: Long): QuotasUse? {
    val pace = x?.takeIf { !it.aside }?.pace
    val holds = x?.size?.let { size ->
        val cost = size.cost.takeIf { size.priced }
        size.tokens?.let { stringResource(Res.string.magpie_quotas_holds, magpieCount(it.roundToLong())) + if (cost != null) ", " + magpieUsd(cost) else "" }
    }
    val sent = x?.routed?.takeIf { it.calls > 0 && it.thisWindow }?.let {
        pluralStringResource(Res.plurals.moon_magpiea_quotas_sent, it.calls.toInt(), magpieCount(it.calls), magpieCount(it.tokens))
    }
    val lines = listOfNotNull(
        when {
            pace == null -> null
            pace > 0 -> stringResource(Res.string.moon_magpiea_quotas_ahead, "$pace%")
            pace < 0 -> stringResource(Res.string.moon_magpiea_quotas_under, "${-pace}%")
            else -> stringResource(Res.string.moon_magpiea_quotas_even)
        },
        quotasForecast(w, x, nowMs)?.second,
        holds,
        sent,
    )
    val trend = readings?.takeIf { it.size >= 2 && !w.text }
    return if (lines.isEmpty() && trend == null) null else QuotasUse(w.name, lines, trend)
}

/** Those figures for each window of an account, behind a line that opens them. */
@Composable
private fun QuotasUseFold(uses: List<QuotasUse>) {
    if (uses.isEmpty()) return
    val course = stringResource(Res.string.magpie_quotas_trend)
    AdminFold(stringResource(Res.string.moon_magpiea_quotas_fold), Modifier.magpieReach()) {
        Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            uses.forEach { use ->
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(use.window, style = Theme[typography][label], color = Theme[colors][textSecondary])
                        use.lines.forEach { Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
                    }
                    if (use.trend != null) {
                        MagpieSparkline(use.trend, Modifier.padding(top = 2.dp).width(72.dp).semantics { contentDescription = course }, height = 24.dp, range = 0.0..100.0)
                    }
                }
            }
        }
    }
}

// ── reset cards ──

/** The cards that start an account's windows over: how many it has, until when, and the way to use one where Magpie can. */
@Composable
private fun QuotasResetCards(a: QuotasAccount, resets: QuotasResets, nowMs: Long, onUseReset: MagpieQuotasUseReset?) {
    var asking by remember { mutableStateOf(false) }
    val now = quotasInstant(nowMs)
    val facts = listOfNotNull(
        resets.until?.let { stringResource(Res.string.magpie_quotas_first_runs_out, magpieUntil(it, now)) } ?: stringResource(Res.string.magpie_quotas_none_run_out),
        // Without a reason the words end after the time.
        resets.lastUsed?.let { last ->
            last.at?.let { stringResource(Res.string.magpie_quotas_last_used, magpieAgo(it, now), last.why).trimEnd(' ', ',', '，') }
        },
        resets.where.takeIf { !resets.usable && it.isNotBlank() },
    )
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(pluralStringResource(Res.plurals.magpie_quotas_reset_cards, resets.count, resets.count), style = lunaRowWords, color = Theme[colors][text])
            Text(quotasLine(facts), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
        if (resets.usable && onUseReset != null) {
            Button(stringResource(Res.string.magpie_quotas_use_reset_button), onClick = { asking = true }, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
        }
    }
    if (resets.usable && onUseReset != null) {
        QuotasResetDialog(asking, a, resets, nowMs, onDismiss = { asking = false }, onUseReset = onUseReset)
    }
}

/**
 * Asks before spending a reset card, saying plainly what it does and that it can't be undone; lets the user pick a
 * card when there are several, and shows Magpie's answer.
 */
@Composable
internal fun QuotasResetDialog(
    visible: Boolean,
    a: QuotasAccount,
    resets: QuotasResets,
    nowMs: Long,
    onDismiss: () -> Unit,
    onUseReset: MagpieQuotasUseReset,
) {
    val scope = rememberCoroutineScope()
    var card by remember(a.id) { mutableStateOf<String?>(null) }
    var busy by remember(a.id) { mutableStateOf(false) }
    var answer by remember(a.id) { mutableStateOf<QuotasUseResetReply?>(null) }
    val chosen = resets.each.firstOrNull { it.id == card } ?: resets.each.firstOrNull()
    val close = {
        if (!busy) {
            onDismiss()
            answer = null
            card = null
        }
    }
    Dialog(
        visible = visible,
        onDismissRequest = close,
        title = stringResource(Res.string.magpie_quotas_use_reset_title),
        message = if (answer == null) {
            stringResource(Res.string.magpie_quotas_use_reset_message, quotasAccountWords(a), pluralStringResource(Res.plurals.magpie_quotas_reset_cards, resets.count, resets.count))
        } else {
            null
        },
        actions = {
            LunaHermesActions(alignment = Alignment.End) {
                if (answer != null) {
                    Button(stringResource(Res.string.magpie_quotas_close), onClick = close, variant = ButtonVariant.Secondary, size = ButtonSize.Small)
                } else {
                    Button(stringResource(Res.string.magpie_quotas_cancel), onClick = close, variant = ButtonVariant.Ghost, size = ButtonSize.Small, enabled = !busy)
                    Button(
                        stringResource(Res.string.magpie_quotas_use_reset_confirm),
                        onClick = {
                            busy = true
                            scope.launch {
                                try {
                                    answer = onUseReset(a, resets, card)
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        variant = ButtonVariant.Danger,
                        size = ButtonSize.Small,
                        loading = busy,
                    )
                }
            }
        },
    ) {
        val done = answer
        if (done != null) {
            MagpieNotice(
                done.message.ifBlank { stringResource(if (done.ok) Res.string.magpie_quotas_use_reset_done else Res.string.magpie_quotas_use_reset_failed) },
                if (done.ok) MagpieTone.Good else MagpieTone.Bad,
            )
        } else {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (resets.each.size > 1) {
                    MagpieLabel(stringResource(Res.string.magpie_quotas_pick_card), maxLines = 2)
                    Column(Modifier.selectableGroup()) {
                        resets.each.forEachIndexed { i, c ->
                            QuotasCardChoice(c, first = i == 0, picked = c.id == chosen?.id, enabled = !busy, nowMs = nowMs, onPick = { card = c.id })
                        }
                    }
                }
                Text(quotasCardSpent(chosen, resets.each.firstOrNull(), nowMs), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
                if (a.windows.none { (it.used ?: 0.0) > 0 }) MagpieNotice(stringResource(Res.string.magpie_quotas_nothing_used), MagpieTone.Warn)
            }
        }
    }
}

/** One reset card to pick: its place in the line and when it runs out, with a full moon on the one that would be used. */
@Composable
private fun QuotasCardChoice(card: QuotasResetCard, first: Boolean, picked: Boolean, enabled: Boolean, nowMs: Long, onPick: () -> Unit) {
    val until = quotasMs(card.until)
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    MagpieState(
        stringResource(Res.string.moon_magpiea_quotas_card, card.n),
        Modifier
            .magpieReach()
            .clip(shape)
            .background(pressFill(press))
            .handCursor(enabled)
            .selectable(picked, press, rememberHoverIndication(Theme[colors][text], shape), enabled = enabled, role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = LunaRowInset),
        line = listOfNotNull(
            if (until != null) stringResource(Res.string.moon_magpiea_quotas_card_until, quotasWhen(until, nowMs)) else stringResource(Res.string.moon_magpiea_quotas_card_always),
            if (first) stringResource(Res.string.magpie_quotas_card_default) else null,
        ).joinToString("\n"),
        tone = if (picked) MagpieTone.Good else MagpieTone.Neutral,
    )
}

/** What using the [chosen] card spends: when it would have run out, and that the [first] is kept, and lost, when it is another. */
@Composable
private fun quotasCardSpent(chosen: QuotasResetCard?, first: QuotasResetCard?, nowMs: Long): String {
    val at = quotasMs(chosen?.until)
    val firstAt = quotasMs(first?.until)
    return when {
        chosen == null -> stringResource(Res.string.magpie_quotas_card_first)
        at == null -> stringResource(Res.string.magpie_quotas_card_never)
        chosen.n > 1 && firstAt != null -> stringResource(Res.string.magpie_quotas_card_kept, quotasWhen(at, nowMs), quotasWhen(firstAt, nowMs))
        else -> stringResource(Res.string.magpie_quotas_card_used, quotasWhen(at, nowMs))
    }
}

// ── next resets ──

/** How many of the next resets stand in the ledger; the rest are counted under it. */
private const val QUOTAS_NEXT = 8

/** The windows in use by when they start over, soonest first. */
@Composable
private fun QuotasNextResets(accounts: List<QuotasAccount>, nowMs: Long) {
    val rows = remember(accounts, nowMs) { quotasUpcoming(accounts, nowMs, ::quotasMs) }
    val horizon = quotasHorizonDays(rows, nowMs)
    val soon = rows.filter { it.at - nowMs <= horizon * QUOTAS_DAY_MS }
    val shown = soon.take(QUOTAS_NEXT)
    MagpieCard(
        title = stringResource(Res.string.magpie_quotas_next_resets),
        subtitle = if (shown.isEmpty()) null else quotasLine(listOf(stringResource(Res.string.magpie_quotas_next_days, horizon))),
    ) {
        if (shown.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_quotas_next_none))
        } else {
            Column { shown.forEach { QuotasNextReset(it, nowMs) } }
            val more = listOfNotNull(
                (soon.size - shown.size).takeIf { it > 0 }?.let { stringResource(Res.string.magpie_quotas_next_more, it) },
                (rows.size - soon.size).takeIf { it > 0 }?.let { stringResource(Res.string.magpie_quotas_next_later, it, horizon) },
            )
            if (more.isNotEmpty()) MagpieQuiet(more.joinToString(", "))
        }
    }
}

/** One reset to come: when, whose, which window and what is left of it until then. One that is nearly used up has a moon. */
@Composable
private fun QuotasNextReset(next: QuotasUpcoming, nowMs: Long) {
    val used = next.window.used ?: 0.0
    LedgerRow(
        time = "",
        title = quotasAccountWords(next.account),
        modifier = Modifier.semantics(mergeDescendants = true) {},
        detail = next.window.name + ", " + magpieLeft(used),
        detailLines = 2,
        gutter = 0.dp,
        lead = { QuotasMoment(next.at, nowMs) },
        after = {
            Text(magpieUntil(next.at.toString(), quotasInstant(nowMs)), style = Theme[typography][bodySmall].magpieFigures(), color = Theme[colors][textSecondary], maxLines = 1)
        },
        mark = if (used < QUOTAS_WARN) null else ({ MagpieDot(quotasTone(used)) }),
    )
}

/** A moment to come, for the ledger's narrow column: its weekday, or its date from a week on, over its clock; today only the clock. */
@Composable
private fun QuotasMoment(ms: Long, nowMs: Long) {
    val words = TimeWords.current
    val at = localMoment(ms)
    val ahead = at.epochDay - localMoment(nowMs).epochDay
    val day = when {
        ahead <= 0L -> null
        ahead < 7L -> words.weekdaysShort[at.dayOfWeek - 1]
        else -> fill(words.monthDay, words.monthsShort[at.month - 1], at.day)
    }
    val small = Theme[typography][caption].magpieFigures()
    // As tall as the title and the detail beside them, so the two lines stand level with those.
    val first = small.copy(lineHeight = 23.sp)
    val second = small.copy(lineHeight = 20.sp)
    val clock = clockTime(at, uses24HourClock(), words)
    Column(Modifier.padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(day ?: clock, style = first, color = Theme[colors][textTertiary])
        if (day != null) Text(clock, style = second, color = Theme[colors][textMuted])
    }
}
