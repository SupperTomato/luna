package dev.hermeskotlin.ui.sessions

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.compactCount
import dev.hermeskotlin.core.insights.InsightsApi
import dev.hermeskotlin.core.insights.YEAR_RECAP5_DAYS
import dev.hermeskotlin.core.insights.YearRecap5
import dev.hermeskotlin.core.insights.YearRecap5Share
import dev.hermeskotlin.core.insights.isoDateOf
import dev.hermeskotlin.core.models.displayModelName
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.network.errorMessage
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.MoonStar
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Share2
import dev.hermeskotlin.designsystem.moonDark
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaLinkRow
import dev.hermeskotlin.ui.settings.lunaMirrored
import kotlin.math.abs
import kotlin.time.Clock
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/** Today, in days since 1970-01-01 (the device's UTC date, as Insights' own range uses). */
private fun yearRecap5Today(): Long = Clock.System.now().toEpochMilliseconds() / 86_400_000

/**
 * Insights' way into the yearly recap: in December (and the first week of January) right under the period's numbers
 * ([banner] true); the rest of the year among the ways to look back ([banner] false). Nothing is read until it is opened.
 */
@Composable
internal fun YearRecap5Entry(banner: Boolean, today: Long = yearRecap5Today()) {
    val target = LocalOps4ReplayTarget.current ?: return
    if (YearRecap5.inSeason(today) != banner) return
    var open by remember { mutableStateOf(false) }
    LunaLinkRow(stringResource(Res.string.yr5_entry_title), stringResource(Res.string.yr5_entry_detail), Glyphs.MoonStar, onClick = { open = true }, lead = banner)
    if (open) YearRecap5Sheet(target, today, onDismiss = { open = false })
}

@Composable
private fun YearRecap5Sheet(target: Ops4ReplayTarget, today: Long, onDismiss: () -> Unit) {
    val api = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<InsightsApi>() }.getOrNull() }
    var recap by remember { mutableStateOf<YearRecap5?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var sharing by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(target, reload) {
        val insights = api ?: return@LaunchedEffect
        error = null
        when (val read = insights.usage(target.gateway, YEAR_RECAP5_DAYS, target.profile)) {
            is ApiResult.Success -> recap = runCatching { YearRecap5.of(read.value, today) }.getOrNull()
            else -> error = read.errorMessage.orEmpty()
        }
    }
    val dismiss = { visible = false; onDismiss() }
    BottomSheet(visible = visible, onDismiss = dismiss) {
        val shown = recap
        val failed = error
        SheetHeader(
            stringResource(Res.string.yr5_title),
            shown?.let { yearRecap5Range(it.firstDay, it.lastDay) } ?: stringResource(Res.string.yr5_subtitle),
        )
        when {
            shown != null -> YearRecap5View(shown, onShare = { sharing = true })
            failed != null -> LunaSheetEmpty(Glyphs.CloudOff, stringResource(Res.string.yr5_failed, failed), error = true) {
                Button(stringResource(Res.string.sessions_try_again), onClick = { reload++ }, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
            }
            else -> YearOnItsWay()
        }
    }
    recap?.takeIf { sharing }?.let { year ->
        val share = remember(year) { year.shareFigures() }
        PosterDialog(stringResource(Res.string.yr5_share), "luna-year-${isoDateOf(share.lastDay)}.png", onDismiss = { sharing = false }) { recorded ->
            YearRecap5Card(share, recorded)
        }
    }
}

/** "Jan 1 2026 – Dec 20 2026", from days since 1970. */
@Composable
internal fun yearRecap5Range(first: Long, last: Long): String {
    val short = rememberShortDate()
    val from = isoDateOf(first)
    val to = isoDateOf(last)
    return "${short(from)} ${from.take(4)} – ${short(to)} ${to.take(4)}"
}

/** One thing the year is told by. Each has a page to itself. */
internal enum class YearThought { Tokens, Chats, Days, Model, Tools, Picture }

/** What there is to say about [recap], in the order it is told; the picture to share comes last. */
internal fun yearThoughts(recap: YearRecap5): List<YearThought> = YearThought.entries.filter {
    when (it) {
        YearThought.Tokens -> recap.tokens > 0
        YearThought.Chats -> recap.sessions > 0
        YearThought.Days -> recap.activeDays > 0
        YearThought.Model -> recap.topModel != null
        YearThought.Tools -> recap.topTool != null || recap.topSkill != null
        YearThought.Picture -> true
    }
}

/**
 * The year as pages one turns, a thought to each: its tokens, its chats, its days, the model it used most, then the tool
 * and the skill, and the picture to share. The Moon stands over them and grows from page to page, until it is full on the
 * last. It opens on the [first] of them.
 */
@Composable
internal fun YearRecap5View(recap: YearRecap5, onShare: () -> Unit, first: Int = 0) {
    if (!recap.hasHistory) {
        LunaSheetEmpty(Glyphs.MoonStar, stringResource(Res.string.yr5_empty))
        return
    }
    val thoughts = remember(recap) { yearThoughts(recap) }
    val pager = rememberPagerState(first) { thoughts.size }
    val at = pager.currentPage.coerceIn(thoughts.indices)
    // The days are small moons themselves, so their page has no large one.
    val moon = if (thoughts[at] == YearThought.Days) null else yearMoon(at, thoughts.size)
    Column(Modifier.fillMaxWidth().height(yearHeight)) {
        YearSky(moon, Modifier.weight(1f)) { under ->
            HorizontalPager(pager, Modifier.fillMaxSize()) { page -> YearWords(thoughts[page], recap, under, onShare) }
        }
        YearTurns(pager, at, thoughts.size)
    }
}

/** What stands in for the year while it is read, which can take a while: its first page, with the Moon just new. */
@Composable
private fun YearOnItsWay() {
    YearSky(yearMoon(0, 1), Modifier.height(yearHeight)) { under ->
        Column(
            Modifier.fillMaxSize().padding(start = SheetGutter, end = SheetGutter, top = under, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom),
        ) {
            Skeleton(Modifier.width(184.dp).height(46.dp), RoundedCornerShape(Theme[radii][radiusSmall]))
            Text(stringResource(Res.string.yr5_loading), style = Theme[typography][headingStyle], color = Theme[colors][textSecondary])
        }
    }
}

/** As tall as a page of the year is where there is room for it: a phone's whole sheet, a good part of a desktop's window. */
private val yearHeight: Dp
    @Composable get() = if (LocalDesktopLayout.current) 620.dp else 860.dp

/** The Moon over page [at] of [count]: a young crescent on the first, full on the last. */
private fun yearMoon(at: Int, count: Int): MoonPhase =
    MoonPhase.ofAge(YOUNG_MOON + (MoonPhase.SYNODIC_DAYS / 2 - YOUNG_MOON) * at / (count - 1).coerceAtLeast(1))

/** Days after new. */
private const val YOUNG_MOON = 3.7

/**
 * The room the year is told in: the Moon at the top, a part of it out of the frame, and [content], which is told how far
 * down the Moon reaches so that its words stand under that light, not in it. Too low for both, it goes without the Moon.
 */
@Composable
private fun YearSky(phase: MoonPhase?, modifier: Modifier = Modifier, content: @Composable BoxScope.(under: Dp) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().clipSides()) {
        val room = minOf(maxWidth * 0.8f, maxHeight - WORDS_ROOM * LocalDensity.current.fontScale, MOON_MOST)
        val moon = if (room < MOON_LEAST) 0.dp else room
        if (moon > 0.dp) {
            // By day a moon rests on a shade that goes a little past its edge, so it fades in a frame larger than itself.
            val shade = moon / 8
            Crossfade(
                phase,
                Modifier.align(Alignment.TopEnd).offset(x = moon * 0.24f + shade, y = MOON_TOP - shade).size(moon + shade * 2),
                animationSpec = if (lunaMotionAllowed()) tween(420) else snap(),
            ) { shown ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (shown != null) RealMoon(moon, phase = shown)
                }
            }
        }
        content(if (moon > 0.dp) MOON_TOP + moon + 12.dp else 8.dp)
    }
}

private val MOON_TOP = 14.dp
private val MOON_MOST = 420.dp

/** A smaller one than this says nothing. */
private val MOON_LEAST = 140.dp

/** What the words of a page need under the Moon, at the usual text size. */
private val WORDS_ROOM = 236.dp

/** Cuts what runs out at the sides, but not above and below, where a moon's shade may go on. */
private fun Modifier.clipSides(): Modifier = drawWithContent {
    clipRect(top = -size.height, bottom = size.height * 2) { this@drawWithContent.drawContent() }
}

/** What one page says. The words stand at its foot, [under] the Moon; where they need more than the page has, it scrolls. */
@Composable
private fun YearWords(thought: YearThought, recap: YearRecap5, under: Dp, onShare: () -> Unit) {
    val short = rememberShortDate()
    val days = thought == YearThought.Days
    Column(
        Modifier.fillMaxSize().verticalScrollWithBar().padding(start = SheetGutter, end = SheetGutter, top = if (days) 8.dp else under, bottom = 10.dp),
        verticalArrangement = if (days) Arrangement.SpaceBetween else Arrangement.Bottom,
    ) {
        when (thought) {
            YearThought.Tokens -> Thought(
                compactCount(recap.tokens),
                said = stringResource(Res.string.moon_pages_year_tokens),
                quiet = listOfNotNull(recap.firstActiveDay?.takeIf { recap.partialYear }?.let { stringResource(Res.string.yr5_since, short(isoDateOf(it))) }),
            )
            YearThought.Chats -> Thought(
                compactCount(recap.sessions.toLong()),
                said = pluralStringResource(Res.plurals.sessions_insights_chats, recap.sessions),
                quiet = listOf(stringResource(Res.string.moon_pages_with_calls, compactCount(recap.apiCalls.toLong()), compactCount(recap.toolCalls))),
            )
            YearThought.Days -> {
                YearMoons(remember(recap) { recap.days.map { it.level } }, recap.firstDay)
                Thought(
                    "${recap.activeDays}",
                    Modifier.padding(top = 18.dp),
                    said = pluralStringResource(Res.plurals.moon_pages_year_days, recap.activeDays, recap.days.size),
                    quiet = listOfNotNull(
                        recap.bestStreak.takeIf { it > 1 }?.let { stringResource(Res.string.moon_pages_year_run, it) },
                        recap.peakDay?.takeIf { recap.peakDayTokens > 0 }?.let { stringResource(Res.string.moon_pages_moons_busiest, short(isoDateOf(it)), compactCount(recap.peakDayTokens)) },
                    ),
                )
            }
            YearThought.Model -> recap.topModel?.let {
                Thought(
                    displayModelName(it.name),
                    over = stringResource(Res.string.moon_pages_year_model),
                    quiet = listOf(stringResource(Res.string.moon_pages_year_of_tokens, compactCount(it.value), "${it.percent}%")),
                    style = yearName,
                    lines = 2,
                )
            }
            YearThought.Tools -> {
                recap.topTool?.let {
                    Thought(
                        it.name,
                        over = stringResource(Res.string.moon_pages_year_tool),
                        quiet = listOf(stringResource(Res.string.moon_pages_year_of_uses, compactCount(it.value), "${it.percent}%")),
                        style = yearName,
                        lines = 2,
                    )
                }
                recap.topSkill?.let {
                    Thought(
                        it.name,
                        Modifier.padding(top = if (recap.topTool != null) 22.dp else 0.dp),
                        over = stringResource(Res.string.moon_pages_year_skill),
                        quiet = listOf(stringResource(Res.string.moon_pages_year_of_uses, compactCount(it.value), "${it.percent}%")),
                        style = Theme[typography][titleStyle].copy(color = Theme[colors][textColor]),
                        lines = 2,
                    )
                }
            }
            YearThought.Picture -> {
                Text(stringResource(Res.string.moon_pages_year_picture), style = Theme[typography][titleStyle], color = Theme[colors][textColor], modifier = Modifier.semantics { heading() })
                Text(
                    stringResource(Res.string.yr5_share_note),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textSecondary],
                    modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
                )
                Button(stringResource(Res.string.yr5_share), onClick = onShare, modifier = Modifier.fillMaxWidth(), size = ButtonSize.Large, leadingIcon = Glyphs.Share2)
            }
        }
    }
}

/** A page's figure, larger than anywhere else: there is nothing beside it. */
private val yearFigure: TextStyle
    @Composable get() = Theme[typography][display].copy(fontSize = 76.sp, lineHeight = 78.sp, fontFeatureSettings = "lnum", color = Theme[colors][textColor]).atMost(84.dp)

/** A name in a figure's place. */
private val yearName: TextStyle
    @Composable get() = Theme[typography][display].copy(color = Theme[colors][textColor]).atMost(52.dp)

/** One thought: a word [over] it of what it is, the [figure] or name itself, what it counts ([said]), and the rest in [quiet] lines. */
@Composable
private fun Thought(
    figure: String,
    modifier: Modifier = Modifier,
    over: String? = null,
    said: String? = null,
    quiet: List<String> = emptyList(),
    style: TextStyle = yearFigure,
    lines: Int = 1,
) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        if (over != null) Text(over, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(bottom = 4.dp))
        Figure(AnnotatedString(figure), style = style, lines = lines)
        if (said != null) Text(said, style = Theme[typography][headingStyle], color = Theme[colors][textColor])
        for (words in quiet) Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(top = 8.dp))
    }
}

/** How far through the year one is, a small moon to a page that grows as the large one does, and the keys to turn a page. */
@Composable
private fun YearTurns(pager: PagerState, at: Int, count: Int) {
    val scope = rememberCoroutineScope()
    val moving = lunaMotionAllowed()
    val place = stringResource(Res.string.moon_pages_of, "${at + 1}", "$count")
    val turn = { to: Int -> scope.launch { if (moving) pager.animateScrollToPage(to) else pager.scrollToPage(to) } }
    Row(
        // An icon button has room round its glyph, which is what meets the margin.
        Modifier.fillMaxWidth().padding(start = SheetGutter, end = if (LocalDesktopLayout.current) 16.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = place },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(count) { page -> PhaseMark((page + 1f) / count, size = 11.dp, tone = if (page == at) PhaseTone.Lit else PhaseTone.Quiet) }
        }
        IconButton(Glyphs.ChevronLeft, stringResource(Res.string.tools85_previous), onClick = { turn(at - 1) }, modifier = Modifier.lunaMirrored(), enabled = at > 0)
        IconButton(Glyphs.ChevronRight, stringResource(Res.string.tools85_next), onClick = { turn(at + 1) }, modifier = Modifier.lunaMirrored(), enabled = at < count - 1)
    }
}

/** A month's part of a year: which [month] (1 to 12), the date its first day here has, and where its days are among the year's. */
internal data class YearMonth(val month: Int, val firstDate: Int, val days: IntRange)

/** [count] days from [firstDay] on by the month they are in. A year that starts in the middle of a month touches thirteen. */
internal fun yearMonths(firstDay: Long, count: Int): List<YearMonth> {
    fun date(day: Int) = isoDateOf(firstDay + day).substring(8, 10).toInt()
    val months = mutableListOf<YearMonth>()
    var start = 0
    while (start < count) {
        var next = start + 1
        while (next < count && date(next) != 1) next++
        months += YearMonth(isoDateOf(firstDay + start).substring(5, 7).toInt(), date(start), start until next)
        start = next
    }
    return months
}

/**
 * Every day of the year as a small moon, the fuller the busier it was ([levels], 0 to 4): a month to a line, and a day
 * under the same date of the month before.
 */
@Composable
internal fun YearMoons(levels: List<Int>, firstDay: Long, modifier: Modifier = Modifier) {
    val months = remember(firstDay, levels.size) { yearMonths(firstDay, levels.size) }
    val names = TimeWords.current.monthsShort
    val spoken = stringResource(Res.string.yr5_heatmap_spoken, levels.count { it > 0 }, levels.size)
    val light = Theme[colors][accent]
    val dark = Theme[colors][moonDark]
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
            for (month in months) {
                Box(Modifier.height(MONTH_LINE), contentAlignment = Alignment.CenterStart) {
                    Text(
                        names[month.month - 1],
                        style = Theme[typography][caption].atMost(13.dp),
                        color = Theme[colors][textTertiary],
                        singleLine = true,
                        // Its line is a little taller than the moons' is, and its letters aren't.
                        modifier = Modifier.wrapContentHeight(unbounded = true),
                    )
                }
            }
        }
        Spacer(
            Modifier.weight(1f).height(MONTH_LINE * months.size).drawWithCache {
                val step = size.width / 31
                val radius = minOf(step * 0.41f, 5.5.dp.toPx())
                val discs = Path()
                val faces = Path()
                months.forEachIndexed { line, month ->
                    for (day in month.days) {
                        val across = (month.firstDate + (day - month.days.first) - 0.5f) * step
                        val center = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - across else across, (line + 0.5f) * MONTH_LINE.toPx())
                        discs.addOval(Rect(center, radius))
                        faces.addFace(levels[day] / 4f, center, radius)
                    }
                }
                onDrawBehind {
                    drawPath(discs, dark)
                    drawPath(faces, light)
                }
            },
        )
    }
}

private val MONTH_LINE = 16.dp

/** Adds the lit part of a moon of [radius] at [center], [lit] of its face and lit from the right, as a [PhaseMark] has it. */
private fun Path.addFace(lit: Float, center: Offset, radius: Float) {
    val limb = Rect(center, radius)
    if (lit >= 1f) addOval(limb)
    if (lit <= 0f || lit >= 1f) return
    val half = abs(1f - 2f * lit) * radius
    arcTo(limb, -90f, 180f, true)
    arcTo(Rect(center.x - half, limb.top, center.x + half, limb.bottom), 90f, if (lit < 0.5f) -180f else 180f, false)
    close()
}

/** The year as a picture to share: its tokens and calls, and its days as moons; no names, no gateway, no chat. */
@Composable
internal fun YearRecap5Card(share: YearRecap5Share, modifier: Modifier = Modifier) {
    val short = rememberShortDate()
    PosterPage(stringResource(Res.string.yr5_card_title), yearRecap5Range(share.firstDay, share.lastDay), MoonPhase.Full, modifier) {
        PosterFigure(AnnotatedString(compactCount(share.tokens)), stringResource(Res.string.moon_pages_year_tokens))
        PosterWords(
            pluralStringResource(
                Res.plurals.moon_pages_year_in_chats,
                share.sessions,
                compactCount(share.sessions.toLong()),
                compactCount(share.apiCalls.toLong()),
                compactCount(share.toolCalls),
            ),
        )
        YearMoons(share.levels, share.firstDay, Modifier.padding(top = 20.dp, bottom = 6.dp))
        share.peakDay?.takeIf { share.peakDayTokens > 0 }?.let { PosterWords(stringResource(Res.string.moon_pages_moons_busiest, short(isoDateOf(it)), compactCount(share.peakDayTokens))) }
        PosterWords(
            if (share.bestStreak > 1) {
                stringResource(Res.string.moon_pages_days_used_run, share.activeDays, share.levels.size, share.bestStreak)
            } else {
                stringResource(Res.string.moon_pages_days_used, share.activeDays, share.levels.size)
            },
        )
    }
}
