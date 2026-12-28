package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.caption as lunaCaption
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.sectionInk
import dev.hermeskotlin.designsystem.components.wholeWords
import dev.hermeskotlin.designsystem.heading as lunaHeading
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.text as lunaInk
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/*
 * The parts the chat's sheets, panels and viewers are built from: the serif title, sections named in it, rows that stand
 * on the sheet itself with a hairline between them, big serif figures, and what a sheet shows when it's empty, on its way
 * or broken.
 *
 * Edges: a row lights up from [LunaSheetCardEdge] and its words start on the sheet's gutter ([LunaSheetEdge]), under the
 * title, whether it's in a group or alone.
 */

/**
 * True where a chat sheet should draw in place instead of as a modal (snapshot tests: an offscreen scene doesn't slide
 * a modal sheet in). Never set in the app.
 */
internal val LocalLunaSheetInline = staticCompositionLocalOf { false }

/**
 * The chat's sheets open through here: the design system's [BottomSheet], as before. Where [LocalLunaSheetInline] says
 * so, the same glass frame (8dp in from the edges, the sheet radius, the grabber) is drawn in place at the bottom over a
 * scrim, so a snapshot shows the sheet's insides.
 */
@Composable
internal fun LunaChatSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onEscape: (() -> Unit)? = null,
    anchor: androidx.compose.ui.geometry.Rect? = null,
    fromBottom: Boolean = false,
    popoverWidth: Dp? = null,
    popoverPage: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalLunaSheetInline.current) {
        if (visible) LunaInlineSheet(content)
        return
    }
    if (popoverWidth != null) {
        BottomSheet(visible, onDismiss, onEscape, anchor, fromBottom, popoverWidth, popoverPage, content = content)
    } else {
        BottomSheet(visible, onDismiss, onEscape, anchor, fromBottom, popoverPage = popoverPage, content = content)
    }
}

@Composable
private fun LunaInlineSheet(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Theme[colors][scrim]), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().heightIn(max = 820.dp).horizon().padding(top = HorizonRise + 16.dp, bottom = 16.dp), content = content)
    }
}

/** Where a sheet's cards and chip rows start, inside the sheet. */
internal val LunaSheetCardEdge = 12.dp

/** Where a row's content starts inside its card. */
internal val LunaSheetRowEdge = SheetGutter - LunaSheetCardEdge

/**
 * Where a sheet's heading, labels and loose text start, inside the sheet: in line with the icons of the rows in its
 * cards, so the sheet reads down one edge.
 */
internal val LunaSheetEdge = LunaSheetCardEdge + LunaSheetRowEdge

/**
 * A sheet's title: the serif, a quiet line under it, and [trailing] actions at its end (a count, a tag, a button).
 * [leading] goes before the title (a mark or a world), a [badge] under it, so a long title keeps its line.
 */
@Composable
internal fun LunaSheetTitle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    badge: (@Composable () -> Unit)? = null,
) {
    val desktop = LocalDesktopLayout.current
    Row(
        // An icon button at the end reaches the rows' own edge, which puts its glyph over what they end with.
        modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetCardEdge, top = 2.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val style = Theme[typography][if (desktop) lunaHeading else dev.hermeskotlin.designsystem.title]
            BasicText(
                title,
                modifier = Modifier.semantics { heading() },
                style = style.copy(color = Theme[colors][lunaInk]),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                autoSize = style.wholeWords(),
            )
            if (subtitle != null) {
                Text(subtitle, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            badge?.invoke()
        }
        trailing?.invoke(this)
    }
}

/** A section's name in the serif, on the line its rows' words start at. */
@Composable
internal fun LunaSheetLabel(
    words: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    /** Where the label starts: on the sheet's text line ([LunaSheetEdge]), over a card or a row of chips alike. */
    start: Dp = LunaSheetEdge,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(start = start, end = LunaSheetRowEdge, top = 20.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            words,
            style = dev.hermeskotlin.ui.settings.groupNameStyle,
            color = sectionInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = trailing != null).semantics {
                heading()
                contentDescription = if (count != null) "$words, $count" else words
            },
        )
        if (count != null) {
            Text(
                "$count",
                style = Theme[typography][lunaCaption],
                color = Theme[colors][textMuted],
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        trailing?.invoke(this)
    }
}

/** A run of a sheet's rows, standing on the sheet itself. What it's all about ([gold]: what is live, or what is asked) has a pane under it. */
@Composable
internal fun LunaSheetCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp),
    gold: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusLarge])
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = LunaSheetCardEdge)
            .then(if (gold) Modifier.glass(shape, Theme[colors][surface2]) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** A label and its card, as Settings groups its rows. */
@Composable
internal fun LunaSheetGroup(
    words: String?,
    modifier: Modifier = Modifier,
    count: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (words != null) LunaSheetLabel(words, count = count)
        LunaSheetCard(content = content)
    }
}

/**
 * A row of a sheet: its mark ([icon], a [seed]'s world, or [leading]), a title and a [subtitle], then [trailing]. The
 * [selected] one stands on a pane of its own (the current model, the chosen chat). [danger] colours the title for a risky
 * action. One that can be tapped lights up under the finger.
 */
@Composable
internal fun LunaSheetRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    tint: Color = Theme[colors][tintSilver],
    seed: String? = null,
    selected: Boolean = false,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    titleMaxLines: Int = 1,
    subtitleMaxLines: Int = 1,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val titleColor = when {
        danger -> Theme[colors][dev.hermeskotlin.designsystem.danger]
        else -> Theme[colors][lunaInk]
    }
    val press = remember { MutableInteractionSource() }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .background(pressFill(press, rest = if (selected) Theme[colors][surface2] else Color.Transparent))
            .then(
                if (onClick != null) {
                    Modifier.handCursor().clickable(press, indication = rememberHoverIndication(titleColor), role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = LunaSheetRowEdge, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaSheetMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leading != null -> leading()
            icon != null || seed != null -> TintedIcon(icon, if (danger) Theme[colors][dev.hermeskotlin.designsystem.danger] else tint, seed = seed)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                style = Theme[typography][body].copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, lineHeight = 22.sp),
                color = titleColor,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(subtitle, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = subtitleMaxLines, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke(this)
    }
}

/** The hairline between two rows, from where their words start ([start]) to where they end. */
@Composable
internal fun LunaSheetDivider(start: Dp = LunaSheetTextStart) {
    Box(Modifier.fillMaxWidth().padding(start = start, end = LunaSheetRowEdge).height(1.dp).background(Theme[colors][stroke]))
}

/**
 * A figure in the page's largest serif with its [words] under it (the usage sheet's tokens and cost). [spoken] is what a
 * screen reader says for both.
 */
@Composable
internal fun LunaBigNumber(value: String, words: String, modifier: Modifier = Modifier, spoken: String? = null, gold: Boolean = false, small: Boolean = false) {
    Column(
        modifier.semantics(mergeDescendants = true) { if (spoken != null) contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            value,
            style = (if (small) Theme[typography][lunaHeading] else Theme[typography][dev.hermeskotlin.designsystem.pageTitle]).copy(fontFeatureSettings = "tnum, lnum"),
            color = Theme[colors][if (gold) accentText else lunaInk],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(words, style = Theme[typography][lunaCaption], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Nothing to show yet, or a load that failed: the mark over a short title in the serif, a line of what to know, and an
 * optional [action] (Try again), on the sheet's gutter. Sized for a sheet, not a page.
 */
@Composable
internal fun LunaSheetEmpty(
    icon: ImageVector,
    title: String,
    body: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = Theme[colors][tintPeriwinkle],
    error: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = LunaSheetEdge, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TintedIcon(icon, if (error) Theme[colors][dev.hermeskotlin.designsystem.danger] else tint, Modifier.padding(bottom = 6.dp), size = TintedIconSize.Tile)
        Text(title, style = Theme[typography][lunaHeading], color = Theme[colors][lunaInk], modifier = Modifier.semantics { heading() })
        if (body != null) Text(body, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        if (action != null) Box(Modifier.padding(top = 10.dp)) { action() }
    }
}

/** Rows on their way: [rows] stand-ins, each a round mark and two lines, with a slow shimmer. */
@Composable
internal fun LunaSheetSkeleton(rows: Int = 4, modifier: Modifier = Modifier) {
    val loading = stringResource(Res.string.app_loading)
    LunaSheetCard(modifier.semantics(mergeDescendants = true) { contentDescription = loading }) {
        repeat(rows) { i ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = LunaSheetRowEdge, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(LunaSheetMarkGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Skeleton(Modifier.size(TintedIconSize.Row.size), CircleShape)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Skeleton(Modifier.fillMaxWidth(LUNA_SKELETON_WIDTHS[i % LUNA_SKELETON_WIDTHS.size]).height(12.dp), CircleShape)
                    Skeleton(Modifier.fillMaxWidth(LUNA_SKELETON_WIDTHS[(i + 2) % LUNA_SKELETON_WIDTHS.size] * 0.7f).height(10.dp), CircleShape)
                }
            }
        }
    }
}

private val LUNA_SKELETON_WIDTHS = listOf(0.62f, 0.48f, 0.8f, 0.56f, 0.4f, 0.72f)

/** What state something is in: a small moon in [color], or its [icon], and a word or two. */
@Composable
internal fun LunaStatusPill(words: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier.heightIn(min = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) com.composeunstyled.UnstyledIcon(icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
        else Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(words, style = Theme[typography][label], color = color, maxLines = 1)
    }
}

/** The seven category tints, in the chart order after gold, for things that only need telling apart (providers). */
@Composable
internal fun lunaTints(): List<Color> = listOf(
    Theme[colors][tintPeriwinkle], Theme[colors][tintMint], Theme[colors][tintRose], Theme[colors][tintLilac],
    Theme[colors][tintAmber], Theme[colors][tintSky], Theme[colors][tintSilver],
)

/** One tint per [key], the same every time (a provider keeps its colour across sheets and runs). */
@Composable
internal fun lunaTintFor(key: String?): Color {
    val tints = lunaTints()
    if (key.isNullOrEmpty()) return tints.last()
    val known = LUNA_KNOWN_TINTS[key.lowercase()]
    if (known != null) return tints[known]
    var h = 7
    for (c in key.lowercase()) h = h * 31 + c.code
    val n = tints.size - 1
    return tints[((h % n) + n) % n]
}

/** Well-known providers, so the big ones never share a colour. Indexes into [lunaTints]. */
private val LUNA_KNOWN_TINTS = mapOf(
    "anthropic" to 4, "openai" to 1, "openai-codex" to 1, "openrouter" to 0, "google" to 5, "gemini" to 5,
    "deepseek" to 0, "xai" to 6, "mistral" to 2, "nous" to 3, "local" to 6, "ollama" to 6, "groq" to 2, "z-ai" to 3,
)

/**
 * One row of a run that a lazy list draws row by row: nothing under it, and a hairline inset to the words ([divider] from
 * the run's edge, null for none) above every one but the [first].
 */
@Composable
internal fun Modifier.lunaSegment(first: Boolean, @Suppress("UNUSED_PARAMETER") last: Boolean, divider: Dp? = LunaSheetTextStart): Modifier {
    val line = Theme[colors][stroke]
    return this
        .padding(horizontal = LunaSheetCardEdge)
        .drawBehind {
            if (first || divider == null) return@drawBehind
            val from = divider.toPx().coerceAtMost(size.width)
            val to = (size.width - LunaSheetRowEdge.toPx()).coerceAtLeast(from)
            val rtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
            drawLine(line, Offset(if (rtl) size.width - from else from, 0.5f), Offset(if (rtl) size.width - to else to, 0.5f), 1.dp.toPx())
        }
}

/** Between a row's mark and its words. */
private val LunaSheetMarkGap = 14.dp

/** The width of a sheet's leading icon column, for text that lines up under a row's title. */
internal val LunaSheetTextStart: Dp = LunaSheetRowEdge + TintedIconSize.Row.size + LunaSheetMarkGap

/** A spacer as wide as [LunaSheetTextStart], for a line under a row that starts where its text does. */
@Composable
internal fun LunaSheetIndent() = Box(Modifier.width(LunaSheetTextStart))
