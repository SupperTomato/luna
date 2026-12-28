package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.ChatsChat
import dev.hermeskotlin.core.magpie.ChatsCostSource
import dev.hermeskotlin.core.magpie.ChatsModelTotal
import dev.hermeskotlin.core.magpie.ChatsReply
import dev.hermeskotlin.core.magpie.ChatsSort
import dev.hermeskotlin.core.magpie.ChatsTokens
import dev.hermeskotlin.core.magpie.chatsModelName
import dev.hermeskotlin.core.magpie.chatsModelTotals
import dev.hermeskotlin.core.magpie.chatsSorted
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.ArrowDownUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.AdminFold
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

// The Chats tab: what each Hermes chat cost through Magpie, the last 24 hours by the hour, the chats themselves, the models
// that answered in them, and each chat's detail in a sheet. The desktop page opens a chat from its row; the Magpie page here
// is given no way to open one, so the detail says what the chat cost and stops there.

private val PERIODS = listOf(1, 7, 30)

/** How many chats the list starts with, so that what stands under it stays in reach, and how many more a tap brings. */
private const val FIRST = 12
private const val PAGE = 40

/** How many chats of one hour, and how many models, are named; the rest are counted. */
private const val HOUR_CHATS = 8
private const val MODELS = 6

private const val HOURS = 24
private const val HOUR_SECONDS = 3_600

/** The token parts' colours (new prompt, cached, written to cache, output), the same wherever tokens are told apart. */
internal val ChatsTokenColors: List<Color>
    @Composable get() = magpieSeries().let { listOf(it[5], it[6], it[0], it[2]) }

/** The token parts' names, in [ChatsTokenColors]' order. */
internal val ChatsTokenNames = listOf(
    Res.string.magpie_chats_tokens_fresh,
    Res.string.magpie_chats_tokens_cached,
    Res.string.magpie_chats_tokens_cache_write,
    Res.string.magpie_chats_tokens_output,
)

internal fun chatsTokenParts(tokens: ChatsTokens): List<Long> = listOf(tokens.fresh, tokens.cached, tokens.cacheWrite, tokens.output)

@Composable
internal fun MagpieChatsTab() {
    var days by rememberSaveable { mutableIntStateOf(30) }
    var sort by rememberSaveable { mutableStateOf(ChatsSort.Cost) }
    val load = trafficKeep(rememberMagpie("chats", mapOf("days" to days.toString()), every = 2.minutes) { it.decodeMagpie<ChatsReply>() })
    ChatsPage(days, { days = it }, load.notes, load.fetchedAt) { wide ->
        MagpieLoaded(load) { reply -> ChatsBody(reply, sort, { sort = it }, wide) }
    }
}

/** The tab drawn from [reply], its period included, for previews and snapshots; [opened] shows a chat's detail. */
@Composable
internal fun MagpieChatsView(
    reply: ChatsReply,
    days: Int = reply.days,
    sort: ChatsSort = ChatsSort.Cost,
    onDays: (Int) -> Unit = {},
    onSort: (ChatsSort) -> Unit = {},
    opened: ChatsChat? = null,
) {
    ChatsPage(days, onDays, emptyList(), null) { wide -> ChatsBody(reply, sort, onSort, wide, opened) }
}

/** The tab's page: its period over the [body], which is told whether it has room for two columns. */
@Composable
private fun ChatsPage(days: Int, onDays: (Int) -> Unit, notes: List<String>, fetchedAt: String?, body: @Composable (wide: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 792.dp
        MagpieTabScroll {
            MagpieChoices(PERIODS, days, onDays, { chatsPeriodLabel(it) })
            MagpieNotes(notes)
            body(wide)
            MagpieUpdated(fetchedAt)
        }
    }
}

@Composable
private fun chatsPeriodLabel(days: Int): String = when (days) {
    1 -> stringResource(Res.string.magpie_chats_period_today)
    7 -> stringResource(Res.string.magpie_chats_period_7)
    else -> stringResource(Res.string.magpie_chats_period_30)
}

@Composable
private fun chatsSpan(days: Int): String =
    if (days == 1) stringResource(Res.string.magpie_chats_span_today) else stringResource(Res.string.magpie_chats_span_days, days)

@Composable
private fun chatsSortLabel(sort: ChatsSort): String = stringResource(
    when (sort) {
        ChatsSort.Cost -> Res.string.magpie_chats_sort_cost
        ChatsSort.Recent -> Res.string.magpie_chats_sort_recent
        ChatsSort.Tokens -> Res.string.magpie_chats_sort_tokens
        ChatsSort.Requests -> Res.string.magpie_chats_sort_requests
    },
)

/** What the chats cost, their last day, the chats themselves and the models that answered; a tapped chat opens as a sheet. */
@Composable
private fun ChatsBody(reply: ChatsReply, sort: ChatsSort, onSort: (ChatsSort) -> Unit, wide: Boolean, opened: ChatsChat? = null) {
    var open by remember(opened) { mutableStateOf(opened) }
    val list = remember(reply.chats, sort) { chatsSorted(reply.chats, sort) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
        if (reply.truncated) MagpieNotice(stringResource(Res.string.magpie_chats_truncated))
        when {
            list.isEmpty() -> {
                MagpieEmpty(
                    if (reply.days == 1) stringResource(Res.string.magpie_chats_empty_today) else stringResource(Res.string.magpie_chats_empty_days, reply.days),
                )
                ChatsMatching(reply)
            }
            wide -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                    ChatsLead(reply)
                    ChatsDay(reply) { open = it }
                    ChatsList(reply, list, sort, onSort) { open = it }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                    ChatsModels(reply.chats)
                    ChatsMatching(reply)
                }
            }
            else -> {
                ChatsLead(reply)
                ChatsDay(reply) { open = it }
                ChatsList(reply, list, sort, onSort) { open = it }
                ChatsModels(reply.chats)
                ChatsMatching(reply)
            }
        }
    }
    val chat = open
    BottomSheet(visible = chat != null, onDismiss = { open = null }) {
        if (chat != null) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(bottom = 16.dp)) { MagpieChatsDetail(chat, reply) }
        }
    }
}

// ── what they cost ──────────────────────────────────────────────────────────────────────────

/**
 * What the chats Magpie carried cost, as the tab's one large figure, and what they took. Hermes's own estimates for the
 * others stay out of it and are told under it; where there is nothing else, they are the figure.
 */
@Composable
private fun ChatsLead(reply: ChatsReply) {
    val totals = reply.totals
    val estimate = totals.matched == 0 && totals.estimated > 0
    val count = if (estimate) totals.estimated else totals.matched
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        LunaHermesStat(
            if (estimate) "≈" + magpieUsd(totals.estimatedCost) else magpieUsd(totals.cost),
            pluralStringResource(if (estimate) Res.plurals.moon_magpiea_chats_estimate else Res.plurals.moon_magpiea_chats_cost, count, magpieCount(count)),
            big = true,
        )
        MagpieQuiet(
            listOfNotNull(
                chatsSpan(reply.days),
                if (totals.requests > 0) chatsRequests(totals.requests) else null,
                if (totals.tokens > 0) stringResource(Res.string.magpie_traffic_n_tokens, magpieCount(totals.tokens)) else null,
                when {
                    totals.errors > 0 -> stringResource(Res.string.magpie_chats_stat_failed, magpieCount(totals.errors))
                    totals.requests > 0 -> stringResource(Res.string.magpie_chats_stat_none_failed)
                    else -> null
                },
            ).joinToString(", "),
        )
        if (!estimate && totals.estimated > 0) {
            MagpieQuiet(pluralStringResource(Res.plurals.moon_magpiea_chats_estimated_more, totals.estimated, magpieCount(totals.estimated), magpieUsd(totals.estimatedCost)))
        }
    }
}

/** A count as a plural's quantity. */
internal fun chatsQuantity(n: Long): Int = n.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

@Composable
internal fun chatsRequests(n: Long): String = pluralStringResource(Res.plurals.magpie_chats_n_requests, chatsQuantity(n), magpieCount(n))

// ── the last day ────────────────────────────────────────────────────────────────────────────

/** One of the last 24 hours: its [requests], how many of them failed ([errors]), and the [chats] they came from with how many each, the most first. */
internal class ChatsHour(val requests: Long, val errors: Long, val chats: List<Pair<ChatsChat, Long>>)

/** The last 24 hours of [chats], the oldest first, from the slots of [slotSeconds] their activity is counted in. */
internal fun chatsHours(chats: List<ChatsChat>, slotSeconds: Int): List<ChatsHour> {
    val slot = slotSeconds.coerceAtLeast(60)
    val slots = chats.flatMap { chat -> chat.slots.map { chat to it } }.groupBy { (_, at) -> (at.slot * slot).floorDiv(HOUR_SECONDS) }
    return List(HOURS) { hour ->
        val here = slots[hour].orEmpty()
        ChatsHour(
            requests = here.sumOf { (_, at) -> at.requests },
            errors = here.sumOf { (_, at) -> at.errors },
            chats = here.groupBy({ it.first }, { it.second.requests }).map { (chat, counts) -> chat to counts.sum() }
                .filter { (_, n) -> n > 0 }
                .sortedByDescending { (_, n) -> n },
        )
    }
}

/** How many of [chats] were active since [startMs] without a request of Magpie's that carries them. */
internal fun chatsUntagged(chats: List<ChatsChat>, startMs: Long): Int =
    chats.count { chat -> chat.slots.isEmpty() && (magpieInstant(chat.lastAt)?.toEpochMilliseconds() ?: Long.MIN_VALUE) >= startMs }

/** The requests of all chats by the hour; a tapped hour names the chats they came from. */
@Composable
private fun ChatsDay(reply: ChatsReply, onOpen: (ChatsChat) -> Unit) {
    val hours = remember(reply) { chatsHours(reply.chats, reply.activitySlotSeconds) }
    val untagged = remember(reply) {
        val start = magpieInstant(reply.dayStart)?.toEpochMilliseconds() ?: (Clock.System.now().toEpochMilliseconds() - HOURS * HOUR_SECONDS * 1000L)
        chatsUntagged(reply.chats, start)
    }
    var picked by remember(reply) { mutableStateOf<Int?>(null) }
    val requests = hours.sumOf { it.requests }
    val active = remember(hours) { hours.flatMap { it.chats }.distinctBy { (chat, _) -> chat.id }.size }
    MagpieCard(
        title = stringResource(Res.string.magpie_chats_day_title),
        subtitle = if (requests > 0) {
            pluralStringResource(Res.plurals.magpie_chats_n_chats, active, magpieCount(active)) + ", " + chatsRequests(requests)
        } else {
            null
        },
    ) {
        if (requests <= 0 && untagged == 0) MagpieEmpty(stringResource(Res.string.magpie_chats_day_empty))
        if (requests > 0) {
            ChatsHoursChart(hours, picked) { picked = it }
            val hour = picked?.let { hours[it] }
            if (hour == null) MagpieQuiet(stringResource(Res.string.moon_magpiea_chats_tap_hour)) else ChatsOfTheHour(hour, onOpen)
        }
        if (untagged > 0) MagpieQuiet(pluralStringResource(Res.plurals.moon_magpiea_chats_untagged, untagged, untagged))
    }
}

/** The chats the requests of one hour came from. */
@Composable
private fun ChatsOfTheHour(hour: ChatsHour, onOpen: (ChatsChat) -> Unit) {
    val quieter = hour.chats.size - HOUR_CHATS
    Column {
        hour.chats.take(HOUR_CHATS).forEach { (chat, n) -> MagpieRow(chatsTitle(chat), value = chatsRequests(n), onClick = { onOpen(chat) }) }
        if (quieter > 0) MagpieQuiet(pluralStringResource(Res.plurals.magpie_chats_n_quieter, quieter, quieter))
    }
}

/** Requests hour by hour as slim bars, what failed of them in the danger's colour. */
@Composable
private fun ChatsHoursChart(hours: List<ChatsHour>, picked: Int? = null, onPick: ((Int?) -> Unit)? = null) {
    val ago = hours.indices.map { stringResource(Res.string.magpie_hours_ago, HOURS - it) }
    val errors = hours.sumOf { it.errors }
    MagpieChart(
        values = hours.map { it.requests.toDouble() },
        name = { magpieCount(hours[it].requests) + ", " + ago[it] },
        ends = listOf(ago.first(), stringResource(Res.string.magpie_chats_day_now)),
        description = stringResource(Res.string.moon_magpiea_chats_by_hour),
        height = 96.dp,
        selected = picked,
        onSelect = onPick,
        parts = if (errors > 0) hours.map { listOf((it.requests - it.errors).coerceAtLeast(0).toDouble(), it.errors.toDouble()) } else null,
        partColors = listOf(Theme[colors][accent], Theme[colors][danger]),
    )
    if (errors > 0) MagpieLegend(Theme[colors][danger], stringResource(Res.string.magpie_chats_stat_failed, magpieCount(errors)))
}

// ── the chats ───────────────────────────────────────────────────────────────────────────────

/** The chats in the picked order, a few at first. */
@Composable
private fun ChatsList(reply: ChatsReply, list: List<ChatsChat>, sort: ChatsSort, onSort: (ChatsSort) -> Unit, onOpen: (ChatsChat) -> Unit) {
    // Kept while the same list is read again, so it doesn't close under the reader.
    var shown by remember(reply.days, sort) { mutableIntStateOf(FIRST) }
    MagpieCard(
        title = stringResource(Res.string.magpie_chats_list_title),
        trailing = { MagpiePick(ChatsSort.entries, sort, onSort, { chatsSortLabel(it) }, Glyphs.ArrowDownUp) },
    ) {
        Column {
            list.take(shown).forEach { chat -> ChatsRow(chat, sort, reply.totals.cost) { onOpen(chat) } }
        }
        if (list.size > shown) {
            Column {
                MagpieQuiet(stringResource(Res.string.magpie_chats_showing, magpieCount(shown), magpieCount(list.size)))
                MagpieLink(stringResource(Res.string.magpie_chats_show_more, minOf(PAGE, list.size - shown)), { shown += PAGE })
            }
        }
    }
}

/** A chat: its moon and its name, when, where and with what it last ran, and at the end what the list is ordered by. */
@Composable
private fun ChatsRow(chat: ChatsChat, sort: ChatsSort, totalCost: Double, onClick: () -> Unit) {
    val cost = chat.cost?.let { chatsAmount(it, chat.estimate) } ?: stringResource(Res.string.magpie_chats_no_price)
    val requests = if (chat.matched) chatsRequests(chat.requests) else pluralStringResource(Res.plurals.magpie_chats_n_calls, chatsQuantity(chat.requests), magpieCount(chat.requests))
    val share = chatsShare(chat, totalCost)
    MagpieRow(
        chatsTitle(chat),
        detail = chatsFacts(chat),
        value = when (sort) {
            ChatsSort.Cost, ChatsSort.Recent -> cost
            ChatsSort.Tokens -> stringResource(Res.string.magpie_traffic_n_tokens, magpieCount(chat.tokens.total))
            ChatsSort.Requests -> requests
        },
        valueDetail = when (sort) {
            ChatsSort.Cost, ChatsSort.Recent -> listOfNotNull(share, requests).joinToString(", ")
            ChatsSort.Tokens, ChatsSort.Requests -> cost
        },
        onClick = onClick,
        leading = { World(chat.id, size = 42.dp) },
    )
}

@Composable
internal fun chatsTitle(chat: ChatsChat): String = chat.title.ifBlank { stringResource(Res.string.magpie_chats_untitled) }

/** Dollars, marked as a rough figure when nobody billed them. */
internal fun chatsAmount(cost: Double, estimate: Boolean): String = (if (estimate) "≈" else "") + magpieUsd(cost)

/** How much of everything the chats cost was this one's, null for one Magpie didn't bill. */
private fun chatsShare(chat: ChatsChat, totalCost: Double): String? =
    chat.cost?.takeIf { chat.matched && totalCost > 0 }?.let { magpiePercent(it / totalCost) }

@Composable
internal fun chatsSourceLabel(source: String): String = when (source.lowercase()) {
    "local", "gui" -> stringResource(Res.string.magpie_chats_source_desktop)
    "cli", "tui" -> stringResource(Res.string.magpie_chats_source_terminal)
    "oneshot" -> stringResource(Res.string.magpie_chats_source_oneshot)
    "cron" -> stringResource(Res.string.magpie_chats_source_scheduled)
    "subagent" -> stringResource(Res.string.magpie_chats_source_subagent)
    "tool" -> stringResource(Res.string.magpie_chats_source_tool)
    "api" -> "API"
    "" -> stringResource(Res.string.magpie_chats_source_chat)
    else -> source.replaceFirstChar { it.uppercase() }
}

@Composable
private fun chatsSubagents(chat: ChatsChat): String? =
    chat.subagents.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.magpie_chats_n_subagents, it, it) }

/** When the chat was last active, where it ran, its subagents and models, and whether something failed or only Hermes counted. */
@Composable
private fun chatsFacts(chat: ChatsChat): String {
    val models = chat.models.filter { it.name.isNotBlank() }
    val failed = chat.errors ?: 0
    return listOfNotNull(
        magpieAgo(chat.lastAt),
        chatsSourceLabel(chat.source),
        chatsSubagents(chat),
        models.firstOrNull()?.let { first ->
            val name = chatsModelName(first.name)
            val more = models.size - 1
            if (more > 0) pluralStringResource(Res.plurals.moon_magpiea_chats_models, more, name, more) else name
        },
        if (failed > 0) stringResource(Res.string.magpie_chats_stat_failed, magpieCount(failed)) else null,
        if (chat.matched) null else stringResource(Res.string.moon_magpiea_chats_counted),
    ).joinToString(", ")
}

// ── the models ──────────────────────────────────────────────────────────────────────────────

/** What the chats' cost went to, model by model, or their requests where nothing was priced. */
@Composable
private fun ChatsModels(chats: List<ChatsChat>) {
    val rows = remember(chats) { chatsModelTotals(chats).filter { it.requests > 0 || it.cost > 0 } }
    val priced = rows.any { it.cost > 0 }
    val of = { m: ChatsModelTotal -> if (priced) m.cost else m.requests.toDouble() }
    val total = rows.sumOf(of)
    val rest = rows.drop(MODELS)
    MagpieCard(
        title = stringResource(if (priced) Res.string.magpie_chats_mix_cost else Res.string.magpie_chats_mix_requests),
        subtitle = stringResource(Res.string.magpie_chats_mix_hint),
    ) {
        if (total <= 0) {
            MagpieEmpty(stringResource(Res.string.magpie_chats_mix_empty))
        } else {
            Column {
                rows.take(MODELS).forEach { model ->
                    val share = of(model) / total
                    MagpieShareRow(
                        chatsModelName(model.name),
                        if (priced) magpieUsd(model.cost) else magpieCount(model.requests),
                        share,
                        detail = listOf(
                            magpiePercent(share),
                            chatsRequests(model.requests),
                            pluralStringResource(Res.plurals.magpie_chats_n_chats, model.chats, magpieCount(model.chats)),
                        ).joinToString(", "),
                    )
                }
                if (rest.isNotEmpty()) {
                    val share = rest.sumOf(of) / total
                    MagpieShareRow(
                        pluralStringResource(Res.plurals.magpie_chats_n_more_models, rest.size, rest.size),
                        if (priced) magpieUsd(rest.sumOf { it.cost }) else magpieCount(rest.sumOf { it.requests }),
                        share,
                        detail = magpiePercent(share),
                        color = trafficOtherColor(),
                    )
                }
            }
        }
    }
}

/** What no chat accounts for, and behind a line of its own how requests are matched to their chats. */
@Composable
private fun ChatsMatching(reply: ChatsReply) {
    val outside = reply.unmatched
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (outside.requests > 0) {
            MagpieQuiet(
                stringResource(
                    Res.string.magpie_chats_outside_explained,
                    chatsRequests(outside.requests),
                    magpieUsd(outside.cost),
                    magpieCount(outside.noSession),
                    magpieCount(outside.otherSession),
                ),
            )
        }
        AdminFold(stringResource(Res.string.magpie_chats_how_title), Modifier.magpieReach()) {
            Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MagpieQuiet(stringResource(Res.string.magpie_chats_how_text))
                if (reply.filter.isNotBlank()) MagpieQuiet(reply.filter)
            }
        }
    }
}

// ── one chat ────────────────────────────────────────────────────────────────────────────────

/** What [kind] of cost this is, in words. */
internal fun chatsCostSourceText(kind: ChatsCostSource): StringResource = when (kind) {
    ChatsCostSource.Magpie -> Res.string.magpie_chats_source_magpie
    ChatsCostSource.Hermes -> Res.string.magpie_chats_source_hermes
    ChatsCostSource.Price -> Res.string.magpie_chats_source_price
    ChatsCostSource.None -> Res.string.magpie_chats_source_none
}

/** One chat in full, as a sheet reads: what it cost and how that was worked out, what it took, its models and its last day. */
@Composable
internal fun MagpieChatsDetail(chat: ChatsChat, reply: ChatsReply) {
    val failed = chat.errors
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(
            chatsTitle(chat),
            listOfNotNull(
                chatsSourceLabel(chat.source),
                stringResource(Res.string.magpie_chats_detail_started, magpieAgo(chat.startedAt)),
                stringResource(Res.string.magpie_chats_detail_last, magpieAgo(chat.lastAt)),
                chatsSubagents(chat),
            ).joinToString(", "),
            leading = { World(chat.id, size = 44.dp) },
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
            LunaHermesStat(
                chat.cost?.let { chatsAmount(it, chat.estimate) } ?: stringResource(Res.string.magpie_chats_sheet_unpriced),
                stringResource(chatsCostSourceText(chat.kind)),
                big = true,
                captionLines = 4,
            )
            MagpieStatGrid(
                listOf(
                    MagpieStat(magpieCount(chat.requests), stringResource(Res.string.magpie_chats_stat_requests)),
                    MagpieStat(
                        magpieCount(failed),
                        stringResource(Res.string.magpie_chats_detail_failed),
                        tone = if (failed != null && failed > 0) MagpieTone.Bad else MagpieTone.Neutral,
                    ),
                    MagpieStat(magpieCount(chat.tokens.total), stringResource(Res.string.magpie_chats_stat_tokens)),
                    MagpieStat(chatsShare(chat, reply.totals.cost) ?: "—", stringResource(Res.string.magpie_chats_detail_share)),
                ),
                Modifier.padding(top = 6.dp),
                minTileWidth = 120.dp,
                flat = true,
            )
            if (chat.tokens.total > 0) {
                MagpieCard(title = stringResource(Res.string.magpie_chats_stat_tokens)) { ChatsTokensLine(chat.tokens) }
            }
            if (chat.models.any { it.name.isNotBlank() }) {
                MagpieCard(title = stringResource(Res.string.magpie_chats_detail_models)) { ChatsAnswered(chat) }
            }
            ChatsLastDay(chat, reply.activitySlotSeconds)
        }
    }
}

/** A chat's tokens as one line in their four colours, over what each colour is: two things under each other in a part of a page. */
@Composable
internal fun ChatsTokensLine(tokens: ChatsTokens) {
    val parts = chatsTokenParts(tokens)
    MagpieShareBar(parts.map { it.toDouble() }, ChatsTokenColors)
    MagpieChatsTokenLegend(parts)
}

/** The token parts two to a row, or one where a narrow phone or large text needs it: the line's colour, a name, a count. */
@Composable
internal fun MagpieChatsTokenLegend(parts: List<Long>) {
    TrafficGrid(ChatsTokenNames.indices.toList(), minWidth = 132.dp, maxPerRow = 2, spacing = 24.dp, rowSpacing = 6.dp) { i, modifier ->
        Row(
            modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TrafficSwatch(ChatsTokenColors[i])
            Text(
                stringResource(ChatsTokenNames[i]),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(magpieCount(parts.getOrElse(i) { 0L }), style = Theme[typography][bodySmall].magpieFigures(), color = Theme[colors][text], maxLines = 1)
        }
    }
}

/** The models that answered in a chat, each with its cost and how much of the requests it took. */
@Composable
internal fun ChatsAnswered(chat: ChatsChat) {
    Column {
        chat.models.filter { it.name.isNotBlank() }.forEach { model ->
            val share = if (chat.requests > 0 && model.requests > 0) model.requests.toDouble() / chat.requests else null
            MagpieShareRow(
                chatsModelName(model.name),
                magpieUsd(model.cost),
                share,
                detail = share?.let { magpiePercent(it) + ", " + chatsRequests(model.requests) },
            )
        }
    }
}

/** One chat's own last 24 hours. */
@Composable
private fun ChatsLastDay(chat: ChatsChat, slotSeconds: Int) {
    val hours = remember(chat, slotSeconds) { chatsHours(listOf(chat), slotSeconds) }
    val requests = hours.sumOf { it.requests }
    MagpieCard(
        title = stringResource(Res.string.magpie_chats_day_title),
        subtitle = if (requests > 0) stringResource(Res.string.magpie_chats_detail_activity, chatsRequests(requests)) else null,
    ) {
        if (requests > 0) ChatsHoursChart(hours) else MagpieEmpty(stringResource(Res.string.magpie_chats_detail_no_activity))
    }
}
