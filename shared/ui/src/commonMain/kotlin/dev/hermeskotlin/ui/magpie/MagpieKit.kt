package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.ArrowDown
import dev.hermeskotlin.designsystem.icons.ArrowUp
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.strokeStrong
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PageFoot
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.groupNameStyle
import dev.hermeskotlin.ui.settings.lunaRowWords
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The Magpie tabs' shared parts. A tab builds from these so the eighteen read as one instrument; what only one tab needs
// lives in its own file. Everything stands on the page itself: a part is its name in the serif over what it holds, with
// air round it and no box; figures lead in the serif and line up in the sans; a share is a thin line of light; a state is
// a small moon beside the words that say it. The one pane is [MagpiePane], for what needs the reader now.

/** What a number or a state means: nothing in particular, the page's own light, all well, something to look at, a problem. */
enum class MagpieTone { Neutral, Accent, Good, Warn, Bad }

/** The tone as a mark's or a line's colour. What is well is in the page's own light: only what isn't has a colour of its own. */
@Composable
fun MagpieTone.color(): Color = when (this) {
    MagpieTone.Neutral -> Theme[colors][textSecondary]
    MagpieTone.Accent, MagpieTone.Good -> Theme[colors][accent]
    MagpieTone.Warn -> Theme[colors][eclipse]
    MagpieTone.Bad -> Theme[colors][danger]
}

/** [color] for words, which are plain ink unless something is the matter. */
@Composable
fun MagpieTone.textColor(): Color = when (this) {
    MagpieTone.Neutral, MagpieTone.Good -> Theme[colors][text]
    MagpieTone.Accent -> Theme[colors][accentText]
    MagpieTone.Warn, MagpieTone.Bad -> color()
}

/** The faint light something marked stands on. */
@Composable
fun MagpieTone.soft(): Color = when (this) {
    MagpieTone.Neutral, MagpieTone.Good -> Theme[colors][surface2]
    MagpieTone.Accent -> Theme[colors][accentSoft]
    MagpieTone.Warn -> Theme[colors][eclipse].fade(0.13f)
    MagpieTone.Bad -> Theme[colors][dangerSoft]
}

/** The tone as a glyph's colour: the marks' own light, unless something is the matter. */
@Composable
fun MagpieTone.tint(): Color = when (this) {
    MagpieTone.Neutral, MagpieTone.Accent, MagpieTone.Good -> Theme[colors][accentText]
    MagpieTone.Warn, MagpieTone.Bad -> color()
}

/** A tone for a share used up: fine below [warn], a warning from it, a problem from [bad]. */
fun magpieUsedTone(fraction: Double?, warn: Double = 0.75, bad: Double = 0.9): MagpieTone = when {
    fraction == null -> MagpieTone.Neutral
    fraction >= bad -> MagpieTone.Bad
    fraction >= warn -> MagpieTone.Warn
    else -> MagpieTone.Good
}

/**
 * The chart palette, in Luna's order: moonlight (the accent), periwinkle, mint, rose, lilac, amber and sky, then silver.
 * By day the pale tints are deepened a quarter toward the ink so thin lines read on paper.
 */
@Composable
fun magpieSeries(): List<Color> {
    val night = Theme[colors][dev.hermeskotlin.designsystem.background].magpieIsDark()
    val ink = Theme[colors][text]
    val tints = listOf(
        Theme[colors][tintPeriwinkle], Theme[colors][tintMint], Theme[colors][tintRose], Theme[colors][tintLilac],
        Theme[colors][tintAmber], Theme[colors][tintSky], Theme[colors][tintSilver],
    )
    return listOf(Theme[colors][accent]) + if (night) tints else tints.map { lerp(it, ink, 0.25f) }
}

/** The [index]th colour of a chart's series (models, providers, accounts), the same in every tab. */
@Composable
fun magpieSeriesColor(index: Int): Color = magpieSeries().let { it[((index % it.size) + it.size) % it.size] }

internal fun Color.magpieIsDark(): Boolean = (0.2126f * red + 0.7152f * green + 0.0722f * blue) < 0.5f

/** How strongly a chart's area is washed in its line's colour: one even tint, hardly there, so the line is what one sees. */
internal const val MAGPIE_WASH = 0.08f

/** A chart over the words of its axis, left to right in every language: a date stays under the bar it names. */
@Composable
internal fun MagpiePlot(modifier: Modifier = Modifier, spacing: Dp = 6.dp, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

/** The words under a chart, spread evenly over its width, left to right as the chart is (see [magpieAxisStarts]). */
@Composable
internal fun MagpieAxis(labels: List<String>, modifier: Modifier = Modifier) {
    Layout(
        content = {
            labels.forEach { Text(it, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][textTertiary], maxLines = 1) }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val starts = magpieAxisStarts(placeables.map { it.width }, constraints.maxWidth, 6.dp.roundToPx())
        layout(constraints.maxWidth, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEachIndexed { i, label -> starts[i]?.let { label.place(it, 0) } }
        }
    }
}

/** A dashed line's pattern, [on] drawn and [off] left out: a chart's gridlines, or longer for a line that means something. */
internal fun Density.magpieDashes(on: Dp = 2.dp, off: Dp = 3.dp): PathEffect = PathEffect.dashPathEffect(floatArrayOf(on.toPx(), off.toPx()))

/** Draws [bar] from the reader's start: mirrored where the language runs right to left, as the row around it is. */
internal inline fun DrawScope.magpieFromStart(bar: DrawScope.() -> Unit) {
    if (layoutDirection == LayoutDirection.Rtl) scale(-1f, 1f, block = bar) else bar()
}

/** The margin every word of a tab starts on, the page's own: names, rows and figures alike stand under the title. */
internal val MagpieGutter = PageGutter

/** Between one thing and the next, and between the figures of a grid. A part with a name brings more air of its own. */
internal val MagpieGap = 12.dp

/** Between two columns of a wide page: with nothing drawn between them, the air has to say that they are two. */
internal val MagpieColumnAir = 44.dp

/** Over a part's name, on top of the [MagpieGap] above it. */
private val PART_AIR = 20.dp

/** Between rows of chips: a phone's carry their own room in their touch targets, the desktop's are packed tight. */
internal val magpieChipRows: Dp get() = if (isDesktop) 4.dp else 0.dp

/** Whether a tab's scrolling body has already set the gutter, so a skeleton or a notice inside it adds none. */
private val LocalMagpieInset = staticCompositionLocalOf { false }

/** Whether rows stand on the page itself, where air parts them, rather than in a pane, where a hairline does. */
private val LocalMagpieOnPage = staticCompositionLocalOf { false }

/** The gutter still to add here: the page's, or none inside a tab's body. */
private val magpieInset: Dp
    @Composable get() = if (LocalMagpieInset.current) 0.dp else MagpieGutter

/** Digits of one width, so figures under each other line up and a live number doesn't push its neighbours. */
internal fun TextStyle.magpieFigures(): TextStyle = copy(fontFeatureSettings = "tnum, lnum")

/**
 * [fits] to a row for [count] things, or fewer when that keeps the last from standing alone: five as three and two, not
 * four and one.
 */
internal fun magpieEvenRows(count: Int, fits: Int): Int = (fits downTo 2).firstOrNull { count % it != 1 } ?: fits

/**
 * How many figures of at least [minTile] go in a row [available] wide, for [count] of them: up to four. A phone shows
 * two, a little under the asked width if need be, or one when the reader's text is large ([fontScale]).
 */
internal fun magpieStatColumns(count: Int, available: Dp, minTile: Dp, fontScale: Float = 1f): Int {
    if (count <= 1) return 1
    val fits = (available / (minTile * fontScale.coerceIn(1f, 2f))).toInt()
    return magpieEvenRows(count, fits.coerceIn(if (fontScale < 1.3f) 2 else 1, 4).coerceAtMost(count))
}

/** An hour's width in a day-by-hour grid: 24 to a row beside the day [names], never past the page on a narrow phone. */
internal fun magpieHourCell(available: Dp, names: Dp): Dp = ((available - names) / 24).coerceAtLeast(1.dp)

/**
 * Where an axis's labels, [widths] wide, start on a line [available] wide: each centred under its mark, the marks evenly
 * apart, the first and the last kept inside. Where two would come closer than [gap], every other one is left out (null).
 */
internal fun magpieAxisStarts(widths: List<Int>, available: Int, gap: Int): List<Int?> {
    val last = (widths.size - 1).coerceAtLeast(1)
    val starts = widths.mapIndexed { i, w -> (available * i / last - w / 2).coerceIn(0, (available - w).coerceAtLeast(0)) }
    val clear = (1 until starts.size).all { starts[it] >= starts[it - 1] + widths[it - 1] + gap }
    return starts.mapIndexed { i, start -> start.takeIf { clear || i % 2 == 0 } }
}

/**
 * Lays an element out [by] past the words' margin on both sides, without moving what stands round it: a pane, or the light
 * under a row, whose own words then start on the margin again.
 */
internal fun Modifier.magpieReach(by: Dp = LunaRowInset): Modifier = layout { measurable, constraints ->
    val past = by.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = past * 2))
    layout((placeable.width - past * 2).coerceAtLeast(constraints.minWidth), placeable.height) { placeable.place(-past, 0) }
}

/** Makes a row of the page a key: the light under a finger or the mouse reaches [by] past its words, which pad as much. */
@Composable
internal fun Modifier.magpieKey(by: Dp = LunaRowInset, label: String? = null, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    return magpieReach(by)
        .clip(shape)
        .background(pressFill(press))
        .handCursor()
        .clickable(press, rememberHoverIndication(Theme[colors][text], shape), onClickLabel = label, role = Role.Button, onClick = onClick)
}

/** A row of the page, read out as one. With [onClick] it is a key ([magpieKey]) whose words stay on the margin. */
@Composable
internal fun Modifier.magpieRow(onClick: (() -> Unit)?): Modifier =
    if (onClick == null) semantics(mergeDescendants = true) {}
    else magpieKey(onClick = onClick).heightIn(min = MinTouchTarget).padding(horizontal = LunaRowInset)

/**
 * For what stands after a part's name, such as a key: where two parts can stand side by side it makes the name's line no
 * higher than the name does, so that the two start level whether or not something follows their names.
 */
@Composable
internal fun Modifier.magpieLevel(): Modifier = if (!LocalDesktopLayout.current) this else layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val height = minOf(placeable.height, HEAD_LEAST.roundToPx())
    layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
}

/** Less than any part's name is high: a desktop's is 17sp, with no air of its own over or under it. */
private val HEAD_LEAST = 16.dp

/**
 * A tab's scrolling body: everything in it starts on the page's margin, the bottom is clear of the phone's navigation, and
 * it is as wide as a desktop window allows but never wider than reads well.
 */
@Composable
fun MagpieTabScroll(
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    ScrollbarBox(scroll, modifier.fillMaxSize(), bottomInset = PageFoot) {
        CompositionLocalProvider(LocalMagpieInset provides true) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(start = MagpieGutter, end = MagpieGutter, top = 4.dp, bottom = PageFoot)
                    .wrapContentWidth(Alignment.Start)
                    .widthIn(max = 1100.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MagpieGap),
                content = content,
            )
        }
    }
}

/** Two columns side by side on a wide desktop page, one under the other elsewhere. */
@Composable
fun MagpieColumns(
    modifier: Modifier = Modifier,
    wideFrom: Dp = 760.dp,
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (isDesktop && maxWidth >= wideFrom) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap), content = left)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap), content = right)
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                left()
                right()
            }
        }
    }
}

/**
 * Shows [load]: lines of light until the first reply, the error with Try again when there's nothing to show, else
 * [content] under the reply's own notes and, when a read again failed, its error.
 */
@Composable
fun <T : Any> MagpieLoaded(
    load: MagpieLoad<T>,
    modifier: Modifier = Modifier,
    skeleton: @Composable () -> Unit = { MagpieSkeleton() },
    content: @Composable (T) -> Unit,
) {
    val value = load.value
    Box(modifier.fillMaxWidth()) {
        when {
            value == null && load.error != null -> MagpieUnread(load.error, load.retry)
            value == null -> skeleton()
            else -> Column(Modifier.fillMaxWidth()) {
                // The last numbers stay up under what went wrong, with a way to ask again beside it.
                if (load.error != null) {
                    MagpieNotice(load.error, MagpieTone.Bad, Modifier.padding(start = magpieInset, end = magpieInset, bottom = MagpieGap)) {
                        MagpieLink(stringResource(Res.string.magpie_retry), load.retry)
                    }
                }
                content(value)
            }
        }
    }
}

/**
 * Nothing could be read: an eclipse, why, and Try again. Inside a tab's body it is a block of the page, since an
 * [EmptyState] scrolls by itself and can't be measured in something that scrolls too.
 */
@Composable
private fun MagpieUnread(why: String, onRetry: () -> Unit) {
    val failed = stringResource(Res.string.magpie_load_failed)
    val again: @Composable () -> Unit = {
        Button(stringResource(Res.string.magpie_retry), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
    }
    if (!LocalMagpieInset.current) {
        EmptyState(Glyphs.CloudOff, failed, why, error = true, action = again)
        return
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EclipsedMoon(112.dp, Modifier.padding(bottom = 14.dp))
        Text(failed, style = Theme[typography][title], color = Theme[colors][text], modifier = Modifier.semantics { heading() })
        if (why.isNotBlank()) {
            CopyableOnDesktop { Text(why, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.widthIn(max = 440.dp)) }
        }
        Box(Modifier.padding(top = 10.dp)) { again() }
    }
}

/** A tab on its way, as lines of light where its words will be: the figure it leads with, then [cards] parts of a few rows. */
@Composable
fun MagpieSkeleton(cards: Int = 3) {
    val loading = stringResource(Res.string.app_loading)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = magpieInset, vertical = 6.dp).clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(34.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Skeleton(Modifier.width(168.dp).height(44.dp), RoundedCornerShape(Theme[radii][radiusSmall]))
            Skeleton(Modifier.width(220.dp).height(11.dp), CircleShape)
        }
        repeat(cards) { part ->
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Skeleton(Modifier.fillMaxWidth(LINE_WIDTHS[part % LINE_WIDTHS.size] * 0.6f).height(14.dp), CircleShape)
                repeat(2) { row ->
                    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Skeleton(Modifier.fillMaxWidth(LINE_WIDTHS[(part + row + 1) % LINE_WIDTHS.size]).height(11.dp), CircleShape)
                        Skeleton(Modifier.fillMaxWidth().height(2.dp), CircleShape)
                    }
                }
            }
        }
    }
}

private val LINE_WIDTHS = listOf(0.55f, 0.72f, 0.4f, 0.64f)

/** What a tab has to say first, in the book's voice, with a quiet [line] under it. */
@Composable
internal fun MagpieSentence(words: String, modifier: Modifier = Modifier, line: String? = null) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(words, style = Theme[typography][dev.hermeskotlin.designsystem.heading], color = Theme[colors][text])
        if (!line.isNullOrBlank()) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
}

/** The one pane of a tab, for what needs the reader now. It reaches past the margin, so the words in it stand on it. */
@Composable
internal fun MagpiePane(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.magpieReach().fillMaxWidth()) {
        CompositionLocalProvider(LocalMagpieOnPage provides false) {
            Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset, vertical = 6.dp), content = content)
        }
    }
}

/**
 * A part of a tab: its name ([title]) in the serif with a quiet [subtitle] under it and [trailing] at its far end, then
 * [content], all on the page itself with air over it. A small glyph ([icon], in [tint]) can go before the name.
 */
@Composable
fun MagpieCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    icon: ImageVector? = null,
    tint: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val named = title != null
    Column(
        modifier.fillMaxWidth().padding(top = if (named) PART_AIR else 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(MagpieGap),
    ) {
        if (title != null || trailing != null) {
            PartHead(
                name = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (icon != null) UnstyledIcon(icon.duotone(), contentDescription = null, tint = tint ?: Theme[colors][textTertiary], modifier = Modifier.size(20.dp))
                        if (title != null) MagpieCardTitle(title)
                    }
                },
                line = subtitle,
                trailing = trailing,
            )
        }
        CompositionLocalProvider(LocalMagpieOnPage provides true) { content() }
    }
}

/** A part's name, a quiet [line] under it, and what stands at the name's far end, or under it where both don't fit on one line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartHead(name: @Composable () -> Unit, line: String?, trailing: (@Composable RowScope.() -> Unit)?) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (trailing == null) {
            name()
        } else {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(end = 14.dp)) { name() }
                Row(Modifier.magpieLevel(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = trailing)
            }
        }
        if (line != null) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
    }
}

/** The name of a part of a tab, in the serif every page names its parts in. */
@Composable
fun MagpieCardTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, style = groupNameStyle, color = Theme[colors][textSecondary], modifier = modifier.semantics { heading() })
}

/** A name over several parts, a step larger than theirs. */
@Composable
fun MagpieSectionTitle(text: String, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Box(modifier.fillMaxWidth().padding(top = PART_AIR)) {
        PartHead(
            name = {
                Text(
                    text,
                    style = Theme[typography][dev.hermeskotlin.designsystem.heading],
                    color = Theme[colors][dev.hermeskotlin.designsystem.text],
                    modifier = Modifier.semantics { heading() },
                )
            },
            line = null,
            trailing = trailing,
        )
    }
}

/** A few quiet words over some rows or a chart inside a part. */
@Composable
fun MagpieLabel(text: String, modifier: Modifier = Modifier, maxLines: Int = 1) {
    Text(
        text,
        style = Theme[typography][label],
        color = Theme[colors][textTertiary],
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** A quiet line of the page: a note under a list, or what a part has to say when it has nothing to show. */
@Composable
internal fun MagpieQuiet(words: String, modifier: Modifier = Modifier) {
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = modifier)
}

/** Some words of a [MagpieMarked] text: marked in [ink], or plain where they only stand between two that are. An id is set as [code]. */
internal class MagpieWords(val words: String, val ink: Color? = null, val code: Boolean = false)

/** [sentence] with the one gap it has (`%1$s`) filled with [value], marked in [ink] and set as [code] where asked; as it stands where it has none. */
internal fun magpieMarkIn(sentence: String, value: String, ink: Color?, code: Boolean = false): List<MagpieWords> {
    val gap = "%1\$s"
    val at = sentence.indexOf(gap)
    if (at < 0) return listOf(MagpieWords(sentence))
    return listOf(MagpieWords(sentence.substring(0, at)), MagpieWords(value, ink, code), MagpieWords(sentence.substring(at + gap.length)))
}

/**
 * A few lines of text with some of its words marked the way one marks a page with a coloured pencil: a thin line under them,
 * in the colour the chart beside it has for the same thing.
 */
@Composable
internal fun MagpieMarked(
    said: List<MagpieWords>,
    modifier: Modifier = Modifier,
    style: TextStyle = Theme[typography][bodySmall].copy(lineHeight = 26.sp).magpieFigures(),
    color: Color = Theme[colors][textSecondary],
) {
    val face = Theme[typography][code].fontFamily
    val whole = buildAnnotatedString {
        said.forEach { part ->
            // The code face looks larger than the others at the same size.
            if (part.code) withStyle(SpanStyle(fontFamily = face, fontSize = 0.88.em)) { append(part.words) } else append(part.words)
        }
    }
    var set by remember(whole) { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        whole,
        style = style,
        color = color,
        onTextLayout = { set = it },
        // The room under the last line is for its marks: the text itself ends with its letters.
        modifier = modifier.padding(bottom = 6.dp).drawBehind {
            val laid = set ?: return@drawBehind
            val between = if (laid.lineCount > 1) (laid.lastBaseline - laid.firstBaseline) / (laid.lineCount - 1) else 0f
            // Just clear of the letters that hang under the line.
            val under = laid.firstBaseline + style.fontSize.toPx() * 0.34f
            val thick = 2.dp.toPx()
            var from = 0
            said.forEach { part ->
                val until = from + part.words.length
                if (part.ink != null) {
                    laid.stretches(from, until).forEach { (line, start, end) ->
                        drawRoundRect(part.ink, topLeft = Offset(start, under + between * line), size = Size(end - start, thick), cornerRadius = CornerRadius(thick / 2))
                    }
                }
                from = until
            }
        },
    )
}

/** Where the letters [from] up to [until] stand: for each line they are on, its number and from where to where along it. */
private fun TextLayoutResult.stretches(from: Int, until: Int): List<Triple<Int, Float, Float>> =
    (from until until)
        .filterNot { layoutInput.text.text[it].isWhitespace() }
        .groupBy { getLineForOffset(it) }
        .map { (line, letters) ->
            val boxes = letters.map { getBoundingBox(it) }
            Triple(line, boxes.minOf { it.left }, boxes.maxOf { it.right })
        }

/**
 * One headline number: its [value], what it is ([caption]), an optional [detail] line, coloured by [tone]; with a
 * [trend], a thin line of how it came there, in [trendColor] (the tone's or the page's light).
 */
data class MagpieStat(
    val value: String,
    val caption: String,
    val detail: String? = null,
    val tone: MagpieTone = MagpieTone.Neutral,
    val trend: List<Double>? = null,
    val trendColor: Color? = null,
)

/**
 * Headline numbers beside each other, as many to a row as [magpieStatColumns] fits at [minTileWidth], the last row's
 * columns as wide as the others'. [flat], they are a step smaller, for figures inside a part rather than at its head.
 */
@Composable
fun MagpieStatGrid(stats: List<MagpieStat>, modifier: Modifier = Modifier, minTileWidth: Dp = 150.dp, flat: Boolean = false) {
    if (stats.isEmpty()) return
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val perRow = magpieStatColumns(stats.size, maxWidth, minTileWidth, fontScale)
        Column(verticalArrangement = Arrangement.spacedBy(if (flat) 16.dp else MagpieGap)) {
            stats.chunked(perRow).forEach { row ->
                // Figures in a row end level, however their captions wrap.
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    row.forEach { MagpieStatTile(it, Modifier.weight(1f).fillMaxHeight(), flat) }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * One headline number, on the page itself: the figure in the serif, what it counts under it with an optional quiet [icon],
 * an optional [change] (against before, or whose number it is), its detail, and its trend at the foot. With [onClick] all
 * of it takes the tap.
 */
@Composable
fun MagpieStatTile(
    stat: MagpieStat,
    modifier: Modifier = Modifier,
    flat: Boolean = false,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    change: (@Composable () -> Unit)? = null,
) {
    val largest = if (flat) 22.sp else 28.sp
    Column(
        modifier
            .then(if (onClick != null) Modifier.magpieKey(onClick = onClick).padding(horizontal = LunaRowInset) else Modifier.semantics(mergeDescendants = true) {})
            .padding(vertical = if (flat) 0.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        BasicText(
            stat.value,
            style = Theme[typography][title].copy(color = stat.tone.textColor(), fontSize = largest, lineHeight = 1.2.em).magpieFigures(),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = largest),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stat.caption,
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (icon != null) UnstyledIcon(icon, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(15.dp))
        }
        change?.invoke()
        if (!stat.detail.isNullOrBlank()) {
            Text(stat.detail, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        val trend = stat.trend
        if (trend != null && trend.size >= 2) {
            Spacer(Modifier.weight(1f))
            MagpieSparkline(
                trend,
                Modifier.padding(top = 6.dp),
                color = stat.trendColor ?: if (stat.tone == MagpieTone.Neutral) Theme[colors][accent] else stat.tone.color(),
                height = 22.dp,
            )
        }
    }
}

/**
 * One figure among others in a part: the [value] over its [name], with an optional [detail] under them, in the sans so that
 * several line up. A [faint] one steps back, for a count of nothing among others that count something.
 */
@Composable
internal fun MagpieFigure(
    name: String,
    value: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    tone: MagpieTone = MagpieTone.Neutral,
    valueLines: Int = 1,
    faint: Boolean = false,
) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            value,
            style = Theme[typography][body].copy(fontWeight = FontWeight.Medium, lineHeight = 22.sp).magpieFigures(),
            color = if (faint && tone == MagpieTone.Neutral) Theme[colors][textMuted] else tone.textColor(),
            maxLines = valueLines,
            overflow = TextOverflow.Ellipsis,
        )
        Text(name, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!detail.isNullOrBlank()) {
            Text(detail, style = Theme[typography][caption], color = Theme[colors][textMuted], maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A change against before, in words ("16% more"): quiet unless it went the wrong way. */
@Composable
internal fun MagpieChange(words: String, tone: MagpieTone, modifier: Modifier = Modifier) {
    val wrong = tone == MagpieTone.Warn || tone == MagpieTone.Bad
    Text(
        words,
        style = Theme[typography][caption].magpieFigures(),
        color = if (wrong) tone.color() else Theme[colors][textTertiary],
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * Words that do something (show more, open another tab, clear), in the light links have, with an optional [icon] after
 * them. What takes the tap is a full target high and reaches a little past the words, which stay on their margin.
 */
@Composable
internal fun MagpieLink(words: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val ink = Theme[colors][accentText]
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val press = remember { MutableInteractionSource() }
    Row(
        modifier
            .magpieReach(LINK_REACH)
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(ink, shape), role = Role.Button, onClick = onClick)
            .padding(horizontal = LINK_REACH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(words, style = Theme[typography][label], color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (icon != null) UnstyledIcon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
    }
}

private val LINK_REACH = 10.dp

/** A word or two that say what a thing is or how it stands, after its name: words alone, in [tone]'s ink when it matters. */
@Composable
fun MagpiePill(text: String, tone: MagpieTone = MagpieTone.Neutral, modifier: Modifier = Modifier) {
    Text(
        text,
        style = Theme[typography][caption],
        color = if (tone == MagpieTone.Neutral) Theme[colors][textTertiary] else tone.textColor(),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * A state as a small moon, beside the words that say it: dark for nothing to tell, full and lit when all is well, copper
 * for something to look at, and dark in the danger's own colour for what broke.
 */
@Composable
fun MagpieDot(tone: MagpieTone, modifier: Modifier = Modifier, size: Dp = MARK) {
    // Under this it is a dot again, and its phase can't be seen.
    val face = size.coerceAtLeast(10.dp)
    when (tone) {
        MagpieTone.Neutral -> PhaseMark(0f, modifier, face, PhaseTone.Quiet)
        MagpieTone.Accent, MagpieTone.Good -> PhaseMark(1f, modifier, face)
        MagpieTone.Warn -> PhaseMark(1f, modifier, face, PhaseTone.NeedsYou)
        MagpieTone.Bad -> {
            val ink = Theme[colors][danger]
            Canvas(modifier.size(face)) {
                val rim = 1.25.dp.toPx()
                val radius = (this.size.minDimension - rim) / 2
                drawCircle(ink.fade(0.28f), radius)
                drawCircle(ink, radius, style = Stroke(rim))
            }
        }
    }
}

/** A small moon's size beside a line of words. */
private val MARK = 12.dp

/** How far in the words of a [MagpieState] start: what stands under them, and a hairline between two of them, begins there. */
internal val MagpieStateWords = MARK + 14.dp

/**
 * How something stands: its small moon ([tone], or half lit while it is under way: [busy]), the [words] that say so and a
 * quiet [line] under them, with [trailing] at the far end. The moon, the first line of the words and a key at the end
 * share one height, so they stay level however many lines there are.
 */
@Composable
internal fun MagpieState(
    words: String,
    modifier: Modifier = Modifier,
    line: String? = null,
    tone: MagpieTone = MagpieTone.Good,
    busy: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val first = with(LocalDensity.current) { lunaRowWords.lineHeight.toDp() }
    val tall = maxOf(MinTouchTarget, first)
    // The row itself is what a screen reader stops at, so one that is a key says its words; a key at its end stays its own.
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(MagpieStateWords - MARK)) {
        Box(Modifier.height(tall), contentAlignment = Alignment.Center) {
            if (busy) PhaseMark(0.5f, size = MARK, tone = PhaseTone.Working) else MagpieDot(tone)
        }
        Column(Modifier.weight(1f).padding(vertical = (tall - first) / 2), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(words, style = lunaRowWords, color = Theme[colors][text])
            if (!line.isNullOrBlank()) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        trailing?.invoke(this)
    }
}

/**
 * How much of something is used: a thin line, lit as far as [fraction] (0..1) goes, in [tone]'s colour, with a small tick at
 * [mark] (0..1), where it would be by now at an even pace.
 */
@Composable
fun MagpieMeter(fraction: Double?, modifier: Modifier = Modifier, tone: MagpieTone = magpieUsedTone(fraction), height: Dp = 2.dp, mark: Double? = null) =
    MagpieLine(fraction ?: 0.0, tone.color(), modifier, height, mark)

/**
 * A line lit in [ink] as far as [fraction] goes, over a faint rest, with a tick across it at [mark]. Never thicker than a
 * line, whatever [height] is asked for.
 */
@Composable
internal fun MagpieLine(fraction: Double, ink: Color, modifier: Modifier = Modifier, height: Dp = 2.dp, mark: Double? = null) {
    val lit = fraction.coerceIn(0.0, 1.0).toFloat()
    // Strong enough to be seen to its end: how much is left is read off it.
    val rest = Theme[colors][strokeStrong]
    val tick = Theme[colors][textSecondary]
    Canvas(modifier.fillMaxWidth().height(height.coerceAtMost(3.dp))) {
        val round = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(rest, cornerRadius = round)
        magpieFromStart {
            if (lit > 0f) drawRoundRect(ink, size = Size((size.width * lit).coerceAtLeast(size.height), size.height), cornerRadius = round)
            if (mark != null) {
                // Past the line on both sides, so it is seen on the lit part as on the rest.
                val wide = 1.5.dp.toPx()
                val past = 3.dp.toPx()
                val x = (size.width * mark.coerceIn(0.0, 1.0).toFloat() - wide / 2).coerceAtMost(size.width - wide).coerceAtLeast(0f)
                drawRoundRect(tick, topLeft = Offset(x, -past), size = Size(wide, size.height + past * 2), cornerRadius = CornerRadius(wide / 2))
            }
        }
    }
}

/**
 * A part of a whole, the way the pages list models, apps and allowances: its [name] and its [value] on one line, a thin
 * line under them lit as far as its [share] goes, and with that line what else is worth knowing ([detail]); with no share
 * to tell (null), only the words. [color] is a chart's own, for one of its series; a [tone] of warning colours the line and
 * the value's ink instead. [mark] is a [MagpieMeter]'s.
 */
@Composable
internal fun MagpieShareRow(
    name: String,
    value: String,
    share: Double?,
    modifier: Modifier = Modifier,
    detail: String? = null,
    color: Color = Theme[colors][accent],
    tone: MagpieTone = MagpieTone.Neutral,
    mark: Double? = null,
) {
    Box(modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {}) { MagpieShareLines(name, value, share, detail, color, tone, mark) }
}

/** What a [MagpieShareRow] shows, for a key that holds it among other words and is read out as one with them. */
@Composable
internal fun MagpieShareLines(
    name: String,
    value: String,
    share: Double?,
    detail: String? = null,
    color: Color = Theme[colors][accent],
    tone: MagpieTone = MagpieTone.Neutral,
    mark: Double? = null,
) {
    val warns = tone == MagpieTone.Warn || tone == MagpieTone.Bad
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).alignByBaseline())
            Text(value, style = lunaRowWords.copy(fontWeight = FontWeight.Normal).magpieFigures(), color = tone.textColor(), maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        when {
            share != null -> LineAndWords(share, if (warns) tone.color() else color, detail, mark)
            !detail.isNullOrBlank() -> LineWords(detail)
        }
    }
}

/** The quiet words that go with a thin line. */
@Composable
private fun LineWords(words: String) =
    Text(words, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][textTertiary], maxLines = 3, overflow = TextOverflow.Ellipsis)

/**
 * A thin line lit in [ink] as far as [share] goes, ticked at [mark], with [words] under it. It is always as long as the row:
 * the shares of a list can only be told apart by eye on lines of one length.
 */
@Composable
private fun LineAndWords(share: Double, ink: Color, words: String?, mark: Double?) {
    MagpieLine(share, ink, Modifier.padding(vertical = 5.dp), mark = mark)
    if (!words.isNullOrBlank()) LineWords(words)
}

/**
 * A row of a list of counts: the [name], its count [n] and, after a line as long as it is against [max], its share of
 * [total]. The row that is Hermes's own says so ([mark]) and has the page's light; the others' lines are quieter.
 */
@Composable
internal fun MagpieBarRow(name: String, n: Long, max: Long, total: Long, mark: String? = null) = MagpieShareRow(
    name = name,
    value = magpieCount(n),
    share = if (max > 0) n.toDouble() / max else 0.0,
    detail = listOfNotNull(mark, if (total > 0) magpiePercent(n.toDouble() / total) else null).joinToString(", "),
    color = (if (mark != null) MagpieTone.Accent else MagpieTone.Neutral).color(),
)

/** A place in a line, or a count, as a plain figure: in a chart's colour ([fill]) when it goes with one of its parts, else in [tone]'s ink. */
@Composable
internal fun MagpieRank(words: String, modifier: Modifier = Modifier, fill: Color? = null, tone: MagpieTone = MagpieTone.Neutral) {
    Text(
        words,
        style = Theme[typography][label].magpieFigures(),
        color = fill ?: if (tone == MagpieTone.Neutral) Theme[colors][textTertiary] else tone.textColor(),
        maxLines = 1,
        modifier = modifier.widthIn(min = 20.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)),
    )
}

/**
 * One of the accounts Magpie lined up for a request: its [place] in the line, marked in [tone] for the one the request
 * went to, its [name] with what's known of it under it, and how much of its allowance is [used] (percent, null when
 * nobody knows) over a thin line in [usedTone].
 */
@Composable
internal fun MagpieCandidate(
    place: Int,
    name: String,
    details: List<String>,
    used: Double?,
    usedTone: MagpieTone,
    tone: MagpieTone = MagpieTone.Neutral,
    usedDetail: String? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MagpieRank("$place", Modifier.alignByBaseline(), tone = tone)
        Column(Modifier.weight(1f).alignByBaseline(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(name, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            details.filter { it.isNotBlank() }.forEach {
                Text(it, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(
            Modifier.width(76.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)).alignByBaseline(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val figure = lunaRowWords.copy(fontWeight = FontWeight.Normal).magpieFigures()
            if (used == null) {
                Text("—", style = figure, color = Theme[colors][textTertiary])
            } else {
                Text(magpieFixed(used, 0) + "%", style = figure, color = Theme[colors][text], maxLines = 1)
                MagpieMeter(used / 100, tone = usedTone)
                if (usedDetail != null) {
                    Text(usedDetail, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][textTertiary], textAlign = TextAlign.End, maxLines = 2)
                }
            }
        }
    }
}

/**
 * A row of a list on the page itself: an optional two-tone [icon] in the marks' column, the [title] with its [detail] under
 * it, a [value] (and [valueDetail]) at the far end, then [trailing]. With [onClick] the whole row takes the tap and lights
 * up under it; nothing at its end says so, as with every row that opens something.
 */
@Composable
fun MagpieRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    value: String? = null,
    valueDetail: String? = null,
    icon: ImageVector? = null,
    tone: MagpieTone = MagpieTone.Neutral,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .then(if (onClick != null) Modifier.magpieKey(onClick = onClick).padding(horizontal = LunaRowInset) else Modifier)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MagpieGap),
    ) {
        if (icon != null) {
            Box(Modifier.padding(end = LunaMarkGap - MagpieGap).size(LunaMarkColumn), contentAlignment = Alignment.Center) {
                UnstyledIcon(icon.duotone(), contentDescription = null, tint = tone.tint(), modifier = Modifier.size(24.dp))
            }
        }
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = lunaRowWords, color = Theme[colors][text], maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        if (value != null || valueDetail != null) {
            // Never so wide that a long value squeezes the title out on a narrow phone.
            Column(Modifier.widthIn(max = 168.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (value != null) {
                    Text(value, style = lunaRowWords.copy(fontWeight = FontWeight.Normal).magpieFigures(), color = tone.textColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (valueDetail != null) {
                    Text(valueDetail, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        trailing?.invoke()
    }
}

/**
 * The faint light on a row that's the one picked ([on]), drawn past its ends as a pressed row's is: its words stay in line
 * with the others whether it's picked or not. A screen reader says which one it is.
 */
@Composable
internal fun Modifier.magpiePicked(on: Boolean): Modifier {
    val row = semantics { selected = on }
    if (!on) return row
    val fill = Theme[colors][surface2]
    val radius = Theme[radii][radiusMedium]
    return row.drawBehind {
        val past = LunaRowInset.toPx()
        drawRoundRect(fill, topLeft = Offset(-past, 0f), size = Size(size.width + past * 2, size.height), cornerRadius = CornerRadius(radius.toPx()))
    }
}

/**
 * A table's column heading, its words at the cell's end (over numbers) or start. With [onSort] a tap sorts by the
 * column; the one [sorted] by is brighter, its arrow showing which way.
 */
@Composable
internal fun MagpieHeadCell(
    words: String,
    modifier: Modifier = Modifier,
    end: Boolean = true,
    sorted: Boolean = false,
    ascending: Boolean = false,
    onSort: (() -> Unit)? = null,
) {
    Row(
        modifier.heightIn(min = MinTouchTarget).then(if (onSort != null) Modifier.handCursor().clickable(role = Role.Button, onClick = onSort) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(4.dp, if (end) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            words,
            style = Theme[typography][caption],
            color = if (sorted) Theme[colors][text] else Theme[colors][textTertiary],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (sorted) {
            UnstyledIcon(if (ascending) Glyphs.ArrowUp else Glyphs.ArrowDown, contentDescription = null, tint = Theme[colors][accentText], modifier = Modifier.size(12.dp))
        }
    }
}

/** A label and its value at the two ends of a line, for details; a value too long for the line goes under its label. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MagpieKeyValue(label: String, value: String, modifier: Modifier = Modifier, tone: MagpieTone = MagpieTone.Neutral) {
    FlowRow(
        modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(end = 14.dp))
        Text(value, style = Theme[typography][bodySmall].magpieFigures(), color = tone.textColor(), maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One figure in a [MagpieTableRow]: the column it stands in ([of], which a screen reader says before it), its [value], a dash
 * where nobody keeps it, and a quiet [detail] under that. One that has little to say steps back beside the others ([faint]).
 */
internal class MagpieCell(val of: String, val value: String, val detail: String? = null, val tone: MagpieTone = MagpieTone.Neutral, val faint: Boolean = false) {
    val spoken: String? get() = if (value == "—") null else listOfNotNull("$of $value", detail).joinToString(", ")
}

/** How wide a table's column of figures is: room for its numbers, and for its name on two lines. */
private val figureColumn: Dp
    @Composable get() = 76.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)

/** The names over the columns of the [MagpieTableRow]s under it, each with what its figures are out of where that is told. */
@Composable
internal fun MagpieTableHead(columns: List<Pair<String, String?>>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Bottom) {
        Spacer(Modifier.weight(1f))
        columns.forEach { (name, of) ->
            Column(Modifier.padding(start = 10.dp).width(figureColumn), horizontalAlignment = Alignment.End) {
                Text(name, style = Theme[typography][caption], color = Theme[colors][textSecondary], textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (of != null) Text(of, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][textTertiary], maxLines = 1)
            }
        }
    }
}

/**
 * A row of a table on the page itself: what is counted ([name]), a figure in each column ([cells]) and under them [words] on
 * what they mean, in the ink of a [wordsTone] that warns. [mark] is its colour in the chart that goes with the table.
 */
@Composable
internal fun MagpieTableRow(
    name: String,
    cells: List<MagpieCell>,
    modifier: Modifier = Modifier,
    words: String? = null,
    wordsTone: MagpieTone = MagpieTone.Neutral,
    mark: Color? = null,
) {
    val first = with(LocalDensity.current) { lunaRowWords.lineHeight.toDp() }
    val warns = wordsTone == MagpieTone.Warn || wordsTone == MagpieTone.Bad
    val spoken = (listOf(name) + cells.mapNotNull { it.spoken } + listOfNotNull(words)).joinToString(", ")
    Column(
        modifier.fillMaxWidth().padding(vertical = 7.dp).clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            if (mark != null) {
                Box(Modifier.width(MagpieStateWords).height(first), contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.width(12.dp).height(3.dp).background(mark, CircleShape))
                }
            }
            Text(name, style = lunaRowWords, color = Theme[colors][text], modifier = Modifier.weight(1f))
            cells.forEach { cell ->
                Column(Modifier.padding(start = 10.dp).width(figureColumn), horizontalAlignment = Alignment.End) {
                    Text(
                        cell.value,
                        style = lunaRowWords.copy(fontWeight = FontWeight.Normal).magpieFigures(),
                        color = if (cell.faint) Theme[colors][textTertiary] else cell.tone.textColor(),
                        maxLines = 1,
                    )
                    if (cell.detail != null) Text(cell.detail, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][textTertiary], maxLines = 1)
                }
            }
        }
        if (words != null) {
            Text(
                words,
                style = Theme[typography][bodySmall],
                color = if (warns) wordsTone.color() else Theme[colors][textTertiary],
                modifier = Modifier.padding(start = if (mark != null) MagpieStateWords else 0.dp),
            )
        }
    }
}

/** What parts two rows: a hairline in a pane, from where their words start; on the page itself nothing but a little air. */
@Composable
fun MagpieDivider(modifier: Modifier = Modifier) {
    if (LocalMagpieOnPage.current) Spacer(modifier.height(2.dp))
    else Box(modifier.fillMaxWidth().height(1.dp).background(Theme[colors][stroke]))
}

/**
 * A short message on the page: what a reply couldn't read, a warning, a result. Its small moon says how it stands
 * ([MagpieDot]), or an [icon] what it is about; with an [action], a link under it.
 */
@Composable
fun MagpieNotice(
    message: String,
    tone: MagpieTone = MagpieTone.Warn,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(StatusWordsStart - MARK)) {
        WordsMark(icon, tone)
        Column(Modifier.weight(1f)) {
            CopyableOnDesktop { Text(message, style = Theme[typography][bodySmall], color = Theme[colors][text]) }
            action?.invoke()
        }
    }
}

/** The mark before a line of small words, level with the middle of the first of them. */
@Composable
private fun WordsMark(icon: ImageVector?, tone: MagpieTone) {
    val words = Theme[typography][bodySmall]
    val line = with(LocalDensity.current) { words.lineHeight.toDp() }
    Box(Modifier.width(MARK).height(line), contentAlignment = Alignment.Center) {
        if (icon == null) MagpieDot(tone)
        else UnstyledIcon(icon, contentDescription = null, tint = if (tone == MagpieTone.Neutral) Theme[colors][textTertiary] else tone.color(), modifier = Modifier.requiredSize(16.dp))
    }
}

/** The reply's own notes (parts Magpie couldn't read), at most [max] shown, the rest counted. */
@Composable
fun MagpieNotes(notes: List<String>, modifier: Modifier = Modifier, max: Int = 3) {
    if (notes.isEmpty()) return
    val more = notes.size - max
    val rest = if (more > 0) pluralStringResource(Res.plurals.moon_magpiea_more_notes, more, more) else null
    MagpieNotice((notes.take(max) + listOfNotNull(rest)).joinToString("\n"), MagpieTone.Warn, modifier)
}

/** Quiet words where a list or a chart has nothing to show, after a dark moon, or a full one ([tone]) when nothing is good news. */
@Composable
fun MagpieEmpty(
    text: String = stringResource(Res.string.magpie_empty),
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tone: MagpieTone = MagpieTone.Neutral,
) {
    Row(modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(StatusWordsStart - MARK)) {
        WordsMark(icon, tone)
        Text(text, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.weight(1f, fill = false))
    }
}

/** How wide a slim bar is in a [slot] of its chart: a line where there is room, never touching its neighbour. */
private fun Density.slimBar(slot: Float): Float = (slot * 0.46f).coerceIn(1.5.dp.toPx(), 7.dp.toPx()).coerceAtMost(slot * 0.8f)

/** Tells [onSelect] which of [count] slots was tapped, or null when it was the one already [selected]. */
private fun Modifier.picksSlot(count: Int, selected: Int?, onSelect: ((Int?) -> Unit)?): Modifier =
    if (onSelect == null) {
        this
    } else {
        pointerInput(count, selected, onSelect) {
            detectTapGestures { offset ->
                val index = (offset.x / (size.width.toFloat() / count)).toInt().coerceIn(0, count - 1)
                onSelect(if (index == selected) null else index)
            }
        }
    }

/** What a bar keeps of its light beside the one picked, and beside the highest when none is. */
private const val UNPICKED = 0.3f
private const val BELOW_PEAK = 0.55f

/**
 * [values] as slim bars on one line, in [color] (or [barColors] per bar): the highest in full light and the rest a step
 * back, or the [selected] one while one is picked. A tap picks a bar ([onSelect] with its index) or, on the one picked,
 * drops it. Draws nothing for no values; a value of nothing is a dot on the line.
 */
@Composable
fun MagpieBars(
    values: List<Double>,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    color: Color = Theme[colors][accent],
    barColors: List<Color>? = null,
    selected: Int? = null,
    onSelect: ((Int?) -> Unit)? = null,
    description: String? = null,
) {
    if (values.isEmpty()) return
    val peak = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val nothing = Theme[colors][surface3]
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .picksSlot(values.size, selected, onSelect)
            .semantics { if (description != null) contentDescription = description },
    ) {
        val slot = size.width / values.size
        val wide = slimBar(slot)
        val low = 2.dp.toPx()
        values.forEachIndexed { index, value ->
            val x = index * slot + (slot - wide) / 2
            val tall = if (value > 0) (size.height * (value / peak).toFloat().coerceIn(0f, 1f)).coerceAtLeast(low) else low
            val ink = barColors?.getOrNull(index) ?: color
            val fill = when {
                value <= 0 -> nothing
                selected != null -> if (index == selected) ink else ink.fade(UNPICKED)
                barColors != null || value >= peak -> ink
                else -> ink.fade(BELOW_PEAK)
            }
            drawRoundRect(fill, topLeft = Offset(x, size.height - tall), size = Size(wide, tall), cornerRadius = CornerRadius(minOf(wide, tall) / 2))
        }
    }
}

/**
 * Slim bars of several parts: for each bar, [stacks] its parts bottom up, part `i` in [partColors]`[i]`. A tap picks a bar
 * as in [MagpieBars].
 */
@Composable
fun MagpieStackedBars(
    stacks: List<List<Double>>,
    partColors: List<Color>,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    selected: Int? = null,
    onSelect: ((Int?) -> Unit)? = null,
    description: String? = null,
) {
    if (stacks.isEmpty()) return
    val peak = stacks.maxOfOrNull { it.sum() }?.takeIf { it > 0 } ?: 1.0
    val nothing = Theme[colors][surface3]
    val series = magpieSeries()
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .picksSlot(stacks.size, selected, onSelect)
            .semantics { if (description != null) contentDescription = description },
    ) {
        val slot = size.width / stacks.size
        val wide = slimBar(slot)
        val low = 2.dp.toPx()
        stacks.forEachIndexed { index, parts ->
            val x = index * slot + (slot - wide) / 2
            val total = parts.sum()
            if (total <= 0) {
                drawRoundRect(nothing, topLeft = Offset(x, size.height - low), size = Size(wide, low), cornerRadius = CornerRadius(low / 2))
                return@forEachIndexed
            }
            val dim = selected != null && index != selected
            val tall = (size.height * (total / peak).toFloat()).coerceAtLeast(low)
            // The whole stack is clipped to one bar with round ends, its parts drawn inside it.
            val bar = Path().apply {
                addRoundRect(RoundRect(left = x, top = size.height - tall, right = x + wide, bottom = size.height, cornerRadius = CornerRadius(minOf(wide, tall) / 2)))
            }
            clipPath(bar) {
                var top = size.height
                parts.forEachIndexed { part, value ->
                    if (value <= 0) return@forEachIndexed
                    val h = (tall * (value / total).toFloat()).coerceAtLeast(1f)
                    val ink = partColors.getOrElse(part) { series[part % series.size] }
                    drawRect(if (dim) ink.fade(UNPICKED) else ink, topLeft = Offset(x, top - h), size = Size(wide, h))
                    top -= h
                }
            }
        }
    }
}

/** Which of [values] is the highest, the latest where several are; null when none is more than nothing. */
internal fun magpiePeak(values: List<Double>): Int? = values.maxOrNull()?.takeIf { it > 0 }?.let { values.lastIndexOf(it) }

/**
 * The one chart of a tab: a value for each day or hour ([values]) as slim bars, with [name]'s words for the highest over it,
 * or for the one picked, and [ends] along the line under them. A dashed line stands at their [mean]. Where the bars are made
 * of several things, [parts] are each bar's, in [partColors].
 */
@Composable
internal fun MagpieChart(
    values: List<Double>,
    name: (Int) -> String,
    ends: List<String>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 116.dp,
    selected: Int? = null,
    onSelect: ((Int?) -> Unit)? = null,
    mean: Double? = null,
    parts: List<List<Double>>? = null,
    partColors: List<Color> = emptyList(),
) {
    val peak = magpiePeak(values)
    val said = selected?.takeIf { it in values.indices } ?: peak
    val spoken = when (said) {
        null -> description
        selected -> description + ", " + name(said)
        else -> description + ", " + stringResource(Res.string.moon_magpiea_at_most, name(said))
    }
    val level = Theme[colors][textMuted]
    MagpiePlot(modifier, spacing = 5.dp) {
        if (said != null) ChartWords(name(said), (said + 0.5f) / values.size, picked = said == selected)
        Box {
            if (parts != null) {
                MagpieStackedBars(parts, partColors, height = height, selected = selected, onSelect = onSelect, description = spoken)
            } else {
                MagpieBars(values, height = height, selected = selected, onSelect = onSelect, description = spoken)
            }
            if (mean != null && peak != null) {
                Canvas(Modifier.matchParentSize()) {
                    val y = size.height - size.height * (mean / values[peak]).toFloat().coerceIn(0f, 1f)
                    drawLine(level, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = magpieDashes(4.dp, 3.dp))
                }
            }
        }
        MagpieAxis(ends)
    }
}

/** Words centred over one place of a chart ([at], 0..1 across it), kept inside it at either end. The chart's own description says them. */
@Composable
private fun ChartWords(words: String, at: Float, picked: Boolean) {
    Layout(
        content = {
            Text(
                words,
                style = Theme[typography][caption].magpieFigures(),
                color = Theme[colors][if (picked) text else textSecondary],
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
    ) { measurables, constraints ->
        val label = measurables.single().measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, label.height) {
            label.place((constraints.maxWidth * at - label.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - label.width).coerceAtLeast(0)), 0)
        }
    }
}

/**
 * How large an hour's dot is in a [MagpieHours], against the largest: by its area as much as its [value] is of the [peak],
 * though never too small to be seen; 0 for nothing, null for an hour nobody knows yet.
 */
internal fun magpieHourLight(value: Double?, peak: Double): Float? = when {
    value == null -> null
    value <= 0 || peak <= 0 -> 0f
    else -> sqrt(value / peak).toFloat().coerceIn(0.3f, 1f)
}

/**
 * Days by their hours as a clear night: a dot for every hour, the larger the busier, a speck where nothing came and none for
 * an hour still to come (null). [rows] are the days with their 24 hours, [names] what they are called; a month's stand closer
 * and every other one is named. A tap picks an hour by its row and hour, or drops the one [picked].
 */
@Composable
internal fun MagpieHours(
    rows: List<List<Double?>>,
    names: List<String>,
    description: String,
    modifier: Modifier = Modifier,
    picked: Pair<Int, Int>? = null,
    onPick: (Pair<Int, Int>?) -> Unit = {},
) {
    if (rows.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val small = Theme[typography][caption].magpieFigures().copy(color = Theme[colors][textTertiary])
    val lit = Theme[colors][accent]
    val speck = Theme[colors][surface3]
    val ring = Theme[colors][text]
    val peak = rows.maxOf { hours -> hours.maxOfOrNull { it ?: 0.0 } ?: 0.0 }
    val close = rows.size > 10
    val line = with(density) { small.lineHeight.toDp() }
    val tall = if (close) line * 0.72f else line + 5.dp
    val named = remember(names, small, density) { names.map { measurer.measure(it, small) } }
    val lead = with(density) { (named.maxOfOrNull { it.size.width } ?: 0).toDp() } + 10.dp
    MagpiePlot(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(tall * rows.size + 6.dp + line)
                .semantics { contentDescription = description }
                .pointerInput(rows, picked, lead, onPick) {
                    detectTapGestures { tap ->
                        val row = (tap.y / tall.toPx()).toInt()
                        val hour = ((tap.x - lead.toPx()) / magpieHourCell(size.width.toDp(), lead).toPx()).toInt()
                        if (tap.x >= lead.toPx() && rows.getOrNull(row)?.getOrNull(hour) != null) {
                            onPick(if (picked == row to hour) null else row to hour)
                        }
                    }
                },
        ) {
            val from = lead.toPx()
            val wide = magpieHourCell(size.width.toDp(), lead).toPx()
            val high = tall.toPx()
            // The busiest almost fills its place, but stays a dot on a wide page.
            val largest = (minOf(wide, high) / 2 - 0.75.dp.toPx()).coerceIn(1.dp.toPx(), 7.dp.toPx())
            rows.forEachIndexed { r, hours ->
                val y = (r + 0.5f) * high
                // Back from the latest, whose name matters most.
                if (!close || (rows.lastIndex - r) % 2 == 0) named.getOrNull(r)?.let { drawText(it, topLeft = Offset(0f, y - it.size.height / 2f)) }
                hours.forEachIndexed { h, value ->
                    val light = magpieHourLight(value, peak) ?: return@forEachIndexed
                    val at = Offset(from + (h + 0.5f) * wide, y)
                    if (light > 0f) drawCircle(lit.fade(0.45f + 0.55f * light), largest * light, at) else drawCircle(speck, 1.dp.toPx(), at)
                    if (picked == r to h) drawCircle(ring, largest + 1.5.dp.toPx(), at, style = Stroke(1.25.dp.toPx()))
                }
            }
            for (h in 0 until 24 step 6) {
                val hour = measurer.measure("$h", small)
                drawText(hour, topLeft = Offset(from + (h + 0.5f) * wide - hour.size.width / 2f, size.height - hour.size.height))
            }
        }
    }
}

/**
 * A thin line through [values], scaled to their range or to [range] where it means something by itself (0 to 100 of an
 * allowance), for a trend beside a number, a dot on the latest value; with [fill], one even wash of its colour under it.
 */
@Composable
fun MagpieSparkline(
    values: List<Double>,
    modifier: Modifier = Modifier,
    color: Color = Theme[colors][accent],
    height: Dp = 28.dp,
    fill: Boolean = false,
    range: ClosedFloatingPointRange<Double>? = null,
) {
    if (values.size < 2) {
        Spacer(modifier.height(height))
        return
    }
    val low = range?.start ?: values.min()
    val span = ((range?.endInclusive ?: values.max()) - low).takeIf { it > 0 } ?: 1.0
    Canvas(modifier.fillMaxWidth().height(height)) {
        val thick = 1.5.dp.toPx()
        // The latest value's dot stays inside the chart, so the line ends where it does.
        val dot = 2.25.dp.toPx()
        val step = (size.width - dot) / (values.size - 1)
        val path = Path()
        var lastX = 0f
        var lastY = 0f
        values.forEachIndexed { index, value ->
            val x = index * step
            val y = size.height - ((value - low) / span).coerceIn(0.0, 1.0).toFloat() * (size.height - dot * 2) - dot
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            lastX = x
            lastY = y
        }
        if (fill) {
            val area = Path().apply {
                addPath(path)
                lineTo(lastX, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(area, color.fade(MAGPIE_WASH))
        }
        drawPath(path, color.fade(0.8f), style = Stroke(width = thick, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = dot, center = Offset(lastX, lastY))
    }
}

/** A legend entry: a short line in [color], as the chart draws it, the [label] and an optional [value]. */
@Composable
fun MagpieLegend(color: Color, label: String, modifier: Modifier = Modifier, value: String? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.width(12.dp).height(3.dp).background(color, CircleShape))
        Text(label, style = Theme[typography][caption], color = Theme[colors][textSecondary], maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (value != null) Text(value, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][text], maxLines = 1)
    }
}

/** Shares of a whole as one thin line in as many colours ([partColors]), for "where it went" at a glance. */
@Composable
fun MagpieShareBar(parts: List<Double>, partColors: List<Color>, modifier: Modifier = Modifier, height: Dp = 3.dp) {
    val total = parts.sum()
    val rest = Theme[colors][strokeStrong]
    val series = magpieSeries()
    Canvas(modifier.fillMaxWidth().height(height.coerceAtMost(3.dp)).clip(CircleShape)) {
        if (total <= 0) {
            drawRect(rest)
            return@Canvas
        }
        val gap = 2.dp.toPx()
        magpieFromStart {
            var x = 0f
            parts.forEachIndexed { index, part ->
                if (part <= 0) return@forEachIndexed
                val w = size.width * (part / total).toFloat()
                drawRect(partColors.getOrElse(index) { series[index % series.size] }, topLeft = Offset(x, 0f), size = Size((w - gap).coerceAtLeast(1f), size.height))
                x += w
            }
        }
    }
}

/** A row of choices (a period, a filter), the [selected] one lit; it wraps when it can't fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> MagpieChoices(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(magpieChipRows),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            Chip(text = label(option), selected = option == selected, onClick = { onSelect(option) })
        }
    }
}

/** How tall a menu of choices gets before it scrolls. */
private val PICKER_HEIGHT = 420.dp

/**
 * A menu of [options] under its [anchor], which is given the words of the one [selected] and what opens the menu. [count]
 * says how many there are of an option, where they are counted; [alignment] is the anchor's edge the menu lines up with.
 */
@Composable
internal fun <T> MagpiePicker(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    icon: ImageVector,
    alignment: AnchorAlignment = AnchorAlignment.End,
    count: (T) -> Int? = { null },
    anchor: @Composable (words: String, open: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    DropdownMenu(
        expanded = open,
        onExpandedChange = { open = it },
        alignment = alignment,
        maxHeight = PICKER_HEIGHT,
        items = {
            options.forEach { option ->
                MenuChoice(
                    label(option),
                    icon,
                    selected = option == selected,
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                    count = count(option),
                )
            }
        },
    ) { anchor(label(selected)) { open = true } }
}

/**
 * Words that say how a list stands (its order, how many a page holds, whose it is) and open a menu of how else it could:
 * the small arrow after them says so.
 */
@Composable
internal fun <T> MagpiePick(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    alignment: AnchorAlignment = AnchorAlignment.End,
    count: (T) -> Int? = { null },
) {
    MagpiePicker(options, selected, onSelect, label, icon, alignment, count) { words, open -> MagpieLink(words, open, modifier, Glyphs.ChevronDown) }
}

/** What a tab's numbers cover ([words]) and when they were read, on one quiet line under its period. */
@Composable
internal fun MagpieCovers(words: String, fetchedAt: String?, modifier: Modifier = Modifier) {
    Text(
        if (fetchedAt == null) words else stringResource(Res.string.moon_magpiea_covers, words, magpieAgo(fetchedAt)),
        style = Theme[typography][bodySmall],
        color = Theme[colors][textTertiary],
        modifier = modifier,
    )
}

/** "Updated 2 min ago" for a reply's [fetchedAt], quiet, for a tab's foot or a part's corner. */
@Composable
fun MagpieUpdated(fetchedAt: String?, modifier: Modifier = Modifier) {
    if (fetchedAt == null) return
    Text(
        stringResource(Res.string.magpie_updated, magpieAgo(fetchedAt)),
        style = Theme[typography][caption],
        color = Theme[colors][textTertiary],
        modifier = modifier,
    )
}

/** A tab not built yet: its name, icon and hint, quietly. */
@Composable
internal fun MagpieComingSoon(tab: MagpieTab) {
    EmptyState(tab.icon, stringResource(tab.label), stringResource(tab.hint) + "\n" + stringResource(Res.string.magpie_coming))
}
