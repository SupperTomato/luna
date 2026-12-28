package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.DialogPanel
import com.composeunstyled.DialogScope
import com.composeunstyled.DragIndication
import com.composeunstyled.ModalBottomSheetProperties
import com.composeunstyled.Scrim
import com.composeunstyled.Sheet
import com.composeunstyled.SheetDetent
import com.composeunstyled.Text
import com.composeunstyled.UnstyledButton
import com.composeunstyled.UnstyledDialog
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.UnstyledModalBottomSheet
import com.composeunstyled.rememberModalBottomSheetState
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.background as groundColor
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.radiusXLarge
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.scrim
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography

/**
 * What a panel over the app is filled with (a sheet, a dialog, a menu, a toast, a tooltip): the elevated surface laid on
 * the ground, so it is opaque in every scheme. Some schemes' elevated glass lets a few percent of the page through, which
 * was enough for a large title behind a sheet to ghost between its rows.
 */
@Composable
fun panelFill(): Color = opaquePanel(Theme[colors][surfaceElevated], Theme[colors][groundColor])

/** [elevated] laid on [ground]. */
internal fun opaquePanel(elevated: Color, ground: Color): Color = elevated.compositeOver(ground.copy(alpha = 1f))

/**
 * Modal sheet from the bottom edge, sized to its content: the ground of the bar coming up, its lit horizon for an edge
 * ([horizon]). Controlled: show with [visible];
 * a drag-down, scrim tap or Back calls [onDismiss] once the sheet has slid out, which should set [visible] to false.
 * [onEscape], while set, takes the desktop's Escape instead: a sheet showing one of its items goes back to the list.
 * [anchor], on the desktop, is the button it opened from in window coordinates: it opens there as a popover.
 * [fromBottom] keeps the bottom-edge presentation on desktop.
 *
 * Its content starts [SheetGutter] in from the sides: a [SheetHeader], then [SheetAction] rows, grouped with
 * [SheetSection] when they are for different things.
 */
@Composable
fun BottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onEscape: (() -> Unit)? = null,
    anchor: Rect? = null,
    fromBottom: Boolean = false,
    popoverWidth: Dp = POPOVER_WIDTH,
    popoverPage: Any? = null,
    /** What stands behind the sheet's edge on a phone and comes up with it, such as the menu's moon; [risingHeight] of it shows. */
    rising: (@Composable BoxScope.() -> Unit)? = null,
    risingHeight: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    OpenModals.Count(visible)
    if (LocalDesktopLayout.current && !fromBottom) {
        DesktopSheet(visible, onDismiss, onEscape, anchor, popoverWidth, popoverPage, content)
    } else {
        PhoneSheet(visible, onDismiss, rising, if (rising != null) risingHeight else 0.dp, content)
    }
}

/**
 * A sheet's content as a desktop shows it: a panel in the middle of the window, as tall as it needs up to the
 * window's height; or, given an [anchor], a popover over (or under) that button, the window not dimmed. A click
 * outside or Escape calls [onDismiss].
 */
@Composable
private fun DesktopSheet(
    visible: Boolean, onDismiss: () -> Unit, onEscape: (() -> Unit)?, anchor: Rect?,
    popoverWidth: Dp, popoverPage: Any?, content: @Composable ColumnScope.() -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    val escape by rememberUpdatedState(onEscape)
    val focus = remember { FocusRequester() }
    UnstyledDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        overlay = { Scrim(scrimColor = if (anchor != null) Color.Transparent else Theme[colors][scrim], enter = fadeIn(), exit = fadeOut()) },
    ) {
        // Here, so each opening starts without the last one's focus.
        var focusInside by remember { mutableStateOf(false) }
        // The highest the panel's top has been, centred, for this window height. Content that grows (a list that
        // loads) keeps it centred; content that shrinks (a search filtering a list) leaves it there, so what's under
        // the pointer doesn't jump. A window resized centres it again.
        val held = remember { IntArray(2) { -1 } }
        // The tallest a popover has been while open.
        val tallest = remember(popoverPage) { IntArray(1) }
        // The button as it was when the popover opened: one that moves or goes meanwhile doesn't take it along.
        // Taken again on a reopening that comes while the last one still fades.
        val button = remember(visible) { anchor }
        // Where the layout itself sits in the window, to place a popover against its button. The dialog fills the
        // window, so its padding is a good first guess, before the first layout says.
        val inset = with(LocalDensity.current) { 12.dp.toPx() }
        var origin by remember { mutableStateOf(Offset(inset, inset)) }
        val gap = with(LocalDensity.current) { POPOVER_GAP.roundToPx() }
        val roomy = with(LocalDensity.current) { POPOVER_MIN_ROOM.roundToPx() }
        val widthPx = with(LocalDensity.current) { popoverWidth.roundToPx() }
        Layout(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (button != null) 12.dp else 24.dp, vertical = if (button != null) 12.dp else 40.dp)
                .onGloballyPositioned { origin = it.positionInWindow() },
            content = {
                SheetPanel(focus, popover = button != null, onFocusInside = { focusInside = it }, dismiss = { escape?.invoke() ?: dismiss() }, content = content)
            },
        ) { measurables, constraints ->
            if (button == null) {
                val panels = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
                return@Layout layout(constraints.maxWidth, constraints.maxHeight) {
                    for (panel in panels) {
                        if (panel.height == 0) continue
                        val centred = ((constraints.maxHeight - panel.height) / 2).coerceAtLeast(0)
                        if (held[1] != constraints.maxHeight) held[0] = centred
                        held[1] = constraints.maxHeight
                        held[0] = minOf(held[0], centred)
                        panel.place((constraints.maxWidth - panel.width) / 2, held[0])
                    }
                }
            }
            // A popover: over its button when there's room, else under it, and never shorter than it's been while
            // open, so a search filtering its list doesn't pull the field away from the pointer.
            val top = (button.top - origin.y).toInt()
            val bottom = (button.bottom - origin.y).toInt()
            val above = top - gap
            val below = constraints.maxHeight - bottom - gap
            val over = above >= roomy || above >= below
            val room = (if (over) above else below).coerceIn(0, constraints.maxHeight)
            val width = minOf(constraints.maxWidth, widthPx)
            val panels = measurables.map {
                it.measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = tallest[0].coerceIn(0, room), maxHeight = room))
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                for (panel in panels) {
                    if (panel.height == 0) continue
                    tallest[0] = maxOf(tallest[0], panel.height)
                    val x = (button.left - origin.x).toInt().coerceIn(0, (constraints.maxWidth - panel.width).coerceAtLeast(0))
                    panel.place(x, if (over) top - gap - panel.height else bottom + gap)
                }
            }
        }
        LaunchedEffect(Unit) {
            // Escape reaches the panel only with the focus in it; a field that took it first keeps it. Two frames:
            // the dialog's panel is only put in on the frame after it opens.
            withFrameNanos {}
            withFrameNanos {}
            if (!focusInside) runCatching { focus.requestFocus() }
        }
    }
}

@Composable
private fun DialogScope.SheetPanel(
    focus: FocusRequester,
    popover: Boolean,
    onFocusInside: (Boolean) -> Unit,
    dismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusXLarge])
    DialogPanel(
        enter = fadeIn() + scaleIn(initialScale = 0.96f),
        exit = fadeOut() + scaleOut(targetScale = 0.96f),
        modifier = Modifier
            .widthIn(max = DESKTOP_SHEET_WIDTH)
            .fillMaxWidth()
            // A popover floats over an undimmed window, so its lift shows; a centred panel's scrim does that job.
            .glass(shape, panelFill(), floating = popover)
            .onFocusChanged { onFocusInside(it.hasFocus) }
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                val escape = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                if (escape) dismiss()
                escape
            },
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp), content = content)
    }
}

/** Where a phone's sheet starts its content, below the highest point of its curved edge. */
private val SHEET_TOP = HorizonRise + 14.dp

/** On a wide phone or a tablet a sheet's ground still goes from side to side, and its content keeps to this. */
private val SHEET_MOST = 640.dp

/** How wide a sheet opens on the desktop. */
private val DESKTOP_SHEET_WIDTH = 560.dp

/** How wide a sheet opens as a popover over its button. */
private val POPOVER_WIDTH = 520.dp

/** The space between a popover and its button. */
private val POPOVER_GAP = 8.dp

/** Room enough over a button for a popover to open there rather than under it. */
private val POPOVER_MIN_ROOM = 360.dp

@Composable
private fun PhoneSheet(
    visible: Boolean, onDismiss: () -> Unit, rising: (@Composable BoxScope.() -> Unit)?, risingHeight: Dp, content: @Composable ColumnScope.() -> Unit,
) {
    val stillVisible by rememberUpdatedState(visible)
    val dismiss by rememberUpdatedState(onDismiss)
    val rules = remember { SheetDismissRules() }
    // A tap outside or Back only hides a sheet that has come to rest open, so a second tap on whatever opened it
    // lands on the scrim and does nothing while the sheet is still sliding in. (A drag that catches the sheet
    // mid-slide still closes it: the library falls back to Hidden when it is refused there.)
    val state = rememberModalBottomSheetState(
        initialDetent = SheetDetent.Hidden,
        confirmDetentChange = { it != SheetDetent.Hidden || rules.mayHide(stillVisible) },
    )
    LaunchedEffect(visible) {
        state.targetDetent = if (visible) SheetDetent.FullyExpanded else SheetDetent.Hidden
    }
    // The one place a dismiss is reported, whichever way the user closed the sheet. The library's own onDismiss
    // is not used: it fires twice for a drag next to this, and not at all for some taps outside.
    LaunchedEffect(state) {
        snapshotFlow {
            val hidden = state.currentDetent == SheetDetent.Hidden && state.targetDetent == SheetDetent.Hidden
            state.isIdle to hidden
        }.collect { (idle, hidden) ->
            if (rules.onPosition(idle = idle, hidden = hidden, visible = stillVisible)) dismiss()
        }
    }
    UnstyledModalBottomSheet(
        state = state,
        // Constant on purpose: the library adds or drops a pointer input as this value changes, so a value derived
        // from the sheet's state rebuilt it mid-drag and every drag-down was cancelled. confirmDetentChange above
        // holds back early taps instead.
        properties = ModalBottomSheetProperties(dismissOnClickOutside = true, offsetForIme = false),
        // What rises behind a sheet has the sky to itself: the page goes, rather than show through beside it.
        overlay = { Scrim(scrimColor = if (rising != null) Theme[colors][groundColor] else Theme[colors][scrim], enter = fadeIn(), exit = fadeOut()) },
    ) {
        // Measure the keyboard space with the sheet, so its bottom anchor follows IME animation instead of
        // subtracting a changing inset from an independently animated sheet offset.
        // A sheet tall enough to reach the top stops under the status bar rather than running beneath it.
        Box(Modifier.fillMaxWidth().statusBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
            Sheet(Modifier.fillMaxWidth()) {
                if (rising != null) {
                    // Above the edge the page is still behind it: a tap there closes the sheet, as on the scrim.
                    val still = remember { MutableInteractionSource() }
                    Box(
                        Modifier.matchParentSize().clickable(still, indication = null) { state.targetDetent = SheetDetent.Hidden }.clearAndSetSemantics { },
                        contentAlignment = Alignment.TopCenter,
                        content = rising,
                    )
                }
                Box(Modifier.padding(top = risingHeight).fillMaxWidth().horizon().pointerInput(Unit) { }.navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = SHEET_MOST).fillMaxWidth().padding(top = SHEET_TOP, bottom = 16.dp), content = content)
                    // The curve itself is what a finger takes hold of; this is where a screen reader does.
                    DragIndication(Modifier.size(96.dp, SHEET_TOP))
                }
            }
        }
    }
}

/** A sheet's gutter: where its title, its rows and the content under them start, in from the sheet's sides. */
val SheetGutter = 24.dp

/** How far a row lights up short of the sheet's sides when it is pressed. */
private val ROW_INSET = 10.dp

/** Optional heading block for a [BottomSheet]: the title in the sheet's title style, a quiet line under it. */
@Composable
fun SheetHeader(title: String, subtitle: String? = null) {
    if (LocalInMenu.current) return MenuHeader(title, subtitle)
    // A desktop panel's title is a heading, not a page's.
    val desktop = LocalDesktopLayout.current
    Column(
        Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = if (desktop) 0.dp else 4.dp, bottom = if (desktop) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val style = Theme[typography][if (desktop) headingStyle else titleStyle]
        BasicText(
            title,
            modifier = Modifier.semantics { heading() },
            style = style.copy(color = Theme[colors][textColor]),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            autoSize = style.wholeWords(),
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The parts of a [SheetSection], composed in the order they're needed. */
private enum class SectionPart { Rows, Heading, Note }

/**
 * A group of a sheet's rows under a quiet [heading], with an optional [note] after them. What goes in one often decides
 * for itself whether it's offered (a phone without a scanner has no Scan row), so a group left with nothing in it shows
 * no heading and no note.
 */
@Composable
fun SheetSection(heading: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    // A desktop's menu asks its rows how wide they'd like to be, which a part composed as it's measured can't answer.
    if (LocalInMenu.current) {
        MenuHeading(heading)
        Column(Modifier.fillMaxWidth(), content = content)
        return
    }
    SubcomposeLayout { constraints ->
        val loose = constraints.copy(minHeight = 0)
        val rows = subcompose(SectionPart.Rows) { Column(Modifier.fillMaxWidth(), content = content) }.map { it.measure(loose) }
        val height = rows.sumOf { it.height }
        if (height == 0) {
            layout(constraints.minWidth, 0) {}
        } else {
            val head = subcompose(SectionPart.Heading) { SectionHeading(heading) }.map { it.measure(loose) }
            val foot = subcompose(SectionPart.Note) { if (note != null) SectionNote(note) }.map { it.measure(loose) }
            val top = head.sumOf { it.height }
            layout(
                constraints.constrainWidth((head + rows + foot).maxOf { it.width }),
                constraints.constrainHeight(top + height + foot.sumOf { it.height }),
            ) {
                head.forEach { it.placeRelative(0, 0) }
                rows.forEach { it.placeRelative(0, top) }
                foot.forEach { it.placeRelative(0, top + height) }
            }
        }
    }
}

@Composable
private fun SectionHeading(words: String) =
    SectionLabel(words, Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 16.dp, bottom = 4.dp))

@Composable
private fun SectionNote(words: String) {
    Text(
        words,
        style = Theme[typography][caption],
        color = Theme[colors][textTertiary],
        modifier = Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 4.dp, bottom = 4.dp),
    )
}

/**
 * One full-width row in a [BottomSheet]: its icon, then the label. [destructive] tints both with the danger color.
 * [maxLines] cuts a long label (a chat's title) short with an ellipsis. In [SheetTiles] it is a tile, in a desktop's menu
 * a compact [MenuRow].
 */
@Composable
fun SheetAction(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    destructive: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    if (LocalInMenu.current) return MenuRow(text, icon, onClick, destructive = destructive)
    if (LocalSheetTile.current) return SheetTile(text, icon, onClick, destructive)
    val rows = LocalSheetRows.current
    val ink = Theme[colors][if (destructive) danger else textColor]
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .then(if (rows == null) Modifier else Modifier.notedIn(rows))
            .handCursor()
            // The row takes a tap from edge to edge; what lights up is the rounded fill inside it.
            .clickable(press, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = ROW_INSET),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(shape)
                .background(pressFill(press))
                .indication(press, rememberHoverIndication(ink, shape))
                .padding(horizontal = SheetGutter - ROW_INSET, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(
                icon.duotone(),
                contentDescription = null,
                tint = if (destructive) ink else Theme[colors][accentText],
                modifier = Modifier.size(25.dp),
            )
            Text(
                text,
                style = Theme[typography][body].copy(fontSize = 16.5.sp, fontWeight = FontWeight.Medium),
                color = ink,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Tells the [ActionSheet] holding this row that it lays its rows out itself: a column that scrolls gives them endless room. */
private fun Modifier.notedIn(rows: SheetRows): Modifier = layout { measurable, constraints ->
    if (constraints.hasBoundedHeight) rows.direct = true
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/**
 * What a row or a tile is filled with under a finger: a step up from [rest], for as long as it's held. A mouse has the
 * hover tint instead (`rememberHoverIndication`).
 */
@Composable
fun pressFill(press: InteractionSource, rest: Color = Color.Transparent): Color {
    val held by press.collectIsPressedAsState()
    return if (held && !LocalDesktopLayout.current) Theme[colors][surface3] else rest
}

/** True inside [SheetTiles]' grid, where a [SheetAction] draws itself as a tile. */
private val LocalSheetTile = staticCompositionLocalOf { false }

/** The narrowest a tile gets at the usual text size: the longest word on one ("Dokumentum") still fits. */
private val TILE_MIN = 84.dp

/** The space between tiles. */
private val TILE_GAP = 8.dp

/** A tile's least height: the icon over one line of words, with room around both. */
private val TILE_HEIGHT = 84.dp

/**
 * A sheet's first choices, the ones it was opened for, side by side: each [SheetAction] in [content] is a tile with its
 * icon over its words, three to a row on a phone. At a large text size, where words that wide would break, they are the
 * usual rows.
 */
@Composable
fun SheetTiles(content: @Composable () -> Unit) {
    if (LocalInMenu.current) return content()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = sheetTilesAcross(maxWidth - SheetGutter * 2, LocalDensity.current.fontScale)
        if (across == 0) {
            Column { content() }
        } else {
            CompositionLocalProvider(LocalSheetTile provides true) {
                Layout(
                    content = content,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SheetGutter, vertical = 4.dp),
                ) { tiles, constraints ->
                    val gap = TILE_GAP.roundToPx()
                    val placed = ArrayList<Triple<Placeable, Int, Int>>(tiles.size)
                    var next = 0
                    var top = 0
                    for (count in sheetTileRows(tiles.size, across)) {
                        val row = tiles.subList(next, next + count)
                        next += count
                        // The full width to the last pixel: what doesn't divide goes to the row's first tiles.
                        val room = constraints.maxWidth - gap * (count - 1)
                        val widths = List(count) { room / count + if (it < room % count) 1 else 0 }
                        // As tall as the row's tallest, so the row reads as one strip.
                        val height = row.indices.maxOf { row[it].maxIntrinsicHeight(widths[it]) }
                        var start = 0
                        for (i in row.indices) {
                            placed += Triple(row[i].measure(Constraints.fixed(widths[i], height)), start, top)
                            start += widths[i] + gap
                        }
                        top += height + gap
                    }
                    layout(constraints.maxWidth, (top - gap).coerceAtLeast(0)) {
                        for ((tile, x, y) in placed) tile.placeRelative(x, y)
                    }
                }
            }
        }
    }
}

/**
 * How many tiles go across [width] at this text size, or 0 when that is fewer than three: then the choices read better one
 * under the other.
 */
internal fun sheetTilesAcross(width: Dp, fontScale: Float): Int {
    val tile = TILE_MIN * fontScale.coerceAtLeast(1f)
    return ((width + TILE_GAP) / (tile + TILE_GAP)).toInt().takeIf { it >= 3 } ?: 0
}

/**
 * How [count] tiles share rows of at most [across]: as evenly as they go, the fuller rows first, so four are two and two
 * rather than three and one left over.
 */
internal fun sheetTileRows(count: Int, across: Int): List<Int> {
    if (count <= 0) return emptyList()
    val rows = (count + across - 1) / across
    return List(rows) { count / rows + if (it < count % rows) 1 else 0 }
}

@Composable
private fun SheetTile(text: String, icon: ImageVector, onClick: () -> Unit, destructive: Boolean) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val ink = Theme[colors][if (destructive) danger else textColor]
    val press = remember { MutableInteractionSource() }
    Column(
        Modifier
            .clip(shape)
            .background(pressFill(press, rest = Theme[colors][surface2]))
            .litFromAbove()
            .handCursor()
            .clickable(press, indication = rememberHoverIndication(ink, shape), role = Role.Button, onClick = onClick)
            .heightIn(min = TILE_HEIGHT)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        UnstyledIcon(icon.duotone(), contentDescription = null, tint = if (destructive) ink else Theme[colors][accentText], modifier = Modifier.size(27.dp))
        Text(
            text,
            style = Theme[typography][label].copy(fontSize = 14.5.sp),
            color = ink,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A [SheetHeader] in a desktop menu: the title in small bold type, the line under it quieter, a rule below. */
@Composable
private fun MenuHeader(title: String, subtitle: String?) {
    val edge = MenuRowSize.current().edge
    Column(Modifier.fillMaxWidth().padding(start = edge, end = edge, top = 6.dp, bottom = 6.dp)) {
        Text(
            title,
            style = Theme[typography][bodySmall].copy(fontWeight = FontWeight.SemiBold),
            color = Theme[colors][textColor],
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (subtitle != null) {
            Text(subtitle, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    MenuSeparator()
}

/**
 * One row of a desktop menu ([MenuPanel], or a [SheetAction] in a desktop [ActionSheet]): compact, the icon bare
 * beside the label. Without an [icon] the label keeps the icon's room, so it lines up with the rows that have one.
 * [keys] names the key that does the same without the menu, at the row's end ("F2").
 */
@Composable
fun MenuRow(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
    keys: String? = null,
    /** Drawn in the icon's place, for a row that shows what it acts on (a picture's thumbnail). */
    leading: (@Composable () -> Unit)? = null,
    accessibleLabel: String? = null,
) {
    val tint = when {
        !enabled -> Theme[colors][textTertiary]
        destructive -> Theme[colors][danger]
        else -> Theme[colors][textColor]
    }
    // The row under the pointer takes the focus, so a menu has one row lit, as a desktop's does, and the arrow keys
    // carry on from where the pointer left off.
    val focus = remember { FocusRequester() }
    val shape = menuRowShape()
    UnstyledButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MENU_INSET)
            .clip(shape)
            .heightIn(min = 32.dp)
            .semantics { if (accessibleLabel != null) contentDescription = accessibleLabel }
            .focusRequester(focus)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        if (awaitPointerEvent().type == PointerEventType.Enter) runCatching { focus.requestFocus() }
                    }
                }
            },
        indication = rememberHoverIndication(tint, shape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconTint = if (destructive || !enabled) tint else Theme[colors][textSecondary]
            if (leading != null) leading()
            else if (icon != null) UnstyledIcon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            else Spacer(Modifier.size(18.dp))
            Text(
                text,
                style = Theme[typography][bodySmall],
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (keys != null) Modifier.weight(1f, fill = false) else Modifier,
            )
            if (keys != null) {
                Spacer(Modifier.width(12.dp))
                Text(keys, style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1)
            }
        }
    }
}

/**
 * A quiet heading over a group of a menu's rows, for a menu long enough to need finding your way in. It isn't a row: a tap
 * on it does nothing and the arrow keys pass it by.
 */
@Composable
fun MenuHeading(words: String) {
    val edge = MenuRowSize.current().edge
    Text(
        words,
        style = Theme[typography][label],
        color = Theme[colors][textTertiary],
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .padding(start = edge, end = edge, top = if (LocalDesktopLayout.current) 8.dp else 12.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

/** A rule between groups of a menu's rows, from where their icons start. */
@Composable
fun MenuSeparator() {
    Box(Modifier.fillMaxWidth().padding(horizontal = MenuRowSize.current().edge, vertical = 4.dp).height(1.dp).background(Theme[colors][stroke]))
}
