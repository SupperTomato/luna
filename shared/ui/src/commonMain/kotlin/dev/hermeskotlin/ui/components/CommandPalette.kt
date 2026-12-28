package dev.hermeskotlin.ui.components

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.DialogPanel
import com.composeunstyled.Scrim
import com.composeunstyled.Text
import com.composeunstyled.TextInput
import com.composeunstyled.UnstyledDialog
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.UnstyledTextField
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentText
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.OpenModals
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SectionLabel
import dev.hermeskotlin.designsystem.components.TintedIcon
import dev.hermeskotlin.designsystem.components.glass
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.panelFill
import dev.hermeskotlin.designsystem.heading
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.radiusXLarge
import dev.hermeskotlin.designsystem.radiusXSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.scrim
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.surface
import dev.hermeskotlin.designsystem.surface2
import dev.hermeskotlin.designsystem.surface3
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** One thing the palette can do: [label] under [group], found by it or its [keywords]; [hint] is its shortcut. */
class PaletteItem internal constructor(
    val group: String,
    val label: String,
    val icon: ImageVector,
    val hint: String?,
    val keywords: String,
    internal val trail: String?,
    val run: () -> Unit,
) {
    constructor(
        group: String,
        label: String,
        icon: ImageVector,
        hint: String? = null,
        keywords: String = "",
        run: () -> Unit,
    ) : this(group, label, icon, hint, keywords, null, run)
}

private val querySpacing = Regex("\\s+")
private fun paletteTerms(query: String) = query.trim().lowercase().split(querySpacing).filter { it.isNotEmpty() }

/**
 * Keep the blank palette short by leaving deeper links in the search index. Prefer the exact destination,
 * then its prefix, a word boundary and finally aliases. Stable ties preserve the owner's section order.
 */
fun paletteMatches(query: String, items: List<PaletteItem>): List<PaletteItem> {
    val words = paletteTerms(query)
    if (words.isEmpty()) return items.filter { it.trail == null }
    val q = words.joinToString(" ")
    return items
        .filter { item -> "${item.label} ${item.keywords} ${item.group}".lowercase().let { text -> words.all { it in text } } }
        .sortedBy { item ->
            val label = item.label.lowercase()
            val destination = label.substringAfterLast(" › ")
            when {
                label == q -> 0
                destination == q -> 1
                label.startsWith(q) || destination.startsWith(q) -> 2
                label.split(' ').any { it.startsWith(words.first()) } -> 3
                else -> 4
            }
        }
}

/**
 * Character ranges in [label] that match any word in [query] (case-insensitive), merged and sorted.
 * Used to highlight matched query terms inside palette rows.
 */
internal fun paletteHighlightRanges(label: String, query: String): List<IntRange> {
    val words = paletteTerms(query).distinct()
    if (words.isEmpty() || label.isEmpty()) return emptyList()
    val lower = label.lowercase()
    // Guard against locale-dependent case folding changing string length.
    if (lower.length != label.length) return emptyList()
    val hits = mutableListOf<IntRange>()
    for (word in words) {
        var from = 0
        while (from < lower.length) {
            val at = lower.indexOf(word, from)
            if (at < 0) break
            hits.add(at until (at + word.length))
            from = at + word.length
        }
    }
    if (hits.isEmpty()) return emptyList()
    hits.sortBy { it.first }
    val merged = mutableListOf(hits.first())
    for (i in 1 until hits.size) {
        val prev = merged.last()
        val cur = hits[i]
        if (cur.first <= prev.last + 1) {
            merged[merged.lastIndex] = prev.first..maxOf(prev.last, cur.last)
        } else {
            merged.add(cur)
        }
    }
    return merged
}

/**
 * Splits a formatted shortcut label into individual keycap tokens:
 * `"Ctrl+Shift+F"` -> `["Ctrl", "Shift", "F"]`, `"⇧⌘F"` -> `["⇧", "⌘", "F"]`, `"Ctrl++"` -> `["Ctrl", "+"]`.
 */
internal fun shortcutKeycaps(hint: String): List<String> {
    val trimmed = hint.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed == "+") return listOf("+")
    if (trimmed.first() in MAC_MODIFIERS) {
        val result = mutableListOf<String>()
        var i = 0
        while (i < trimmed.length && trimmed[i] in MAC_MODIFIERS) {
            result.add(trimmed[i].toString())
            i++
        }
        val tail = trimmed.substring(i).trim()
        if (tail.isNotEmpty()) result.add(tail)
        return result
    }
    if ('+' in trimmed) {
        val endsWithPlus = trimmed.endsWith("++")
        val body = if (endsWithPlus) trimmed.dropLast(1) else trimmed
        val parts = body.split('+').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        if (endsWithPlus) parts.add("+")
        return parts
    }
    return listOf(trimmed)
}

private val MAC_MODIFIERS = setOf('⌘', '⇧', '⌥', '⌃')

/**
 * Hermes Desktop's Ctrl+K: one field to reach a chat, a page or an action. Up and Down pick, Enter runs,
 * Escape closes. [onSearchAll] adds a last row that searches every chat for what's typed.
 */
@Composable
fun CommandPalette(
    visible: Boolean,
    items: List<PaletteItem>,
    onDismiss: () -> Unit,
    onSearchAll: ((String) -> Unit)? = null,
    /** Starting text in the search field, for previews. */
    initialQuery: String = "",
) {
    val query = remember { TextFieldState(initialQuery) }
    val focus = remember { FocusRequester() }
    var selected by remember { mutableIntStateOf(0) }
    // Whether the arrow keys or typing moved the highlight last: then the pointer takes it back only by moving,
    // not when rows slide under it as the list scrolls or filters.
    var byKeys by remember { mutableStateOf(true) }
    var openedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            if (openedOnce) query.clearText()
            openedOnce = true
            selected = 0
            byKeys = true
        }
    }
    // Kept while the panel fades out: its owner passes no items once it's closed.
    var kept by remember { mutableStateOf(items) }
    if (visible) kept = items
    val found by remember(kept) { derivedStateOf { paletteMatches(query.text.toString(), kept) } }
    val typed = query.text.toString().trim()
    // Best match first, and every group once: what follows from it keeps to the order of its best.
    val grouped = found.groupBy { it.group }.values.flatten()
    val searchGroup = stringResource(Res.string.app_palette_search)
    val searchAll = stringResource(Res.string.app_palette_search_all, typed)
    val rows = if (onSearchAll != null && typed.isNotEmpty()) {
        grouped + PaletteItem(searchGroup, searchAll, Glyphs.Search) { onSearchAll(typed) }
    } else {
        grouped
    }
    val list = rememberLazyListState()
    // Each new query, and each opening, starts at its best match, at the top of the list.
    LaunchedEffect(typed, visible) {
        // Not on closing: the list holds still while it fades out.
        if (!visible) return@LaunchedEffect
        selected = 0
        byKeys = true
        list.scrollToItem(0)
    }
    // The list can also shrink while it's open (a chat deleted elsewhere): the highlight stays on a row.
    LaunchedEffect(rows.size) { selected = selected.coerceIn(0, (rows.size - 1).coerceAtLeast(0)) }
    val scope = rememberCoroutineScope()
    // The arrow keys bring their row into view, only as far as it takes; the pointer picks what it rests on and never scrolls.
    fun pick(index: Int) {
        selected = index
        byKeys = true
        scope.launch { list.reveal(index) }
    }
    fun run(item: PaletteItem) {
        onDismiss()
        item.run()
    }

    OpenModals.Count(visible)
    UnstyledDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        overlay = { Scrim(scrimColor = Theme[colors][scrim], enter = fadeIn(), exit = fadeOut()) },
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = if (isDesktop) 24.dp else 12.dp, vertical = if (isDesktop) 72.dp else 24.dp), contentAlignment = Alignment.TopCenter) {
            DialogPanel(
                paneTitle = stringResource(Res.string.app_palette_title),
                enter = fadeIn() + scaleIn(initialScale = 0.97f),
                exit = fadeOut() + scaleOut(targetScale = 0.97f),
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(Theme[radii][radiusXLarge]), panelFill(), floating = true)) {
                    // What one types is set as large as a page's title in a list: this panel is about nothing else.
                    Row(
                        Modifier.padding(start = PageGutter, end = 14.dp, top = 14.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LaunchedEffect(visible) { if (visible) focus.requestFocus() }
                        val asked = Theme[typography][heading]
                        UnstyledTextField(
                            state = query,
                            textStyle = asked,
                            textColor = Theme[colors][textColor],
                            cursorBrush = SolidColor(Theme[colors][accent]),
                            selectionColors = LocalTextSelectionColors.current,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 6.dp)
                                .focusRequester(focus)
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (event.key) {
                                        Key.DirectionDown -> true.also { if (rows.isNotEmpty()) pick((selected + 1) % rows.size) }
                                        Key.DirectionUp -> true.also { if (rows.isNotEmpty()) pick((selected - 1 + rows.size) % rows.size) }
                                        Key.Enter, Key.NumPadEnter -> true.also { rows.getOrNull(selected)?.let(::run) }
                                        Key.Escape -> true.also { onDismiss() }
                                        else -> false
                                    }
                                },
                        ) {
                            TextInput(placeholder = {
                                Text(
                                    stringResource(Res.string.app_palette_placeholder),
                                    style = asked,
                                    color = Theme[colors][textMuted],
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            })
                        }
                        if (query.text.isNotEmpty()) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .handCursor()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = rememberHoverIndication(Theme[colors][textSecondary], CircleShape),
                                        role = Role.Button,
                                    ) {
                                        query.clearText()
                                        runCatching { focus.requestFocus() }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                UnstyledIcon(
                                    Glyphs.X,
                                    contentDescription = stringResource(Res.string.app_clear),
                                    tint = Theme[colors][textSecondary],
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (isDesktop) {
                            Keycap(
                                text = "Esc",
                                emphasized = false,
                                onClick = onDismiss,
                                contentDescription = stringResource(Res.string.app_dismiss),
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        } else {
                            Text(
                                stringResource(Res.string.app_dismiss),
                                style = Theme[typography][label],
                                color = Theme[colors][textSecondary],
                                modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onDismiss).padding(horizontal = 10.dp, vertical = 15.dp),
                            )
                        }
                    }
                    Hairline()
                    if (rows.isEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // A new moon: nothing to be seen.
                            PhaseMark(0f, size = 24.dp, tone = PhaseTone.Quiet)
                            Text(
                                stringResource(Res.string.app_palette_nothing),
                                style = Theme[typography][body],
                                color = Theme[colors][textSecondary],
                            )
                        }
                    } else {
                        ScrollbarBox(
                            list,
                            // The panel doesn't scroll, so a new place on it is the pointer really moving.
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .pointerInput(Unit) {
                                var last: Offset? = null
                                awaitPointerEventScope {
                                    while (true) {
                                        val at = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.position ?: continue
                                        if (last != null && at != last) byKeys = false
                                        last = at
                                    }
                                }
                            },
                        ) {
                            val fill = panelFill()
                            LazyColumn(
                                Modifier.fillMaxWidth().heightIn(max = 460.dp).drawWithContent {
                                    drawContent()
                                    // More below: the list goes under rather than being cut off.
                                    if (list.canScrollForward) {
                                        val reach = LIST_FADE.toPx()
                                        drawRect(
                                            Brush.verticalGradient(listOf(fill.copy(alpha = 0f), fill), startY = size.height - reach, endY = size.height),
                                            topLeft = Offset(0f, size.height - reach),
                                            size = Size(size.width, reach),
                                        )
                                    }
                                },
                                state = list,
                                contentPadding = PaddingValues(start = PageGutter - ROW_INSET, end = PageGutter - ROW_INSET, top = 4.dp, bottom = 14.dp),
                            ) {
                                itemsIndexed(rows) { index, item ->
                                    val newGroup = index == 0 || rows[index - 1].group != item.group
                                    if (newGroup) SectionLabel(
                                        item.group,
                                        Modifier.padding(start = ROW_INSET, end = ROW_INSET, top = if (index == 0) 12.dp else 24.dp, bottom = 6.dp),
                                    )
                                    PaletteRow(
                                        item = item,
                                        query = typed,
                                        selected = index == selected,
                                        onHover = { if (!byKeys) selected = index },
                                        onClick = { run(item) },
                                    )
                                }
                            }
                        }
                    }
                    if (isDesktop) {
                        Hairline()
                        PaletteFooter(
                            matchedCount = found.size,
                            totalCount = if (typed.isEmpty()) found.size else kept.size,
                            filtering = typed.isNotEmpty(),
                        )
                    }
                }
            }
        }
    }
}

/** How far a row's light reaches past its words, so that these stand on the panel's own margin. */
private val ROW_INSET = 14.dp

/** How far up a list with more below fades into the panel. */
private val LIST_FADE = 44.dp

/** What stands still from what scrolls. */
@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().padding(horizontal = PageGutter).height(1.dp).background(Theme[colors][stroke]))
}

@Composable
private fun PaletteRow(
    item: PaletteItem,
    query: String,
    selected: Boolean,
    onHover: () -> Unit,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val hover by rememberUpdatedState(onHover)
    val found = Theme[colors][textColor]
    val rest = if (query.isEmpty()) found else Theme[colors][textSecondary]
    val rowLabel = if (item.trail != null) item.label.substringAfterLast(" › ") else item.label
    val highlightedLabel = remember(rowLabel, query, found) {
        val ranges = paletteHighlightRanges(rowLabel, query)
        if (ranges.isEmpty()) {
            AnnotatedString(rowLabel)
        } else {
            buildAnnotatedString {
                append(rowLabel)
                for (range in ranges) {
                    addStyle(SpanStyle(color = found, fontWeight = FontWeight.SemiBold), range.first, range.last + 1)
                }
            }
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Theme[colors][surface3] else Color.Transparent, shape)
            // One highlight, wherever it came from: the row under the mouse becomes the one Enter runs.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Enter || event.type == PointerEventType.Move) hover()
                    }
                }
            }
            .handCursor()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics { this.selected = selected }
            .heightIn(min = if (isDesktop) 42.dp else 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TintedIcon(item.icon, if (selected) Theme[colors][accentText] else Theme[colors][textSecondary])
        Column(Modifier.weight(1f)) {
            Text(
                highlightedLabel,
                style = Theme[typography][body].copy(fontWeight = FontWeight.Medium),
                // What was typed stands out in the words that hold it.
                color = rest,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            item.trail?.let { trail ->
                Text(trail, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        item.hint?.let { hint ->
            val keys = remember(hint) { shortcutKeycaps(hint) }
            if (keys.isNotEmpty()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        keys.forEach { key -> Keycap(key, emphasized = selected) }
                    }
                }
            }
        }
    }
}

/** A key of the keyboard: its name on a small soft key, for a shortcut or the footer's hints. */
@Composable
private fun Keycap(
    text: String,
    emphasized: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentDescription: String? = null,
) {
    val shape = RoundedCornerShape(Theme[radii][radiusXSmall])
    val interactive = if (onClick != null) {
        Modifier
            .handCursor()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = rememberHoverIndication(Theme[colors][textTertiary], shape),
                role = Role.Button,
                onClick = onClick,
            )
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
    } else {
        Modifier
    }
    Box(
        modifier
            .heightIn(min = 24.dp)
            .widthIn(min = 24.dp)
            .clip(shape)
            .background(Theme[colors][if (emphasized) surface else surface2], shape)
            .then(interactive)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Theme[typography][caption].copy(fontWeight = FontWeight.Medium),
            color = if (emphasized) Theme[colors][textColor] else Theme[colors][textSecondary],
            maxLines = 1,
        )
    }
}

/** What the key before it does. */
@Composable
private fun KeyWords(words: String) {
    Text(words, Modifier.padding(start = 2.dp, end = 14.dp), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1)
}

/** The quiet foot of the panel: the keys that work here, and how many things match. */
@Composable
private fun PaletteFooter(matchedCount: Int, totalCount: Int, filtering: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Keycap("↑", emphasized = false)
            Keycap("↓", emphasized = false)
            KeyWords(stringResource(Res.string.moon_shell_key_move))
            Keycap("↵", emphasized = false)
            KeyWords(stringResource(Res.string.moon_shell_key_open))
        }
        if (matchedCount > 0) {
            Text(
                if (filtering) "$matchedCount / $totalCount" else "$totalCount",
                style = Theme[typography][caption],
                color = Theme[colors][textTertiary],
            )
        }
    }
}

/** Scrolls the least that shows the item at [index] whole: up to its top when above, or its bottom to the end when below. */
private suspend fun LazyListState.reveal(index: Int) {
    // How far the item's bottom reaches past the list's end; negative while it shows whole.
    fun overhang(): Int? = layoutInfo.let { info ->
        info.visibleItemsInfo.firstOrNull { it.index == index }
            ?.let { it.offset + it.size - info.viewportEndOffset + info.afterContentPadding }
    }
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    when {
        // Out of sight below, as the next row down is: it comes in on the bottom edge, not the top.
        item == null && index > (info.visibleItemsInfo.lastOrNull()?.index ?: Int.MAX_VALUE) -> {
            scrollToItem(index)
            overhang()?.let { scrollBy(it.toFloat()) }
        }
        item == null || item.offset < info.viewportStartOffset -> scrollToItem(index)
        else -> overhang()?.takeIf { it > 0 }?.let { scrollBy(it.toFloat()) }
    }
}
