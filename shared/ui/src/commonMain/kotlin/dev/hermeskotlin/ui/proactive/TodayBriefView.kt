package dev.hermeskotlin.ui.proactive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ComposeDraft
import dev.hermeskotlin.core.chat.DraftStart
import dev.hermeskotlin.core.cron.CronApi
import dev.hermeskotlin.core.cron.CronJob
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.proactive.ProactiveBrief
import dev.hermeskotlin.core.proactive.ProactiveBriefItem
import dev.hermeskotlin.core.proactive.ProactiveBriefJob
import dev.hermeskotlin.core.proactive.ProactiveBriefPlan
import dev.hermeskotlin.core.proactive.ProactiveBriefReader
import dev.hermeskotlin.core.proactive.ProactiveBriefSection
import dev.hermeskotlin.core.proactive.ProactiveStore
import dev.hermeskotlin.core.proactive.proactiveSummaryModel
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.ui.components.messageTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.inbox.LunaAskAir
import dev.hermeskotlin.ui.inbox.LunaAskFace
import dev.hermeskotlin.ui.inbox.LunaAskKey
import dev.hermeskotlin.ui.inbox.LunaAskKeys
import dev.hermeskotlin.ui.inbox.LunaAskPane
import dev.hermeskotlin.ui.inbox.LunaFeedInset
import dev.hermeskotlin.ui.inbox.LunaFeedLabel
import dev.hermeskotlin.ui.inbox.LunaFeedLine
import dev.hermeskotlin.ui.inbox.LunaFeedNotice
import dev.hermeskotlin.ui.inbox.LunaFeedSkeleton
import dev.hermeskotlin.ui.inbox.lunaFeedKey
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.readableScheduleText
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.Field
import dev.hermeskotlin.ui.settings.LunaGroupColumn
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What is known of the brief. */
internal sealed interface BriefTabState {
    data object Loading : BriefTabState
    data object Offline : BriefTabState

    /** No brief job on the gateway yet. */
    data object NoJob : BriefTabState
    data class Ready(val job: CronJob, val brief: ProactiveBrief?, val running: Boolean = false) : BriefTabState
}

/** The brief on a page of its own, whole: every part of it, and all that is said of each item. */
@Composable
internal fun TodayBriefPage(gateway: GatewayUrl, profile: String?, opener: ProactiveOpener, onBack: () -> Unit) {
    val held = remember(gateway) { mutableStateOf<BriefTabState>(BriefTabState.Loading) }
    TodaySubpage(TodayTab.Brief, onBack) { TodayBriefView(gateway, profile, opener, held) }
}

/**
 * The daily brief, read from the gateway into [held]: on its own page, or, with [day], as the part of Today that says what
 * the day holds. A tap on an item discusses it: a chat opens with the item quoted. The brief is written by an ordinary
 * cron job the user creates here, after a confirmation that says when it runs and that each run is a paid model turn.
 */
@Composable
internal fun TodayBriefView(
    gateway: GatewayUrl,
    profile: String?,
    opener: ProactiveOpener,
    held: MutableState<BriefTabState>,
    day: TodayDay? = null,
    /** Opens the brief on its own page, from Today; null there. */
    onReadAll: (() -> Unit)? = null,
) {
    val reader = remember { proactiveKoin<ProactiveBriefReader>() }
    val cron = remember { proactiveKoin<CronApi>() }
    val store = remember { proactiveKoin<ProactiveStore>() }
    val platform = remember { proactiveKoin<ProactivePlatform>() }
    val settings = rememberProactiveSettingsStore()?.settings?.value ?: AppSettings()
    val scope = rememberCoroutineScope()
    val voice = rememberProactiveReadAloud()
    var state by held
    var loads by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<ProactiveBriefPlan?>(null) }
    var plan by remember { mutableStateOf(ProactiveBriefPlan()) }
    var problem by remember { mutableStateOf<String?>(null) }
    if (reader == null || cron == null) return TodayNote(stringResource(Res.string.proactive_unavailable))

    suspend fun load() {
        state = when (val job = reader.job(gateway)) {
            is ApiResult.Success -> job.value?.let { BriefTabState.Ready(it, reader.latest(gateway, it)) } ?: BriefTabState.NoJob
            else -> BriefTabState.Offline
        }
        val brief = (state as? BriefTabState.Ready)?.brief
        if (brief != null && store != null) {
            store.updateWidget { it.copy(headline = brief.headline ?: brief.summary, rows = brief.widgetRows(), briefAt = ((brief.at ?: 0.0) * 1000).toLong()) }
            platform?.refreshWidgets()
        }
    }
    LaunchedEffect(gateway, loads) { load() }

    BriefStateView(
        state = state,
        plan = plan,
        problem = problem,
        onPlan = { plan = it },
        onCreate = { confirm = plan },
        onRetry = { loads++ },
        onRefresh = { s ->
            scope.launch {
                // Runs the job now (a paid turn the user asked for), then looks for its answer a while.
                if (cron.trigger(gateway, s.job.id, s.job.profile) !is ApiResult.Success) {
                    problem = null
                    loads++
                    return@launch
                }
                state = s.copy(running = true)
                val before = s.brief?.at
                repeat(REFRESH_POLLS) {
                    delay(REFRESH_POLL_MS)
                    val latest = reader.latest(gateway, s.job)
                    if (latest != null && latest.at != before) {
                        loads++
                        return@launch
                    }
                }
                loads++
            }
        },
        onDoIt = { job, item -> opener.open(job.profile, null, item.title, ComposeDraft(briefYes(item), start = DraftStart.Send)) },
        onDiscuss = { job, item -> opener.open(job.profile, null, item.title, ComposeDraft(briefQuote(item), start = DraftStart.Typing)) },
        play = { brief ->
            val spoken = listOfNotNull(brief.greeting, brief.headline, brief.summary).joinToString(". ")
            if (spoken.isNotBlank()) ProactivePlayButton(voice, "proactive-brief", spoken, gateway, profile)
        },
        onReadAll = onReadAll,
        day = day,
    )
    val pending = confirm
    if (pending != null) {
        Dialog(
            visible = true,
            onDismissRequest = { confirm = null },
            title = stringResource(Res.string.proactive_brief_confirm_title),
            message = stringResource(
                if (pending.evening) Res.string.proactive_brief_confirm_two else Res.string.proactive_brief_confirm_one,
                todayClock(pending.morningHour * 60), todayClock(pending.eveningHour * 60),
            ),
            actions = {
                Button(stringResource(Res.string.proactive_cancel), onClick = { confirm = null }, variant = ButtonVariant.Ghost)
                Button(stringResource(Res.string.proactive_create), onClick = {
                    confirm = null
                    scope.launch {
                        val made = cron.create(gateway, ProactiveBriefJob.draft(pending, settings.proactiveSummaryModel()))
                        problem = if (made is ApiResult.Success) null else (made as? ApiResult.Failed)?.message ?: made.toString()
                        if (made is ApiResult.Success) {
                            proactiveFollow(gateway, made.value.id)
                            state = BriefTabState.Ready(made.value, null)
                            loads++
                        }
                    }
                })
            },
        )
    }
}

/**
 * The brief from its state, for its page, for Today ([day]) and for pictures of either: its lines on their way, a way to try
 * again when the gateway can't be reached, how to have one written where there is none, else what it says. [play] draws
 * the key that reads it aloud (none in pictures).
 */
@Composable
internal fun BriefStateView(
    state: BriefTabState,
    plan: ProactiveBriefPlan,
    problem: String?,
    onPlan: (ProactiveBriefPlan) -> Unit,
    onCreate: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: (BriefTabState.Ready) -> Unit,
    onDoIt: (CronJob, ProactiveBriefItem) -> Unit,
    onDiscuss: (CronJob, ProactiveBriefItem) -> Unit,
    play: @Composable (ProactiveBrief) -> Unit = {},
    /** Opens the whole brief on a page of its own; without it this is that page. */
    onReadAll: (() -> Unit)? = null,
    day: TodayDay? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        TodayProblem(problem)
        when (state) {
            BriefTabState.Loading -> {
                WordsSkeleton()
                LunaFeedSkeleton(cards = 1, rows = 3, inset = false)
            }
            // What the day holds isn't known, so nothing is said of it.
            BriefTabState.Offline -> LunaFeedNotice(stringResource(Res.string.proactive_offline), stringResource(Res.string.proactive_retry), onRetry, Modifier.padding(top = 8.dp))
            BriefTabState.NoJob -> {
                if (day != null) {
                    TodayWords(day)
                    TodayAhead(day.ahead, onDiscuss = null)
                }
                BriefSetup(plan, onPlan = onPlan, onCreate = onCreate)
            }
            is BriefTabState.Ready -> {
                val refresh = { onRefresh(state) }
                val doIt = { item: ProactiveBriefItem -> onDoIt(state.job, item) }
                val discuss = { item: ProactiveBriefItem -> onDiscuss(state.job, item) }
                val brief = state.brief
                when {
                    day != null && day.brief == null -> {
                        TodayWords(day)
                        TodayAhead(day.ahead, onDiscuss = null)
                        // The last one is about a day gone by: it is there to be read, and says nothing here.
                        LunaFeedLabel(stringResource(Res.string.luna_today_brief_title), Modifier.padding(top = 8.dp))
                        BriefToCome(state, refresh, onReadAll.takeIf { brief != null })
                    }
                    brief == null -> BriefToCome(state, refresh, onReadAll = null)
                    else -> {
                        if (day != null) TodayWords(day) else BriefWords(brief)
                        BriefFoot(state, refresh) { play(brief) }
                        BriefDecisions(brief.decisions, whole = onReadAll == null, onDiscuss = discuss)
                        if (day != null) TodayAhead(day.ahead, onDiscuss = discuss)
                        BriefSections(brief, day, whole = onReadAll == null, onDoIt = doIt, onDiscuss = discuss)
                        if (onReadAll != null) ReadAll(onReadAll)
                    }
                }
            }
        }
    }
}

/** The day's words on their way, as the two lines of serif they mostly are. */
@Composable
private fun WordsSkeleton() {
    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(start = LunaFeedInset, end = LunaFeedInset, top = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Skeleton(Modifier.fillMaxWidth(0.94f).height(17.dp), CircleShape)
        Skeleton(Modifier.fillMaxWidth(0.58f).height(17.dp), CircleShape)
    }
}

/** How the brief opens on its own page: its greeting, what matters most in the page's serif, and the rest of its words. */
@Composable
private fun BriefWords(brief: ProactiveBrief) {
    Column(Modifier.widthIn(max = TodayWordsMost).fillMaxWidth().padding(horizontal = LunaFeedInset)) {
        brief.greeting?.let { Text(it, style = Theme[typography][eyebrow], color = Theme[colors][textTertiary], modifier = Modifier.padding(bottom = 4.dp)) }
        brief.headline?.let { Text(it, style = Theme[typography][dev.hermeskotlin.designsystem.heading].copy(fontSize = 23.sp, lineHeight = 31.sp), color = Theme[colors][text]) }
        brief.summary?.let { Text(it, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.padding(top = if (brief.headline != null) 8.dp else 0.dp)) }
    }
}

/** Under the brief's words: when they were written, and at the line's end the keys that read them out and have new ones written. */
@Composable
private fun BriefFoot(s: BriefTabState.Ready, onRefresh: () -> Unit, play: @Composable () -> Unit) {
    // The keys' glyphs stand on the margin, their targets reach past it.
    Row(Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(start = LunaFeedInset), verticalAlignment = Alignment.CenterVertically) {
        BriefStanding(s, Modifier.weight(1f).padding(vertical = 4.dp))
        play()
        if (!s.running) IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.proactive_brief_refresh), onClick = onRefresh)
    }
}

/** Where the brief's job stands: running, or when it last wrote one, and that it is paused while it is. */
@Composable
private fun BriefStanding(s: BriefTabState.Ready, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val at = s.brief?.at
        val style = Theme[typography][bodySmall]
        val quiet = Theme[colors][textTertiary]
        if (s.running) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PhaseMark(0.5f, tone = PhaseTone.Working)
                Text(stringResource(Res.string.proactive_brief_running), style = style, color = Theme[colors][textSecondary], modifier = Modifier.weight(1f))
            }
        } else if (at != null) {
            Text(stringResource(Res.string.proactive_brief_written, messageTime(at, uses24HourClock())), style = style, color = quiet)
        }
        if (s.job.paused) Text(stringResource(Res.string.moon_feed_brief_paused), style = style, color = quiet)
    }
}

/** The brief's part of the page until there is one of today: when its job writes the next, and the key to have it now. */
@Composable
private fun BriefToCome(s: BriefTabState.Ready, onRefresh: () -> Unit, onReadAll: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaFeedInset, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val words = stringResource(if (s.brief == null) Res.string.moon_feed_brief_waits else Res.string.moon_feed_brief_next, readableScheduleText(s.job.scheduleDisplay))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!s.running && !s.job.paused) Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            BriefStanding(s)
        }
        if (!s.running) Button(stringResource(Res.string.proactive_brief_refresh), onClick = onRefresh, variant = ButtonVariant.Secondary, size = ButtonSize.Small, modifier = Modifier.heightIn(min = MinTouchTarget))
    }
    if (onReadAll != null) ReadAll(onReadAll)
}

/** The way to the whole brief: words on the margin, as quiet as the lines they end. */
@Composable
private fun ReadAll(onReadAll: () -> Unit) {
    // A small key keeps 16dp round its words, 4 more than the margin is in.
    Button(
        stringResource(Res.string.luna_today_read_brief), onClick = onReadAll, variant = ButtonVariant.Ghost, size = ButtonSize.Small,
        modifier = Modifier.offset(x = LunaFeedInset - ButtonSize.Small.horizontalPadding).heightIn(min = MinTouchTarget),
    )
}

/** What the brief leaves for the user to decide, each on a pane as in the Inbox; answered in a chat about it. */
@Composable
private fun BriefDecisions(decisions: List<ProactiveBriefItem>, whole: Boolean, onDiscuss: (ProactiveBriefItem) -> Unit) {
    if (decisions.isEmpty()) return
    LunaFeedLabel(stringResource(Res.string.proactive_brief_needs_you), Modifier.padding(top = 8.dp, bottom = 6.dp))
    Column(verticalArrangement = Arrangement.spacedBy(LunaAskAir)) {
        decisions.forEachIndexed { i, item ->
            val clock = item.time?.let { time -> briefMinute(time)?.let { todayClock(it) } ?: time }
            LunaAskPane(
                title = item.title,
                where = listOfNotNull(item.detail, item.area?.asWord()?.takeIf { whole || item.detail == null }).joinToString("\n"),
                face = { World(item.area ?: ProactiveBriefJob.NAME, size = LunaAskFace, mark = WorldMark(1f, PhaseTone.NeedsYou)) },
                time = listOfNotNull(item.`when`, clock).joinToString(" "),
                lead = i == 0,
                whereLines = if (whole) Int.MAX_VALUE else 2,
            ) {
                LunaAskKeys { LunaAskKey(stringResource(Res.string.proactive_discuss), onClick = { onDiscuss(item) }, lit = i == 0) }
            }
        }
    }
}

/**
 * The brief's other items as lines under the names it gave its parts. On Today ([day]) those with a time stand on the day's
 * path and in its list already, and unless [whole] only the first few of the rest are there.
 */
@Composable
private fun BriefSections(brief: ProactiveBrief, day: TodayDay?, whole: Boolean, onDoIt: (ProactiveBriefItem) -> Unit, onDiscuss: (ProactiveBriefItem) -> Unit) {
    for (section in remember(brief, day, whole) { briefRest(brief, day?.placed.orEmpty(), if (whole) Int.MAX_VALUE else PREVIEW_ITEMS) }) key(section.id) {
        // On Today itself a part named "Today" would be the whole page.
        LunaFeedLabel(if (day != null && section.id == "today") stringResource(Res.string.moon_feed_also_today) else section.title, Modifier.padding(top = 8.dp))
        val timed = section.items.any { it.time != null }
        for (item in section.items) BriefItemLine(item, timed, whole, suggestion = section.id == "suggestions", onDoIt, onDiscuss)
    }
}

/** The parts of [brief] without its decisions and what is [placed] elsewhere, at most [most] items of them in all. */
internal fun briefRest(brief: ProactiveBrief, placed: Set<ProactiveBriefItem>, most: Int): List<ProactiveBriefSection> {
    var room = most
    return brief.sections.mapNotNull { section ->
        val items = section.items.filter { !it.decision && it !in placed }.take(room)
        room -= items.size
        if (items.isEmpty()) null else section.copy(items = items)
    }
}

/**
 * One item: its time in the column a part with times has, what it is, when it is due at the line's end, and what is said of
 * it. A suggestion says what Hermes would do, with the key that has it done.
 */
@Composable
private fun BriefItemLine(
    item: ProactiveBriefItem,
    timed: Boolean,
    whole: Boolean,
    suggestion: Boolean,
    onDoIt: (ProactiveBriefItem) -> Unit,
    onDiscuss: (ProactiveBriefItem) -> Unit,
) {
    val due = item.`when`
    val dueColor = Theme[colors][if (item.overdue) warning else textTertiary]
    // "Tomorrow" ends the line; words of any length go under it.
    val beside = due != null && due.length <= DUE_BESIDE
    LunaFeedLine(
        time = if (timed) item.time?.asClock().orEmpty() else null,
        title = item.title,
        modifier = Modifier.lunaFeedKey({ onDiscuss(item) }, label = stringResource(Res.string.proactive_discuss)),
        mark = if (due != null && beside) ({ Text(due, style = Theme[typography][caption], color = dueColor, singleLine = true) }) else null,
    ) {
        val quiet = Theme[typography][bodySmall]
        if (due != null && !beside) Text(due, style = quiet, color = dueColor)
        item.detail?.let { Text(it, style = quiet, color = Theme[colors][textTertiary], maxLines = if (whole) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis) }
        item.area?.let { Text(it.asWord(), style = Theme[typography][caption], color = Theme[colors][textMuted]) }
        val action = item.action
        if (suggestion && action != null) {
            Text(action, style = quiet, color = Theme[colors][textSecondary], modifier = Modifier.padding(top = 4.dp))
            Button(
                stringResource(Res.string.moon_feed_yes), onClick = { onDoIt(item) }, size = ButtonSize.Small, variant = ButtonVariant.Secondary,
                modifier = Modifier.padding(top = 8.dp).heightIn(min = MinTouchTarget),
            )
        }
    }
}

/** A brief item's time as the ledger's column has it; as the brief wrote it where that isn't a time. */
@Composable
private fun String.asClock(): String = briefMinute(this)?.let { todayLedgerClock(it) } ?: this

/** A part of life ("work") as a word by itself. */
private fun String.asWord(): String = replaceFirstChar { it.uppercase() }

/** How many of a brief's items Today shows beside its decisions and what has a time. */
private const val PREVIEW_ITEMS = 3
private const val DUE_BESIDE = 16

/** On the first run: what the brief is, when it is to be written (in the morning, and looking at tomorrow in the evening), and the key that sets it up. */
@Composable
private fun BriefSetup(plan: ProactiveBriefPlan, onPlan: (ProactiveBriefPlan) -> Unit, onCreate: () -> Unit) {
    val clocks = BRIEF_HOURS.associateWith { todayClock(it * 60) }
    Surface(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        LunaGroupColumn {
            Column(Modifier.fillMaxWidth().padding(start = LunaFeedInset, end = LunaFeedInset, top = 18.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(Res.string.proactive_brief_setup_title), style = Theme[typography][dev.hermeskotlin.designsystem.heading],
                    color = Theme[colors][text], modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(Res.string.moon_feed_brief_setup), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            }
            Field(stringResource(Res.string.proactive_brief_morning)) {
                SegmentedControl(BRIEF_HOURS, plan.morningHour, { onPlan(plan.copy(morningHour = it)) }, optionLabel = { clocks.getValue(it) })
            }
            Divider()
            SwitchRow(stringResource(Res.string.proactive_brief_evening), todayClock(plan.eveningHour * 60), plan.evening, { onPlan(plan.copy(evening = it)) })
            Column(Modifier.fillMaxWidth().padding(start = LunaFeedInset, end = LunaFeedInset, top = 8.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(Res.string.proactive_paid_note), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
                Button(stringResource(Res.string.proactive_brief_setup_button), onClick = onCreate, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private val BRIEF_HOURS = listOf(6, 7, 8, 9)

/** What a yes sends: the suggestion's action, for the bot to carry out. */
internal fun briefYes(item: ProactiveBriefItem): String =
    "Yes, please go ahead with this from my daily brief: ${item.action ?: item.title}"

/** What Discuss puts in the composer: the item quoted, for the user to say more. */
internal fun briefQuote(item: ProactiveBriefItem): String = buildString {
    append("> ").append(item.title)
    item.detail?.let { append("\n> ").append(it) }
    append("\n\n")
}

private const val REFRESH_POLLS = 18
private const val REFRESH_POLL_MS = 10_000L
