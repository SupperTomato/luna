package dev.hermeskotlin.ui.connect

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.VerticalScrollbar
import dev.hermeskotlin.designsystem.components.fadeWhereMore
import dev.hermeskotlin.designsystem.components.skyBackground
import dev.hermeskotlin.designsystem.pageTitle
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.clearOfWindowControls
import dev.hermeskotlin.ui.components.PageBack
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.PageTitle
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.LunaStack
import dev.hermeskotlin.ui.settings.rememberLunaPress
import dev.hermeskotlin.ui.windowControlsHeight

/*
 * The frame of the pages one works in at first: finding Hermes and signing in. Each asks one thing. Back stands at the
 * top with the moon that fills as the first run goes on, the question under it in the serif, and the key that answers it
 * at the foot of the window, under the thumb. The first run's first and last page are mostly the Moon (LunaWelcome.kt).
 */

/** How an entry page fits its window, worked out from the window's size and the text's alone ([entryFit]). */
@Immutable
internal data class EntryFit(
    /** What else helps stands beside the question: a phone on its side, a wide window. */
    val sideBySide: Boolean,
    /** Little height to spread out in (a cover screen, a split window, large text): the question is set smaller. */
    val short: Boolean,
    /**
     * The page's keys stay at the foot of the window under what scrolls. Not where that is far from what they're about,
     * on a tablet held upright or in a wide window with height to spare: there they follow it on the page.
     */
    val pinsActions: Boolean,
)

/** The [EntryFit] for a window [width] by [height] with text at [fontScale]. */
internal fun entryFit(width: Dp, height: Dp, fontScale: Float): EntryFit {
    // Larger text needs more room for the same words, so the window counts as that much smaller.
    val scale = fontScale.coerceAtLeast(1f)
    val wide = width / scale
    val tall = height / scale
    val low = tall < 480.dp
    val sideBySide = wide >= 840.dp || (low && wide >= 640.dp)
    return EntryFit(
        sideBySide = sideBySide,
        short = low || (!sideBySide && tall < 600.dp),
        pinsActions = low || (!sideBySide && tall < 1000.dp),
    )
}

/** The widest a page's one column gets, and two beside each other, their margins counted in. */
internal val EntryOneWide = 560.dp
internal val EntryTwoWide = 1040.dp

/** The room between two columns. */
private val Between = 32.dp

/** How far in from the page's column a field or a key stands: on the line of the page's words, its label over it. */
internal val EntryFieldInset = LunaRowInset

/** Where a form stands that a row opened: under the row, its fields where the page's own are. */
internal val EntryOpenedForm = Modifier.padding(start = EntryFieldInset, end = EntryFieldInset, top = 4.dp, bottom = 20.dp)

/** Where something said about a row stands: under it, on the line of its words. */
internal val EntryUnderRow = Modifier.padding(start = LunaRowInset + LunaMarkColumn + LunaMarkGap, end = LunaRowInset, top = 2.dp, bottom = 10.dp)

/** The space from one of the page's keys to the next. */
private val KeyGap = 10.dp

/** Less height than this, with a keyboard up in a low window, and a key that stayed put would leave nothing to see over it. */
private val PinnedFrom = 280.dp

/**
 * A page of the first minutes, which asks one thing: [title] in the serif with a sentence of help under it ([detail]),
 * what answers it ([lead]), the key that goes on ([foot]) and what else helps ([more]). One column on a phone; where
 * there's width, [more] stands beside the question. They are the same children either way, so turning the device or
 * resizing the window keeps what's typed and what's open.
 */
@Composable
internal fun EntryPage(
    title: String,
    detail: String?,
    /** Back to where the page came from; null where there's nothing behind it. */
    onBack: (() -> Unit)? = null,
    /** How far the first run has come, 1 to [FIRST_RUN_STEPS]; null outside it. */
    step: Int? = null,
    scroll: ScrollState = rememberScrollState(),
    foot: (@Composable () -> Unit)? = null,
    more: @Composable () -> Unit = {},
    lead: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().skyBackground()) {
        // From the whole window, before the keyboard takes its part: opening it doesn't lay the page out anew.
        val fit = entryFit(maxWidth, maxHeight, LocalDensity.current.fontScale)
        CompositionLocalProvider(LocalIndication provides rememberLunaPress()) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                val pinned = foot != null && fit.pinsActions && maxHeight >= PinnedFrom
                val wide = if (fit.sideBySide) EntryTwoWide else EntryOneWide
                // Beside each other the parts are short: they start a little way down a tall window.
                val top = if (fit.sideBySide && !fit.short) (maxHeight * 0.06f).coerceIn(2.dp, 56.dp) else 2.dp
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    EntryTop(onBack, step, Modifier.widthIn(max = wide))
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        EntryParts(
                            fit = fit,
                            lead = {
                                LunaStack(spacing = if (fit.short) 16.dp else 26.dp) {
                                    EntryQuestion(title, detail, fit.short)
                                    lead()
                                }
                            },
                            foot = {
                                if (foot != null && !pinned) EntryKeys(beside = false, Modifier.padding(horizontal = EntryFieldInset), keys = foot)
                            },
                            more = { LunaStack(spacing = if (fit.short) 24.dp else 30.dp) { more() } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .fadeWhereMore(scroll)
                                .verticalScroll(scroll)
                                .padding(start = PageCardSide, end = PageCardSide, top = top, bottom = if (pinned) 16.dp else 32.dp),
                        )
                        VerticalScrollbar(scroll, Modifier.align(Alignment.TopEnd).fillMaxHeight().padding(vertical = 2.dp, horizontal = 1.dp))
                    }
                    if (foot != null && pinned) {
                        val side = PageCardSide + EntryFieldInset
                        EntryKeys(
                            beside = fit.sideBySide,
                            Modifier.widthIn(max = wide).padding(start = side, end = side, top = 8.dp, bottom = 12.dp),
                            // Each key under its own column.
                            between = Between + EntryFieldInset * 2,
                            keys = foot,
                        )
                    }
                }
            }
        }
    }
}

/** The page's first line: Back, and beside it how far the first run has come. With neither, only the room over the question. */
@Composable
internal fun EntryTop(onBack: (() -> Unit)?, step: Int?, modifier: Modifier = Modifier) {
    if (onBack == null && step == null) {
        // Under a desktop window's buttons, which the line would have kept clear of itself.
        Spacer(Modifier.height(windowControlsHeight() + 20.dp))
        return
    }
    val desktop = LocalDesktopLayout.current
    Row(
        modifier
            .fillMaxWidth()
            .clearOfWindowControls()
            .padding(
                // Back's arrow, well inside its target, is what stands on the margin.
                start = if (onBack == null) PageGutter else if (desktop) 10.dp else 4.dp,
                end = PageGutter,
                top = if (desktop) 8.dp else 4.dp,
            )
            .heightIn(min = MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) PageBack(onBack)
        if (step != null) FirstRunMoon(step)
    }
}

/** What the page asks, in the serif, and a sentence of help. */
@Composable
internal fun EntryQuestion(title: String, detail: String?, short: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaRowInset), verticalArrangement = Arrangement.spacedBy(if (short) 4.dp else 8.dp)) {
        PageTitle(title, Theme[typography][if (short) titleStyle else pageTitle], maxLines = 3)
        if (detail != null) Text(detail, style = Theme[typography][body], color = Theme[colors][textSecondary])
    }
}

/** Lays the page's parts out as [EntryPage] says. Only their places differ between the two ways, never what they are. */
@Composable
private fun EntryParts(
    fit: EntryFit,
    lead: @Composable () -> Unit,
    foot: @Composable () -> Unit,
    more: @Composable () -> Unit,
    modifier: Modifier,
) {
    Layout(contents = listOf(lead, foot, more), modifier = modifier) { (leads, feet, mores), constraints ->
        val room = constraints.maxWidth
        val wide = room.coerceAtMost(((if (fit.sideBySide) EntryTwoWide else EntryOneWide) - PageCardSide * 2).roundToPx())
        val between = Between.roundToPx()
        val column = if (fit.sideBySide) ((wide - between) / 2).coerceAtLeast(0) else wide
        val each = Constraints.fixedWidth(column)
        val first = leads.single().measure(each)
        val key = feet.firstOrNull()?.measure(each)
        val second = mores.single().measure(each)

        val start = (room - wide) / 2
        val gap = (if (fit.short) 20.dp else 28.dp).roundToPx()
        val answered = first.height + if (key != null) gap + key.height else 0
        if (fit.sideBySide) {
            // What stands beside the question starts on the question's own line.
            val level = (if (fit.short) 5.dp else 13.dp).roundToPx()
            layout(room, maxOf(answered, level + second.height)) {
                first.placeRelative(start, 0)
                key?.placeRelative(start, first.height + gap)
                second.placeRelative(start + column + between, level)
            }
        } else {
            layout(room, answered + if (second.height > 0) gap + second.height else 0) {
                first.placeRelative(start, 0)
                key?.placeRelative(start, first.height + gap)
                second.placeRelative(start, answered + gap)
            }
        }
    }
}

/**
 * A page's keys, all of one width: one under another, or two to a line where there's little height ([beside]), then
 * [between] them.
 */
@Composable
internal fun EntryKeys(beside: Boolean, modifier: Modifier = Modifier, between: Dp = KeyGap, keys: @Composable () -> Unit) {
    Layout(content = keys, modifier = modifier) { measurables, constraints ->
        val across = if (beside) 2 else 1
        val side = between.roundToPx()
        val gap = KeyGap.roundToPx()
        val width = ((constraints.maxWidth - side * (across - 1)) / across).coerceAtLeast(0)
        val lines = measurables.chunked(across).map { line ->
            // As tall as the taller of the two, so they stay a pair where one's words take two lines.
            val height = line.maxOf { it.minIntrinsicHeight(width) }
            line.map { it.measure(Constraints(minWidth = width, maxWidth = width, minHeight = height)) }
        }
        val heights = lines.map { line -> line.maxOf { it.height } }
        layout(constraints.maxWidth, heights.sum() + gap * (lines.size - 1).coerceAtLeast(0)) {
            var y = 0
            lines.forEachIndexed { i, line ->
                line.forEachIndexed { at, key -> key.placeRelative(at * (width + side), y) }
                y += heights[i] + gap
            }
        }
    }
}
