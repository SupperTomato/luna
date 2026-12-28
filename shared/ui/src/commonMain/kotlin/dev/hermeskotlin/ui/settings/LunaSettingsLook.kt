package dev.hermeskotlin.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.VerticalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accentSoft
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.Tag
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronRight
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * True inside the Luna settings pages (and the pages of their own they open): the shared rows take the one look per
 * kind of row there (switches without an icon, captions of at most two lines with More, tags by the title), and keep
 * the look they always had on every other screen that uses them.
 */
internal val LocalLunaSettingsLook = staticCompositionLocalOf { false }

/** The tags each row title carries, in the app's language (from [LunaSettingsTags]). */
internal val LocalLunaSettingsTags = staticCompositionLocalOf<Map<String, Set<LunaSettingsTag>>> { emptyMap() }

/** The row a search result asked for, which scrolls into view and lights up for a moment. */
internal val LocalLunaSettingsTarget = compositionLocalOf<LunaSettingsTarget?> { null }

/** How far in from a page's sides its panes and its search field start: [LunaRowInset] further in, their words are on the page's margin. */
internal val LunaPageGutter = PageCardSide

/** How far inside its pane a row starts and ends; a group's name and the dividers keep to it too. */
internal val LunaRowInset = PageGutter - PageCardSide

/** The words a row leads with: a step firmer than what is said under them. */
internal val lunaRowWords: TextStyle
    @Composable
    get() = Theme[typography][body].copy(fontWeight = FontWeight.Medium, lineHeight = 22.sp)

/** The colour of [tone]: the accent, or the theme's category tint token. */
@Composable
internal fun lunaToneColor(tone: LunaTone): Color = Theme[colors][
    when (tone) {
        LunaTone.Accent -> dev.hermeskotlin.designsystem.accent
        LunaTone.Amber -> dev.hermeskotlin.designsystem.tintAmber
        LunaTone.Lilac -> dev.hermeskotlin.designsystem.tintLilac
        LunaTone.Periwinkle -> dev.hermeskotlin.designsystem.tintPeriwinkle
        LunaTone.Mint -> dev.hermeskotlin.designsystem.tintMint
        LunaTone.Rose -> dev.hermeskotlin.designsystem.tintRose
        LunaTone.Sky -> dev.hermeskotlin.designsystem.tintSky
        LunaTone.Silver -> dev.hermeskotlin.designsystem.tintSilver
    },
]

/** A round tinted icon, for a page that tells its entries apart by colour: the design system's [TintedIcon] in [tone]. */
@Composable
internal fun LunaRoundIcon(icon: ImageVector, tone: LunaTone = LunaTone.Accent) {
    TintedIcon(icon, lunaToneColor(tone))
}

/** A row's mark: a glyph in two tones with nothing round it, all of them in one column. The row a page [lead]s with has it in the page's light. */
@Composable
internal fun LunaIconTile(icon: ImageVector, lead: Boolean = false) {
    Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) {
        UnstyledIcon(icon.duotone(), contentDescription = null, tint = Theme[colors][if (lead) dev.hermeskotlin.designsystem.accent else accentText], modifier = Modifier.size(26.dp))
    }
}

/** The room a row's mark has, and what stands between it and the row's words. */
internal val LunaMarkColumn = 28.dp
internal val LunaMarkGap = 16.dp

/** What a row that opens something ends with. */
@Composable
internal fun LunaChevron() {
    UnstyledIcon(Glyphs.ChevronRight, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(16.dp).lunaMirrored())
}

/** Turns an arrow round where the app reads right to left. */
@Composable
internal fun Modifier.lunaMirrored(): Modifier = if (LocalLayoutDirection.current == LayoutDirection.Rtl) scale(scaleX = -1f, scaleY = 1f) else this

/**
 * A row that opens a page: its mark, a title and a short [subtitle]. Nothing at its end says that it opens: every row
 * with a mark does. The root's places, a page's own pages and what the search finds are these; [found] is what was
 * searched for, marked in the title.
 */
@Composable
internal fun LunaLinkRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lead: Boolean = false,
    found: String = "",
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (LocalDesktopLayout.current) 52.dp else 62.dp)
            .clip(RoundedCornerShape(Theme[radii][radiusMedium]))
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LunaIconTile(icon, lead)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(lunaMarked(title, found), style = lunaRowWords, color = Theme[colors][text])
            if (subtitle != null) {
                Text(subtitle, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A row that shows its current [value] and opens a picker for it: the small arrow after the value says so. The value
 * stands on the title's line, so that a [detail] has the row's whole width under both.
 */
@Composable
internal fun LunaValueRow(title: String, detail: String?, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(modifier)
            .heightIn(min = 56.dp)
            .handCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = LunaRowInset, vertical = if (detail == null) 11.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LunaRowTitle(title, Theme[colors][text], Modifier.weight(1f).padding(end = 6.dp))
            Text(
                value,
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                // As wide as it is, up to near half the row; the title has the rest.
                modifier = Modifier.layout { measurable, constraints ->
                    val most = if (constraints.hasBoundedWidth) (constraints.maxWidth * VALUE_SHARE).roundToInt() else Constraints.Infinity
                    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = most))
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                },
            )
            UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
        }
        if (detail != null) LunaCaption(detail)
    }
}

/** The most of its row a [LunaValueRow]'s value takes. */
private const val VALUE_SHARE = 0.45f

/** The link row of [page], opening it with [onOpen]; [lead] for the row the page it's on starts with. */
@Composable
internal fun LunaPageLink(
    page: LunaSettingsPage,
    subtitle: String?,
    onOpen: (LunaSettingsPage) -> Unit,
    title: String = stringResource(page.titleRes),
    lead: Boolean = false,
) {
    LunaLinkRow(title, subtitle, page.icon, onClick = { onOpen(page) }, lead = lead)
}

/**
 * A group of rows under its name in the page's serif, on one pane: what is set, be it a single switch, always stands on
 * one. [flat] is for rows that only open pages or do something once: they stand on the page itself with nothing between
 * them. Dividers a pane's rows start or end with, or two in a row, aren't drawn, so a feature's rows look the same alone in
 * a pane as after others. A group with nothing showing takes no room at all, name included.
 */
@Composable
internal fun LunaGroup(title: String?, modifier: Modifier = Modifier, flat: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Layout(
        content = {
            if (title != null) LunaGroupLabel(title)
            if (flat) LunaGroupColumn(dividers = false, content) else Surface(Modifier.fillMaxWidth()) { LunaGroupColumn(content = content) }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0)
        val card = measurables.last().measure(loose)
        if (card.height == 0) return@Layout layout(constraints.minWidth, 0) {}
        val label = if (measurables.size > 1) measurables.first().measure(loose) else null
        val gap = if (label != null) (if (flat) 4.dp else 10.dp).roundToPx() else 0
        val height = (label?.height ?: 0) + gap + card.height
        layout(constraints.maxWidth.takeIf { it != Constraints.Infinity } ?: card.width, height) {
            label?.placeRelative(0, 0)
            card.placeRelative(0, (label?.height ?: 0) + gap)
        }
    }
}

/** A group's name, on the line its rows' words or marks start at. Whole however long it is: it says what the rows are about. */
@Composable
internal fun LunaGroupLabel(title: String) {
    Text(
        title,
        style = groupNameStyle,
        color = Theme[colors][textSecondary],
        modifier = Modifier.padding(horizontal = LunaRowInset).semantics { heading() },
    )
}

/** The serif a group is named in, smaller on a desktop, whose pages are read from further off but stand closer. */
internal val groupNameStyle: TextStyle
    @Composable
    get() = Theme[typography][section].let { if (LocalDesktopLayout.current) it.copy(fontSize = 17.sp, lineHeight = 22.sp) else it }

/** What marks a [Divider] to the group's column. */
internal object LunaDividerId

/**
 * The column inside a group's card: the rows one under another, leaving out dividers that would show at its top or
 * bottom, or next to another divider, and all of them without [dividers]. Gives its rows a [ColumnScope], as the row groups written for a Column ask.
 */
@Composable
internal fun LunaGroupColumn(dividers: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Layout(content = { LunaGroupScope.content() }, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val width = constraints.maxWidth.takeIf { it != Constraints.Infinity } ?: constraints.minWidth
        val child = Constraints(minWidth = 0, maxWidth = width, minHeight = 0, maxHeight = Constraints.Infinity)
        val placed = mutableListOf<Pair<androidx.compose.ui.layout.Placeable, Alignment.Horizontal>>()
        var pending: androidx.compose.ui.layout.Placeable? = null
        var content = false
        for (measurable in measurables) {
            val placeable = measurable.measure(child)
            val align = (measurable.parentData as? LunaAlign)?.alignment ?: Alignment.Start
            when {
                measurable.layoutId == LunaDividerId -> if (content && dividers) pending = placeable
                placeable.height > 0 -> {
                    pending?.let { placed += it to Alignment.Start }
                    pending = null
                    placed += placeable to align
                    content = true
                }
                // Nothing to see (a highlight's marker): kept, so it still lays out, but takes no room.
                else -> placed += placeable to align
            }
        }
        val height = placed.sumOf { it.first.height }
        layout(width, height) {
            var y = 0
            for ((placeable, align) in placed) {
                placeable.place(align.align(placeable.width, width, layoutDirection), y)
                y += placeable.height
            }
        }
    }
}

private class LunaAlign(val alignment: Alignment.Horizontal) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@LunaAlign
}

/** [ColumnScope] for [LunaGroupColumn]: align works as in a Column; weight has no room to share in a scrolling page. */
private object LunaGroupScope : ColumnScope {
    override fun Modifier.weight(weight: Float, fill: Boolean): Modifier = this
    override fun Modifier.align(alignment: Alignment.Horizontal): Modifier = this.then(LunaAlign(alignment))
    override fun Modifier.alignBy(alignmentLine: VerticalAlignmentLine): Modifier = this
    override fun Modifier.alignBy(alignmentLineBlock: (Measured) -> Int): Modifier = this
}

/**
 * A page's groups one under another, [spacing] apart; a group with nothing showing (all its rows are another
 * platform's) leaves no gap.
 */
@Composable
internal fun LunaStack(modifier: Modifier = Modifier, spacing: androidx.compose.ui.unit.Dp = 30.dp, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val placeables = measurables.map { it.measure(loose) }
        val gap = spacing.roundToPx()
        val shown = placeables.filter { it.height > 0 }
        val height = shown.sumOf { it.height } + gap * (shown.size - 1).coerceAtLeast(0)
        val width = constraints.maxWidth.takeIf { it != Constraints.Infinity } ?: (placeables.maxOfOrNull { it.width } ?: 0)
        layout(width, height) {
            var y = 0
            for (placeable in placeables) {
                placeable.placeRelative(0, y)
                if (placeable.height > 0) y += placeable.height + gap
            }
        }
    }
}

/**
 * A row's caption, whole while it is short; of a long one, as much as says something by itself ([captionStart]) and a More
 * link that opens the rest in place. More never stands for a last few words: they take no more room than it does. The
 * whole text stays in what a screen reader reads.
 */
@Composable
internal fun LunaCaption(text: String, color: Color = Theme[colors][textTertiary], modifier: Modifier = Modifier) {
    var open by remember(text) { mutableStateOf(false) }
    // What stands before More, once the text turned out too long for the width it has.
    var start by remember(text) { mutableStateOf<String?>(null) }
    val cut = start != null
    Column(modifier) {
        Text(
            if (open) text else start ?: text,
            style = Theme[typography][bodySmall],
            color = color,
            maxLines = if (open) Int.MAX_VALUE else LUNA_CAPTION_WHOLE,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = {
                if (!open && !cut && it.hasVisualOverflow) start = captionStart(text, room = it.getLineEnd(LUNA_CAPTION_LINES - 1, visibleEnd = true))
            },
            modifier = if (cut && !open) Modifier.semantics { this.text = AnnotatedString(text) } else Modifier,
        )
        if (cut || open) {
            Text(
                stringResource(if (open) Res.string.luna_settings_less else Res.string.luna_settings_more),
                style = Theme[typography][label],
                color = Theme[colors][textSecondary],
                // The press shows a little past the word on every side, the word itself level with the caption.
                modifier = Modifier
                    .offset(x = (-8).dp)
                    .clip(RoundedCornerShape(Theme[radii][radiusXSmall]))
                    .handCursor()
                    .clickable(role = Role.Button) { open = !open }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

/** How many lines a caption can take whole, and how many of a longer one stand before its More at most. */
internal const val LUNA_CAPTION_WHOLE = 4
internal const val LUNA_CAPTION_LINES = 3

/**
 * The start of a long [text] with [room] for that many characters: its first sentences as far as they fit, so that it
 * says something whole. Where not even one does, it breaks off after a word.
 */
internal fun captionStart(text: String, room: Int): String {
    val fits = text.take(room.coerceAtLeast(1))
    if (fits.length == text.length) return text
    // A mark followed by a space, or a full-width one, ends a sentence; "e.g." and "3.5" don't, nor does a lone "No."
    val end = fits.indices.lastOrNull { i ->
        i + 1 >= CAPTION_LEAST && (fits[i] in "\u3002\uFF01\uFF1F" || fits[i] in ".!?" && text.getOrNull(i + 1) == ' ' && text.getOrNull(i + 2)?.isLowerCase() != true)
    }
    if (end != null) return text.substring(0, end + 1)
    val word = fits.dropLast(1).trimEnd().let { if (text[it.length].isWhitespace()) it else it.substringBeforeLast(' ') }
    return word.trimEnd(' ', ',', ';', ':', '\u2013', '\u2014', '\uFF0C', '\u3001') + "\u2026"
}

/** Fewer characters than this say too little to stand by themselves. */
private const val CAPTION_LEAST = 24

/** A row title with its tags after it ([LocalLunaSettingsTags]), under it when they don't fit; the plain title anywhere else. */
@Composable
internal fun LunaRowTitle(title: String, color: Color, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val tags = if (LocalLunaSettingsLook.current) LocalLunaSettingsTags.current[title].orEmpty() else emptySet()
    if (tags.isEmpty()) {
        Text(title, style = lunaRowWords, color = color, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = lunaRowWords, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        for (tag in LunaSettingsTag.entries.filter { it in tags }) LunaTagChip(tag)
    }
}

/** One small tag after a row's title: Gateway, Paid or Android, in words alone. Only Paid is in the page's light, as it's the one that costs. */
@Composable
internal fun LunaTagChip(tag: LunaSettingsTag) {
    val words = stringResource(
        when (tag) {
            LunaSettingsTag.Gateway -> Res.string.luna_settings_tag_gateway
            LunaSettingsTag.Paid -> Res.string.luna_settings_tag_paid
            LunaSettingsTag.Android -> Res.string.luna_settings_tag_android
        },
    )
    Tag(words, gold = tag == LunaSettingsTag.Paid)
}

/**
 * On the row titled [title] when a search result asked for it: scrolls it into view and lights it up for a moment.
 * Nothing on any other row.
 */
@Composable
internal fun Modifier.lunaSettingTarget(title: String?): Modifier {
    val target = LocalLunaSettingsTarget.current
    if (target == null || title == null || target.title != title) return this
    val requester = remember { BringIntoViewRequester() }
    val glow = remember(target.id) { Animatable(0f) }
    val motion = lunaMotionAllowed()
    LaunchedEffect(target.id) {
        // Once laid out on the page it was opened on.
        withFrameNanos {}
        runCatching { requester.bringIntoView() }
        glow.lightUp(motion)
    }
    val color = Theme[colors][accentSoft]
    return this
        .bringIntoViewRequester(requester)
        .drawBehind { drawRect(color.fade(glow.value)) }
}

/**
 * The same for a row drawn its own way, which only says its title to the search ([settingShown]): a mark with no
 * size just above it scrolls there and lights a band the height of a row.
 */
@Composable
internal fun LunaSettingTargetMark(title: String?) {
    val target = LocalLunaSettingsTarget.current ?: return
    if (title == null || target.title != title) return
    val requester = remember { BringIntoViewRequester() }
    val glow = remember(target.id) { Animatable(0f) }
    val motion = lunaMotionAllowed()
    val band = with(LocalDensity.current) { LUNA_BAND_HEIGHT.toPx() }
    val width = remember { IntArray(1) }
    LaunchedEffect(target.id) {
        withFrameNanos {}
        runCatching { requester.bringIntoView(Rect(0f, 0f, 1f, band)) }
        glow.lightUp(motion)
    }
    val color = Theme[colors][accentSoft]
    Box(
        Modifier
            .layout { measurable, constraints ->
                width[0] = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
                val placeable = measurable.measure(Constraints.fixed(0, 0))
                layout(0, 0) { placeable.place(0, 0) }
            }
            .bringIntoViewRequester(requester)
            .drawBehind {
                // It stands at the row's leading edge: right to left, the band runs the other way.
                val wide = width[0].toFloat()
                drawRect(color.fade(glow.value), topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) -wide else 0f, 0f), size = Size(wide, band))
            },
    )
}

/** Lights a found row up, holds it and lets it fade; with no [motion] allowed it only comes on and goes out. */
private suspend fun Animatable<Float, AnimationVector1D>.lightUp(motion: Boolean) {
    if (motion) animateTo(1f, tween(220)) else snapTo(1f)
    delay(LUNA_HIGHLIGHT_MS)
    if (motion) animateTo(0f, tween(600)) else snapTo(0f)
}

/** How long a found row stays lit before it fades. */
private const val LUNA_HIGHLIGHT_MS = 1100L

/** The lit band of a row drawn its own way. */
private val LUNA_BAND_HEIGHT = 60.dp

/** Marks the shared [Divider] for [LunaGroupColumn]. */
internal fun Modifier.lunaDivider(): Modifier = layoutId(LunaDividerId)

/**
 * What a row of these pages shows under a finger. The theme's own indication draws a press only on a desktop, which
 * keeps it, focus ring and all; on a phone the row takes a wash under its words.
 */
@Composable
internal fun rememberLunaPress(): Indication {
    if (LocalDesktopLayout.current) return LocalIndication.current
    val wash = Theme[colors][surface3]
    // Where nothing may animate it goes at once: E Ink would redraw for every step of the fade.
    val fades = lunaMotionAllowed()
    return remember(wash, fades) { LunaPress(wash, fades) }
}

private class LunaPress(private val wash: Color, private val fades: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = LunaPressNode(interactionSource, wash, fades)

    override fun equals(other: Any?) = other is LunaPress && other.wash == wash && other.fades == fades

    override fun hashCode() = 31 * wash.hashCode() + fades.hashCode()
}

private class LunaPressNode(private val interactions: InteractionSource, private val wash: Color, private val fades: Boolean) :
    Modifier.Node(), DrawModifierNode {
    // What is pressing or hovering now, each until its own end.
    private val held = mutableListOf<Interaction>()
    private var shown by mutableFloatStateOf(0f)
    private var fading: Job? = null

    override fun onAttach() {
        coroutineScope.launch {
            interactions.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press, is HoverInteraction.Enter -> held += interaction
                    is PressInteraction.Release -> held -= interaction.press
                    is PressInteraction.Cancel -> held -= interaction.press
                    is HoverInteraction.Exit -> held -= interaction.enter
                    else -> return@collect
                }
                fading?.cancel()
                // On at once, off over a moment: a quick tap comes and goes within a frame, and is still seen landing.
                when {
                    held.isNotEmpty() -> shown = 1f
                    fades -> fading = launch { animate(shown, 0f, animationSpec = tween(LUNA_PRESS_FADE_MS)) { value, _ -> shown = value } }
                    else -> shown = 0f
                }
            }
        }
    }

    override fun onDetach() {
        held.clear()
        shown = 0f
    }

    override fun ContentDrawScope.draw() {
        // Under the words, as an older style's surface 3 is opaque.
        if (shown > 0f) drawRect(wash, alpha = shown)
        drawContent()
    }
}

/** How long a press takes to fade once the finger lifts. */
private const val LUNA_PRESS_FADE_MS = 160
