package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.Surface
import dev.hermeskotlin.designsystem.components.TextField
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.sectionInk
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.dangerSoft
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.icons.ArrowLeft
import dev.hermeskotlin.designsystem.icons.ArrowRight
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.success
import dev.hermeskotlin.designsystem.successSoft
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.warning
import dev.hermeskotlin.designsystem.warningSoft
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.app_loading
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.lunaDivider
import org.jetbrains.compose.resources.stringResource

/*
 * The Luna pieces the Hermes pages (Skills & tools, Plugins, Config, Insights & usage, gateway admin) share. Built from
 * the design system's tokens and components only, after the Settings pages (settings/LunaSettings*.kt). Generic enough
 * to move into the design system later: LunaHermesBar (ScreenScaffold's bar with a subtitle and actions),
 * LunaHermesLabel, LunaHermesStat and LunaHermesNotice.
 *
 * Edges: everything a page holds starts on the page's pane edge, and its words, in a pane or out of one, on the page's
 * margin ([dev.hermeskotlin.ui.components.PageGutter]), under the title.
 */

/** How far a Hermes page's panes and lists sit in from its edges. */
internal val LunaHermesEdge: Dp = PageCardSide

/** How far a card's rows sit in from the card's own edges, level with the shared rows (SwitchRow, NavRow, Field). */
internal val LunaHermesInset: Dp = LunaRowInset

/** How far a label or a hint that isn't in a card sits in from the cards' edges. */
internal val LunaHermesTextInset: Dp = LunaRowInset

/**
 * The shared rows (Section, NavRow, SwitchRow, IconTile, Field) in their Luna look on a Hermes page: sentence-case
 * group labels over glass cards, round tinted icons, captions of two lines with More.
 */
@Composable
internal fun LunaHermesLook(content: @Composable () -> Unit) {
    CompositionLocalProvider(dev.hermeskotlin.ui.settings.LocalLunaSettingsLook provides true, content = content)
}

/** The arrow to where the reader came from: it points right where the language reads that way. */
@Composable
internal fun lunaHermesBackIcon(): ImageVector = if (LocalLayoutDirection.current == LayoutDirection.Rtl) Glyphs.ArrowRight else Glyphs.ArrowLeft

/** The chevron of a row that opens a page: it points where the page comes from in the reader's direction. */
@Composable
internal fun lunaHermesNextIcon(): ImageVector = if (LocalLayoutDirection.current == LayoutDirection.Rtl) Glyphs.ChevronLeft else Glyphs.ChevronRight

/** A Hermes page's head ([LunaPageHead]): Back and [iconActions], the title, then the [subtitle] and [labelledActions] with the page's width to themselves. */
@Composable
internal fun LunaHermesBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    labelledActions: (@Composable RowScope.() -> Unit)? = null,
    /** One of the menu's own pages, not a page under one. */
    large: Boolean = true,
    iconActions: @Composable RowScope.() -> Unit = {},
) {
    LunaPageHead(title, onBack, subtitle = subtitle?.takeIf { it.isNotBlank() }, large = large, maxLines = 3, actions = iconActions)
    if (labelledActions != null) LunaHermesActions(Modifier.padding(start = PageGutter, end = PageGutter, top = 2.dp, bottom = 14.dp), content = labelledActions)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LunaHermesActions(
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable RowScope.() -> Unit,
) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, alignment),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** A section's name in the page's serif, where its rows' words start, with an optional [count] after it. */
@Composable
internal fun LunaHermesLabel(words: String, modifier: Modifier = Modifier, count: Int? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = LunaHermesTextInset, end = LunaHermesTextInset, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(words, style = dev.hermeskotlin.ui.settings.groupNameStyle, color = sectionInk, modifier = Modifier.weight(1f, fill = false).alignByBaseline().semantics { heading() })
        if (count != null) Text(count.toString(), style = Theme[typography][caption], color = Theme[colors][textMuted], maxLines = 1, modifier = Modifier.alignByBaseline())
    }
}

/** One glass card holding [content] one under another. */
@Composable
internal fun LunaHermesCard(modifier: Modifier = Modifier, padding: Dp = 0.dp, spacing: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

/** A hairline between a card's rows, from where their words start ([inset]) to the rows' own end. */
@Composable
internal fun LunaHermesDivider(inset: Dp = LunaHermesInset) {
    Box(Modifier.lunaDivider().padding(start = inset, end = LunaHermesInset).fillMaxWidth().height(1.dp).background(Theme[colors][stroke]))
}

/** A card of rows still being read, where the real ones will be: no page of its own, so it lines up with what's round it. */
@Composable
internal fun LunaHermesSkeleton(modifier: Modifier = Modifier, rows: Int = 5) {
    val loading = stringResource(Res.string.app_loading)
    LunaHermesCard(modifier.clearAndSetSemantics { contentDescription = loading }) { LunaHermesSkeletonRows(rows) }
}

/** The rows of a [LunaHermesSkeleton] alone, for a card that has its own first rows already. */
@Composable
internal fun LunaHermesSkeletonRows(rows: Int) {
    repeat(rows) { i ->
        if (i > 0) LunaHermesDivider(inset = LunaHermesInset + 28.dp + 16.dp)
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = LunaHermesInset),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Skeleton(Modifier.size(28.dp), CircleShape)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Skeleton(Modifier.fillMaxWidth(SkeletonWidths[i % SkeletonWidths.size]).height(12.dp), CircleShape)
                Skeleton(Modifier.fillMaxWidth(SkeletonWidths[(i + 2) % SkeletonWidths.size]).height(10.dp), CircleShape)
            }
        }
    }
}

private val SkeletonWidths = listOf(0.55f, 0.4f, 0.8f, 0.5f, 0.65f)

/** Narrows a long page to what's typed in it. As wide as the page's cards, with a clear button once there's something. */
@Composable
internal fun LunaHermesFind(state: TextFieldState, hint: String, modifier: Modifier = Modifier) {
    TextField(
        state = state,
        modifier = modifier.fillMaxWidth(),
        placeholder = hint,
        leadingIcon = Glyphs.Search,
        clearable = true,
        // Names, routes and commands, not prose.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
    )
}

/**
 * A headline number in the page's serif, shrinking to fit rather than wrapping mid-number, over what it counts. [big] is
 * the page's one hero figure (a period's cost); the others stand beside each other under it.
 */
@Composable
internal fun LunaHermesStat(value: String, caption: String, modifier: Modifier = Modifier, big: Boolean = false, captionLines: Int = 2) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(if (big) 6.dp else 1.dp)) {
        val style = Theme[typography][if (big) display else dev.hermeskotlin.designsystem.title]
        BasicText(
            value,
            style = (if (big) style.copy(fontSize = 56.sp, lineHeight = 58.sp) else style).copy(color = Theme[colors][text], fontFeatureSettings = "tnum, lnum"),
            maxLines = 1,
            autoSize = if (big) TextAutoSize.StepBased(minFontSize = 26.sp, maxFontSize = 56.sp) else TextAutoSize.StepBased(minFontSize = 13.sp, maxFontSize = 24.sp),
        )
        Text(caption, style = Theme[typography][bodySmall], color = Theme[colors][if (big) textSecondary else textTertiary], maxLines = captionLines, overflow = TextOverflow.Ellipsis)
    }
}

/** A page link with room for its full title and description. */
@Composable
internal fun LunaHermesLinkRow(title: String, detail: String?, icon: ImageVector, tone: dev.hermeskotlin.ui.settings.LunaTone, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaHermesInset, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(dev.hermeskotlin.ui.settings.LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dev.hermeskotlin.ui.settings.LunaRoundIcon(icon, tone)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = dev.hermeskotlin.ui.settings.lunaRowWords, color = Theme[colors][text])
            if (!detail.isNullOrBlank()) {
                Text(detail, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
            }
        }
    }
}

/** What a [LunaHermesFittedRow] holds, so its parts are told apart when they're measured. */
private enum class FittedPart { Lead, Words, Controls }

/** The least room words keep beside a row's controls, at the default text size; with less, the controls go under them. */
private val WordsMin = 136.dp

/** Words taller than this, at the default text size, have the icon and the controls beside their first lines. */
private val WordsTall = 72.dp

/**
 * [words] after an optional [lead] (an icon), with [controls] at the end of the line, or on a line of their own under the
 * words when beside them they'd leave too little to read in. What the controls take is measured, not guessed from the
 * screen: one button stays beside its words on a small phone, and four don't crush them on a large one. Words with no
 * control beside them end [wordsEnd] short of the row's own end, where that's set nearer the edge for the buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LunaHermesFittedRow(
    modifier: Modifier = Modifier,
    lead: (@Composable () -> Unit)? = null,
    controls: (@Composable RowScope.() -> Unit)? = null,
    wordsEnd: Dp = 0.dp,
    words: @Composable ColumnScope.() -> Unit,
) {
    // Larger text needs more room for the same few words.
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Layout(
        content = {
            if (lead != null) Box(Modifier.layoutId(FittedPart.Lead)) { lead() }
            Column(Modifier.layoutId(FittedPart.Words), verticalArrangement = Arrangement.spacedBy(2.dp), content = words)
            if (controls != null) {
                FlowRow(
                    Modifier.layoutId(FittedPart.Controls),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) { controls() }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gap = 12.dp.roundToPx()
        val drop = 4.dp.roundToPx()
        val icon = measurables.firstOrNull { it.layoutId == FittedPart.Lead }?.measure(loose)
        val buttons = measurables.firstOrNull { it.layoutId == FittedPart.Controls }?.measure(loose)?.takeIf { it.width > 0 }
        val before = if (icon != null) icon.width + gap else 0
        val after = if (buttons != null) buttons.width + gap else 0
        val bounded = constraints.hasBoundedWidth
        val under = buttons != null && bounded && constraints.maxWidth - before - after < (WordsMin * scale).roundToPx()
        val taken = before + if (under || buttons == null) wordsEnd.roundToPx() else after
        val room = if (bounded) (constraints.maxWidth - taken).coerceAtLeast(0) else Constraints.Infinity
        val text = measurables.first { it.layoutId == FittedPart.Words }.measure(Constraints(maxWidth = room))
        val beside = buttons?.takeIf { !under }
        val below = buttons?.takeIf { under }
        val controlled = maxOf(icon?.height ?: 0, beside?.height ?: 0)
        val line = maxOf(text.height, controlled)
        val content = line + if (below != null) below.height + drop else 0
        val width = if (bounded) constraints.maxWidth else taken + text.width
        val height = content.coerceAtLeast(constraints.minHeight)
        val top = (height - content) / 2
        // Beside a long text the icon and the controls keep to its first lines, rather than float halfway down it.
        val middle = if (text.height > (WordsTall * scale).roundToPx()) controlled / 2 else line / 2
        layout(width, height) {
            icon?.placeRelative(0, top + middle - icon.height / 2)
            text.placeRelative(before, top + (line - text.height) / 2)
            beside?.placeRelative(width - beside.width, top + middle - beside.height / 2)
            below?.placeRelative(width - below.width, top + line + drop)
        }
    }
}

/** How a [LunaHermesNotice] reads: news, a good result, something to look at, or a failure. */
internal enum class LunaHermesTone { Info, Good, Warn, Bad }

/**
 * A short notice in a pane's place: [icon] in the tone's colour, in two tones, on the tone's soft fill, the words beside it,
 * selectable on the desktop as an error is worth copying. Used for a page's warnings and results (a blocked skill, a
 * config issue), never as a coloured rail.
 */
@Composable
internal fun LunaHermesNotice(icon: ImageVector, words: String, tone: LunaHermesTone, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    val (fill, ink) = when (tone) {
        LunaHermesTone.Info -> Theme[colors][surface2] to Theme[colors][textSecondary]
        LunaHermesTone.Good -> Theme[colors][successSoft] to Theme[colors][success]
        LunaHermesTone.Warn -> Theme[colors][warningSoft] to Theme[colors][warning]
        LunaHermesTone.Bad -> Theme[colors][dangerSoft] to Theme[colors][danger]
    }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    LunaHermesFittedRow(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(fill, shape)
            .padding(horizontal = LunaHermesInset, vertical = 12.dp),
        lead = { UnstyledIcon(icon.duotone(), contentDescription = null, tint = ink, modifier = Modifier.size(24.dp)) },
        controls = trailing,
    ) {
        CopyableOnDesktop {
            Text(words, style = Theme[typography][bodySmall], color = if (tone == LunaHermesTone.Info) Theme[colors][textSecondary] else Theme[colors][text])
        }
    }
}

/** The tint of [tone] from the Settings pages' set, for a page's tinted icons. */
@Composable
internal fun lunaHermesTint(tone: dev.hermeskotlin.ui.settings.LunaTone): Color = dev.hermeskotlin.ui.settings.lunaToneColor(tone)

/** The chart palette in the design's order: gold first, then the tints. Series [index] wraps round. */
@Composable
internal fun lunaHermesSeries(index: Int): Color {
    val tokens = listOf(dev.hermeskotlin.designsystem.accent) + dev.hermeskotlin.designsystem.lunaSeriesTints
    return Theme[colors][tokens[((index % tokens.size) + tokens.size) % tokens.size]]
}
