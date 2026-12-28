package dev.hermeskotlin.ui.replycards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.ReplyDataCard
import dev.hermeskotlin.core.uicards4.UiTone
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.components.LocalReplyMarkdownWords
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Switch
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.CircleCheck
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Info
import dev.hermeskotlin.designsystem.icons.MoveRight
import dev.hermeskotlin.designsystem.icons.OctagonAlert
import dev.hermeskotlin.designsystem.icons.TrendingDown
import dev.hermeskotlin.designsystem.icons.TrendingUp
import dev.hermeskotlin.designsystem.icons.TriangleAlert
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/*
 * What every card a reply draws is set from: one large figure, rows of a name and what it is, thin lines for shares and
 * a rail of moons. A card is one pane already, so none of these draws a box of its own.
 */

/** The column a row's mark stands in, as wide as the mark in the card's head, so the words of both share an edge. */
internal val CardMarkColumn = 21.dp

/** The air between a mark and its words, the head's own. */
internal val CardMarkGap = 10.dp

/** A row of a name and its value stops growing here: on a wide pane the two stay one glance apart. */
internal val CardRowsWidth = 560.dp

/** How far the light of a pressed row reaches past its words on both sides. */
internal val CardPressReach = 8.dp

/** The room there is to lay out in, less what larger text takes: a column of twice the text needs twice the room. */
@Composable
internal fun Dp.atTextSize(): Dp = this / LocalDensity.current.fontScale.coerceAtLeast(1f)

/** Figures of one width, so those under each other line up. */
internal fun TextStyle.tabularFigures(): TextStyle = copy(fontFeatureSettings = "tnum")

// ── Words ────────────────────────────────────────────────────────────────────────────────────────────────────────

/** The style of what a card's row is about. */
@Composable
internal fun cardRowStyle(): TextStyle = Theme[typography][bodySmall].copy(fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)

/** What a row is about. */
@Composable
internal fun CardWords(words: String, modifier: Modifier = Modifier, color: Color = Theme[colors][text], lines: Int = Int.MAX_VALUE) =
    Text(words, style = cardRowStyle(), color = color, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** The quiet line under it. */
@Composable
internal fun CardQuiet(words: String, modifier: Modifier = Modifier, color: Color = Theme[colors][textSecondary], lines: Int = Int.MAX_VALUE) =
    Text(words, style = Theme[typography][bodySmall], color = color, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** A few sentences to read on a card. */
@Composable
internal fun CardProse(words: String, modifier: Modifier = Modifier, color: Color = Theme[colors][text], lines: Int = Int.MAX_VALUE) =
    Text(words, style = Theme[typography][bodySmall].copy(fontSize = 15.5.sp, lineHeight = 22.sp), color = color, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = modifier)

/** The quietest words of a card, with figures of one width: a date at a row's end, an axis. */
@Composable
internal fun CardCaption(words: String, modifier: Modifier = Modifier, color: Color = Theme[colors][textTertiary], lines: Int = Int.MAX_VALUE) =
    Text(words, style = Theme[typography][caption], color = color, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = modifier)

// ── The figure a card is about ───────────────────────────────────────────────────────────────────────────────────

/** A value taken apart: the [figure] itself, and what stands quieter after it, its cents or its unit. */
internal data class FigureParts(val figure: String, val rest: String)

private const val FIGURE_NUMBER = """(?:\d{1,3}(?:[ .,'’\u00A0\u202F]\d{3})+|\d+)"""
private const val FIGURE_PREFIX = """(?:[^\p{L}\d]{0,3}|[A-Z]{3}\s?)"""

/** `$4` and `.20`, `4` and `,20 €`, `€12` and `.50/mo`: exactly two decimals at the end of an amount of money. */
private val MONEY_WITH_CENTS = Regex("^($FIGURE_PREFIX$FIGURE_NUMBER)" + """([.,]\d{2}(?:[^\d.,:]{1,12})?)$""")

/** `120` and ` g`, `+12` and `%`, `18°` and `C`: one number and a short unit without a digit in it. */
private val NUMBER_WITH_UNIT = Regex("^($FIGURE_PREFIX$FIGURE_NUMBER" + """(?:[.,]\d+)?°?)(\s?[^\s\d.,:;/°–—-][^\d:]{0,9}|\s°[CFK]?)$""")

private val CURRENCY_CODE = Regex("""\b[A-Z]{3}\b""")

/**
 * What of [value] is the figure and what only goes with it. The two always make up the value as it was written. A time,
 * a date, a score, a span like "4h 35m" and plain words stay whole.
 */
internal fun figureParts(value: String): FigureParts {
    val money = value.any { it.category == CharCategory.CURRENCY_SYMBOL } || CURRENCY_CODE.containsMatchIn(value)
    val match = (if (money) MONEY_WITH_CENTS.find(value) else null) ?: NUMBER_WITH_UNIT.find(value) ?: return FigureParts(value, "")
    return FigureParts(match.groupValues[1], match.groupValues[2])
}

/** How large a figure stands. [most] is how many characters it holds on one line; a longer value is set as words. */
internal enum class CardFigureSize(val most: Int) {
    /** The one thing a card is about. */
    Display(12),

    /** One of two or three that matter alike. */
    Title(16),

    /** One of many. */
    Heading(18),
}

/** The part of a figure's size its cents and its unit are drawn at. */
private const val FIGURE_REST = 0.52f

/**
 * A figure in the book serif: a price, a temperature, a score, with its cents or unit smaller and quieter after it. It
 * shrinks to stay on one line; a value that is really a phrase is set a size smaller and wraps.
 */
@Composable
internal fun CardFigure(value: String, modifier: Modifier = Modifier, size: CardFigureSize = CardFigureSize.Display) {
    val parts = remember(value) { figureParts(value) }
    val quiet = Theme[colors][textTertiary]
    val line = remember(parts, quiet) {
        buildAnnotatedString {
            append(parts.figure)
            if (parts.rest.isNotEmpty()) withStyle(SpanStyle(color = quiet, fontSize = FIGURE_REST.em)) { append(parts.rest) }
        }
    }
    val phrase = value.length > size.most
    val style = Theme[typography][
        when (size) {
            CardFigureSize.Display -> if (phrase) title else display
            CardFigureSize.Title -> if (phrase) heading else title
            CardFigureSize.Heading -> if (phrase) section else heading
        },
    ]
    BasicText(
        line,
        modifier,
        style.copy(color = Theme[colors][text], fontFeatureSettings = "tnum, lnum"),
        maxLines = if (phrase) 4 else 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = if (phrase || !style.fontSize.isSp) null else TextAutoSize.StepBased(minFontSize = style.fontSize * 0.5f, maxFontSize = style.fontSize),
    )
}

/**
 * What stands under a figure: what it counts ([label]), how it changed or a word on it ([change]), and the way it went.
 * An [ink] says the figure is good or bad news; it colours the last words under the figure, never the figure itself.
 */
internal class StatWords(val value: String, val label: String, val change: String = "", val trend: ReplyDataCard.Trend? = null, val ink: Color = Color.Unspecified)

/** A figure, what it counts, and how it changed, said in words beside a thin sign for the way it went. */
@Composable
internal fun CardStat(stat: StatWords, modifier: Modifier = Modifier, size: CardFigureSize = CardFigureSize.Title) {
    val changed = stat.change.isNotEmpty() || stat.trend != null
    Column(modifier.semantics(mergeDescendants = true) {}) {
        CardFigure(stat.value, size = size)
        if (stat.label.isNotEmpty()) {
            CardQuiet(
                stat.label,
                Modifier.padding(top = if (size == CardFigureSize.Display) 4.dp else 2.dp),
                color = if (!changed && stat.ink.isSpecified) stat.ink else Theme[colors][textSecondary],
            )
        }
        if (changed) CardChange(stat, Modifier.padding(top = 2.dp))
    }
}

/** The narrowest a figure's column gets, at the normal text size. */
private val STAT_WIDTH = 120.dp

/** How many figures share a row in [width]: as many as have room to be read, never more than there are, three at most. */
internal fun statColumns(width: Dp, count: Int): Int = (width / STAT_WIDTH).toInt().coerceIn(1, 3).coerceAtMost(count.coerceAtLeast(1))

/**
 * Figures with their words. The first is the one the card is about and stands large, by itself or over the others, which
 * share rows of two or three; two alone matter alike and stand side by side. Without a [lead] all of them share rows.
 */
@Composable
internal fun CardStats(stats: List<StatWords>, modifier: Modifier = Modifier, lead: Boolean = stats.size != 2) {
    if (stats.isEmpty()) return
    val rest = if (lead) stats.drop(1) else stats
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (lead) CardStat(stats.first(), size = CardFigureSize.Display)
        if (rest.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = statColumns(maxWidth.atTextSize(), rest.size)
            Column(Modifier.widthIn(max = CardRowsWidth), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                rest.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { CardStat(it, Modifier.weight(1f), if (lead || rest.size > 2) CardFigureSize.Heading else CardFigureSize.Title) }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** How a figure changed. Up is not always good, so the sign has the words' own quiet ink. */
@Composable
private fun CardChange(stat: StatWords, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        val sign = when (stat.trend) {
            ReplyDataCard.Trend.Up -> Glyphs.TrendingUp
            ReplyDataCard.Trend.Down -> Glyphs.TrendingDown
            ReplyDataCard.Trend.Flat -> Glyphs.MoveRight
            null -> null
        }
        if (sign != null) UnstyledIcon(sign, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(15.dp))
        if (stat.change.isNotEmpty()) CardCaption(stat.change, color = if (stat.ink.isSpecified) stat.ink else Theme[colors][textSecondary], lines = 3)
    }
}

// ── Lines ────────────────────────────────────────────────────────────────────────────────────────────────────────

/** The hairline between two rows of a card. */
@Composable
internal fun CardHairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Theme[colors][stroke]))

/** A share as a thin line: [fraction] of it lit from where one starts to read, the rest a faint track. */
@Composable
internal fun CardShareLine(fraction: Float, modifier: Modifier = Modifier, color: Color = Theme[colors][accent], thickness: Dp = 2.dp) =
    CardRangeLine(0f, fraction, modifier, color, thickness)

/** The stretch of a thin line [from] one part of it [to] another, lit on a faint track: a day's low to its high. */
@Composable
internal fun CardRangeLine(from: Float, to: Float, modifier: Modifier = Modifier, color: Color = Theme[colors][accent], thickness: Dp = 2.dp) {
    val track = Theme[colors][surface3]
    Spacer(
        modifier.fillMaxWidth().height(thickness).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = round)
            val start = (if (from.isNaN()) 0f else from).coerceIn(0f, 1f) * size.width
            val end = (if (to.isNaN()) 0f else to).coerceIn(0f, 1f) * size.width
            if (end <= start) return@drawBehind
            // Never shorter than it is thick, so the smallest share still shows as a point.
            val long = (end - start).coerceAtLeast(size.height)
            val left = start.coerceAtMost(size.width - long)
            drawRoundRect(color, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - left - long else left, 0f), Size(long, size.height), round)
        },
    )
}

/** Whether what this scrolls is longer than its place. Before both are measured the most it scrolls has no end. */
private val ScrollState.hasMore: Boolean get() = maxValue in 1 until Int.MAX_VALUE

/** Whether [scroll] has anywhere to go. Where it hasn't, a swipe over what it holds belongs to whatever is behind. */
@Composable
internal fun rememberScrolls(scroll: ScrollState): State<Boolean> = remember(scroll) { derivedStateOf { scroll.hasMore } }

/** How far something wider than its card fades where it goes on. */
private val SIDE_FADE = 28.dp

/** The most pixels a picture may measure to be drawn by itself first: what every device's graphics can hold. */
private const val LAYER_MOST = 4096f

/**
 * Fades the sides at which [scroll] has more: the far one until its end is in sight, the near one once it has moved. What
 * stays in place at the start takes [held] of the width, and the near side fades past it. The fade needs the content drawn
 * by itself first, so what is too high for that is simply cut.
 */
internal fun Modifier.fadeWhereMore(scroll: ScrollState, held: DrawScope.() -> Float = { 0f }): Modifier = this
    .graphicsLayer { if (scroll.hasMore && size.maxDimension <= LAYER_MOST) compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (!scroll.hasMore || size.maxDimension > LAYER_MOST) return@drawWithContent
        val fade = SIDE_FADE.toPx()
        val rtl = layoutDirection == LayoutDirection.Rtl
        val near = held()
        if (scroll.value > 0) if (rtl) fadeOut(size.width - fade, size.width) else fadeOut(near + fade, near)
        if (scroll.value < scroll.maxValue) if (rtl) fadeOut(fade, 0f) else fadeOut(size.width - fade, size.width)
    }

/** Takes what is drawn away between [from], where all of it stays, and [to], where none does. */
private fun DrawScope.fadeOut(from: Float, to: Float) = drawRect(
    Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = from, endX = to),
    topLeft = Offset(minOf(from, to), 0f),
    size = Size(abs(to - from), size.height),
    blendMode = BlendMode.DstIn,
)

/** How strong the theme's lines are where it outlines things: high contrast and E Ink. */
private const val OUTLINED = 0.45f

/**
 * The edge of a soft shape of my own drawing: nothing, but a line in the looks that outline things, where a fill alone
 * hardly shows. The design system's own controls follow the same rule.
 */
@Composable
internal fun softEdge(): Color = Theme[colors][strokeStrong].let { if (it.alpha >= OUTLINED) it else Color.Transparent }

/** The ground of a key that is more than a button's one or two words: a soft fill that lights up under a finger or the mouse. */
@Composable
internal fun Modifier.cardSoftKey(shape: Shape, onClick: () -> Unit): Modifier {
    val press = remember { MutableInteractionSource() }
    return clip(shape)
        .background(pressFill(press, rest = Theme[colors][surface2]))
        .border(1.dp, softEdge(), shape)
        .handCursor()
        .clickable(press, rememberHoverIndication(Theme[colors][text], shape), role = Role.Button, onClick = onClick)
}

// ── Rows ─────────────────────────────────────────────────────────────────────────────────────────────────────────

/** A name and what it is: the name quiet, the value in ink at the row's end, or under the name where both don't fit. */
@Composable
internal fun CardFact(name: String, value: String, modifier: Modifier = Modifier) {
    Beside(
        start = { CardQuiet(name) },
        end = { Text(value, style = Theme[typography][bodySmall].tabularFigures(), color = Theme[colors][text]) },
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 9.dp),
        gap = 16.dp,
    )
}

/** Facts one under the other, a hairline between two. */
@Composable
internal fun CardFacts(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Column(modifier.widthIn(max = CardRowsWidth).fillMaxWidth()) {
        facts.forEachIndexed { i, (name, value) ->
            if (i > 0) CardHairline()
            CardFact(name, value)
        }
    }
}

/** A row's mark, in two tones with nothing behind it. */
@Composable
internal fun CardMark(icon: ImageVector, tint: Color = Theme[colors][accentText]) =
    UnstyledIcon(icon.duotone(), contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))

/** Draws wider on both sides than it takes room, for a light that reaches past the words it is under. */
internal fun Modifier.cardReach(by: Dp = CardPressReach): Modifier = layout { measurable, constraints ->
    val reach = by.roundToPx()
    val wide = measurable.measure(constraints.offset(horizontal = 2 * reach))
    layout((wide.width - 2 * reach).coerceAtLeast(0), wide.height) { wide.place(-reach, 0) }
}

/**
 * A key as wide as the card. Its light reaches a little past the words on both sides, so it never cuts close to them,
 * while the words keep the card's own edge.
 */
@Composable
internal fun Modifier.cardRowPress(enabled: Boolean = true, label: String? = null, role: Role = Role.Button, onClick: () -> Unit): Modifier =
    cardReach()
        .clip(RoundedCornerShape(Theme[radii][radiusSmall]))
        .handCursor(enabled)
        .clickable(enabled = enabled, onClickLabel = label, role = role, onClick = onClick)
        .padding(horizontal = CardPressReach)

/**
 * One thing of a list: its [mark], what it is about, up to two quiet lines, and what stands at the row's end. With
 * [onClick] the row is one key, tall enough for a thumb; its words are quiet while it isn't [enabled].
 */
@Composable
internal fun CardRow(
    words: String,
    modifier: Modifier = Modifier,
    detail: String = "",
    note: String = "",
    mark: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val firstLine = with(LocalDensity.current) { cardRowStyle().lineHeight.toDp() }
    Box(
        modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.cardRowPress(enabled, onClickLabel, onClick = onClick).heightIn(min = MinTouchTarget)
                else Modifier.semantics(mergeDescendants = true) {},
            )
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(CardMarkGap)) {
            if (mark != null) Box(Modifier.width(CardMarkColumn).height(firstLine), contentAlignment = Alignment.Center) { mark() }
            Column(Modifier.weight(1f)) {
                CardWords(words, color = Theme[colors][if (enabled) text else textTertiary])
                if (detail.isNotEmpty()) CardQuiet(detail, Modifier.padding(top = 1.dp))
                if (note.isNotEmpty()) CardQuiet(note, Modifier.padding(top = 1.dp), color = Theme[colors][textTertiary])
            }
            if (end != null) Box(Modifier.heightIn(min = firstLine), contentAlignment = Alignment.CenterEnd) { end() }
        }
    }
}

/**
 * One of a list of answers: a full moon beside what is picked, a dark one beside the others. [many] can be picked at
 * once, else the one before gives way.
 */
@Composable
internal fun CardPickRow(words: String, picked: Boolean, many: Boolean, modifier: Modifier = Modifier, detail: String = "", enabled: Boolean = true, onClick: () -> Unit) {
    val firstLine = with(LocalDensity.current) { cardRowStyle().lineHeight.toDp() }
    Row(
        modifier
            .fillMaxWidth()
            .cardRowPress(enabled, role = if (many) Role.Checkbox else Role.RadioButton, onClick = onClick)
            .semantics { if (many) toggleableState = ToggleableState(picked) else selected = picked }
            .heightIn(min = MinTouchTarget)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(CardMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(CardMarkColumn).height(firstLine), contentAlignment = Alignment.Center) { PhaseMark(if (picked) 1f else 0f, size = 18.dp) }
        Column(Modifier.weight(1f)) {
            CardWords(words, color = Theme[colors][if (picked) text else textSecondary])
            if (detail.isNotEmpty()) CardQuiet(detail, Modifier.padding(top = 1.dp), color = Theme[colors][textTertiary])
        }
    }
}

/** Something one turns on or off: the words, and its switch at the row's end. The whole row is the key. */
@Composable
internal fun CardSwitchRow(words: String, checked: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .cardRowPress(enabled, role = Role.Switch, onClick = onClick)
            .semantics { toggleableState = ToggleableState(checked) }
            .heightIn(min = MinTouchTarget)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CardWords(words, Modifier.weight(1f))
        Switch(checked)
    }
}

/**
 * The name of a part that folds away, with a small chevron after it that lies down while the part is closed. An [icon]
 * stands in the marks' column, what is in the part ([detail]) in a quiet line under its name, and what it comes to
 * ([end]) at the row's end.
 */
@Composable
internal fun CardFoldKey(
    words: String,
    open: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    ink: Color = Theme[colors][text],
    detail: String = "",
    end: String = "",
    onToggle: () -> Unit,
) {
    val state = LocalReplyMarkdownWords.current.let { if (open) it.expanded else it.collapsed }
    val firstLine = with(LocalDensity.current) { cardRowStyle().lineHeight.toDp() }
    Box(
        modifier
            .fillMaxWidth()
            .cardRowPress(onClick = onToggle)
            .semantics { stateDescription = state }
            .heightIn(min = MinTouchTarget)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(CardMarkGap)) {
            if (icon != null) Box(Modifier.width(CardMarkColumn).height(firstLine), contentAlignment = Alignment.Center) { CardMark(icon) }
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    CardWords(words, Modifier.weight(1f, fill = false), color = ink)
                    FoldChevron(open)
                }
                if (detail.isNotEmpty()) CardQuiet(detail, Modifier.padding(top = 1.dp), lines = 1)
            }
            if (end.isNotEmpty()) Box(Modifier.height(firstLine), contentAlignment = Alignment.Center) { CardCaption(end, color = Theme[colors][textSecondary], lines = 1) }
        }
    }
}

/** The small chevron of something that folds: down while it's open, towards the words' end while it's closed. */
@Composable
internal fun FoldChevron(open: Boolean) {
    val closed = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 90f else -90f
    UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(14.dp).rotate(if (open) 0f else closed))
}

/**
 * Grows and shrinks with what it holds as a part is opened or folded, at once where motion is off. It cuts off what is
 * past its edge while it does, so that edge lies as far out as the light of a pressed row.
 */
@Composable
internal fun Modifier.foldsGently(): Modifier =
    if (lunaMotionAllowed()) cardReach().animateContentSize().padding(horizontal = CardPressReach) else this

/** The one lit key of a card, at its foot: across a phone's card, no wider than a phone's on a wide pane. */
internal fun Modifier.cardKey(): Modifier = widthIn(max = 336.dp).fillMaxWidth()

/** The air between two keys of a set, beside and under each other. */
private val KEY_AIR = 8.dp

/** The widest a key of a set gets where it doesn't share its line: what one reads across at a glance. */
private val KEY_MOST = 420.dp

/**
 * How many keys stand side by side in [room]: all of them where their [natural] widths fit with a [gap] between two, else
 * as many equal columns as hold the longest, else one under the other. Four never stand as three and one.
 */
internal fun keyColumns(natural: List<Int>, room: Int, gap: Int): Int {
    val count = natural.size
    if (count < 2 || natural.sum() + gap * (count - 1) <= room) return count.coerceAtLeast(1)
    val longest = natural.max()
    val tries = if (count == 4) listOf(2) else listOf(3, 2)
    return tries.firstOrNull { it < count && (room - gap * (it - 1)) / it >= longest } ?: 1
}

/**
 * A few keys that belong together, placed so that they read as one set: in one line at their own widths, or in columns of
 * one width, never in a ragged wrap. Keys of a line are equally high.
 */
@Composable
internal fun CardKeys(modifier: Modifier = Modifier, keys: @Composable () -> Unit) = Layout(keys, modifier) { measurables, constraints ->
    val gap = KEY_AIR.roundToPx()
    val most = KEY_MOST.roundToPx()
    val room = if (constraints.hasBoundedWidth) constraints.maxWidth else most
    val natural = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(room) }
    val columns = keyColumns(natural, room, gap)
    val shared = ((room - gap * (columns - 1)) / columns).coerceAtMost(most)
    val widths = if (columns == natural.size) natural else natural.map { shared }
    val lines = measurables.indices.chunked(columns).map { line ->
        val height = line.maxOf { measurables[it].minIntrinsicHeight(widths[it]) }
        line.map { measurables[it].measure(Constraints.fixed(widths[it], height)) }
    }
    val wide = lines.maxOfOrNull { line -> line.sumOf { it.width } + gap * (line.size - 1) } ?: 0
    val high = lines.sumOf { it.first().height } + gap * (lines.size - 1).coerceAtLeast(0)
    layout(constraints.constrainWidth(wide), constraints.constrainHeight(high)) {
        var y = 0
        lines.forEach { line ->
            var x = 0
            line.forEach { key ->
                key.placeRelative(x, y)
                x += key.width + gap
            }
            y += line.first().height + gap
        }
    }
}

/**
 * The head of something that stands in the chat without a frame round it: its mark, what it is, a quiet line under that,
 * and at the [end] what one can do with it.
 */
@Composable
internal fun CardHead(icon: ImageVector, words: String, modifier: Modifier = Modifier, detail: String = "", end: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(CardMarkColumn), contentAlignment = Alignment.Center) { CardMark(icon) }
        Column(Modifier.weight(1f).padding(start = CardMarkGap)) {
            CardWords(words, lines = 2)
            if (detail.isNotEmpty()) CardQuiet(detail, lines = 2)
        }
        if (end != null) Box(Modifier.padding(start = 8.dp)) { end() }
    }
}

/** Something a card opens elsewhere, a page, a number, an address: its mark and the words, as one key. */
@Composable
internal fun CardOpenRow(icon: ImageVector, words: String, modifier: Modifier = Modifier, detail: String = "", note: String = "", onClick: () -> Unit) =
    CardRow(words, modifier, detail, note, mark = { CardMark(icon) }, onClick = onClick)

// ── What a model marks as good or bad ────────────────────────────────────────────────────────────────────────────

/** The ink of words the model gave a [tone]: they are coloured, nothing behind them is. */
@Composable
internal fun toneInk(tone: UiTone): Color = Theme[colors][
    when (tone) {
        UiTone.Good -> success
        UiTone.Warn -> warning
        UiTone.Bad -> danger
        UiTone.Info -> accentText
        UiTone.Neutral -> text
    },
]

/** The sign beside what is marked, none for what is only a remark. */
internal fun toneSign(tone: UiTone): ImageVector? = when (tone) {
    UiTone.Good -> Glyphs.CircleCheck
    UiTone.Warn -> Glyphs.TriangleAlert
    UiTone.Bad -> Glyphs.OctagonAlert
    UiTone.Info -> Glyphs.Info
    UiTone.Neutral -> null
}

/** Something marked: the sign of its [tone] in the marks' column, [content] beside it, on the card itself. */
@Composable
internal fun CardMarked(tone: UiTone, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val sign = toneSign(tone)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CardMarkGap)) {
        if (sign != null) Box(Modifier.size(CardMarkColumn), contentAlignment = Alignment.Center) { CardMark(sign, toneInk(tone)) }
        Box(Modifier.weight(1f)) { content() }
    }
}

/** Something to mind: a line that names it and what there is to say about it, either of them alone where that is all. */
@Composable
internal fun CardCallout(title: String, words: String, tone: UiTone, modifier: Modifier = Modifier) =
    CardMarked(tone, modifier.semantics(mergeDescendants = true) {}) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (title.isNotEmpty()) CardWords(title)
            if (words.isNotEmpty()) CardProse(words)
        }
    }

/** A state in words, with the small moon the app marks one with. */
@Composable
internal fun CardState(words: String, tone: UiTone, modifier: Modifier = Modifier) {
    Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        when (tone) {
            UiTone.Good -> PhaseMark(1f, size = 10.dp)
            UiTone.Info -> PhaseMark(0.5f, size = 10.dp, tone = PhaseTone.Working)
            UiTone.Warn -> PhaseMark(1f, size = 10.dp, tone = PhaseTone.NeedsYou)
            UiTone.Bad -> UnstyledIcon(Glyphs.TriangleAlert, contentDescription = null, tint = Theme[colors][danger], modifier = Modifier.size(14.dp))
            UiTone.Neutral -> Unit
        }
        CardQuiet(words, color = Theme[colors][if (tone == UiTone.Bad) danger else textSecondary])
    }
}

// ── Rails ────────────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * One row of a rail: its [mark] on the middle of the row's first line, and the stretch of hairline to the next one. Each
 * row draws its own stretch, so the line reaches the next mark however long the words are. [line] is the height of the
 * first line, [size] that of the mark. A row that is a key has the same air over and under its words ([pad]), so its
 * light stands evenly round them; the others have theirs only under them.
 */
@Composable
internal fun CardRailRow(
    first: Boolean,
    last: Boolean,
    mark: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = CardRailMark,
    line: TextUnit = cardRowStyle().lineHeight,
    pad: Dp? = null,
    content: @Composable () -> Unit,
) {
    val rail = Theme[colors][strokeStrong]
    val markTop = with(LocalDensity.current) { ((line.toDp() - size) / 2).coerceAtLeast(0.dp) } + (pad ?: 0.dp)
    Row(
        modifier.fillMaxWidth().drawBehind {
            val middle = CardMarkColumn.toPx() / 2
            val x = if (layoutDirection == LayoutDirection.Rtl) this.size.width - middle else middle
            val air = 4.dp.toPx()
            val above = markTop.toPx() - air
            val under = markTop.toPx() + size.toPx() + air
            if (!first && above > 0f) drawLine(rail, Offset(x, 0f), Offset(x, above), 1.dp.toPx())
            if (!last && under < this.size.height) drawLine(rail, Offset(x, under), Offset(x, this.size.height), 1.dp.toPx())
        },
        horizontalArrangement = Arrangement.spacedBy(CardMarkGap),
    ) {
        Box(Modifier.width(CardMarkColumn).padding(top = markTop), contentAlignment = Alignment.TopCenter) { mark() }
        Box(Modifier.weight(1f).padding(top = pad ?: 0.dp, bottom = pad ?: if (last) 0.dp else 16.dp)) { content() }
    }
}

/** A rail's moon. */
internal val CardRailMark = 14.dp

/**
 * How far one entry of a rail has come: full for what is done, dark for what isn't yet. One that says neither is a quiet
 * disc without words of its own.
 */
@Composable
internal fun StateMoon(done: Boolean?) = PhaseMark(
    lit = if (done == false) 0f else 1f,
    size = CardRailMark,
    tone = if (done == null) PhaseTone.Quiet else PhaseTone.Lit,
    contentDescription = when (done) {
        true -> stringResource(Res.string.rcards_flow_done)
        false -> stringResource(Res.string.rcards_flow_queued)
        null -> null
    },
)

/** The place of a step in a list that says nothing about how far it has come: a moon there would claim a state. */
@Composable
internal fun StepNumber(number: Int, ink: Color = Theme[colors][textTertiary]) = Text(
    "$number",
    style = Theme[typography][section].copy(fontSize = 17.sp, lineHeight = 21.sp, fontFeatureSettings = "lnum"),
    color = ink,
    maxLines = 1,
    overflow = TextOverflow.Visible,
)
