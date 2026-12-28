package dev.hermeskotlin.ui.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.insights.ModelUsage
import dev.hermeskotlin.core.insights.UsageDay
import dev.hermeskotlin.core.insights.UsageReport
import dev.hermeskotlin.core.insights.UsageTotals
import dev.hermeskotlin.core.insights.dailySeries
import dev.hermeskotlin.core.insights.isoDateOf
import dev.hermeskotlin.core.insights.usageCalendar
import dev.hermeskotlin.core.insights.yearRecap5Weekday
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.DropdownMenu
import dev.hermeskotlin.designsystem.components.MenuChoice
import dev.hermeskotlin.designsystem.components.MenuSeparator
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.icons.CalendarDays
import dev.hermeskotlin.designsystem.icons.ChartColumn
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.User
import dev.hermeskotlin.designsystem.icons.Users
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.ReportSkeleton
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.gateways.savedPlace
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaGroup
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.roundToInt
import kotlin.time.Clock
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Insights: what the profile's agent used over 7, 30 or 90 days. What it cost comes first, then the days as moons, the
 * models it went on, the budgets, and what else is known, down to the ways to look back and to take the numbers along.
 */
@Composable
internal fun InsightsPage(
    gateway: SavedGateway,
    profile: String?,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
    viewModel: InsightsViewModel = koinViewModel(),
    /** Opens a chat the extras list (InsightsExtras.kt); null leaves the rows untappable. */
    onOpenChat: ((id: String, title: String?) -> Unit)? = null,
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    LaunchedEffect(gateway, profile) { viewModel.bind(gateway, profile) }
    LaunchedEffect(Unit) { viewModel.refresh() }
    // Consume before the callback: the route changes on it, and the view model outlives the screen,
    // so a stale flag must not bounce the next mount after a fresh sign-in.
    LaunchedEffect(state.sessionExpired) {
        if (state.sessionExpired) {
            viewModel.consumeSessionExpired()
            onSessionExpired()
        }
    }
    ProvideInsightsExtras(gateway, profile, state, onOpenChat) { shown ->
        // The gateway the day's replay and the year's recap read (Ops4DayReplayPage.kt, YearRecap5Page.kt).
        Ops4ReplayScope(gateway.gatewayUrl, profile) {
            InsightsView(shown, place = gateway.savedPlace(), onBack = onBack, onSelectPeriod = viewModel::selectPeriod, onRetry = viewModel::refresh)
        }
    }
}

/** The Insights page's layout, apart from its view model, so previews can draw it from sample data. */
@Composable
internal fun InsightsView(
    state: InsightsUiState,
    onBack: () -> Unit,
    onSelectPeriod: (InsightsPeriod) -> Unit,
    onRetry: () -> Unit,
    /** The gateway the numbers come from, said under the title. */
    place: String? = null,
) {
    val report = state.report
    val today = Clock.System.now().toEpochMilliseconds() / 86_400_000
    val days = remember(report) { report?.dailySeries(today) }
    // The report's own days once it's here; until then the period's, so the line under the title doesn't jump as it loads.
    val range = days?.takeIf { it.isNotEmpty() }?.let { it.first().day to it.last().day }
        ?: (isoDateOf(today - state.period.days + 1) to isoDateOf(today))
    val shortDate = rememberShortDate()
    val everyone = if (LocalInsightsExtras.current?.state?.allProfiles == true) stringResource(Res.string.models_usage_all_profiles) else null
    Column(Modifier.fillMaxSize()) {
        LunaPageHead(
            stringResource(Res.string.sessions_nav_insights),
            onBack = onBack,
            subtitle = listOfNotNull(everyone, "${shortDate(range.first)} – ${shortDate(range.second)}", place).joinToString(", "),
        ) { PeriodKey(state.period, onSelectPeriod) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (report != null && (report.totals.sessions > 0 || report.totals.apiCalls > 0)) Report(report, days.orEmpty()) else NoReport(state, onRetry)
        }
    }
}

/**
 * The period the page is about, in words at the end of its head. Pressed, it offers the others, and whether they are this
 * profile's or every profile's.
 */
@Composable
private fun PeriodKey(period: InsightsPeriod, onSelect: (InsightsPeriod) -> Unit) {
    val host = LocalInsightsExtras.current
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    var open by remember { mutableStateOf(false) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        items = {
            for (choice in InsightsPeriod.entries) {
                MenuChoice(pluralStringResource(Res.plurals.sessions_insights_days, choice.days, choice.days), Glyphs.CalendarDays, selected = choice == period, onClick = { onSelect(choice) })
            }
            if (host != null) {
                MenuSeparator()
                MenuChoice(stringResource(Res.string.models_usage_this_profile), Glyphs.User, selected = !host.state.allProfiles, onClick = { host.setAllProfiles(false) })
                MenuChoice(stringResource(Res.string.models_usage_all_profiles), Glyphs.Users, selected = host.state.allProfiles, onClick = { host.setAllProfiles(true) })
            }
        },
    ) {
        Row(
            Modifier
                .clip(shape)
                .handCursor()
                .clickable(interactionSource = null, indication = rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button) { open = true }
                .heightIn(min = MinTouchTarget)
                // The head ends short of the margin by what an icon button has round its glyph; the arrow meets the margin.
                .padding(start = 12.dp, end = if (LocalDesktopLayout.current) 8.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(pluralStringResource(Res.plurals.sessions_insights_days, period.days, period.days), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], singleLine = true)
            UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textSecondary], modifier = Modifier.size(13.dp))
        }
    }
}

/** No numbers to show: on their way, not to be had, or none yet. What doesn't wait for them, the budgets and the ways to look back, stands under that. */
@Composable
private fun NoReport(state: InsightsUiState, onRetry: () -> Unit) {
    val loading = state.report == null && state.error == null
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = minOf(maxHeight, EMPTY_HEIGHT)
        ScrollbarBox(scroll, Modifier.fillMaxSize(), bottomInset = PageFoot) {
            LunaStack(
                // wrapContentWidth frees the width fillMaxSize fixed, so the cap holds.
                Modifier.fillMaxSize().verticalScroll(scroll).wrapContentWidth(Alignment.Start).widthIn(max = 640.dp).fillMaxWidth().padding(bottom = PageFoot),
                spacing = PART_GAP,
            ) {
                Box(Modifier.fillMaxWidth().height(if (loading) SKELETON_HEIGHT else room)) {
                    when {
                        loading -> ReportSkeleton()
                        state.report == null -> EmptyState(Glyphs.CloudOff, stringResource(Res.string.sessions_insights_load_failed), state.error.orEmpty(), error = true) {
                            Button(stringResource(Res.string.sessions_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
                        }
                        else -> EmptyState(Glyphs.ChartColumn, stringResource(Res.string.sessions_insights_empty), stringResource(Res.string.sessions_insights_empty_detail))
                    }
                }
                if (!loading) ProfileBudgets86()
                InSeason()
                LookBack()
            }
        }
    }
}

/** What an empty page's words and Moon take, where the page has it; what stands under them is then in sight. */
private val EMPTY_HEIGHT = 460.dp

/** As tall as the report's stand-in is drawn. */
private val SKELETON_HEIGHT = 540.dp

/** The air between two parts of the page. */
private val PART_GAP = 28.dp

private val TWO_COLUMNS_FROM = 720.dp

/** The report on the page itself, one part under another; a wide desktop page has two columns, what it came to beside what it went on. */
@Composable
private fun Report(report: UsageReport, days: List<UsageDay>) {
    val scroll = rememberScrollState()
    val page = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = PageFoot)
    ScrollbarBox(scroll, Modifier.fillMaxSize(), bottomInset = PageFoot) {
        BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(scroll)) {
            if (isDesktop && maxWidth >= TWO_COLUMNS_FROM) {
                Row(page) {
                    LunaStack(Modifier.weight(1.2f), spacing = PART_GAP) {
                        Period(report, days)
                        InSeason()
                        TodayByHour()
                        ToolsAndSkills(report)
                    }
                    LunaStack(Modifier.weight(1f), spacing = PART_GAP) {
                        Models(report.byModel)
                        ProfileBudgets86()
                        BotCaps()
                        ChatsByTokens()
                        LookBack()
                        TakeAway(report, days)
                    }
                }
            } else {
                LunaStack(page, spacing = PART_GAP) {
                    Period(report, days)
                    InSeason()
                    Models(report.byModel)
                    ProfileBudgets86()
                    BotCaps()
                    ChatsByTokens()
                    TodayByHour()
                    ToolsAndSkills(report)
                    LookBack()
                    TakeAway(report, days)
                }
            }
        }
    }
}

/** The year's recap where the season has it near the top of the page (YearRecap5Page.kt). */
@Composable
private fun InSeason() {
    Box(Modifier.padding(horizontal = PageCardSide)) { YearRecap5Entry(banner = true) }
}

/** The ways to look back over the day and, the rest of the year, the year. Nothing is read until one is opened. */
@Composable
private fun LookBack() {
    LunaGroup(stringResource(Res.string.moon_pages_look_back), Modifier.padding(horizontal = PageCardSide), flat = true) {
        Ops4DayReplayEntry()
        YearRecap5Entry(banner = false)
    }
}

/** A part of the report: its name in the page's serif, over what stands on the page itself. */
@Composable
internal fun ReportPart(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionLabel(title, Modifier.padding(start = PageGutter, end = PageGutter, bottom = 4.dp))
        content()
    }
}

/** The period itself: what it came to, its days, and how steady it was. */
@Composable
private fun Period(report: UsageReport, days: List<UsageDay>) {
    Column(Modifier.fillMaxWidth()) {
        Spent(report.totals)
        // A calendar of nothing but dark moons says nothing.
        if (days.any { it.tokens > 0 }) DaysPane(days, Modifier.padding(top = 20.dp))
        habits(report.totals, days)?.let { JobQuietLine(it, Modifier.padding(top = 12.dp)) }
    }
}

/** How the one figure a page or a picture is about is set: the serif at its largest, with digits of one height. */
internal val figureStyle: TextStyle
    @Composable get() = Theme[typography][display].copy(fontSize = 58.sp, lineHeight = 60.sp, fontFeatureSettings = "lnum", color = Theme[colors][textColor]).atMost(66.dp)

/** [words] in [style] on no more than [lines]: set smaller, rather than cut or broken, where there isn't the width for them. */
@Composable
internal fun Figure(words: AnnotatedString, modifier: Modifier = Modifier, style: TextStyle = figureStyle, lines: Int = 1) {
    BasicText(words, modifier, style, maxLines = lines, autoSize = TextAutoSize.StepBased(minFontSize = minOf(26f, style.fontSize.value).sp, maxFontSize = style.fontSize))
}

/** [cost] ("$114.68") with its cents standing back behind the dollars; in "<$0.01" they are all there is. */
@Composable
internal fun costFigure(cost: String): AnnotatedString {
    val quiet = Theme[colors][textTertiary]
    return remember(cost, quiet) {
        buildAnnotatedString {
            val cents = cost.lastIndexOf('.')
            if (cents < 0 || cost.startsWith('<')) {
                append(cost)
            } else {
                append(cost.take(cents))
                withStyle(SpanStyle(color = quiet, fontSize = 0.52.em)) { append(cost.drop(cents)) }
            }
        }
    }
}

/** What the period cost, the page's one large figure, and under it what that bought and whose price it is. */
@Composable
private fun Spent(totals: UsageTotals) {
    Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter).semantics(mergeDescendants = true) {}) {
        Figure(costFigure(usd(totals.cost)))
        Text(
            stringResource(
                Res.string.moon_pages_two_sentences,
                pluralStringResource(Res.plurals.moon_pages_tokens_in_chats, totals.sessions, compactCount(totals.input + totals.output), totals.sessions),
                stringResource(if (totals.actualCost > 0) Res.string.moon_pages_cost_billed else Res.string.moon_pages_cost_estimated),
            ),
            style = Theme[typography][bodySmall],
            color = Theme[colors][textSecondary],
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** How steady the use was, and how much of the prompt the provider had in its cache; null when neither is known. */
@Composable
private fun habits(totals: UsageTotals, days: List<UsageDay>): String? {
    val used = remember(days) { usedDays(days) }
    val steady = when {
        used.days == 0 -> null
        used.inARow > 1 && used.inARow < days.size -> stringResource(Res.string.moon_pages_days_used_run, used.days, days.size, used.inARow)
        else -> stringResource(Res.string.moon_pages_days_used, used.days, days.size)
    }
    val saved = totals.cachePercent?.let { stringResource(Res.string.moon_pages_from_cache, "$it%") }
    return if (steady != null && saved != null) stringResource(Res.string.moon_pages_two_sentences, steady, saved) else steady ?: saved
}

/** How many of a period's days were used, and the most of them one after another. */
internal data class UsedDays(val days: Int, val inARow: Int)

internal fun usedDays(days: List<UsageDay>): UsedDays {
    var run = 0
    var longest = 0
    for (day in days) {
        run = if (day.tokens > 0) run + 1 else 0
        longest = maxOf(longest, run)
    }
    return UsedDays(days.count { it.tokens > 0 }, longest)
}

/**
 * [days] in the weeks they are drawn in. Up to seven are one row that starts on its own first day; more start on Monday,
 * with nothing before the first. A few weeks go on to the end of the last one, with the days still to come.
 */
internal fun calendarWeeks(days: List<UsageDay>): List<List<UsageDay?>> {
    if (days.size <= 7) return listOf(days + List(7 - days.size) { null })
    val first = dayNumber(days.first().day.take(10)) ?: return emptyList()
    val ahead = if (days.size > CALENDAR_DAYS) 0 else 6 - yearRecap5Weekday(first + days.size - 1)
    return usageCalendar(days, first, days.size + ahead)
}

/** Up to this many days are a calendar with their numbers; more are a field of moons. */
private const val CALENDAR_DAYS = 45

/** The days of a pane while they are looked at: the busiest, which the others are measured by, and the one that says its numbers. */
private class DayPicks(days: List<UsageDay>) {
    val busiest: UsageDay = days.maxBy { it.tokens }
    val last: UsageDay = days.last()
    var picked by mutableStateOf<UsageDay?>(null)

    /** Under a mouse, the day the pointer is on says its numbers without a click; a click keeps them. */
    var pointed by mutableStateOf<UsageDay?>(null)
    val shown: UsageDay? get() = picked ?: pointed

    /** How much of a day's moon is lit; a used day never so little that it looks like one without any use. */
    fun lit(day: UsageDay): Float = if (day.tokens <= 0) 0f else (day.tokens.toFloat() / busiest.tokens).coerceIn(0.06f, 1f)
}

/**
 * The period's days on one pane, each a moon as full as the day was busy: a few weeks as a calendar, a longer period as a
 * field of small ones. The sentence under them says how to read them and names the busiest; a day that is picked, or under
 * the pointer, says its own numbers in its place.
 */
@Composable
private fun DaysPane(days: List<UsageDay>, modifier: Modifier = Modifier) {
    val weeks = remember(days) { calendarWeeks(days) }
    val picks = remember(days) { DayPicks(days) }
    val shortDate = rememberShortDate()
    val name = stringResource(Res.string.sessions_insights_tokens_by_day)
    Column(
        modifier
            .padding(horizontal = PageCardSide)
            .fillMaxWidth()
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]))
            .semantics {
                heading()
                contentDescription = name
            }
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            if (days.size > CALENDAR_DAYS) {
                DayField(weeks, picks, cell = maxWidth / weeks.size.coerceAtLeast(1), shortDate)
            } else {
                DayCalendar(weeks, picks, cell = maxWidth / 7, shortDate)
            }
        }
        val sentence = stringResource(Res.string.moon_pages_moons_busiest, shortDate(picks.busiest.day), compactCount(picks.busiest.tokens))
        val numbers = picks.shown?.let { day ->
            val each = listOfNotNull(
                stringResource(Res.string.sessions_insights_tokens, compactCount(day.tokens)),
                day.cost.takeIf { it > 0 }?.let { usd(it) },
                pluralStringResource(Res.plurals.sessions_insights_day_chats, day.sessions, day.sessions),
            )
            stringResource(Res.string.moon_pages_week_day, shortDate(day.day), each.joinToString(", "))
        }
        Box(Modifier.padding(horizontal = PageGutter - PageCardSide)) {
            // The sentence keeps its room while a day speaks, so that nothing under the pane moves.
            Text(sentence, style = Theme[typography][bodySmall], color = Color.Transparent, modifier = Modifier.clearAndSetSemantics { })
            Text(
                numbers ?: sentence,
                style = Theme[typography][bodySmall],
                color = Theme[colors][if (numbers != null) textColor else textSecondary],
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * A few weeks as a calendar: the weekdays, then each day's moon over its number, the busiest and the last in full ink. A
 * month's first day has its name for a number, and a day still to come is only a dot.
 */
@Composable
private fun DayCalendar(weeks: List<List<UsageDay?>>, picks: DayPicks, cell: Dp, shortDate: (String) -> String) {
    val moon = (cell * 0.7f).coerceAtMost(40.dp)
    val small = Theme[typography][caption].atMost(16.dp)
    val months = MONTHS.map { stringResource(it) }
    val weekdays = TimeWords.current.weekdaysShort
    // A week by itself starts on its own first day.
    val from = remember(weeks) { weeks.singleOrNull()?.firstOrNull()?.let { dayNumber(it.day.take(10)) }?.let { yearRecap5Weekday(it) } ?: 0 }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 5.dp).clearAndSetSemantics { }) {
            repeat(7) { i ->
                Text(weekdays[(from + i) % 7], style = small, color = Theme[colors][textTertiary], textAlign = TextAlign.Center, singleLine = true, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f))
            }
        }
        for (week in weeks) {
            Row(Modifier.fillMaxWidth()) {
                for (day in week) {
                    val place = Modifier.weight(1f)
                    when {
                        day == null -> Spacer(place)
                        day.day > picks.last.day -> DayAhead(dayLabel(day, months), moon, small, place)
                        else -> DayMoon(day, picks, moon, shortDate, place) {
                            DayNumber(
                                dayLabel(day, months),
                                small.copy(fontWeight = if (day == picks.last) FontWeight.SemiBold else FontWeight.Normal),
                                Theme[colors][if (day == picks.last || day == picks.busiest) textColor else textTertiary],
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A day's number, or for a month's first the name of its month. */
private fun dayLabel(day: UsageDay, months: List<String>): String {
    val (_, month, number) = day.day.take(10).split('-')
    return if (number == "01") months[month.toInt() - 1] else number.trimStart('0')
}

/** A day still to come: a dot where its moon will be. */
@Composable
private fun DayAhead(label: String, moon: Dp, style: TextStyle, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(vertical = 3.dp).clearAndSetSemantics { },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.size(moon), contentAlignment = Alignment.Center) { Box(Modifier.size(3.5.dp).background(Theme[colors][textMuted], CircleShape)) }
        DayNumber(label, style, Theme[colors][textMuted])
    }
}

/** What stands under a day's moon. A month's name may be a little wider than the moon's place, and is then still whole. */
@Composable
private fun DayNumber(words: String, style: TextStyle, ink: Color) {
    Text(words, style = style, color = ink, singleLine = true, overflow = TextOverflow.Visible, modifier = Modifier.wrapContentWidth(unbounded = true).clearAndSetSemantics { })
}

/** A longer period as a field of small moons, a week to a column from Monday down, with each month's name over the week it begins in. */
@Composable
private fun DayField(weeks: List<List<UsageDay?>>, picks: DayPicks, cell: Dp, shortDate: (String) -> String) {
    val moon = (cell * 0.72f).coerceAtMost(30.dp)
    val small = Theme[typography][caption].atMost(16.dp)
    val months = MONTHS.map { stringResource(it) }
    Row(Modifier.fillMaxWidth()) {
        weeks.forEachIndexed { i, week ->
            // Read a week at a time, as the days follow each other, not across.
            Column(Modifier.weight(1f).semantics { isTraversalGroup = true }) {
                val begins = week.firstOrNull { it?.day?.take(10)?.endsWith("-01") == true }?.day?.split('-')?.get(1)?.toInt()
                Text(
                    begins?.let { months[it - 1] }.orEmpty(),
                    style = small,
                    color = Theme[colors][textTertiary],
                    singleLine = true,
                    overflow = TextOverflow.Visible,
                    // Wider than its week: it runs on over the next ones, or back over the last ones from the end.
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 5.dp)
                        .wrapContentWidth(if (i == weeks.lastIndex) Alignment.End else Alignment.Start, unbounded = true)
                        .clearAndSetSemantics { },
                )
                for (day in week) {
                    if (day == null) Spacer(Modifier.height(cell)) else DayMoon(day, picks, moon, shortDate, Modifier.fillMaxWidth().height(cell))
                }
            }
        }
    }
}

/** A day: its moon, with [under] below it where there is room. Pressed, it says its numbers under the pane's moons, and pressed again no more. */
@Composable
private fun DayMoon(day: UsageDay, picks: DayPicks, moon: Dp, shortDate: (String) -> String, modifier: Modifier = Modifier, under: @Composable () -> Unit = {}) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val spoken = stringResource(Res.string.sessions_insights_day_spoken, shortDate(day.day), compactCount(day.tokens))
    val picked = picks.picked == day
    Column(
        modifier
            .clip(shape)
            .then(if (picked) Modifier.background(Theme[colors][surface2]) else Modifier)
            .pointerInput(day, picks) {
                awaitPointerEventScope {
                    while (true) {
                        when (awaitPointerEvent().type) {
                            PointerEventType.Enter -> picks.pointed = day
                            PointerEventType.Exit -> if (picks.pointed == day) picks.pointed = null
                        }
                    }
                }
            }
            .handCursor()
            .clickable(
                interactionSource = null,
                indication = rememberHoverIndication(Theme[colors][textColor], shape),
                onClickLabel = stringResource(Res.string.sessions_insights_show_numbers),
            ) { picks.picked = if (picked) null else day }
            .semantics {
                contentDescription = spoken
                selected = picked
            }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        PhaseMark(picks.lit(day), size = moon)
        under()
    }
}

/** One row in the Models breakdown: sorted by spend when cost is reported, otherwise by tokens. */
internal data class ModelBreakdownRow(
    val name: String,
    val tokens: Long,
    val cost: Double?,
    val shareFraction: Float,
    val sharePercent: Int?,
)

/** Top five models, ordered and scaled by cost when available, else by token count. */
internal fun modelBreakdownRows(models: List<ModelUsage>): List<ModelBreakdownRow> {
    fun ModelUsage.safeCost(): Double = estimatedCost.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    fun ModelUsage.safeTokens(): Long = tokens.coerceAtLeast(0L)

    val active = models.filter { it.safeTokens() > 0L || it.safeCost() > 0.0 }
    if (active.isEmpty()) return emptyList()
    val useCost = active.any { it.safeCost() > 0.0 }
    val totalBasis = if (useCost) active.sumOf { it.safeCost() } else active.sumOf { it.safeTokens() }.toDouble()
    if (!totalBasis.isFinite() || totalBasis <= 0.0) return emptyList()
    val sorted = if (useCost) {
        active.sortedWith(compareByDescending<ModelUsage> { it.safeCost() }.thenByDescending { it.safeTokens() })
    } else {
        active.sortedByDescending { it.safeTokens() }
    }
    return sorted.take(5).map { model ->
        val safeCost = model.safeCost()
        val safeTokens = model.safeTokens()
        val hasBasis = if (useCost) safeCost > 0.0 else safeTokens > 0L
        val basis = if (useCost) safeCost else safeTokens.toDouble()
        val fraction = if (hasBasis) (basis / totalBasis).toFloat().coerceIn(0f, 1f) else 0f
        ModelBreakdownRow(
            name = displayModelName(model.model),
            tokens = safeTokens,
            cost = safeCost.takeIf { useCost && it > 0.0 },
            shareFraction = fraction,
            sharePercent = if (hasBasis) (fraction * 100f).roundToInt().coerceIn(0, 100) else null,
        )
    }
}

/** The models the period went on, the dearest first: each a name and what it cost, over a thin line of its share. */
@Composable
private fun Models(models: List<ModelUsage>) {
    val rows = remember(models) { modelBreakdownRows(models) }
    if (rows.isEmpty()) return
    ReportPart(stringResource(Res.string.sessions_insights_models)) {
        for (row in rows) {
            val tokens = stringResource(Res.string.sessions_insights_tokens, compactCount(row.tokens))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 7.dp).semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(row.name, style = lunaRowWords, color = Theme[colors][textColor], modifier = Modifier.weight(1f))
                    Text(
                        row.cost?.let { usd(it) } ?: tokens,
                        style = lunaRowWords.copy(fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"),
                        color = Theme[colors][if (row.cost != null) textColor else textSecondary],
                        singleLine = true,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShareLine(row.shareFraction, Modifier.weight(1f))
                    val small = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum")
                    row.sharePercent?.let { Text("$it%", style = small, color = Theme[colors][textSecondary], singleLine = true) }
                    if (row.cost != null) Text(tokens, style = small, color = Theme[colors][textTertiary], singleLine = true)
                }
            }
        }
    }
}

/** A share as a thin line: the part of it that [share] (0 to 1) is, in [ink], on a faint track. */
@Composable
internal fun ShareLine(share: Float, modifier: Modifier = Modifier, ink: Color = Theme[colors][accent]) {
    Box(modifier.height(2.dp).background(Theme[colors][surface3], CircleShape)) {
        if (share > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0.01f, 1f)).background(ink, CircleShape))
    }
}

/** What the agent worked with: how often it called each tool, and used each skill. */
@Composable
private fun ToolsAndSkills(report: UsageReport) {
    Counts(stringResource(Res.string.sessions_insights_tool_calls), report.tools.map { it.tool to it.count.toLong() }, spoken = Res.string.sessions_insights_tool_calls_spoken)
    Counts(stringResource(Res.string.sessions_insights_skill_uses), report.topSkills.map { it.skill to it.count.toLong() }, spoken = Res.string.sessions_insights_skill_uses_spoken)
}

/** The most used of [rows], set like a book's index: a name and its count. [spoken] reads one from both. */
@Composable
private fun Counts(title: String, rows: List<Pair<String, Long>>, spoken: StringResource) {
    val shown = rows.filter { it.second > 0 }.sortedByDescending { it.second }.take(8)
    if (shown.isEmpty()) return
    ReportPart(title) {
        for ((name, count) in shown) {
            val said = stringResource(spoken, name, compactCount(count))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 5.dp).clearAndSetSemantics { contentDescription = said },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(name, style = Theme[typography][bodySmall], color = Theme[colors][textColor], modifier = Modifier.weight(1f))
                Text(compactCount(count), style = Theme[typography][bodySmall].copy(fontFeatureSettings = "tnum"), color = Theme[colors][textSecondary], singleLine = true)
            }
        }
    }
}

/**
 * A short date in the user's language: "2026-10-03" → "Oct 3" in English, "3. Okt." in German. The month names
 * and the order come from the catalogue, read once here so the result also works in semantics blocks.
 */
@Composable
internal fun rememberShortDate(): (String) -> String {
    val months = MONTHS.map { stringResource(it) }
    val pattern = stringResource(Res.string.sessions_short_date, "\u0000M", "\u0000D")
    return { iso -> shortDate(iso, months, pattern) }
}

/** [iso] ("2026-10-03") as [pattern] with its month from [months] and its day put in; [iso] as it is if it isn't one. */
internal fun shortDate(iso: String, months: List<String>, pattern: String): String {
    val parts = iso.split('-')
    val month = parts.getOrNull(1)?.toIntOrNull()?.let { months.getOrNull(it - 1) } ?: return iso
    val day = parts.getOrNull(2)?.toIntOrNull() ?: return iso
    return pattern.replace("\u0000M", month).replace("\u0000D", day.toString())
}

private val MONTHS = listOf(
    Res.string.sessions_month_1,
    Res.string.sessions_month_2,
    Res.string.sessions_month_3,
    Res.string.sessions_month_4,
    Res.string.sessions_month_5,
    Res.string.sessions_month_6,
    Res.string.sessions_month_7,
    Res.string.sessions_month_8,
    Res.string.sessions_month_9,
    Res.string.sessions_month_10,
    Res.string.sessions_month_11,
    Res.string.sessions_month_12,
)
