package dev.hermeskotlin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.HeadFold
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalHeadFold
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.wholeWords
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** The page drawn here is one of the places on the phone's bar: it isn't left but changed for another, so its head has no Back. */
val LocalBarPlace = staticCompositionLocalOf { false }

/** What the scrolling content of a page leaves clear at its end, over what it leaves anyway: the bar goes dark over that much of it. */
val LocalPageEnd = compositionLocalOf { 0.dp }

/** The margin of a page's words, its title's too. Cards reach [PageCardSide], so that the words in them start here as well. */
val PageGutter = 24.dp
val PageCardSide = 12.dp

/**
 * The head of every page. A page's own ([large]) is its title in the serif's largest on the page's margin, what it can do
 * at the line's end ([actions]) and a line under it ([subtitle]); Back, when there is one, stands over it with the
 * actions. A page inside another ([large] false), and any page in a window with little height or beside a desktop's
 * sidebar, has Back and its title on one line, under the name of what it belongs to ([over]). On a page that says so
 * ([LocalHeadFold]) a large title folds away as the page scrolls, into the line Back stands on.
 */
@Composable
fun LunaPageHead(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    over: String? = null,
    large: Boolean = true,
    maxLines: Int = 2,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val desktop = LocalDesktopLayout.current
    // 0 until the window's size is known, which is no reason to fold.
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val tall = height == 0.dp || height >= SHORT_WINDOW
    // A button's glyph, inside a larger target, meets the margin.
    val side = PageGutter - if (desktop) 8.dp else 14.dp
    val fold = LocalHeadFold.current
    if (fold != null && large && tall && !desktop) return FoldingHead(title, onBack, fold, side, modifier, subtitle, maxLines, actions)
    Column(modifier.fillMaxWidth().clearOfWindowControls().padding(bottom = if (large && tall) 14.dp else 8.dp)) {
        if (large && tall && !desktop) {
            if (onBack != null) {
                Row(Modifier.fillMaxWidth().padding(start = side - BACK_TRIM, end = side, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    PageBack(onBack)
                    // The actions get all the room past Back, pushed to the end; a weighted one can take it all.
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
                PageTitle(title, Theme[typography][pageTitle], maxLines, Modifier.padding(start = PageGutter, end = PageGutter, top = 2.dp))
            } else {
                Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = side, top = 14.dp), verticalAlignment = Alignment.Bottom) {
                    PageTitle(title, Theme[typography][pageTitle], maxLines, Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(start = if (onBack != null) side - BACK_TRIM else PageGutter, end = side, top = if (desktop) 8.dp else 4.dp).heightIn(min = MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) PageBack(onBack)
                Column(Modifier.weight(1f).padding(start = if (onBack != null) 4.dp else 0.dp, end = 8.dp)) {
                    if (over != null) Text(over, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                    PageTitle(title, Theme[typography][dev.hermeskotlin.designsystem.title], maxLines)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
        if (subtitle != null) {
            // Not cut short: it can carry a note the page relies on, like when changes apply.
            Text(subtitle, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(start = PageGutter, end = PageGutter, top = 5.dp))
        }
    }
}

/**
 * A large head that folds. Its title, and the line under it, go up under the bar and fade, and the title comes in again on
 * the bar in the size of an inner page's: the head is then as low as that one's. Open, it is just what [LunaPageHead] draws.
 */
@Composable
private fun FoldingHead(
    title: String, onBack: (() -> Unit)?, fold: HeadFold, side: Dp, modifier: Modifier, subtitle: String?, maxLines: Int, actions: @Composable RowScope.() -> Unit,
) {
    DisposableEffect(fold) { onDispose { fold.forget() } }
    // Where the title and the line under it stand in the open head, and how far down the bar goes, for what is drawn of them.
    val places = remember { HeadPlaces() }
    val least = MinTouchTarget
    Layout(
        contents = listOf<@Composable () -> Unit>(
            { if (onBack != null) PageBack(onBack) },
            // The same words once more, which a screen reader has as the title already.
            { PageTitle(title, Theme[typography][dev.hermeskotlin.designsystem.title], 1, Modifier.clearAndSetSemantics { }.comesOnTheBar(fold)) },
            // The actions can have all the room past Back; a weighted one takes it.
            { Row(horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = actions) },
            { PageTitle(title, Theme[typography][pageTitle], maxLines, Modifier.goesUnder(fold) { places.bar - places.title }) },
            {
                if (subtitle != null) {
                    Text(subtitle, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.goesUnder(fold) { places.bar - places.under })
                }
            },
        ),
        modifier = modifier.fillMaxWidth().clearOfWindowControls(),
    ) { (back, small, keys, large, under), constraints ->
        val width = constraints.maxWidth
        val gutter = PageGutter.roundToPx()
        val end = side.roundToPx()
        val start = if (back.isEmpty()) gutter else (side - BACK_TRIM).roundToPx()
        fun wide(most: Int) = Constraints(maxWidth = most.coerceAtLeast(0))
        val arrow = back.firstOrNull()?.measure(wide(width))
        val afterArrow = start + (arrow?.width ?: 0)
        val key = keys.first().measure(wide(width - afterArrow - end))
        val bar = maxOf(least.roundToPx(), key.height, arrow?.height ?: 0)
        val barTop = 4.dp.roundToPx()
        // Without Back the title has the actions beside it, on its own last line; with it they stand over it.
        val words = large.first().measure(wide(if (arrow != null) width - 2 * gutter else width - gutter - end - key.width))
        val line = under.firstOrNull()?.measure(wide(width - 2 * gutter))
        val wordsTop = if (arrow != null) barTop + bar + 2.dp.roundToPx() else 14.dp.roundToPx()
        val lineTop = wordsTop + words.height + 5.dp.roundToPx()
        val open = (if (line != null) lineTop + line.height else wordsTop + words.height) + 14.dp.roundToPx()
        // One that scrolls away with the page itself, as in a form, has nothing to fold for.
        fold.most = if (constraints.hasBoundedHeight) (open - (barTop + bar + 8.dp.roundToPx())).coerceAtLeast(0).toFloat() else 0f
        places.bar = if (arrow != null) (barTop + bar).toFloat() else 0f
        places.title = wordsTop.toFloat()
        places.under = lineTop.toFloat()
        val gone = fold.gone.coerceAtMost(fold.most).roundToInt()
        val smallStart = if (arrow != null) afterArrow + 4.dp.roundToPx() else gutter
        val smallRoom = width - smallStart - key.width - end - 8.dp.roundToPx()
        val name = if (smallRoom >= SMALL_LEAST.roundToPx()) small.first().measure(wide(smallRoom)) else null
        layout(width, open - gone) {
            words.placeRelative(gutter, wordsTop - gone)
            line?.placeRelative(gutter, lineTop - gone)
            arrow?.placeRelative(start, barTop + (bar - arrow.height) / 2)
            name?.placeRelative(smallStart, barTop + (bar - name.height) / 2)
            val onBar = barTop + (bar - key.height) / 2
            val keyTop = if (arrow != null) onBar else lerp(wordsTop + words.height - key.height, onBar, fold.part)
            key.placeRelative(width - end - key.width, keyTop)
        }
    }
}

/** Where the parts of an open head stand, in pixels from its top. */
private class HeadPlaces {
    var bar = 0f
    var title = 0f
    var under = 0f
}

/** Goes as the head folds, and is never drawn over its bar, which has [covered] pixels of it when the head is open. */
private fun Modifier.goesUnder(fold: HeadFold, covered: () -> Float): Modifier = this
    .graphicsLayer { alpha = (1f - fold.part / LARGE_GONE).coerceIn(0f, 1f) }
    .drawWithContent {
        val top = covered() + fold.gone
        if (top <= 0f) drawContent() else if (top < size.height) clipRect(left = -size.width, top = top, right = size.width * 2, bottom = size.height * 2) { this@drawWithContent.drawContent() }
    }

/** Comes in as the head has nearly folded, rising the last little way to its line. */
private fun Modifier.comesOnTheBar(fold: HeadFold): Modifier = graphicsLayer {
    val there = ((fold.part - SMALL_FROM) / (1f - SMALL_FROM)).coerceIn(0f, 1f)
    alpha = there
    translationY = (1f - there) * SMALL_RISE.toPx()
}

/** Back, its arrow pointing the way the app reads from. */
@Composable
internal fun PageBack(onBack: () -> Unit) {
    val turned = LocalLayoutDirection.current == LayoutDirection.Rtl
    IconButton(
        Glyphs.ChevronLeft, contentDescription = stringResource(Res.string.common_back), onClick = onBack,
        modifier = if (turned) Modifier.scale(scaleX = -1f, scaleY = 1f) else Modifier, tint = Theme[colors][textSecondary],
    )
}

/** A page's title in [style], set smaller rather than cut short or a word of it broken, where the phone's text is large or a word is long. */
@Composable
internal fun PageTitle(words: String, style: TextStyle, maxLines: Int, modifier: Modifier = Modifier) {
    val set = style.atMost(TITLE_MOST)
    BasicText(
        words,
        modifier = modifier.semantics { heading() },
        style = set.copy(color = Theme[colors][text]),
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
        autoSize = set.wholeWords(),
    )
}

/** By how much of the fold the large title has gone, and from where on the small one comes. */
private const val LARGE_GONE = 0.6f
private const val SMALL_FROM = 0.55f
private val SMALL_RISE = 8.dp

/** With less room than this beside the actions, the bar has no title. */
private val SMALL_LEAST = 64.dp

/** The arrow is drawn well inside its own glyph: this much further out, its tip is what stands on the margin. */
private val BACK_TRIM = 6.dp

/** Under this height a window gives its room to the page, not its title. */
private val SHORT_WINDOW: Dp = 480.dp
private val TITLE_MOST = 58.dp
