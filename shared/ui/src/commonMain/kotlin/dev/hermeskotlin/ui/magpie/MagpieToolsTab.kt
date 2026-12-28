package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.ToolsCalls
import dev.hermeskotlin.core.magpie.ToolsCatalogFilter
import dev.hermeskotlin.core.magpie.ToolsCatalogItem
import dev.hermeskotlin.core.magpie.ToolsFailure
import dev.hermeskotlin.core.magpie.ToolsHermesServer
import dev.hermeskotlin.core.magpie.ToolsHub
import dev.hermeskotlin.core.magpie.ToolsPeriod
import dev.hermeskotlin.core.magpie.ToolsReply
import dev.hermeskotlin.core.magpie.ToolsSearch
import dev.hermeskotlin.core.magpie.ToolsSearchApi
import dev.hermeskotlin.core.magpie.ToolsServer
import dev.hermeskotlin.core.magpie.ToolsServerStatus
import dev.hermeskotlin.core.magpie.ToolsSort
import dev.hermeskotlin.core.magpie.ToolsTool
import dev.hermeskotlin.core.magpie.ToolsToolRow
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.toolsFilterCatalog
import dev.hermeskotlin.core.magpie.toolsSortedRows
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Status
import dev.hermeskotlin.designsystem.components.StatusDot
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesFind
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.ReportSkeleton
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaRowInset
import kotlin.math.abs
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The Tools tab: the MCP servers that Hermes and other apps reach through Magpie, their calls and failures, who called,
// how a web search is answered, the tool hub, the servers in Hermes's own settings and those Magpie features. It only
// reads: servers, tools and the web search are changed in Magpie.

/** How many tools, or servers to add, a list opens with, and how many more a tap brings. */
private const val TOOLS_FIRST = 12
private const val TOOLS_NEXT = 24

/** From how many tools on the list can be searched. */
private const val TOOLS_SEARCHED = 9

/** How many of the latest failures are listed at first. */
private const val FAILURES_FIRST = 6

/** How many hours or days with failures are named before the rest are only counted. */
private const val SLOTS_NAMED = 5

/** How many of the wide table's number columns the tools' names take. */
private const val TOOL_COLUMN = 2.4f

/** Where the hub is reached when the reply doesn't say. */
private const val HUB_PATH = "/mcp/magpie/hub/"

/** The Tools tab. */
@Composable
internal fun MagpieToolsTab() {
    var period by rememberSaveable { mutableStateOf(ToolsPeriod.Week) }
    val load = handbookKeep(rememberMagpie("tools", mapOf("period" to period.query)) { it.decodeMagpie<ToolsReply>() })
    MagpieLoaded(load, skeleton = { ReportSkeleton() }) { reply ->
        MagpieToolsView(reply, period = period, onPeriod = { period = it }, notes = load.notes, updating = load.loading, onRetry = load.retry)
    }
}

/** The period the reply's numbers are of; null where it names none that the page knows. */
private val ToolsReply.readPeriod: ToolsPeriod? get() = ToolsPeriod.entries.firstOrNull { it.query == period }

/** What the server called [name] goes by on the page. */
private fun ToolsReply.serverName(name: String): String = servers.firstOrNull { it.name == name }?.displayName ?: name

/**
 * The tab drawn from its [reply], with the pages of a server, a failure and a server to add that it opens. [period] is
 * the one picked, which the reply catches up with while it's [updating]; [notes] are the parts Magpie couldn't read.
 */
@Composable
internal fun MagpieToolsView(
    reply: ToolsReply,
    period: ToolsPeriod = ToolsPeriod.Week,
    onPeriod: (ToolsPeriod) -> Unit = {},
    notes: List<String> = emptyList(),
    updating: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    val choices: @Composable ColumnScope.() -> Unit = { MagpieChoices(ToolsPeriod.entries, period, onPeriod, { toolsPeriodLabel(it) }) }
    if (!reply.hasData) {
        HandbookNothing(
            MagpieTab.Tools,
            notes.joinToString("\n").ifBlank { stringResource(Res.string.magpie_tools_no_answer) },
            over = choices,
            broken = true,
            action = if (onRetry == null) null else ({
                Button(stringResource(Res.string.magpie_retry), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }),
        )
        return
    }
    // What the reader picks is kept out here: a window that grows wide enough for two columns composes both of them anew.
    var server by rememberSaveable { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<ToolsFailure?>(null) }
    var item by rememberSaveable { mutableStateOf<String?>(null) }
    var slot by remember(reply.calls) { mutableStateOf<Int?>(null) }
    var idle by rememberSaveable { mutableStateOf(false) }
    var failures by rememberSaveable { mutableStateOf(false) }
    var apis by rememberSaveable { mutableStateOf(false) }
    val read = reply.readPeriod ?: period
    val calls = reply.calls
    val search = reply.search
    val library = handbookMagpie(reply.dashboardUrl, "library")
    MagpieTabScroll {
        choices()
        MagpieNotes(notes)
        ToolsLead(reply, read, updating)
        MagpieColumns(
            left = {
                if (calls != null && calls.series.any { it > 0 }) {
                    HandbookPart(stringResource(Res.string.magpie_tools_calls_title), line = stringResource(Res.string.magpie_tools_calls_hint)) {
                        ToolsMoons(calls.series, calls.failedSeries, calls, slot) { slot = it }
                    }
                }
                ToolsServers(reply, read, idle, { idle = !idle }) { server = it }
            },
            right = {
                ToolsFailures(reply, failures, { failures = !failures }) { failure = it }
                ToolsCallers(reply)
            },
        )
        ToolsList(remember(reply) { reply.toolRows }) { server = it }
        MagpieColumns(
            left = { if (search != null) ToolsSearching(search, reply.dashboardUrl, apis) { apis = !apis } else ToolsHubPart(reply.hub) },
            right = {
                if (search != null) ToolsHubPart(reply.hub)
                ToolsHermes(reply.hermes)
            },
        )
        if (reply.catalog.isNotEmpty()) ToolsCatalogue(reply) { item = it }
        ToolsFoot(reply.fetchedAt)
    }
    HandbookSheet(
        reply.servers.firstOrNull { it.name == server },
        onDismiss = { server = null },
        // Signing in is the one thing to do for a server that isn't, so the way there is the page's key only then.
        foot = { if (library != null && it.status == ToolsServerStatus.NotSignedIn) HandbookKey(stringResource(Res.string.magpie_tools_open_in_magpie), library) },
    ) { MagpieToolsServerPage(it, reply) }
    HandbookSheet(failure, onDismiss = { failure = null }) { MagpieToolsFailurePage(it, reply.serverName(it.server)) }
    HandbookSheet(
        reply.catalog.firstOrNull { it.key == item },
        onDismiss = { item = null },
        foot = { if (library != null && !it.added) HandbookKey(stringResource(Res.string.magpie_tools_add_in_magpie), library) },
    ) { MagpieToolsCataloguePage(it) }
}

@Composable
private fun toolsPeriodLabel(period: ToolsPeriod): String = stringResource(
    when (period) {
        ToolsPeriod.Day -> Res.string.magpie_tools_period_24h
        ToolsPeriod.Week -> Res.string.magpie_tools_period_7d
        ToolsPeriod.Month -> Res.string.magpie_tools_period_30d
    },
)

/** The period as a stretch of time, after "in". */
@Composable
private fun toolsSpan(period: ToolsPeriod): String = stringResource(
    when (period) {
        ToolsPeriod.Day -> Res.string.magpie_tools_words_24h
        ToolsPeriod.Week -> Res.string.magpie_tools_words_7d
        ToolsPeriod.Month -> Res.string.magpie_tools_words_30d
    },
)

/** The period within a sentence: "in the last 7 days". */
@Composable
private fun toolsPhrase(period: ToolsPeriod): String = stringResource(
    when (period) {
        ToolsPeriod.Day -> Res.string.moon_magpieb_in_24h
        ToolsPeriod.Week -> Res.string.magpie_agents_in_7
        ToolsPeriod.Month -> Res.string.magpie_agents_in_30
    },
)

/** A median or another time: "<1 ms" for one too short to measure. */
private fun toolsTime(ms: Double): String = if (ms <= 0) "<1 ms" else magpieDuration(ms)

/** A count of calls in words: "1 call", "12.4K calls". */
@Composable
private fun toolsCalls(n: Long): String = pluralStringResource(Res.plurals.magpie_tools_calls, handbookMany(n), magpieCount(n))

// How the page opens, and the calls over time.

/** How many calls there were and how they went, then a quiet line of what answers them; without any calls, of how many servers there are. */
@Composable
private fun ToolsLead(reply: ToolsReply, period: ToolsPeriod, updating: Boolean) {
    val c = reply.calls
    val servers = pluralStringResource(Res.plurals.magpie_gateway_hub_servers, reply.servers.size, reply.servers.size)
    val about = listOfNotNull(
        reply.busyServers.size.takeIf { it > 0 }?.let { stringResource(Res.string.magpie_tools_with_calls, it) },
        reply.builtInCount.takeIf { it > 0 }?.let { stringResource(Res.string.magpie_tools_built_in, it) },
        reply.hub?.let { stringResource(if (it.on) Res.string.magpie_tools_hub_on_short else Res.string.magpie_tools_hub_off_short) },
        c?.last?.ifBlank { null }?.let { stringResource(Res.string.magpie_tools_last_call, magpieAgo(it)) },
        if (updating) stringResource(Res.string.magpie_tools_updating) else null,
    )
    Column {
        if (c != null && c.calls > 0) {
            HandbookBig(magpieCount(c.calls), toolsWent(c, period))
            HandbookWords((listOf(servers) + about).joinToString(", "), ink = Theme[colors][textTertiary])
        } else {
            HandbookLead(
                servers,
                line = if (c == null) stringResource(Res.string.magpie_tools_no_call_statistics) else stringResource(Res.string.magpie_tools_no_calls_in, toolsSpan(period)),
            )
            if (about.isNotEmpty()) HandbookWords(about.joinToString(", ").replaceFirstChar { it.uppercase() }, ink = Theme[colors][textTertiary])
        }
    }
}

/** What the figure of the calls counts, and how they went: against the period before, how many failed, how long they took. */
@Composable
private fun toolsWent(c: ToolsCalls, period: ToolsPeriod): String {
    val change = c.change
    return listOfNotNull(
        pluralStringResource(Res.plurals.moon_magpieb_tools_calls, handbookMany(c.calls), toolsPhrase(period)),
        when {
            change == null || abs(change) < 0.005 -> null
            change > 0 -> stringResource(Res.string.moon_magpieb_tools_more, magpiePercent(change))
            else -> stringResource(Res.string.moon_magpieb_tools_less, magpiePercent(-change))
        },
        if (c.failed > 0) stringResource(Res.string.moon_magpieb_tools_failed, magpieCount(c.failed), trafficRate(c.failRate)) else stringResource(Res.string.moon_magpieb_tools_none_failed),
        if (c.p50 > 0 && c.p95 > 0) stringResource(Res.string.moon_magpieb_tools_times, toolsTime(c.p50), toolsTime(c.p95)) else null,
    ).joinToString(" ")
}

/** The hours or days of [c] as moons, for every call or for one server's: under them the busiest or the one picked, then which of them had failures. */
@Composable
private fun ToolsMoons(series: List<Long>, failed: List<Long>, c: ToolsCalls, picked: Int?, onPick: (Int?) -> Unit) {
    val name: (Int) -> String = { i -> c.starts.getOrNull(i)?.let { toolsSlotName(it, c.hourly) } ?: "${i + 1}" }
    val says: @Composable (Int) -> String = { i -> stringResource(Res.string.magpie_tools_slot, name(i), toolsCalls(series[i]), magpieCount(failed.getOrElse(i) { 0L })) }
    HandbookMoons(remember(series) { series.map { it.toDouble() } }, picked, onPick, says)
    val most = series.indices.maxBy { series[it] }
    val shown = picked?.takeIf { it in series.indices }
    HandbookWords(if (shown != null) says(shown) else stringResource(Res.string.moon_magpieb_moons_calls, name(most), magpieCount(series[most])))
    val broken = series.indices.filter { failed.getOrElse(it) { 0L } > 0 }
    if (shown == null && broken.isNotEmpty()) {
        val slots = handbookNames(broken.map(name), SLOTS_NAMED)
        HandbookWords(handbookStop(stringResource(Res.string.moon_magpieb_tools_failed_when, slots)), ink = Theme[colors][textTertiary])
    }
}

/** A stretch of the calls by its hour, or by its day as the gateway names it. */
private fun toolsSlotName(start: String, hourly: Boolean): String {
    if (!hourly) return handbookDay(start.take(10))
    val at = magpieInstant(start) ?: return start
    return localMoment(at.toEpochMilliseconds()).hour.toString().padStart(2, '0') + ":00"
}

// The servers.

private val ToolsServer.troubled: Boolean get() = status == ToolsServerStatus.Failing || status == ToolsServerStatus.NotSignedIn

/** The servers in the order the page lists them: what fails or isn't signed in, then by how often they were called. */
internal fun toolsInOrder(servers: List<ToolsServer>): List<ToolsServer> =
    servers.sortedWith(compareByDescending<ToolsServer> { it.troubled }.thenByDescending { it.calls })

private fun toolsWhere(where: String): StringResource = when (where) {
    ToolsServer.MAGPIE -> Res.string.magpie_tools_where_magpie
    ToolsServer.LOCAL -> Res.string.magpie_tools_where_local
    else -> Res.string.magpie_tools_where_remote
}

/** A server's world with its small moon: copper for what needs a look, full for one that answers, dark for one that is off or that nobody called. */
@Composable
private fun ToolsServerWorld(s: ToolsServer, size: Dp) {
    val mark = when (s.status) {
        ToolsServerStatus.Failing, ToolsServerStatus.NotSignedIn -> WorldMark(1f, PhaseTone.NeedsYou)
        ToolsServerStatus.Off -> WorldMark(0f, PhaseTone.Quiet)
        ToolsServerStatus.Working -> if (s.calls > 0) WorldMark(1f, PhaseTone.Lit) else WorldMark(0f, PhaseTone.Quiet)
    }
    World(s.name, Modifier.alpha(if (s.off) 0.5f else 1f), size = size, mark = mark)
}

/** Every server, what needs a look first; those that nobody called wait behind a line of their own. */
@Composable
private fun ToolsServers(reply: ToolsReply, period: ToolsPeriod, all: Boolean, onAll: () -> Unit, onOpen: (String) -> Unit) {
    // Without statistics nobody knows which of them went without calls.
    val (idle, listed) = remember(reply) { toolsInOrder(reply.servers).partition { reply.calls != null && it.calls <= 0 && !it.troubled } }
    val whole = maxOf(reply.calls?.calls ?: 0L, reply.servers.sumOf { it.calls })
    HandbookPart(stringResource(Res.string.magpie_tools_servers), count = reply.servers.size, line = stringResource(Res.string.magpie_tools_servers_hint)) {
        if (reply.servers.isEmpty()) {
            HandbookWords(stringResource(Res.string.magpie_tools_no_servers))
        } else if (whole <= 0 && reply.calls != null) {
            HandbookWords(stringResource(Res.string.magpie_tools_no_server_calls, toolsSpan(period)))
        }
        listed.forEach { s -> ToolsServerRow(s, whole, reply.hermesReaches(s)) { onOpen(s.name) } }
        if (idle.isNotEmpty()) {
            HandbookFold(
                pluralStringResource(if (listed.isEmpty()) Res.plurals.magpie_tools_idle else Res.plurals.magpie_tools_more_idle, idle.size, idle.size, toolsSpan(period)),
                open = all,
                onToggle = onAll,
            ) {
                idle.forEach { s -> ToolsServerRow(s, whole, reply.hermesReaches(s)) { onOpen(s.name) } }
            }
        }
        HandbookOut(reply.dashboardUrl, "library", words = stringResource(Res.string.moon_magpieb_tools_out))
    }
}

/** A server's line: where it runs and how fast it answers, at the end its calls and its part of all of them, then what is wrong with it. */
@Composable
private fun ToolsServerRow(s: ToolsServer, whole: Long, hermes: Boolean, onClick: () -> Unit) {
    val st = s.stats
    val part = if (s.calls > 0 && whole > 0) s.calls.toDouble() / whole else null
    HandbookRow(
        s.displayName,
        line = listOfNotNull(
            stringResource(toolsWhere(s.where)),
            if (hermes) stringResource(Res.string.moon_magpieb_tools_open_hermes) else null,
            if (s.off) stringResource(Res.string.moon_magpieb_switched_off) else null,
            if (st != null && st.calls > 0) stringResource(Res.string.magpie_tools_median_of, toolsTime(st.p50)) else null,
            if (st != null && st.failed > 0 && s.status != ToolsServerStatus.Failing) stringResource(Res.string.magpie_tools_n_failed, magpieCount(st.failed)) else null,
            if (s.unused) stringResource(Res.string.moon_magpieb_unused) else null,
        ).joinToString(", "),
        lines = 3,
        figure = if (s.calls > 0) toolsCalls(s.calls) else null,
        share = part,
        under = part?.let(::trafficRate),
        trouble = when (s.status) {
            ToolsServerStatus.Failing -> stringResource(Res.string.moon_magpieb_failed_share, trafficRate(st?.failRate))
            ToolsServerStatus.NotSignedIn -> stringResource(Res.string.magpie_tools_status_signed_out).replaceFirstChar { it.uppercase() }
            else -> null
        },
        waits = s.status == ToolsServerStatus.NotSignedIn,
        dim = s.off,
        onClick = onClick,
        mark = { ToolsServerWorld(s, 42.dp) },
    )
}

/** One server's page: what is wrong with it if anything, three figures and its days, its tools, and what it's reached by. */
@Composable
internal fun MagpieToolsServerPage(s: ToolsServer, reply: ToolsReply) {
    val st = s.stats
    val calls = reply.calls
    var slot by remember(s) { mutableStateOf<Int?>(null) }
    val about = listOfNotNull(
        stringResource(toolsWhere(s.where)),
        s.transport.ifBlank { null },
        if (s.off) stringResource(Res.string.moon_magpieb_switched_off) else null,
        if (reply.hermesReaches(s)) stringResource(Res.string.moon_magpieb_tools_open_hermes) else null,
        if (s.unused) stringResource(Res.string.moon_magpieb_unused) else null,
        st?.last?.ifBlank { null }?.let { stringResource(Res.string.magpie_tools_last_call, magpieAgo(it)) },
    ).joinToString(", ")
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(s.displayName, subtitle = about, leading = { ToolsServerWorld(s, 44.dp) })
        HandbookLeaf {
            when (s.status) {
                ToolsServerStatus.NotSignedIn -> HandbookSays(stringResource(Res.string.moon_magpieb_tools_sign_in))
                ToolsServerStatus.Failing -> HandbookSays(stringResource(Res.string.moon_magpieb_tools_failing, trafficRate(st?.failRate)))
                else -> Unit
            }
            if (st != null && st.calls > 0) {
                val whole = maxOf(calls?.calls ?: 0L, st.calls)
                HandbookFigures(
                    listOf(
                        magpieCount(st.calls) to stringResource(Res.string.moon_magpieb_tools_share, trafficRate(st.calls.toDouble() / whole)),
                        trafficRate(st.failRate) to stringResource(Res.string.magpie_tools_n_failed, magpieCount(st.failed)),
                        toolsTime(st.p50) to if (st.p95 > 0) stringResource(Res.string.moon_magpieb_tools_median, toolsTime(st.p95)) else stringResource(Res.string.magpie_tools_median),
                    ),
                )
                if (calls != null && st.series.size == calls.starts.size && st.series.any { it > 0 }) {
                    HandbookPart(stringResource(Res.string.magpie_tools_calls_label)) { ToolsMoons(st.series, st.failedSeries, calls, slot) { slot = it } }
                }
            } else if (calls != null) {
                HandbookWords(stringResource(Res.string.magpie_tools_no_calls_in, toolsSpan(reply.readPeriod ?: ToolsPeriod.Week)))
            }
            if (s.tools.isNotEmpty()) {
                HandbookPart(stringResource(Res.string.magpie_tools_tools_title), count = s.tools.size) {
                    s.tools.forEach { t ->
                        ToolsToolLine(t, ToolsSort.Calls, whole = s.calls, wrong = if (t.lastError.isBlank()) null else stringResource(Res.string.magpie_tools_last_failure, t.lastError))
                    }
                }
            }
            if (s.agentNames.isNotEmpty()) HandbookWords(stringResource(Res.string.moon_magpieb_tools_direct, s.agentNames.joinToString(", ")), Modifier.padding(top = 10.dp))
            Column(Modifier.padding(horizontal = HandbookInset).padding(top = 12.dp)) {
                if (s.host.isNotBlank()) HandbookCode(stringResource(Res.string.moon_admin_address), s.host)
                HandbookCode(stringResource(Res.string.moon_magpieb_magpie_id), s.name)
            }
            // Where the server waits to be signed in to, the way to Magpie is the key at the foot.
            if (s.status != ToolsServerStatus.NotSignedIn) HandbookOut(reply.dashboardUrl, "library", Modifier.padding(top = 6.dp))
        }
    }
}

// What failed, and who called.

/** What a failure's line says of it before the error: the server, how often it happened, and whether Hermes made the call. */
@Composable
private fun toolsFailed(f: ToolsFailure, server: String): String = listOfNotNull(
    server.ifBlank { null },
    if (f.count > 1) pluralStringResource(Res.plurals.moon_magpieb_times, handbookMany(f.count), handbookMany(f.count)) else null,
    if (f.hermesLikely) stringResource(Res.string.moon_magpieb_tools_likely) else null,
).joinToString(", ")

/** The latest calls that failed, each with its tool and server and the first of what it said. */
@Composable
private fun ToolsFailures(reply: ToolsReply, all: Boolean, onAll: () -> Unit, onOpen: (ToolsFailure) -> Unit) {
    val list = reply.failures
    // Without statistics nobody knows that nothing failed.
    if (list.isEmpty() && reply.calls == null) return
    HandbookPart(
        stringResource(Res.string.magpie_tools_failures_title),
        count = list.size.takeIf { it > 0 },
        line = if (list.isEmpty()) null else stringResource(Res.string.magpie_tools_failures_hint),
    ) {
        if (list.isEmpty()) HandbookWords(stringResource(Res.string.magpie_tools_no_failures))
        (if (all) list else list.take(FAILURES_FIRST)).forEach { f ->
            HandbookLedger(
                f.t,
                f.tool.ifBlank { f.server },
                line = listOf(toolsFailed(f, reply.serverName(f.server)), f.error).filter { it.isNotBlank() }.joinToString("\n"),
                lines = 4,
                onClick = { onOpen(f) },
            )
        }
        if (list.size > FAILURES_FIRST) HandbookMore(all, list.size, onAll)
    }
}

/** One failure's page: the whole error as the tool wrote it, then who called and how long that ran. */
@Composable
internal fun MagpieToolsFailurePage(f: ToolsFailure, server: String) {
    val ran = f.ms
    val by = listOfNotNull(
        if (f.agents.isEmpty()) null else stringResource(Res.string.magpie_tools_called_by, f.agents.joinToString(", ")),
        if (ran == null) null else stringResource(Res.string.magpie_tools_failed_after, magpieDuration(ran)),
    ).joinToString(", ").replaceFirstChar { it.uppercase() }
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(
            f.tool.ifBlank { server },
            subtitle = listOf(toolsFailed(f, server), if (f.t.isBlank()) "" else magpieAgo(f.t)).filter { it.isNotBlank() }.joinToString(", ").ifEmpty { null },
            leading = { World(f.server, size = 44.dp) },
        )
        HandbookLeaf {
            if (f.error.isBlank()) HandbookWords(stringResource(Res.string.magpie_models_no_detail).replaceFirstChar { it.uppercase() })
            else HandbookLines { HandbookCode(null, f.error, copy = stringResource(Res.string.moon_magpieb_tools_copy_error)) }
            if (by.isNotEmpty()) HandbookWords(by, Modifier.padding(top = 8.dp))
        }
    }
}

/** Who made the calls, by the name each program gives itself. */
@Composable
private fun ToolsCallers(reply: ToolsReply) {
    if (reply.agents.isEmpty()) return
    val whole = maxOf(reply.calls?.calls ?: 0L, reply.agents.sumOf { it.calls }).coerceAtLeast(1L)
    HandbookPart(stringResource(Res.string.magpie_tools_callers_title), count = reply.agents.size, line = stringResource(Res.string.magpie_tools_callers_hint)) {
        reply.agents.forEach { a ->
            val part = a.calls.toDouble() / whole
            HandbookRow(
                a.agent,
                line = if (a.hermesLikely) stringResource(Res.string.moon_magpieb_tools_likely).replaceFirstChar { it.uppercase() } else null,
                figure = toolsCalls(a.calls),
                share = part,
                under = trafficRate(part),
                mark = { World(a.agent, size = 42.dp) },
            )
        }
    }
}

// The tools.

@Composable
private fun toolsSortLabel(sort: ToolsSort): String = stringResource(
    when (sort) {
        ToolsSort.Calls -> Res.string.magpie_tools_calls_label
        ToolsSort.Failed -> Res.string.magpie_tools_failed
        ToolsSort.Median -> Res.string.magpie_tools_median
        ToolsSort.Last -> Res.string.magpie_tools_last_call_label
    },
)

/** The id of the server a tool is on. */
private val ToolsToolRow.serverId: String get() = key.removeSuffix("/" + tool.name)

/** Every tool that was called, on whichever server, in the order of what one wants to know. A tap opens its server. */
@Composable
private fun ToolsList(rows: List<ToolsToolRow>, onOpen: (String) -> Unit) {
    if (rows.isEmpty()) return
    val find = rememberTextFieldState()
    val needle = find.text.toString()
    var sort by rememberSaveable { mutableStateOf(ToolsSort.Calls) }
    var shown by remember(needle) { mutableIntStateOf(TOOLS_FIRST) }
    val list = remember(rows, sort, needle) { toolsSortedRows(rows, sort, needle) }
    val whole = rows.sumOf { it.tool.calls }
    HandbookPart(
        stringResource(Res.string.magpie_tools_tools_title),
        count = rows.size,
        line = stringResource(Res.string.magpie_tools_tools_hint),
        end = if (rows.size < 2) null else ({ HandbookOrder(ToolsSort.entries, sort, { sort = it }, { toolsSortLabel(it) }) }),
    ) {
        if (rows.size >= TOOLS_SEARCHED) LunaHermesFind(find, stringResource(Res.string.magpie_tools_find_tool), Modifier.padding(vertical = 4.dp))
        if (list.isEmpty()) {
            HandbookWords(stringResource(Res.string.magpie_tools_nothing_matches, needle.trim()))
        } else if (needle.isNotBlank()) {
            HandbookWords(pluralStringResource(Res.plurals.magpie_tools_tools_match, list.size, list.size), ink = Theme[colors][textTertiary])
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val some = list.take(shown)
            if (maxWidth >= 700.dp) ToolsTable(some, sort, { sort = it }, onOpen)
            else Column { some.forEach { r -> ToolsToolLine(r.tool, sort, whole, server = r.server) { onOpen(r.serverId) } } }
        }
        HandbookNext(minOf(shown, list.size), list.size, TOOLS_NEXT) { shown += TOOLS_NEXT }
    }
}

/**
 * A tool's line: at its end what the list is in the order of, under its name the rest of what counts, and in [wrong] what
 * its last failure said. [whole] is what its calls are a part of; a [server] is named where the list is of several.
 */
@Composable
private fun ToolsToolLine(t: ToolsTool, sort: ToolsSort, whole: Long, server: String? = null, wrong: String? = null, onClick: (() -> Unit)? = null) {
    val part = if (whole > 0) t.calls.toDouble() / whole else null
    val failed = stringResource(Res.string.magpie_tools_n_failed, magpieCount(t.failed))
    val facts = listOfNotNull(
        server,
        if (sort == ToolsSort.Calls) null else toolsCalls(t.calls),
        if (sort == ToolsSort.Median) null else stringResource(Res.string.magpie_tools_median_of, toolsTime(t.p50)),
        if (sort == ToolsSort.Failed || t.failed <= 0) null else failed,
        if (sort == ToolsSort.Last || t.last.isBlank()) null else magpieAgo(t.last),
    ).joinToString(", ")
    HandbookRow(
        t.name,
        // A server's name is written as it is; the page's own words begin a line with a capital.
        line = if (server == null) facts.replaceFirstChar { it.uppercase() } else facts,
        lines = 3,
        figure = when (sort) {
            ToolsSort.Calls -> toolsCalls(t.calls)
            ToolsSort.Failed -> trafficRate(t.failRate)
            ToolsSort.Median -> toolsTime(t.p50)
            ToolsSort.Last -> null
        },
        tone = if (sort == ToolsSort.Failed && t.failed > 0) MagpieTone.Bad else MagpieTone.Neutral,
        stamp = if (sort == ToolsSort.Last && t.last.isNotBlank()) magpieAgo(t.last) else null,
        share = if (sort == ToolsSort.Calls) part else null,
        under = when (sort) {
            ToolsSort.Calls -> part?.let(::trafficRate)
            ToolsSort.Failed -> failed
            ToolsSort.Median -> if (t.p95 > 0) stringResource(Res.string.magpie_tools_p95_within, toolsTime(t.p95)) else null
            ToolsSort.Last -> null
        },
        trouble = wrong,
        onClick = onClick,
    )
}

/** The columns of the wide table after the name; the one without an order is the time 95 of 100 calls took at most. */
private val TOOL_COLUMNS = listOf(ToolsSort.Calls, ToolsSort.Failed, ToolsSort.Median, null, ToolsSort.Last)

/** The same list where there is room for all of its figures: one line a tool, a column for each, a tap on its head to sort. */
@Composable
private fun ToolsTable(rows: List<ToolsToolRow>, sort: ToolsSort, onSort: (ToolsSort) -> Unit, onOpen: (String) -> Unit) {
    val gap = Arrangement.spacedBy(12.dp)
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = HandbookInset), horizontalArrangement = gap) {
            MagpieHeadCell(stringResource(Res.string.magpie_tools_tool), Modifier.weight(TOOL_COLUMN), end = false)
            TOOL_COLUMNS.forEach { by ->
                MagpieHeadCell(
                    if (by == null) "95%" else toolsSortLabel(by),
                    Modifier.weight(1f),
                    sorted = by == sort,
                    onSort = if (by == null) null else ({ onSort(by) }),
                )
            }
        }
        rows.forEach { r ->
            val t = r.tool
            MagpieDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .magpieKey { onOpen(r.serverId) }
                    .heightIn(min = maxOf(40.dp, MinTouchTarget))
                    .padding(horizontal = LunaRowInset, vertical = 6.dp),
                horizontalArrangement = gap,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(TOOL_COLUMN)) {
                    Text(t.name, style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.Medium), color = Theme[colors][text], maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.server, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TOOL_COLUMNS.forEach { by ->
                    ToolsCell(
                        when (by) {
                            ToolsSort.Calls -> magpieCount(t.calls)
                            ToolsSort.Failed -> if (t.failed > 0) "${magpieCount(t.failed)} (${trafficRate(t.failRate)})" else "0"
                            ToolsSort.Median -> toolsTime(t.p50)
                            ToolsSort.Last -> if (t.last.isBlank()) "—" else magpieAgo(t.last)
                            null -> if (t.p95 > 0) magpieDuration(t.p95) else "—"
                        },
                        when {
                            by == ToolsSort.Failed && t.failed > 0 -> Theme[colors][danger]
                            by == sort -> Theme[colors][text]
                            else -> Theme[colors][textSecondary]
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.ToolsCell(words: String, ink: Color) {
    Text(words, style = Theme[typography][bodySmall].magpieFigures(), color = ink, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f))
}

// Web search.

/** How a web search is answered: whom Magpie asks and in which order, by what settings, and which search APIs there are. */
@Composable
private fun ToolsSearching(s: ToolsSearch, dashboardUrl: String, open: Boolean, onToggle: () -> Unit) {
    // A backend of Hermes's own answers it without Magpie: what follows is then about the other apps.
    val own = s.hermes.backend.takeIf { it.isNotBlank() && it != "magpie" }
    val kept = if (s.hermes.cacheMin > 0) stringResource(Res.string.magpie_tools_search_cache, s.hermes.cacheMin.toInt()) else stringResource(Res.string.magpie_tools_search_no_cache)
    val trouble = toolsSearchTrouble(s)
    val on = s.apisOn
    val off = s.apisOff
    val keyed = on.count { it.key == "set" }
    val keySet = stringResource(Res.string.magpie_tools_key_set_note)
    val asides = listOfNotNull(
        if (off.isEmpty()) null else stringResource(Res.string.moon_magpieb_search_off, off.joinToString(", ") { if (it.key == "set") "${it.name} $keySet" else it.name }),
        if (s.relays.isEmpty()) null else stringResource(Res.string.magpie_tools_search_relays, s.relays.joinToString(", ")),
        if (s.leftOut > 0) pluralStringResource(Res.plurals.magpie_tools_search_left_out, handbookMany(s.leftOut), handbookMany(s.leftOut)) else null,
    )
    HandbookPart(stringResource(Res.string.magpie_tools_search_title), line = stringResource(Res.string.moon_magpieb_search_hint)) {
        if (own != null) HandbookWords(stringResource(Res.string.magpie_tools_search_own_notice, own))
        if (s.mode == "off") {
            HandbookWords(stringResource(Res.string.magpie_tools_search_off))
            if (trouble != null) HandbookWords(trouble, ink = Theme[colors][eclipse])
        }
        ToolsSearchSteps(s, own != null, kept, trouble)
        HandbookFacts(
            listOfNotNull(
                own?.let { HandbookFact(stringResource(Res.string.magpie_tools_hermes), stringResource(Res.string.magpie_tools_search_own, it), kept.replaceFirstChar { c -> c.uppercase() }) },
                HandbookFact(stringResource(Res.string.magpie_tools_search_results), magpieCount(s.count)),
                HandbookFact(stringResource(Res.string.magpie_tools_search_reader), s.reader.ifBlank { stringResource(Res.string.magpie_tools_search_own_fetch) }),
                HandbookFact(
                    stringResource(Res.string.magpie_tools_search_models_alone),
                    stringResource(if (s.allModels) Res.string.magpie_tools_search_use_magpie else Res.string.magpie_tools_search_use_own),
                ),
                HandbookFact(stringResource(Res.string.magpie_tools_search_fetch), stringResource(if (s.fetch) Res.string.magpie_tools_on else Res.string.magpie_tools_off)),
            ),
            Modifier.padding(vertical = 8.dp),
        )
        if (on.isNotEmpty()) {
            HandbookFold(
                stringResource(if (s.mix == "all") Res.string.magpie_tools_search_apis_all else Res.string.magpie_tools_search_apis_order),
                open = open,
                onToggle = onToggle,
                count = on.size,
                line = if (keyed > 0) stringResource(Res.string.magpie_tools_n_with_key, keyed) else null,
            ) { ToolsSearchApis(on, joined = s.mix != "all") }
        }
        if (asides.isNotEmpty()) HandbookWords(asides.joinToString("\n"), ink = Theme[colors][textTertiary])
        HandbookOut(dashboardUrl, "settings", words = stringResource(Res.string.moon_magpieb_search_out))
    }
}

/** Why the provider picked to search doesn't: its last search failed, or Magpie can't use it and picks another; null where it does. */
@Composable
private fun toolsSearchTrouble(s: ToolsSearch): String? {
    val failed = s.failed
    return listOfNotNull(
        if (failed == null) null else stringResource(
            Res.string.magpie_tools_search_failed,
            s.provider.ifBlank { stringResource(Res.string.magpie_tools_search_the_provider) },
            failed.why + if (failed.instead.isBlank()) "" else stringResource(Res.string.magpie_tools_search_instead, failed.instead),
        ),
        if (s.unused.isBlank()) null else stringResource(Res.string.magpie_tools_search_unused, s.unused),
    ).joinToString("\n").ifEmpty { null }
}

/** One of those a search is put to: its [name], [how] it came to be asked, whether it can answer, and what kept it from that. */
private class ToolsAsked(val name: String, val how: String, val ready: Boolean, val trouble: String? = null)

/** The way of a search as steps: who asks (Hermes, or only [others] where it searches by itself), whom Magpie asks first, and whom when that fails. */
@Composable
private fun ToolsSearchSteps(s: ToolsSearch, others: Boolean, kept: String, trouble: String?) {
    val named = s.mode == "named"
    val provider = if (s.mode == "off") null else ToolsAsked(
        if (named) s.provider.ifBlank { stringResource(Res.string.magpie_tools_search_the_provider) }
        else s.auto.ifBlank { stringResource(Res.string.magpie_tools_search_none_can).replaceFirstChar { it.uppercase() } },
        stringResource(if (named) Res.string.magpie_tools_search_picked else Res.string.magpie_tools_search_magpie_picks),
        ready = named || s.auto.isNotBlank(),
        trouble = trouble,
    )
    val on = s.apisOn.size
    val apis = ToolsAsked(
        stringResource(Res.string.magpie_tools_search_apis),
        if (on == 0) stringResource(Res.string.magpie_tools_none) else listOf(
            stringResource(Res.string.magpie_tools_n_on, on),
            stringResource(if (s.mix == "all") Res.string.magpie_tools_search_all_at_once else Res.string.magpie_tools_search_in_order),
        ).joinToString(", "),
        ready = on > 0,
    )
    val order = if (s.apisFirst) listOfNotNull(apis, provider) else listOfNotNull(provider, apis)
    val through = stringResource(Res.string.magpie_tools_search_through_magpie)
    Column(Modifier.padding(horizontal = HandbookInset, vertical = 4.dp)) {
        HandbookStep(1f, before = false) {
            if (others) {
                HandbookStepWords(stringResource(Res.string.magpie_tools_your_apps), line = through)
            } else {
                val way = if (s.hermes.backend.isBlank()) stringResource(Res.string.magpie_tools_search_default) else through
                HandbookStepWords(stringResource(Res.string.magpie_tools_hermes), line = "$way, $kept")
            }
        }
        order.forEachIndexed { i, a ->
            val place = stringResource(if (i == 0) Res.string.magpie_tools_search_first else Res.string.magpie_tools_search_then)
            ToolsStep(a.ready, a.trouble, before = true, after = i < order.lastIndex) {
                HandbookStepWords(a.name, line = "$place, ${a.how}", trouble = a.trouble, dim = !a.ready)
            }
        }
    }
}

/** A step of the search: its moon is lit where the step can answer, copper where something keeps it from that, dark where nothing is there to ask. */
@Composable
private fun ToolsStep(ready: Boolean, trouble: String?, before: Boolean, after: Boolean, content: @Composable ColumnScope.() -> Unit) = HandbookStep(
    if (ready || trouble != null) 1f else 0f,
    tone = if (trouble != null) PhaseTone.NeedsYou else if (ready) PhaseTone.Lit else PhaseTone.Quiet,
    before = before,
    after = after,
    content = content,
)

/** The search APIs that are on, [joined] as steps where they are asked one after another. */
@Composable
private fun ToolsSearchApis(on: List<ToolsSearchApi>, joined: Boolean) {
    Column(Modifier.padding(horizontal = HandbookInset)) {
        on.forEachIndexed { i, api ->
            val key = when (api.key) {
                "set" -> stringResource(Res.string.magpie_tools_key_set)
                "sign-in" -> stringResource(Res.string.magpie_tools_key_sign_in)
                "missing" -> stringResource(Res.string.magpie_tools_key_missing)
                "not needed" -> ""
                else -> api.key
            }.replaceFirstChar { it.uppercase() }
            val trouble = key.takeIf { api.key == "missing" }
            ToolsStep(api.ready, trouble, before = joined && i > 0, after = joined && i < on.lastIndex) {
                HandbookStepWords(api.name, line = if (trouble == null) key else null, trouble = trouble, dim = !api.ready)
            }
        }
    }
}

// The hub, and what Hermes itself is set to.

/** Magpie's tool hub: whether it's on, how it hands its tools out, and where apps reach it. */
@Composable
private fun ToolsHubPart(hub: ToolsHub?) {
    HandbookPart(
        stringResource(Res.string.magpie_tools_hub_title),
        line = stringResource(Res.string.magpie_tools_hub_hint),
        end = if (hub == null) null else ({
            StatusDot(if (hub.on) Status.Ok else Status.Neutral, stringResource(if (hub.on) Res.string.magpie_tools_on else Res.string.magpie_tools_off))
        }),
    ) {
        if (hub == null) {
            HandbookWords(stringResource(Res.string.magpie_tools_hub_unknown))
        } else {
            HandbookWords(
                listOfNotNull(
                    stringResource(if (hub.on) Res.string.magpie_tools_hub_fact_on else Res.string.magpie_tools_hub_fact_off),
                    if (hub.onDemandOver > 0) stringResource(Res.string.magpie_tools_hub_fact_on_demand, handbookMany(hub.onDemandOver)) else null,
                    stringResource(if (hub.code) Res.string.magpie_tools_hub_fact_code_on else Res.string.magpie_tools_hub_fact_code_off),
                    if (hub.hermesUses) stringResource(Res.string.moon_magpieb_hub_hermes) else null,
                    if (hub.findsItself.isEmpty()) null else stringResource(Res.string.magpie_tools_hub_fact_apps, hub.findsItself.joinToString(", ")),
                ).joinToString(" "),
            )
            HandbookLines(Modifier.padding(top = 6.dp)) { HandbookCode(stringResource(Res.string.moon_admin_address), hub.path.ifBlank { HUB_PATH }) }
        }
    }
}

/** The MCP servers in Hermes's own settings: how it reaches each, and which of its tools it may use. */
@Composable
private fun ToolsHermes(servers: List<ToolsHermesServer>) {
    HandbookPart(
        stringResource(Res.string.magpie_tools_hermes_own),
        count = servers.size.takeIf { it > 0 },
        line = stringResource(Res.string.magpie_tools_hermes_own_hint),
    ) {
        if (servers.isEmpty()) HandbookWords(stringResource(Res.string.magpie_tools_hermes_none))
        servers.forEach { h ->
            val include = h.include
            val about = listOfNotNull(
                stringResource(
                    when {
                        h.hub -> Res.string.magpie_tools_via_hub
                        h.via == "magpie" -> Res.string.magpie_tools_via_magpie
                        h.via == "remote" -> Res.string.magpie_tools_via_remote
                        else -> Res.string.magpie_tools_via_local
                    },
                ),
                h.transport.ifBlank { null },
                when {
                    include != null -> pluralStringResource(Res.plurals.magpie_tools_only_allowed, include.size, include.size)
                    h.hub -> stringResource(Res.string.magpie_tools_every_hub_tool)
                    else -> null
                },
                if (h.exclude > 0) stringResource(Res.string.magpie_tools_n_blocked, handbookMany(h.exclude)) else null,
                if (h.enabled) null else stringResource(Res.string.moon_magpieb_switched_off),
            ).joinToString(", ")
            HandbookRow(
                h.name,
                line = listOf(about, include?.let { handbookNames(it) }.orEmpty()).filter { it.isNotEmpty() }.joinToString("\n"),
                lines = 6,
                dim = !h.enabled,
                mark = {
                    World(h.name, Modifier.alpha(if (h.enabled) 1f else 0.5f), size = 42.dp, mark = if (h.enabled) null else WorldMark(0f, PhaseTone.Quiet))
                },
            )
        }
    }
}

// The servers Magpie features.

/** What a featured server is picked by; one without an id goes by its title. */
private val ToolsCatalogItem.key: String get() = id.ifBlank { title }

@Composable
private fun toolsFilterLabel(filter: ToolsCatalogFilter): String = stringResource(
    when (filter) {
        ToolsCatalogFilter.NotAdded -> Res.string.magpie_tools_filter_new
        ToolsCatalogFilter.All -> Res.string.magpie_tools_filter_all
        ToolsCatalogFilter.Added -> Res.string.magpie_tools_filter_added
    },
)

/** Whether a featured server is added, who makes it, what kind it is, and whether it takes a key. */
@Composable
private fun toolsMaking(c: ToolsCatalogItem): String = listOfNotNull(
    if (c.added) stringResource(Res.string.moon_magpieb_added) else null,
    c.makerShown,
    c.kind.ifBlank { null },
    if (c.needsKey) stringResource(Res.string.magpie_tools_needs_key) else null,
).joinToString(", ")

@Composable
private fun ToolsCatalogueWorld(c: ToolsCatalogItem, size: Dp) = World(c.key, size = size, mark = if (c.added) WorldMark(1f, PhaseTone.Lit) else null)

/** The servers Magpie features, to search and narrow; a tap opens one, from where it's added in Magpie. */
@Composable
private fun ToolsCatalogue(reply: ToolsReply, onOpen: (String) -> Unit) {
    val all = reply.catalog
    val find = rememberTextFieldState()
    val needle = find.text.toString()
    var filter by rememberSaveable { mutableStateOf(ToolsCatalogFilter.NotAdded) }
    var shown by remember(filter, needle) { mutableIntStateOf(TOOLS_FIRST) }
    val list = remember(all, filter, needle) { toolsFilterCatalog(all, filter, needle) }
    val about = listOfNotNull(
        stringResource(Res.string.moon_magpieb_catalog_line, all.count { it.added }, all.size),
        if (reply.catalogTotal > 0) stringResource(Res.string.moon_magpieb_catalog_market, magpieCount(reply.catalogTotal)) else null,
    ).joinToString(" ")
    HandbookPart(stringResource(Res.string.magpie_tools_catalog_title), line = about) {
        LunaHermesFind(find, stringResource(Res.string.magpie_tools_search_servers), Modifier.padding(vertical = 4.dp))
        MagpieChoices(ToolsCatalogFilter.entries, filter, { filter = it }, { toolsFilterLabel(it) })
        if (list.isEmpty()) {
            HandbookWords(
                when {
                    needle.isNotBlank() -> stringResource(Res.string.magpie_tools_nothing_matches, needle.trim())
                    filter == ToolsCatalogFilter.Added -> stringResource(Res.string.magpie_tools_none_added)
                    else -> stringResource(Res.string.magpie_tools_all_added)
                },
            )
        }
        TrafficGrid(list.take(shown), minWidth = 340.dp, maxPerRow = 2, rowSpacing = 0.dp) { c, each ->
            HandbookRow(
                c.title,
                each,
                line = listOf(toolsMaking(c), c.description).filter { it.isNotBlank() }.joinToString("\n"),
                lines = 4,
                stamp = if (c.users > 0) stringResource(Res.string.magpie_tools_users, magpieCount(c.users)) else null,
                onClick = { onOpen(c.key) },
                mark = { ToolsCatalogueWorld(c, 42.dp) },
            )
        }
        HandbookNext(minOf(shown, list.size), list.size, TOOLS_NEXT) { shown += TOOLS_NEXT }
    }
}

/** The page of a featured server: what it's for, how many use it, and its homepage. */
@Composable
internal fun MagpieToolsCataloguePage(c: ToolsCatalogItem) {
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(c.title, subtitle = toolsMaking(c).ifEmpty { null }, leading = { ToolsCatalogueWorld(c, 44.dp) })
        HandbookLeaf {
            HandbookSays(c.description.ifBlank { stringResource(Res.string.magpie_tools_no_description) })
            if (c.users > 0) HandbookWords(stringResource(Res.string.magpie_tools_users, magpieCount(c.users)))
            if (c.homepage.startsWith("http://") || c.homepage.startsWith("https://")) {
                MagpieLink(
                    stringResource(Res.string.magpie_tools_open_homepage, c.title),
                    { runCatching { uri.openUri(c.homepage) } },
                    Modifier.padding(horizontal = HandbookInset),
                    icon = Glyphs.ExternalLink,
                )
            }
        }
    }
}

/** The page's foot: where the rest of what Magpie gives an agent is, and when this was read. */
@Composable
private fun ToolsFoot(fetchedAt: String?) {
    val magpie = LocalMagpie.current
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        HandbookWords(stringResource(Res.string.magpie_tools_library_note), ink = Theme[colors][textTertiary])
        if (magpie != null) MagpieLink(stringResource(Res.string.magpie_tools_open_library), { magpie.select(MagpieTab.Library) }, Modifier.padding(horizontal = HandbookInset))
        MagpieUpdated(fetchedAt, Modifier.padding(horizontal = HandbookInset, vertical = 6.dp))
    }
}
