package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.MagpieApi
import dev.hermeskotlin.core.magpie.RequestsExportReply
import dev.hermeskotlin.core.magpie.RequestsFacet
import dev.hermeskotlin.core.magpie.RequestsFilter
import dev.hermeskotlin.core.magpie.RequestsMasked
import dev.hermeskotlin.core.magpie.RequestsReply
import dev.hermeskotlin.core.magpie.RequestsRow
import dev.hermeskotlin.core.magpie.RequestsSort
import dev.hermeskotlin.core.magpie.RequestsStatus
import dev.hermeskotlin.core.magpie.RequestsTotals
import dev.hermeskotlin.core.magpie.RequestsTrace
import dev.hermeskotlin.core.magpie.RequestsTraceReply
import dev.hermeskotlin.core.magpie.RequestsTry
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.magpieErrors
import dev.hermeskotlin.core.magpie.requestsCsv
import dev.hermeskotlin.core.magpie.requestsHistogram
import dev.hermeskotlin.core.magpie.requestsQuantile
import dev.hermeskotlin.core.magpie.requestsSorted
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LedgerRow
import dev.hermeskotlin.designsystem.components.MenuAction
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.icons.ArrowDownUp
import dev.hermeskotlin.designsystem.icons.Calendar
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.ChevronsLeft
import dev.hermeskotlin.designsystem.icons.CircleCheck
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.Cpu
import dev.hermeskotlin.designsystem.icons.Download
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListFilter
import dev.hermeskotlin.designsystem.icons.ListOrdered
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.Server
import dev.hermeskotlin.designsystem.icons.Timer
import dev.hermeskotlin.designsystem.icons.Wallet
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.admin.AdminCodeLine
import dev.hermeskotlin.ui.admin.AdminCopyKey
import dev.hermeskotlin.ui.admin.AdminWell
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.chat.rememberMediaActions
import dev.hermeskotlin.ui.components.dayHeading
import dev.hermeskotlin.ui.components.fullMessageTime
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaValueRow
import dev.hermeskotlin.ui.settings.lunaMirrored
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The Requests tab: Magpie's request log for Hermes, a page at a time, as a ledger parted by days. One searches it, or
// picks by period, outcome, model, provider, duration and cost, and what was picked is said in words under how many
// match. Each request opens in full, with the route Magpie took. Export: this page as CSV to the clipboard, or the whole
// log of 7 / 30 / 90 days as a CSV file to share (a phone) or save (the desktop). The desktop page's saved presets and
// column picker are left out: a request is one line here, and the app has no per-tab preferences to keep presets in.

private val PERIODS = listOf(1, 7, 30)
private val PAGE_SIZES = listOf(25, 50, 100)
private val MIN_MS = listOf(0L, 2_000L, 5_000L, 10_000L, 30_000L)
private val MIN_COST = listOf(0.0, 0.01, 0.1, 1.0)
private val EXPORT_DAYS = listOf(7, 30, 90)

/** A built-in filter set the desktop page offers too. */
private class RequestsPreset(val label: StringResource, val filter: RequestsFilter)

private val PRESETS = listOf(
    RequestsPreset(Res.string.magpie_requests_preset_failed_today, RequestsFilter(status = RequestsStatus.Failed, days = 1)),
    RequestsPreset(Res.string.magpie_requests_preset_retried_week, RequestsFilter(status = RequestsStatus.Retried, days = 7)),
    RequestsPreset(Res.string.magpie_requests_preset_slow, RequestsFilter(minMs = 30_000)),
    RequestsPreset(Res.string.magpie_requests_preset_costly, RequestsFilter(minCost = 0.1)),
)

/** The search field and the filters are as wide as they need to be, however wide the page is. */
private val FIELD_WIDTH = 560.dp

@OptIn(FlowPreview::class)
@Composable
internal fun MagpieRequestsTab() {
    var filter by remember { mutableStateOf(RequestsFilter()) }
    var page by remember { mutableIntStateOf(0) }
    var limit by remember { mutableIntStateOf(50) }
    var sort by remember { mutableStateOf(RequestsSort.Newest) }
    var open by remember { mutableStateOf<RequestsRow?>(null) }
    val search = rememberTextFieldState()
    LaunchedEffect(search) {
        snapshotFlow { search.text.toString().trim() }.distinctUntilChanged().debounce(400).collect { q ->
            if (q != filter.q) {
                filter = filter.copy(q = q)
                page = 0
            }
        }
    }
    val load = rememberMagpie("usage-requests", filter.query(page, limit)) { it.decodeMagpie<RequestsReply>() }
    var last by remember { mutableStateOf<RequestsReply?>(null) }
    LaunchedEffect(load.value) { load.value?.let { last = it } }
    val export = rememberRequestsExport()
    val shown = load.value ?: last
    MagpieTabScroll {
        if (shown == null) {
            RequestsSearch(search)
            MagpieLoaded(load) {}
        } else {
            // The last page stays up under what went wrong, with a way to ask again beside it.
            if (load.error != null) {
                MagpieNotice(load.error, MagpieTone.Bad) { MagpieLink(stringResource(Res.string.magpie_retry), load.retry) }
            }
            MagpieNotes(load.notes)
            MagpieRequestsView(
                reply = shown,
                search = search,
                filter = filter,
                onFilter = { next ->
                    if (next.q != filter.q) search.clearText()
                    filter = next
                    page = 0
                },
                page = page,
                onPage = { page = it },
                limit = limit,
                onLimit = {
                    limit = it
                    page = 0
                },
                sort = sort,
                onSort = { sort = it },
                loading = load.loading || (load.value == null && load.error == null),
                onOpen = { open = it },
                exporting = export.busy,
                message = export.message,
                onExportPage = { rows -> export.copyPage(rows) },
                onExportAll = { days -> export.all(days) },
            )
            MagpieUpdated(load.fetchedAt)
        }
    }
    val row = open
    BottomSheet(visible = row != null, onDismiss = { open = null }) {
        if (row != null) {
            val trace = rememberRequestsTrace(row)
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(bottom = 16.dp)) {
                MagpieRequestsDetail(row, trace, shown?.dashboardUrl.orEmpty())
            }
        }
    }
}

/** Exports: busy with how many days (0 when not), and what came of the last one. */
private class RequestsExport(
    val busy: Int,
    val message: Pair<String, MagpieTone>?,
    val copyPage: (List<RequestsRow>) -> Unit,
    val all: (Int) -> Unit,
)

@Composable
private fun rememberRequestsExport(): RequestsExport {
    val magpie = LocalMagpie.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val actions = rememberMediaActions()
    var busy by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<Pair<String, MagpieTone>?>(null) }
    return RequestsExport(
        busy = busy,
        message = message,
        copyPage = { rows ->
            scope.launch {
                clipboard.setClipEntry(plainTextClipEntry(requestsCsv(rows)))
                message = getPluralString(Res.plurals.magpie_requests_n_copied, rows.size, rows.size) to MagpieTone.Good
            }
        },
        all = all@{ days ->
            if (busy != 0 || magpie == null) return@all
            busy = days
            message = null
            scope.launch {
                try {
                    val result = magpie.read("usage-export", mapOf("days" to days.toString()))
                    val reply = (result as? ApiResult.Success)?.value
                    val export = reply?.let { runCatching { it.decodeMagpie<RequestsExportReply>() }.getOrNull() }
                    if (export == null || export.csv.isBlank()) {
                        val why = reply?.magpieErrors?.joinToString("\n")?.takeIf { it.isNotBlank() }
                            ?: result.errorMessage
                            ?: getString(Res.string.magpie_requests_export_empty)
                        message = getString(Res.string.magpie_requests_export_failed, why) to MagpieTone.Bad
                        return@launch
                    }
                    val name = "magpie-requests-${days}d.csv"
                    val bytes = export.csv.encodeToByteArray()
                    val problem = if (isDesktop) {
                        actions.saveOutcome(bytes, name)?.takeIf { !it.saved }?.text
                    } else {
                        actions.shareFailure(bytes, name)
                    }
                    message = when {
                        problem != null -> problem to MagpieTone.Bad
                        export.truncated -> getString(Res.string.magpie_requests_export_done_cut, magpieCount(export.rows), magpieCount(export.total), days) to MagpieTone.Good
                        else -> getString(Res.string.magpie_requests_export_done, magpieCount(export.rows), days) to MagpieTone.Good
                    }
                } finally {
                    busy = 0
                }
            }
        },
    )
}

/** One request's trace, read when its detail opens; null without a route id to look it up by. */
@Composable
private fun rememberRequestsTrace(row: RequestsRow): MagpieLoad<RequestsTraceReply>? {
    if (row.route.isBlank()) return null
    val magpie = LocalMagpie.current
    val failed = stringResource(Res.string.magpie_load_failed)
    var attempt by remember(row) { mutableIntStateOf(0) }
    val state by produceState(MagpieLoad<RequestsTraceReply>(loading = true), row, attempt) {
        value = MagpieLoad(loading = true)
        val api = magpie
        if (api == null) {
            value = MagpieLoad(error = failed)
            return@produceState
        }
        value = when (val result = api.read("usage-trace", mapOf("route" to row.route, "t" to row.t))) {
            is ApiResult.Success -> runCatching { result.value.decodeMagpie<RequestsTraceReply>() }.fold(
                { MagpieLoad(value = it, notes = result.value.magpieErrors) },
                { MagpieLoad(error = it.message ?: failed) },
            )
            else -> MagpieLoad(error = result.errorMessage ?: failed)
        }
    }
    return state.copy(retry = { attempt++ })
}

/**
 * The tab drawn from [reply]: the search, how many match and what they were picked by, the page of requests as a ledger
 * and its pager; how they went and how long they took stand under them, or beside them on a wide page.
 */
@Composable
internal fun MagpieRequestsView(
    reply: RequestsReply,
    search: TextFieldState = rememberTextFieldState(),
    filter: RequestsFilter = RequestsFilter(),
    onFilter: (RequestsFilter) -> Unit = {},
    page: Int = 0,
    onPage: (Int) -> Unit = {},
    limit: Int = 50,
    onLimit: (Int) -> Unit = {},
    sort: RequestsSort = RequestsSort.Newest,
    onSort: (RequestsSort) -> Unit = {},
    loading: Boolean = false,
    onOpen: (RequestsRow) -> Unit = {},
    exporting: Int = 0,
    message: Pair<String, MagpieTone>? = null,
    onExportPage: (List<RequestsRow>) -> Unit = {},
    onExportAll: (Int) -> Unit = {},
) {
    val passing = remember(reply.rows, filter) { reply.rows.filter(filter::passes) }
    val sorted = remember(passing, sort) { requestsSorted(passing, sort) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val list: @Composable ColumnScope.() -> Unit = {
        RequestsCount(reply, filter, passing.size, loading, onClear = { onFilter(RequestsFilter()) }) {
            ExportPick(sorted, exporting, onExportPage, onExportAll)
        }
        message?.let { (words, tone) -> MagpieNotice(words, tone) }
        RequestsLedger(sorted, sort, onSort, loading, filter, onOpen)
        RequestsPager(reply, page, onPage, limit, onLimit)
    }
    val figures: @Composable ColumnScope.() -> Unit = {
        RequestsWent(reply.totals)
        RequestsTook(passing)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 744.dp
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
            // The words that are looked for stand in the field itself; the key beside them is for the rest.
            RequestsSearch(search, picked = !filter.copy(q = "").isDefault, open = picking, onFilters = { picking = !picking })
            if (picking) RequestsFilters(reply, filter, onFilter)
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                    Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(MagpieGap), content = list)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap), content = figures)
                }
            } else {
                list()
                figures()
            }
        }
    }
}

// ── picking ─────────────────────────────────────────────────────────────────────────────────

/**
 * What to look for, and at the field's end the key that opens everything else to pick by ([onFilters]; none while nothing
 * has been read yet), in the page's light while something is [picked].
 */
@Composable
private fun RequestsSearch(search: TextFieldState, picked: Boolean = false, open: Boolean = false, onFilters: (() -> Unit)? = null) {
    val state = stringResource(if (open) Res.string.app_expanded else Res.string.app_collapsed)
    TextField(
        search,
        // A field starts where panes do, and holds its words further in.
        modifier = Modifier.widthIn(max = FIELD_WIDTH).magpieReach().fillMaxWidth(),
        placeholder = stringResource(Res.string.magpie_requests_search),
        leadingIcon = Glyphs.Search,
        clearable = true,
        trailing = if (onFilters == null) null else ({
            IconButton(
                Glyphs.ListFilter,
                contentDescription = stringResource(Res.string.sessions_folder_filter),
                onClick = onFilters,
                modifier = Modifier.semantics { stateDescription = state },
                tint = Theme[colors][if (picked || open) accentText else textSecondary],
            )
        }),
    )
}

/** Everything requests can be picked by, on one pane, and the sets of filters one asks for most as chips under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestsFilters(reply: RequestsReply, filter: RequestsFilter, onFilter: (RequestsFilter) -> Unit) {
    Column(Modifier.widthIn(max = FIELD_WIDTH), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
        LunaGroup(null, Modifier.magpieReach()) {
            FilterRow(
                stringResource(Res.string.moon_magpiea_requests_period),
                PERIODS,
                filter.days,
                { onFilter(filter.copy(days = it)) },
                { requestsPeriodLabel(it) },
                Glyphs.Calendar,
            )
            Divider()
            FilterRow(
                stringResource(Res.string.moon_magpiea_requests_outcome),
                RequestsStatus.entries,
                filter.status,
                { onFilter(filter.copy(status = it)) },
                { requestsStatusLabel(it) },
                Glyphs.CircleCheck,
            )
            Divider()
            FacetRow(
                stringResource(Res.string.magpie_overview_model),
                reply.facets.models,
                filter.model,
                { onFilter(filter.copy(model = it)) },
                stringResource(Res.string.magpie_requests_all_models),
                Glyphs.Cpu,
            )
            Divider()
            FacetRow(
                stringResource(Res.string.magpie_catalogue_row_provider),
                reply.facets.providers,
                filter.provider,
                { onFilter(filter.copy(provider = it)) },
                stringResource(Res.string.magpie_requests_all_providers),
                Glyphs.Server,
            )
            Divider()
            FilterRow(
                stringResource(Res.string.magpie_requests_stat_duration),
                MIN_MS,
                filter.minMs,
                { onFilter(filter.copy(minMs = it)) },
                { requestsMinMsLabel(it) },
                Glyphs.Timer,
            )
            Divider()
            FilterRow(
                stringResource(Res.string.magpie_requests_kv_cost),
                MIN_COST,
                filter.minCost,
                { onFilter(filter.copy(minCost = it)) },
                { requestsMinCostLabel(it) },
                Glyphs.Wallet,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(magpieChipRows)) {
            PRESETS.forEach { preset ->
                val on = filter == preset.filter
                Chip(stringResource(preset.label), selected = on, onClick = { onFilter(if (on) RequestsFilter() else preset.filter) })
            }
        }
    }
}

/** One thing requests can be picked by: what it is, what it is set to, and a menu of what else it could be. */
@Composable
private fun <T> FilterRow(
    name: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    icon: ImageVector,
    count: (T) -> Int? = { null },
) {
    MagpiePicker(options, selected, onSelect, label, icon, count = count) { words, open -> LunaValueRow(name, null, words, onClick = open) }
}

/** The same for a model or a provider: [all] of them, or one, each with how many requests it has. */
@Composable
private fun FacetRow(name: String, facets: List<RequestsFacet>, selected: String, onSelect: (String) -> Unit, all: String, icon: ImageVector) {
    val calls = remember(facets) { facets.filter { it.id.isNotBlank() }.associate { it.id to it.calls.coerceAtMost(Int.MAX_VALUE.toLong()).toInt() } }
    FilterRow(name, listOf("") + calls.keys, selected, onSelect, { if (it.isBlank()) all else facets.named(it) }, icon, count = { calls[it] })
}

/** What the facet with this [id] is called, or the id where the reply doesn't name it. */
private fun List<RequestsFacet>.named(id: String): String = firstOrNull { it.id == id }?.name?.ifBlank { null } ?: id

@Composable
private fun requestsPeriodLabel(days: Int): String = when (days) {
    1 -> stringResource(Res.string.magpie_chats_period_today)
    7 -> stringResource(Res.string.magpie_chats_period_7)
    else -> stringResource(Res.string.magpie_chats_period_30)
}

@Composable
private fun requestsStatusLabel(status: RequestsStatus): String = stringResource(
    when (status) {
        RequestsStatus.All -> Res.string.magpie_requests_status_all
        RequestsStatus.Ok -> Res.string.magpie_requests_status_ok
        RequestsStatus.Failed -> Res.string.magpie_requests_status_failed
        RequestsStatus.Retried -> Res.string.magpie_requests_status_retried
    },
)

@Composable
private fun requestsMinMsLabel(ms: Long): String =
    if (ms <= 0) stringResource(Res.string.magpie_requests_any_duration) else stringResource(Res.string.magpie_requests_over, "${ms / 1000} s")

@Composable
private fun requestsMinCostLabel(cost: Double): String =
    if (cost <= 0) stringResource(Res.string.magpie_requests_any_cost) else stringResource(Res.string.magpie_requests_over, magpieUsd(cost))

@Composable
private fun requestsSortLabel(sort: RequestsSort): String = stringResource(
    when (sort) {
        RequestsSort.Newest -> Res.string.magpie_requests_sort_newest
        RequestsSort.Oldest -> Res.string.magpie_requests_sort_oldest
        RequestsSort.Cost -> Res.string.magpie_requests_sort_cost
        RequestsSort.Duration -> Res.string.magpie_requests_sort_duration
        RequestsSort.FirstToken -> Res.string.magpie_requests_sort_ttft
        RequestsSort.Prompt -> Res.string.magpie_requests_sort_prompt
        RequestsSort.Output -> Res.string.magpie_requests_sort_output
    },
)

// ── how many ────────────────────────────────────────────────────────────────────────────────

/** What the page's figure counts, in words: the period, then everything the gateway was asked to pick by. */
@Composable
private fun requestsCounted(reply: RequestsReply, filter: RequestsFilter): String = listOfNotNull(
    if (filter.days == 1) stringResource(Res.string.moon_magpiea_requests_today) else stringResource(Res.string.moon_magpiea_requests_days, filter.days),
    when (filter.status) {
        RequestsStatus.Failed -> stringResource(Res.string.moon_magpiea_requests_failed)
        RequestsStatus.Retried -> stringResource(Res.string.moon_magpiea_requests_retried)
        // Every request, or picked on the page: the figure doesn't know of it.
        RequestsStatus.All, RequestsStatus.Ok -> null
    },
    if (filter.model.isNotBlank()) reply.facets.models.named(filter.model) else null,
    if (filter.provider.isNotBlank()) stringResource(Res.string.moon_magpiea_requests_by, reply.facets.providers.named(filter.provider)) else null,
    if (filter.q.isNotBlank()) stringResource(Res.string.moon_magpiea_requests_with, filter.q) else null,
).joinToString(", ")

/** How many of the requests on the page are shown, and by what the page itself picked them. */
@Composable
private fun requestsOnPage(filter: RequestsFilter, passing: Int, rows: Int): String {
    if (!filter.pageSide) return stringResource(Res.string.magpie_requests_stat_matching_page, magpieCount(rows))
    val picked = listOfNotNull(
        if (filter.status == RequestsStatus.Ok) stringResource(Res.string.moon_magpiea_requests_answered) else null,
        if (filter.minMs > 0) stringResource(Res.string.moon_magpiea_requests_over, "${filter.minMs / 1000} s") else null,
        if (filter.minCost > 0) stringResource(Res.string.moon_magpiea_requests_over, magpieUsd(filter.minCost)) else null,
    )
    return stringResource(Res.string.moon_magpiea_requests_pass, magpieCount(passing), magpieCount(rows), picked.joinToString(", "))
}

/** How many requests match, the page's one large figure, over what they were picked by; then the [export] and the way back to all of them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestsCount(
    reply: RequestsReply,
    filter: RequestsFilter,
    passing: Int,
    loading: Boolean,
    onClear: () -> Unit,
    export: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        LunaHermesStat(magpieCount(reply.total), requestsCounted(reply, filter), big = true, captionLines = 4)
        // A line in either case, so the ledger under it stays where it is while another page is read.
        if (loading) {
            StatusDot(Status.Working, stringResource(Res.string.magpie_requests_loading))
        } else if (reply.rows.isNotEmpty()) {
            MagpieQuiet(requestsOnPage(filter, passing, reply.rows.size))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            export()
            if (!filter.isDefault) MagpieLink(stringResource(Res.string.magpie_requests_clear), onClear)
        }
    }
}

/** What can be exported, in a menu; while one is on its way, that instead. */
@Composable
private fun ExportPick(rows: List<RequestsRow>, exporting: Int, onExportPage: (List<RequestsRow>) -> Unit, onExportAll: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (exporting > 0) {
        Box(Modifier.heightIn(min = MinTouchTarget), contentAlignment = Alignment.CenterStart) {
            StatusDot(Status.Working, stringResource(Res.string.magpie_requests_exporting, exporting))
        }
        return
    }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        alignment = AnchorAlignment.Start,
        items = {
            MenuAction(stringResource(Res.string.magpie_requests_export_page), Glyphs.Copy) {
                open = false
                onExportPage(rows)
            }
            EXPORT_DAYS.forEach { days ->
                MenuAction(stringResource(Res.string.moon_magpiea_requests_export_all, days), Glyphs.Download) {
                    open = false
                    onExportAll(days)
                }
            }
        },
    ) {
        MagpieLink(stringResource(Res.string.magpie_requests_export), { open = true }, icon = Glyphs.ChevronDown)
    }
}

// ── the ledger ──────────────────────────────────────────────────────────────────────────────

/** The requests of one day; [at] is when the first of them was asked (epoch milliseconds), null when nobody can tell. */
internal class RequestsDay(val at: Long?, val rows: List<RequestsRow>)

/**
 * [rows], in the order of time either way, parted where the day changes ([dayOf] a moment). A row whose time can't be read
 * stays with those it stands among.
 */
internal fun requestsByDay(rows: List<RequestsRow>, dayOf: (Long) -> Long = { localMoment(it).epochDay }): List<RequestsDay> {
    val days = mutableListOf<Pair<Long?, MutableList<RequestsRow>>>()
    var day: Long? = null
    for (row in rows) {
        val at = magpieInstant(row.t)?.toEpochMilliseconds()
        val its = at?.let(dayOf)
        if (days.isEmpty() || (its != null && its != day)) days += at to mutableListOf<RequestsRow>()
        if (its != null) day = its
        days.last().second += row
    }
    return days.map { (at, its) -> RequestsDay(at, its) }
}

/** The page's requests: by the day they were asked on while they stand in the order of time, else as one list in the order asked for. */
@Composable
private fun RequestsLedger(
    rows: List<RequestsRow>,
    sort: RequestsSort,
    onSort: (RequestsSort) -> Unit,
    loading: Boolean,
    filter: RequestsFilter,
    onOpen: (RequestsRow) -> Unit,
) {
    val name = stringResource(Res.string.magpie_requests_list_title)
    if (rows.isEmpty()) {
        // While a page is read, the line over this one says so.
        if (!loading) {
            MagpieCard(title = name) {
                MagpieEmpty(stringResource(if (filter.isDefault) Res.string.magpie_requests_empty else Res.string.magpie_requests_empty_filtered))
            }
        }
        return
    }
    val byTime = sort == RequestsSort.Newest || sort == RequestsSort.Oldest
    val days = remember(rows, byTime) { if (byTime) requestsByDay(rows) else listOf(RequestsDay(null, rows)) }
    days.forEachIndexed { i, day ->
        MagpieCard(
            title = if (day.at != null) dayHeading(day.at / 1000) else name,
            trailing = if (i > 0) null else ({ MagpiePick(RequestsSort.entries, sort, onSort, { requestsSortLabel(it) }, Glyphs.ArrowDownUp) }),
        ) {
            Column { day.rows.forEach { row -> RequestsLine(row, underDay = day.at != null) { onOpen(row) } } }
        }
    }
}

/**
 * One request in the ledger: when, the model that answered and how hard it was to think, then who served it, what went in
 * and came out, how long it took and what it cost. One that failed says so and has a mark; one called off only says so.
 */
@Composable
private fun RequestsLine(row: RequestsRow, underDay: Boolean, onOpen: () -> Unit) {
    val at = magpieInstant(row.t)?.toEpochMilliseconds()
    val who = row.servedBy.ifBlank { "—" }
    val took = magpieDuration(row.ms.toDouble().takeIf { it > 0 })
    LedgerRow(
        // Under the name of its day the clock is enough: read at its own moment, a time is always today's.
        time = ledgerTime(at?.let { it / 1000.0 }, if (underDay) at else null),
        title = row.displayModel.ifBlank { "—" },
        modifier = Modifier.magpieKey(onClick = onOpen),
        detail = when {
            row.isCanceled -> stringResource(Res.string.moon_magpiea_requests_cancelled, who, took)
            row.failed -> stringResource(Res.string.moon_magpiea_request_failed, who, row.statusText.ifBlank { "—" }, took)
            else -> stringResource(Res.string.moon_magpiea_requests_line, who, magpieCount(row.prompt), magpiePercent(row.cachedShare), magpieCount(row.output), took)
        },
        detailLines = 2,
        gutter = LunaRowInset,
        // Beside the name, so that every cost ends on one line.
        beside = if (row.effort.isBlank() && !row.failed) null else ({
            if (row.effort.isNotBlank()) MagpiePill(row.effort)
            if (row.failed) MagpieDot(MagpieTone.Bad)
        }),
        after = { Text(magpieUsd(row.cost), style = Theme[typography][bodySmall].magpieFigures(), color = Theme[colors][textSecondary], maxLines = 1) },
    )
}

/** How far the pager's keys reach past the margin, so that the arrows in the middle of them stand on it. */
private val pagerReach: Dp
    @Composable get() = (MinTouchTarget - 22.dp) / 2

/** Which of the requests these are, the keys to newer and older ones, and how many a page holds. */
@Composable
private fun RequestsPager(reply: RequestsReply, page: Int, onPage: (Int) -> Unit, limit: Int, onLimit: (Int) -> Unit) {
    val total = reply.total
    val pages = ((total + limit - 1) / limit).coerceAtLeast(1)
    val from = page.toLong() * limit + 1
    val to = minOf(total, page.toLong() * limit + reply.rows.size)
    if (total > 0 && (pages > 1 || page > 0)) {
        Row(Modifier.magpieReach(pagerReach).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                Glyphs.ChevronsLeft,
                contentDescription = stringResource(Res.string.magpie_requests_newest),
                onClick = { onPage(0) },
                modifier = Modifier.lunaMirrored(),
                enabled = page > 0,
            )
            IconButton(
                Glyphs.ChevronLeft,
                contentDescription = stringResource(Res.string.magpie_requests_newer),
                onClick = { onPage((page - 1).coerceAtLeast(0)) },
                modifier = Modifier.lunaMirrored(),
                enabled = page > 0,
            )
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(Res.string.magpie_requests_range, magpieCount(from), magpieCount(to), magpieCount(total)),
                    style = Theme[typography][bodySmall].magpieFigures(),
                    color = Theme[colors][textSecondary],
                    textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(Res.string.magpie_requests_page, magpieCount(page + 1), magpieCount(pages)),
                    style = Theme[typography][caption],
                    color = Theme[colors][textTertiary],
                    textAlign = TextAlign.Center,
                )
            }
            // As much room as the second key across from it takes, so the words stand in the middle.
            Spacer(Modifier.width(MinTouchTarget))
            IconButton(
                Glyphs.ChevronRight,
                contentDescription = stringResource(Res.string.magpie_requests_older),
                onClick = { onPage(page + 1) },
                modifier = Modifier.lunaMirrored(),
                enabled = page + 1 < pages,
            )
        }
    }
    // With fewer than the smallest page holds there is nothing to choose.
    if (total > PAGE_SIZES.first()) {
        MagpiePick(PAGE_SIZES, limit, onLimit, { stringResource(Res.string.magpie_requests_per_page, it) }, Glyphs.ListOrdered, alignment = AnchorAlignment.Start)
    }
}

// ── how they went, how long they took ───────────────────────────────────────────────────────

/** What came of every request that matches, not only of those on the page, and what they cost. */
@Composable
private fun RequestsWent(totals: RequestsTotals) {
    val failed = magpieCount(totals.errors)
    MagpieCard(title = stringResource(Res.string.moon_magpiea_requests_went)) {
        Column {
            MagpieKeyValue(
                stringResource(Res.string.magpie_requests_stat_failed),
                if (totals.errors > 0 && totals.calls > 0) {
                    failed + ", " + stringResource(Res.string.magpie_requests_stat_failed_share, magpiePercent(totals.errors.toDouble() / totals.calls, 1), magpieCount(totals.calls))
                } else {
                    failed
                },
                tone = if (totals.errors > 0) MagpieTone.Bad else MagpieTone.Neutral,
            )
            MagpieKeyValue(stringResource(Res.string.magpie_requests_stat_retried), magpieCount(totals.retried))
            MagpieKeyValue(stringResource(Res.string.magpie_live_health_canceled), magpieCount(totals.canceled))
            MagpieKeyValue(
                stringResource(Res.string.magpie_requests_stat_cache),
                if (totals.cacheHit == null) "—" else stringResource(Res.string.moon_magpiea_requests_cached, magpiePercent(totals.cacheHit, 1)),
            )
            MagpieKeyValue(stringResource(Res.string.magpie_requests_kv_cost), magpieUsd(totals.cost))
        }
    }
}

/** How wide a column of times is, with room for its name on two lines. */
private val timeColumn: Dp
    @Composable get() = 84.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)

/** How long the requests on the page took, to their first token and in all, and how the first tokens' times spread. */
@Composable
private fun RequestsTook(passing: List<RequestsRow>) {
    val first = remember(passing) { passing.map { it.ttftMs.toDouble() }.filter { it > 0 } }
    val whole = remember(passing) { passing.map { it.ms.toDouble() }.filter { it > 0 } }
    MagpieCard(title = stringResource(Res.string.moon_magpiea_requests_took), subtitle = stringResource(Res.string.magpie_requests_hist_hint)) {
        if (whole.isNotEmpty() || first.isNotEmpty()) {
            Column {
                Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, verticalAlignment = Alignment.Bottom) {
                    Spacer(Modifier.weight(1f))
                    TimeName(stringResource(Res.string.moon_magpiea_requests_half))
                    TimeName(stringResource(Res.string.moon_magpiea_requests_most))
                }
                TimesRow(stringResource(Res.string.magpie_requests_stat_ttft), first)
                TimesRow(stringResource(Res.string.magpie_requests_stat_duration), whole)
            }
        }
        if (first.size > 2) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MagpieLabel(stringResource(Res.string.magpie_requests_hist_title))
                MagpiePlot {
                    MagpieBars(requestsHistogram(first, 16).map { it.toDouble() }, height = 56.dp)
                    MagpieAxis(listOf(magpieDuration(first.min()), magpieDuration(first.max())))
                }
            }
        } else {
            MagpieEmpty(stringResource(Res.string.magpie_requests_hist_empty))
        }
    }
}

@Composable
private fun TimeName(words: String) {
    Text(
        words,
        style = Theme[typography][caption],
        color = Theme[colors][textTertiary],
        textAlign = TextAlign.End,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 10.dp).width(timeColumn),
    )
}

/** One of the times requests take ([name]): what half of them stayed within, and what nine in ten did. */
@Composable
private fun TimesRow(name: String, times: List<Double>) {
    val half = magpieDuration(requestsQuantile(times, 0.5))
    val most = magpieDuration(requestsQuantile(times, 0.9))
    val spoken = "$name, " + stringResource(Res.string.moon_magpiea_requests_half) + " $half, " + stringResource(Res.string.moon_magpiea_requests_most) + " $most"
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp).clearAndSetSemantics { contentDescription = spoken }) {
        Text(name, style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.weight(1f))
        for (figure in listOf(half, most)) {
            Text(
                figure,
                style = lunaRowWords.copy(fontWeight = FontWeight.Normal).magpieFigures(),
                color = Theme[colors][text],
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.padding(start = 10.dp).width(timeColumn),
            )
        }
    }
}

// ── one request ─────────────────────────────────────────────────────────────────────────────

/**
 * One request in full, as a sheet reads: what came of it, what was asked for, where it went and why ([trace], null without
 * a route id), how long it took, what it cost, and every field of it as Magpie logged them.
 */
@Composable
internal fun MagpieRequestsDetail(row: RequestsRow, trace: MagpieLoad<RequestsTraceReply>?, dashboardUrl: String) {
    val use24 = uses24HourClock()
    val at = magpieInstant(row.t)?.let { fullMessageTime(it.toEpochMilliseconds() / 1000.0, use24) } ?: row.t
    Column(Modifier.fillMaxWidth()) {
        SheetHeader(row.displayModel.ifBlank { "—" }, at.ifBlank { null })
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetGutter), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
            RequestOutcome(row)
            RequestAsked(row)
            RequestWent(row)
            RequestWhy(trace, dashboardUrl)
            RequestTook(row, trace?.value?.takeIf { it.found }?.trace)
            RequestCost(row)
            RequestLogged(row)
        }
    }
}

/** What came of it: the answer, a failure with what Magpie wrote down of it, or that the app called it off. */
@Composable
private fun RequestOutcome(row: RequestsRow) {
    val took = magpieDuration(row.ms.toDouble().takeIf { it > 0 })
    val error = listOf(row.errType.replace('_', ' '), row.err).filter { it.isNotBlank() }.joinToString(": ").replaceFirstChar { it.uppercase() }
    Column {
        MagpieState(
            when {
                row.isCanceled -> stringResource(Res.string.moon_magpiea_request_cancelled_after, took)
                row.failed -> stringResource(Res.string.moon_magpiea_request_failed_after, row.statusText.ifBlank { "—" }, took)
                else -> stringResource(Res.string.moon_magpiea_request_answered_in, took)
            },
            tone = when {
                row.isCanceled -> MagpieTone.Neutral
                row.failed -> MagpieTone.Bad
                else -> MagpieTone.Good
            },
        )
        if (error.isNotBlank()) {
            CopyableOnDesktop {
                Text(error, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(start = MagpieStateWords))
            }
        }
    }
}

@Composable
private fun RequestAsked(row: RequestsRow) {
    MagpieCard(title = stringResource(Res.string.moon_magpiea_request_asked)) {
        Column {
            MagpieKeyValue(stringResource(Res.string.magpie_requests_kv_requested), row.requested.ifBlank { "—" })
            MagpieKeyValue(
                stringResource(Res.string.moon_magpiea_request_client),
                listOf(row.agent, row.keyName).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" },
            )
            MagpieKeyValue(stringResource(Res.string.magpie_requests_kv_input), stringResource(Res.string.magpie_overview_n_tokens, magpieCount(row.input)))
            MagpieKeyValue(
                stringResource(Res.string.moon_magpiea_request_cache),
                stringResource(Res.string.moon_magpiea_request_cache_line, magpieCount(row.cacheRead), magpieCount(row.cacheWrite)),
            )
            if (row.endpoint.isNotBlank()) MagpieKeyValue(stringResource(Res.string.magpie_requests_kv_endpoint), row.endpoint)
        }
    }
}

@Composable
private fun RequestWent(row: RequestsRow) {
    MagpieCard(title = stringResource(Res.string.moon_magpiea_request_where)) {
        Column {
            MagpieKeyValue(stringResource(Res.string.magpie_requests_kv_served), row.served.ifBlank { row.model }.ifBlank { "—" })
            MagpieKeyValue(stringResource(Res.string.magpie_requests_kv_served_by), row.servedBy.ifBlank { "—" } + if (row.access.isNotBlank()) " (${row.access})" else "")
            MagpieKeyValue(
                stringResource(Res.string.magpie_requests_kv_output),
                listOfNotNull(
                    stringResource(Res.string.magpie_overview_n_tokens, magpieCount(row.output)),
                    if (row.reasoning > 0) stringResource(Res.string.magpie_requests_thinking, magpieCount(row.reasoning)) else null,
                ).joinToString(", "),
            )
            MagpieKeyValue(stringResource(Res.string.magpie_requests_kv_status), row.statusText.ifBlank { "—" })
        }
    }
}

/** Why it went there, from the route Magpie remembers of a request for a while; what is missing says so. */
@Composable
private fun RequestWhy(trace: MagpieLoad<RequestsTraceReply>?, dashboardUrl: String) {
    val reply = trace?.value
    MagpieCard(title = stringResource(Res.string.moon_magpiea_request_why)) {
        if (trace != null && reply == null && trace.error == null) {
            StatusDot(Status.Working, stringResource(Res.string.magpie_requests_route_reading))
        } else {
            when {
                trace == null -> MagpieQuiet(stringResource(Res.string.magpie_requests_route_none))
                reply == null -> MagpieNotice(trace.error.orEmpty(), MagpieTone.Bad) { MagpieLink(stringResource(Res.string.magpie_retry), trace.retry) }
                !reply.found -> MagpieQuiet(reply.reason.ifBlank { trace.notes.joinToString("\n") }.ifBlank { stringResource(Res.string.magpie_requests_route_missing) })
                else -> RequestRoute(reply.trace)
            }
            OpenRouting(reply?.dashboardUrl?.ifBlank { null } ?: dashboardUrl)
        }
    }
}

/** The way to the same in Magpie's own dashboard, where its address is known. */
@Composable
private fun OpenRouting(url: String) {
    if (url.isBlank()) return
    val uri = LocalUriHandler.current
    MagpieLink(
        stringResource(Res.string.magpie_requests_open_routing),
        { runCatching { uri.openUri(url.trimEnd('/') + "/?view=routing") } },
        icon = Glyphs.ExternalLink,
    )
}

/** The route: what was asked for and what answered, who stood ready, who was tried, and what was masked on the way out. */
@Composable
private fun RequestRoute(t: RequestsTrace) {
    val said = listOfNotNull(
        if (t.model.isNotBlank() && t.served.isNotBlank() && t.model != t.served) stringResource(Res.string.moon_magpiea_request_through, t.model, t.served) else null,
        if (t.group.isNotBlank()) stringResource(Res.string.moon_magpiea_request_group, t.group) else null,
    )
    if (said.isNotEmpty()) Text(said.joinToString(" "), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    RequestCandidates(t)
    RequestTries(t)
    RequestMasked(t.masked)
}

/** The accounts Magpie lined up, in its order, each with how full it was and what became of it; the one that served it is lit. */
@Composable
private fun RequestCandidates(t: RequestsTrace) {
    if (t.order.isEmpty()) return
    val winner = t.winner
    val tried = t.tries.associate { it.provider to it.statusText }
    Column {
        MagpieLabel(pluralStringResource(Res.plurals.moon_magpiea_request_lined_up, t.order.size, t.order.size), maxLines = 2)
        t.order.forEachIndexed { i, candidate ->
            val status = tried[candidate.provider]
            val became = when {
                i == winner -> stringResource(Res.string.magpie_requests_served_this)
                status != null -> stringResource(Res.string.moon_magpiea_request_tried, status.ifBlank { "—" })
                else -> stringResource(Res.string.magpie_requests_not_needed)
            }
            MagpieCandidate(
                place = candidate.rank,
                name = listOf(candidate.name.ifBlank { candidate.provider }, candidate.plan).filter { it.isNotBlank() }.joinToString(", "),
                details = listOf(listOf(candidate.kind, became).filter { it.isNotBlank() }.joinToString(", ")),
                used = candidate.used,
                usedTone = magpieUsedTone(candidate.used?.let { it / 100 }, warn = 0.8, bad = 0.95),
                tone = if (i == winner) MagpieTone.Accent else MagpieTone.Neutral,
                usedDetail = candidate.pace?.let { stringResource(Res.string.magpie_requests_pace, magpieFixed(it, 1)) },
            )
        }
    }
}

/**
 * When each of [tries] began and ended, as fractions of the time from the first one's beginning to the last one's end. One
 * nobody logged the beginning of counts from the first.
 */
internal fun requestsTrySpans(tries: List<RequestsTry>): List<Pair<Double, Double>> {
    val starts = tries.map { magpieInstant(it.start)?.toEpochMilliseconds() }
    val first = starts.filterNotNull().minOrNull() ?: 0L
    val spans = tries.mapIndexed { i, one ->
        val began = (starts[i] ?: first) - first
        began to began + (one.ms ?: 0L).coerceAtLeast(0)
    }
    val whole = (spans.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1).toDouble()
    return spans.map { (began, ended) -> began / whole to ended / whole }
}

/** Each account that was tried, in turn: what came of it and why, over a thin line from when it began to when it ended. */
@Composable
private fun RequestTries(t: RequestsTrace) {
    if (t.tries.isEmpty()) return
    val names = t.order.associate { it.provider to it.name }
    val spans = remember(t) { requestsTrySpans(t.tries) }
    Column(Modifier.padding(top = 6.dp)) {
        MagpieLabel(pluralStringResource(Res.plurals.moon_magpiea_request_tries, t.tries.size, t.tries.size))
        t.tries.forEachIndexed { i, one ->
            val took = magpieDuration(one.ms?.toDouble())
            val came = if (one.ok) {
                stringResource(Res.string.moon_magpiea_request_answered_in, took)
            } else {
                stringResource(Res.string.moon_magpiea_request_failed_after, one.statusText.ifBlank { "—" }, took)
            }
            // "other" is Magpie's word for a reason it has no word for.
            val why = listOf(one.fail.takeIf { it != "other" }.orEmpty(), one.error).filter { it.isNotBlank() }.joinToString(": ").replaceFirstChar { it.uppercase() }
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                MagpieState(
                    names[one.provider]?.ifBlank { null } ?: one.provider.ifBlank { "—" },
                    line = listOf(came, why).filter { it.isNotBlank() }.joinToString("\n"),
                    tone = if (one.ok) MagpieTone.Good else MagpieTone.Bad,
                )
                SpanLine(spans[i].first, spans[i].second, (if (one.ok) MagpieTone.Good else MagpieTone.Bad).color(), Modifier.padding(start = MagpieStateWords))
            }
        }
    }
}

/** A thin line, lit in [ink] between [from] and [to] of it. */
@Composable
private fun SpanLine(from: Double, to: Double, ink: Color, modifier: Modifier = Modifier) {
    val rest = Theme[colors][stroke]
    Canvas(modifier.fillMaxWidth().height(2.dp)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(rest, cornerRadius = round)
        magpieFromStart {
            // However short it was, it shows.
            val wide = (size.width * (to - from)).toFloat().coerceAtLeast(3.dp.toPx())
            val x = (size.width * from).toFloat().coerceAtMost(size.width - wide)
            drawRoundRect(ink, topLeft = Offset(x, 0f), size = Size(wide, size.height), cornerRadius = round)
        }
    }
}

/** What was taken out of it before it left: how many values, of which kinds, and what found them. */
@Composable
private fun RequestMasked(masked: RequestsMasked) {
    if (masked.n <= 0) return
    val kinds = masked.kinds.entries.sortedByDescending { it.value }.joinToString(", ") { "${it.key.lowercase()} ${magpieCount(it.value)}" }
    val finders = masked.by.map { stringResource(Res.string.magpie_requests_masked_by, it.key, magpieCount(it.value)) }.joinToString(", ")
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        MagpieLabel(pluralStringResource(Res.plurals.moon_magpiea_request_masked, masked.n.toInt(), magpieCount(masked.n), magpieCount(masked.distinct)), maxLines = 3)
        if (kinds.isNotBlank()) Text(kinds.replaceFirstChar { it.uppercase() }, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        if (finders.isNotBlank()) MagpieQuiet(finders.replaceFirstChar { it.uppercase() })
    }
}

/** How long it took, as one thin line in the order things happened: the masking before it left, the wait for the first token, the answer. */
@Composable
private fun RequestTook(row: RequestsRow, t: RequestsTrace?) {
    val whole = t?.ms ?: row.ms
    if (whole <= 0) return
    val wait = (t?.ttftMs ?: row.ttftMs).coerceIn(0, whole)
    val parts = listOf(
        Triple(stringResource(Res.string.magpie_requests_timing_mask), (t?.maskingMs ?: row.maskingMs).toDouble(), magpieSeriesColor(4)),
        Triple(stringResource(Res.string.magpie_requests_timing_wait), wait.toDouble(), Theme[colors][textMuted]),
        Triple(stringResource(Res.string.magpie_requests_timing_answer), (whole - wait).toDouble(), Theme[colors][accent]),
    ).filter { it.second > 0 }
    MagpieCard(title = stringResource(Res.string.moon_magpiea_request_long)) {
        MagpieShareBar(parts.map { it.second }, parts.map { it.third })
        TrafficLegendRow { parts.forEach { (name, ms, ink) -> MagpieLegend(ink, name, value = magpieDuration(ms)) } }
    }
}

@Composable
private fun RequestCost(row: RequestsRow) {
    MagpieCard(title = stringResource(Res.string.moon_magpiea_request_cost)) {
        LunaHermesStat(
            magpieUsd(row.cost),
            if (row.priced) {
                stringResource(Res.string.moon_magpiea_request_cost_for, magpieCount(row.prompt), magpieCount(row.output))
            } else {
                stringResource(Res.string.moon_magpiea_request_no_price)
            },
        )
    }
}

private val RequestsJson = Json(MagpieApi.json) { prettyPrint = true }

/** The request as Magpie logged it: the id to look it up by, then every field of it. Both can be copied. */
@Composable
private fun RequestLogged(row: RequestsRow) {
    val fields = remember(row) { RequestsJson.encodeToString(RequestsRow.serializer(), row) }
    MagpieCard(title = stringResource(Res.string.moon_magpiea_request_logged)) {
        // Wells start where panes do, so that the words in them stand on the margin.
        Column(Modifier.magpieReach(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (row.requestId.isNotBlank()) AdminCodeLine(row.requestId, copyLabel = stringResource(Res.string.magpie_requests_copy_id))
            AdminWell(fields.lines())
            AdminCopyKey(fields)
        }
    }
}
