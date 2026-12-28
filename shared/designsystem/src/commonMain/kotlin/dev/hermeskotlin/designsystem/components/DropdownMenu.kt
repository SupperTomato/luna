package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isFinite
import androidx.compose.ui.unit.isSpecified
import com.composeunstyled.AnchorAlignment
import com.composeunstyled.AnchorSide
import com.composeunstyled.DropdownMenuPanel
import com.composeunstyled.DropdownMenuPanelScope
import com.composeunstyled.MenuItem
import com.composeunstyled.Text
import com.composeunstyled.UnstyledDropdownMenu
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import com.composeunstyled.theme.ThemeToken
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography

/** A menu's panel: a card's corners on a phone, a step tighter around a desktop's compact rows. */
@Composable
internal fun menuShape(): RoundedCornerShape = RoundedCornerShape(Theme[radii][if (LocalDesktopLayout.current) radiusSmall else radiusMedium])

/** What lights up in a menu, [MENU_INSET] in from the panel, so its corners run along the panel's own. */
@Composable
internal fun menuRowShape(): RoundedCornerShape = RoundedCornerShape(Theme[radii][if (LocalDesktopLayout.current) radiusXSmall else radiusSmall])

/** How far a menu's rows sit in from its panel's sides. */
internal val MENU_INSET = 5.dp

/** How far [scrollFade] reaches in from an edge that has more past it. */
private val SCROLL_FADE = 40.dp

/** Kept free between a menu as tall as the screen and the screen's edges. */
private val MENU_SCREEN_MARGIN = 16.dp

/** Tallest a menu gets on a window whose size isn't known yet. */
private val MENU_FALLBACK_HEIGHT = 440.dp

/** A menu always shows at least a row, however short the window. */
private val MENU_MIN_HEIGHT = 56.dp

/**
 * A small menu that opens right under its [anchor] (or above it, when [above], for an anchor at the bottom of
 * the screen), lined up with the anchor's end edge (or its start edge, per [alignment]). Controlled: open with [expanded]; picking an item, tapping
 * outside or Back calls [onExpandedChange] with false.
 *
 * Its rows are [MenuAction]s and [MenuChoice]s. A long menu names its groups with [MenuHeading], or parts them with a
 * [MenuSeparator].
 */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    above: Boolean = false,
    /** Which edge of the anchor the menu lines up with; [AnchorAlignment.Start] for an anchor at the left of the screen. */
    alignment: AnchorAlignment = AnchorAlignment.End,
    /**
     * Tallest the menu gets before it scrolls, for a list that can grow long. Unspecified, a menu of actions
     * shows them all and scrolls only when the screen has no room for them.
     */
    maxHeight: Dp = Dp.Unspecified,
    items: @Composable DropdownMenuPanelScope.() -> Unit,
    anchor: @Composable () -> Unit,
) {
    UnstyledDropdownMenu(
        expanded,
        onExpandedChange,
        modifier,
        if (above) AnchorSide.Top else AnchorSide.Bottom,
        alignment,
        4.dp,
        0.dp,
        {
            // The library measures the panel with no height limit, so the panel sets its own: the window's height
            // less the system bars and a margin, or maxHeight when that is lower. Unbounded, the scroll couldn't
            // measure at all. The menu's window is edge to edge, so rows under the bars would take no taps.
            val density = LocalDensity.current
            val window = LocalWindowInfo.current.containerSize.height
            val bars = WindowInsets.safeDrawing.let { it.getTop(density) + it.getBottom(density) }
            val roomOnScreen = with(density) { (window - bars).toDp() } - MENU_SCREEN_MARGIN
            val cap = maxHeight.takeIf { it.isSpecified && it.isFinite }
            val tallest = when {
                window <= 0 -> cap ?: MENU_FALLBACK_HEIGHT
                cap != null -> minOf(cap, roomOnScreen)
                else -> roomOnScreen
            }.coerceAtLeast(MENU_MIN_HEIGHT)
            val scroll = rememberScrollState()
            val fill = panelFill()
            DropdownMenuPanel(
                Modifier
                    .widthIn(min = 200.dp, max = 296.dp)
                    // As wide as the widest row, so every row can fill it and take a tap anywhere across.
                    .width(IntrinsicSize.Max)
                    .glass(menuShape(), fill, floating = true)
                    // The panel stops at the room on screen (or maxHeight) and scrolls past it: the library
                    // lays every row out and clips the rest, so rows past the edge couldn't be reached.
                    // The rows stay the panel's own children, so arrow keys still move between them.
                    .heightIn(max = tallest)
                    .scrollFade(scroll, fill)
                    .verticalScroll(scroll)
                    .padding(vertical = MENU_INSET),
                enter = fadeIn() + scaleIn(initialScale = 0.96f),
                exit = fadeOut() + scaleOut(targetScale = 0.96f),
            ) { items() }
        },
        anchor,
    )
}

/**
 * Fades what [scroll] moves into [fill], the panel's own colour, at an edge with more past it, so a list the window cuts
 * off reads as one that scrolls. Goes just before `verticalScroll(scroll)`.
 */
fun Modifier.scrollFade(scroll: ScrollState, fill: Color): Modifier = drawWithContent {
    drawContent()
    val reach = SCROLL_FADE.toPx().coerceAtMost(size.height / 3)
    val (top, bottom) = scrollFades(scroll.value, scroll.maxValue, reach)
    val clear = fill.copy(alpha = 0f)
    if (top > 0f) {
        drawRect(
            Brush.verticalGradient(listOf(fill.copy(alpha = top), clear), endY = reach),
            size = Size(size.width, reach),
        )
    }
    if (bottom > 0f) {
        drawRect(
            Brush.verticalGradient(listOf(clear, fill.copy(alpha = bottom)), startY = size.height - reach, endY = size.height),
            topLeft = Offset(0f, size.height - reach),
            size = Size(size.width, reach),
        )
    }
}

/**
 * How strongly the top and the bottom edge fade, 0 to 1, with [at] of [max] pixels scrolled. Each grows with how far there
 * is to scroll that way, over [reach], so opening a menu (which nudges it a few pixels to the focused row) doesn't dim the
 * first row.
 */
internal fun scrollFades(at: Int, max: Int, reach: Float): Pair<Float, Float> {
    if (max <= 0 || max == Int.MAX_VALUE || reach <= 0f) return 0f to 0f
    return (at / reach).coerceIn(0f, 1f) to ((max - at) / reach).coerceIn(0f, 1f)
}

/** One row of a [DropdownMenu]: an icon and a label. The menu closes when it is picked. */
@Composable
fun DropdownMenuPanelScope.MenuAction(text: String, icon: ImageVector, onClick: () -> Unit) {
    MenuAction(text, icon, destructive = false, onClick = onClick)
}

/** The same row, its icon and label in the danger colour when it is [destructive]. */
@Composable
fun DropdownMenuPanelScope.MenuAction(text: String, icon: ImageVector, destructive: Boolean, onClick: () -> Unit) {
    val row = MenuRowSize.current()
    val shape = menuRowShape()
    val ink = Theme[colors][if (destructive) danger else textColor]
    MenuItem(
        onClick = onClick,
        // The panel lays rows out at their own width; filling it makes the whole row the target, not just the words.
        modifier = Modifier.fillMaxWidth().padding(horizontal = MENU_INSET).clip(shape).heightIn(min = row.height),
        indication = rememberHoverIndication(ink, shape),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = row.height).padding(horizontal = row.edge - MENU_INSET, vertical = row.vertical),
            horizontalArrangement = Arrangement.spacedBy(row.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(icon, contentDescription = null, tint = if (destructive) ink else Theme[colors][textSecondary], modifier = Modifier.size(row.icon))
            Text(text, style = Theme[typography][row.style], color = ink, modifier = Modifier.weight(1f))
        }
    }
}

/**
 * A menu row's measures: a finger's on a phone, a pointer's (compact, as desktop menus are) on a desktop. [edge] is where
 * its icon starts, in from the panel's side; a [MenuHeading] starts there too.
 */
internal class MenuRowSize(val height: Dp, val edge: Dp, val vertical: Dp, val gap: Dp, val icon: Dp, val style: ThemeToken<TextStyle>) {
    companion object {
        private val Phone = MenuRowSize(50.dp, 17.dp, 8.dp, 13.dp, 21.dp, body)
        private val Desktop = MenuRowSize(34.dp, 13.dp, 4.dp, 10.dp, 18.dp, bodySmall)

        @Composable
        fun current() = if (LocalDesktopLayout.current) Desktop else Phone
    }
}

/**
 * One choice in a [DropdownMenu] that picks among options: an icon, the label, an optional [count], and a full moon at
 * the end of the [selected] one, whose words are the heavier. The menu closes when it is picked.
 */
@Composable
fun DropdownMenuPanelScope.MenuChoice(
    text: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    count: Int? = null,
) {
    val row = MenuRowSize.current()
    val shape = menuRowShape()
    val accented = Theme[colors][accentText]
    MenuItem(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MENU_INSET)
            .clip(shape)
            .heightIn(min = row.height)
            .semantics { this.selected = selected },
        indication = rememberHoverIndication(Theme[colors][textColor], shape),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = row.height).padding(horizontal = row.edge - MENU_INSET, vertical = row.vertical),
            horizontalArrangement = Arrangement.spacedBy(row.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(icon, contentDescription = null, tint = if (selected) accented else Theme[colors][textSecondary], modifier = Modifier.size(row.icon))
            Text(
                text,
                style = Theme[typography][row.style].copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                color = Theme[colors][textColor],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (count != null) {
                Text(
                    count.toString(),
                    style = Theme[typography][caption],
                    color = Theme[colors][textTertiary],
                    singleLine = true,
                )
            }
            // Always takes the room, so counts line up whether or not a row is the picked one. Silent: the row's
            // own selected state already says it.
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { if (selected) PhaseMark(1f, size = 12.dp) }
        }
    }
}

/** One of [MenuChoiceTiles]' choices. */
class MenuTileChoice(val text: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

/**
 * A few short choices two to a row, each its icon beside its word, so on a phone the menu's commands start near its top
 * rather than under a column of them. On a desktop, whose rows are compact and walked with the arrow keys, and at a large
 * text size, each is a [MenuChoice] row instead.
 */
@Composable
fun DropdownMenuPanelScope.MenuChoiceTiles(choices: List<MenuTileChoice>) {
    if (!menuTilesFit(LocalDesktopLayout.current, LocalDensity.current.fontScale)) {
        for (choice in choices) MenuChoice(choice.text, choice.icon, choice.selected, choice.onClick)
        return
    }
    val menu = this
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TILE_EDGE, vertical = TILE_EDGE - MENU_INSET),
        verticalArrangement = Arrangement.spacedBy(MENU_INSET),
    ) {
        for (pair in choices.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MENU_INSET)) {
                for (choice in pair) menu.MenuTile(choice, Modifier.weight(1f))
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Where [MenuChoiceTiles] start and end, in from the panel's sides. */
private val TILE_EDGE = 8.dp

/** Whether a menu's short choices go two to a row: with a finger, at a text size their words still fit half the menu. */
internal fun menuTilesFit(desktop: Boolean, fontScale: Float): Boolean = !desktop && fontScale <= 1.15f

@Composable
private fun DropdownMenuPanelScope.MenuTile(choice: MenuTileChoice, modifier: Modifier) {
    val shape = menuRowShape()
    MenuItem(
        onClick = choice.onClick,
        modifier = modifier
            .clip(shape)
            .background(Theme[colors][if (choice.selected) surface3 else surface2])
            .heightIn(min = MinTouchTarget)
            .semantics { selected = choice.selected },
        indication = rememberHoverIndication(Theme[colors][textColor], shape),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(
                choice.icon,
                contentDescription = null,
                tint = Theme[colors][if (choice.selected) accentText else textSecondary],
                modifier = Modifier.size(18.dp),
            )
            Text(
                choice.text,
                style = Theme[typography][bodySmall].copy(fontWeight = if (choice.selected) FontWeight.SemiBold else FontWeight.Medium),
                color = Theme[colors][textColor],
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
