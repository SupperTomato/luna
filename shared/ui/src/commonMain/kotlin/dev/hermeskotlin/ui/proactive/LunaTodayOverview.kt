package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.cron.CronApi
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.inbox.InboxLinks
import dev.hermeskotlin.core.inbox.InboxStore
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.proactive.ProactiveBriefItem
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Activity
import dev.hermeskotlin.designsystem.icons.AppWindow
import dev.hermeskotlin.designsystem.icons.BellRing
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.LayoutDashboard
import dev.hermeskotlin.designsystem.icons.Lightbulb
import dev.hermeskotlin.designsystem.icons.Sunrise
import dev.hermeskotlin.designsystem.icons.Target
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.home.lunaMoonLine
import dev.hermeskotlin.ui.home.reach
import dev.hermeskotlin.ui.inbox.LunaFeedEdge
import dev.hermeskotlin.ui.inbox.LunaFeedHeader
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.LunaFeedLabel
import dev.hermeskotlin.ui.inbox.LunaFeedLine
import dev.hermeskotlin.ui.inbox.lunaFeedKey
import dev.hermeskotlin.ui.inbox.lunaFeedPadding
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.readableScheduleText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** A job that runs later today: its name, when (epoch seconds) and how often. */
internal data class TodayComingUp(val id: String, val name: String, val at: Double, val schedule: String)

/**
 * The jobs due to run between [nowMillis] and the end of the local day ([endOfDayMillis]), soonest first, at most
 * [max]: enabled, not paused, with a next run the gateway gave.
 */
internal fun todayComingUp(
    jobs: List<CronJob>,
    nowMillis: Long,
    endOfDayMillis: Long,
    max: Int = 5,
): List<TodayComingUp> = jobs
    .filter { it.enabled && !it.paused }
    .mapNotNull { job -> job.nextRunEpochSeconds?.let { TodayComingUp(job.id, job.displayName, it, job.scheduleDisplay) } }
    .filter { it.at * 1000 >= nowMillis && it.at * 1000 < endOfDayMillis }
    .sortedBy { it.at }
    .take(max)

/** The end of the local day that [nowMillis] is in, as epoch milliseconds. */
internal fun todayEndOfDay(nowMillis: Long): Long {
    val m = localMoment(nowMillis)
    return nowMillis + ((24L * 60 - (m.hour * 60 + m.minute)) * 60_000L) - (nowMillis % 60_000L)
}

/**
 * The page's name is the day's, and under it stand the date and, while the app follows the real Moon, what tonight's looks
 * like.
 */
@Composable
internal fun TodayHeader(onBack: () -> Unit, nowMillis: Long = proactiveNow()) {
    val now = localMoment(nowMillis)
    val month = stringArrayResource(Res.array.journey_months).getOrNull(now.month - 1) ?: TimeWords.current.monthsShort[now.month - 1]
    val date = stringResource(Res.string.moon_feed_month_day, month, now.day)
    LunaFeedHeader(
        TimeWords.current.weekdays[now.dayOfWeek - 1],
        onBack,
        subtitle = if (LocalLunaSky.current.realMoon) stringResource(Res.string.moon_feed_date_and_moon, date, lunaMoonLine(rememberShownMoon(), nowMillis)) else date,
    )
}

/**
 * The overview: the day as it stands and the ways into Today's own pages. Reads the gateway's jobs and the brief once as it
 * opens; the reports are those the Inbox keeps on this device anyway.
 */
@Composable
internal fun TodayOverview(gateway: GatewayUrl, profile: String?, opener: ProactiveOpener, onBack: () -> Unit, onOpen: (TodayTab) -> Unit) {
    val cron = remember { proactiveKoin<CronApi>() }
    val inbox = remember { proactiveKoin<InboxStore>() }
    val links = remember { proactiveKoin<InboxLinks>() }
    // The Moon goes on along its path while the page is open.
    val nowMillis by produceState(proactiveNow()) {
        while (true) {
            delay(MINUTE - value % MINUTE)
            value = proactiveNow()
        }
    }
    var jobs by remember(gateway) { mutableStateOf<List<CronJob>>(emptyList()) }
    LaunchedEffect(gateway) { (cron?.jobs(gateway) as? ApiResult.Success)?.let { jobs = it.value } }
    val brief = remember(gateway) { mutableStateOf<BriefTabState>(BriefTabState.Loading) }
    val written = (brief.value as? BriefTabState.Ready)?.brief
    val kept = remember { inbox?.state ?: MutableStateFlow(InboxStore.Snapshot()) }.collectAsState().value
    val reports = if (inbox?.bound == gateway.value) kept else InboxStore.Snapshot()
    val day = remember(nowMillis / MINUTE, written, jobs, reports) { todayDay(nowMillis, written, jobs, reports.runs, reports.groups::nameOf) }
    val desktop = LocalDesktopLayout.current
    Column(Modifier.fillMaxSize()) {
        // On a phone the page's name goes up with what is under it. On a desktop it stays, and its way back with it.
        if (desktop) TodayHeader(onBack, nowMillis)
        TodayOverviewView(
            day,
            onOpen = onOpen,
            brief = { TodayBriefView(gateway, profile, opener, brief, day, onReadAll = { onOpen(TodayTab.Brief) }) },
            modifier = Modifier.weight(1f),
            head = if (desktop) null else ({ TodayHeader(onBack, nowMillis) }),
            recap = { ProactiveOverviewStrip(gateway, profile, waiting = emptyList(), pane = false) },
            onOpenReport = links?.let { to -> { key: String -> to.open(key) } },
        )
    }
}

private const val MINUTE = 60_000L

/**
 * The overview from its parts, for the page and for pictures of it: the [day] as the Moon's path, the words that say what it
 * holds with what is still to come ([brief]), what Hermes did, the summary across bots ([recap]), and Today's own pages.
 */
@Composable
internal fun TodayOverviewView(
    day: TodayDay,
    onOpen: (TodayTab) -> Unit,
    brief: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** The page's head, where it goes up with the page. */
    head: (@Composable () -> Unit)? = null,
    recap: @Composable () -> Unit = {},
    /** Opens a report in the Inbox, by its key; null where there is no Inbox to open. */
    onOpenReport: ((String) -> Unit)? = null,
) {
    Column(modifier.fillMaxSize().verticalScrollWithBar().padding(lunaFeedPadding(top = 0.dp))) {
        if (head != null) Box(Modifier.reach(LunaFeedEdge, LunaFeedEdge)) { head() }
        TodayMoonPath(day, Modifier.reach(LunaFeedEdge, LunaFeedEdge))
        brief()
        TodayDone(day.done, onOpenReport, onOpenBrief = { onOpen(TodayTab.Brief) })
        recap()
        TodayToolRows(onOpen)
    }
}

/**
 * What the day holds, in the page's serif: how much is left for the user and what the brief puts first, with the rest of
 * its words under it. Without a brief of today it is what comes next, as far as the gateway's jobs tell.
 */
@Composable
internal fun TodayWords(day: TodayDay) {
    val brief = day.brief
    val count = when {
        day.left > 0 -> stringArrayResource(Res.array.moon_feed_things_left).getOrNull(day.left - 1) ?: stringResource(Res.string.moon_feed_many_left, day.left)
        day.gone.isNotEmpty() -> stringResource(Res.string.moon_feed_none_left)
        else -> null
    }
    val next = day.ahead.firstOrNull()
    val said = brief?.headline ?: brief?.summary ?: when {
        next == null -> if (count == null) stringResource(Res.string.moon_feed_nothing_planned) else null
        else -> stringResource(if (next.item != null) Res.string.moon_feed_next_is else Res.string.moon_feed_hermes_runs, next.title, todayClock(next.minute))
    }
    Column(Modifier.widthIn(max = TodayWordsMost).fillMaxWidth().padding(start = LunaFeedInset, end = LunaFeedInset, top = 6.dp)) {
        Text(
            listOfNotNull(count, said).joinToString(" "),
            style = Theme[typography][heading].copy(fontSize = 23.sp, lineHeight = 31.sp),
            color = Theme[colors][text],
        )
        // Without a headline the summary is what the serif says already.
        brief?.takeIf { it.headline != null }?.summary?.let {
            Text(it, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** The width of Today's words: a line of a book is not as long as a desktop's pane is wide. */
internal val TodayWordsMost = 620.dp

/**
 * What is still to come, soonest first: the user's own things, which open a chat about them ([onDiscuss]), and in earthshine
 * the jobs Hermes sees to alone.
 */
@Composable
internal fun TodayAhead(things: List<TodayThing>, onDiscuss: ((ProactiveBriefItem) -> Unit)?) {
    if (things.isEmpty()) return
    LunaFeedLabel(stringResource(Res.string.moon_feed_still_to_come), Modifier.padding(top = 8.dp))
    for (thing in things) key(thing.id) {
        val item = thing.item
        LunaFeedLine(
            todayLedgerClock(thing.minute),
            thing.title,
            modifier = if (item != null && onDiscuss != null) Modifier.lunaFeedKey({ onDiscuss(item) }, label = stringResource(Res.string.proactive_discuss)) else Modifier,
            mark = if (item == null) ({ PhaseMark(ALONE_LIT, tone = PhaseTone.Working) }) else null,
        ) {
            val said = if (item != null) thing.detail else jobWords(thing.schedule)
            if (!said.isNullOrBlank()) Text(said, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** How a job runs: how often, and that nobody needs to be there. */
@Composable
private fun jobWords(schedule: String?): String =
    if (schedule.isNullOrBlank()) stringResource(Res.string.moon_feed_runs_alone) else stringResource(Res.string.moon_feed_runs_alone_on, readableScheduleText(schedule))

/** The mark of what runs by itself: a thin moon in earthshine. */
private const val ALONE_LIT = 0.34f

/** What Hermes did today, the last first: a report is read in the Inbox, the brief on its own page. */
@Composable
private fun TodayDone(things: List<TodayThing>, onOpenReport: ((String) -> Unit)?, onOpenBrief: () -> Unit) {
    if (things.isEmpty()) return
    LunaFeedLabel(stringResource(Res.string.moon_feed_done_by_hermes), Modifier.padding(top = 8.dp))
    for (thing in things) key(thing.id) {
        val open = when {
            thing.isBrief -> onOpenBrief
            thing.report != null && onOpenReport != null -> ({ onOpenReport(thing.report) })
            else -> null
        }
        val said = thing.detail?.takeIf { it.isNotBlank() }
        LedgerRow(
            time = todayLedgerClock(thing.minute),
            title = thing.title,
            modifier = if (open != null) Modifier.lunaFeedKey(open, label = stringResource(Res.string.inbox_read_named, thing.title)) else Modifier,
            detail = when {
                !thing.failed -> said
                said == null -> stringResource(Res.string.inbox_failed)
                // A job without a report says itself what went wrong.
                thing.report == null -> said
                else -> stringResource(Res.string.moon_feed_failed_because, said)
            },
            detailColor = Theme[colors][if (thing.failed) danger else textTertiary],
            gutter = LunaFeedInset,
        )
    }
}

internal class TodayToolGroup(val title: StringResource, val tabs: List<TodayTab>)

internal val TodayToolGroups = listOf(
    TodayToolGroup(Res.string.obsidian_activity_planning, listOf(TodayTab.CheckIns, TodayTab.Goals, TodayTab.Ideas)),
    TodayToolGroup(Res.string.luna_today_more, listOf(TodayTab.Panels, TodayTab.Apps, TodayTab.Activity, TodayTab.Brief)),
)

/** The ways into Today's own pages, their symbols in the column where the lines above have their times. */
@Composable
private fun TodayToolRows(onOpen: (TodayTab) -> Unit) {
    for (group in TodayToolGroups) {
        LunaFeedLabel(stringResource(group.title), Modifier.padding(top = 8.dp))
        for (tab in group.tabs) LunaFeedLine(
            time = null,
            title = stringResource(tab.label),
            modifier = Modifier.lunaFeedKey({ onOpen(tab) }),
            lead = { UnstyledIcon(tab.mark, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(20.dp)) },
        ) { Text(stringResource(tab.about), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary]) }
    }
}

private val TodayTab.mark: ImageVector
    get() = when (this) {
        TodayTab.CheckIns -> Glyphs.BellRing
        TodayTab.Goals -> Glyphs.Target
        TodayTab.Ideas -> Glyphs.Lightbulb
        TodayTab.Panels -> Glyphs.LayoutDashboard
        TodayTab.Apps -> Glyphs.AppWindow
        TodayTab.Activity -> Glyphs.Activity
        TodayTab.Brief -> Glyphs.Sunrise
    }

private val TodayTab.about: StringResource
    get() = when (this) {
        TodayTab.CheckIns -> Res.string.luna_today_checkins_detail
        TodayTab.Goals -> Res.string.luna_today_goals_detail
        TodayTab.Ideas -> Res.string.luna_today_ideas_detail
        TodayTab.Panels -> Res.string.luna_today_panels_detail
        TodayTab.Apps -> Res.string.luna_today_apps_detail
        TodayTab.Activity -> Res.string.luna_today_activity_detail
        TodayTab.Brief -> Res.string.luna_today_brief_detail
    }
