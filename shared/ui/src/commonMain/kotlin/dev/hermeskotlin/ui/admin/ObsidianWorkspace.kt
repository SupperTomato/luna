package dev.hermeskotlin.ui.admin

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.code
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.HorizonRise
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.Spinner
import dev.hermeskotlin.designsystem.components.TalkMoonButton
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.components.halo
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.horizon
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.components.pressFill
import dev.hermeskotlin.designsystem.components.sensitiveTextClipEntry
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.Check
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.CircleAlert
import dev.hermeskotlin.designsystem.icons.Copy
import dev.hermeskotlin.designsystem.icons.CornerDownLeft
import dev.hermeskotlin.designsystem.icons.Eye
import dev.hermeskotlin.designsystem.icons.EyeOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.icons.Square
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.prompt
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusLarge
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.radiusSmall
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.stroke
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.designsystem.well
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.chat.LunaChatSheet
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEdge
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.app_collapsed
import dev.hermeskotlin.ui.resources.app_copied
import dev.hermeskotlin.ui.resources.app_copy
import dev.hermeskotlin.ui.resources.app_expanded
import dev.hermeskotlin.ui.resources.app_loading
import dev.hermeskotlin.ui.resources.common_cancel
import dev.hermeskotlin.ui.resources.gwadmin_refresh
import dev.hermeskotlin.ui.resources.magpie_tools_nothing_matches
import dev.hermeskotlin.ui.resources.moon_admin_hide
import dev.hermeskotlin.ui.resources.moon_admin_printed
import dev.hermeskotlin.ui.resources.moon_admin_show
import dev.hermeskotlin.ui.settings.LunaIconTile
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.settings.settingMatches
import dev.hermeskotlin.ui.shell.opensOver
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * What the gateway admin pages share beyond the kit. How a long list becomes short ones: what a find field matches, and
 * lists under headings in an order of their own; that part is plain, so tests can check that nothing a page holds goes
 * missing in it. Then the pieces the pages are set in: a page with keys of its own in the head and one that is all text,
 * rows that stand on the page and say what state a thing is in, the page of one entry over its list, a share as a line
 * of light, how something went, a secret, and the sheet that asks before anything changes.
 */

/** True when every word of [query] is somewhere in [words], in any order; an empty query matches everything. */
internal fun workspaceFinds(query: String, vararg words: String?): Boolean =
    query.trim().split(Whitespace).all { settingMatches(it, *words) }

private val Whitespace = Regex("""\s+""")

/** The list under headings: groups in [order], each keeping the order its items came in, without the empty ones. */
internal fun <T, G> List<T>.inGroups(order: List<G>, groupOf: (T) -> G): List<Pair<G, List<T>>> {
    val groups = groupBy(groupOf)
    return order.mapNotNull { group -> groups[group]?.let { group to it } }
}

/** Under a find field that leaves nothing: what was looked for, so a typo shows. */
@Composable
internal fun WorkspaceNothingFound(query: String) = AdminHint(stringResource(Res.string.magpie_tools_nothing_matches, query.trim()))

/**
 * An admin page as [AdminScaffold] draws it, with room for [actions] of the page's own in the head, before the refresh.
 * For a page that is one entry's, that is where its world stands ([AdminHeadWorld]).
 */
@Composable
internal fun AdminPage(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    loading: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Theme[colors][background])
            .halo()
            .opensOver()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            LunaHermesBar(title, onBack = onBack, subtitle = subtitle, large = false) {
                actions()
                AdminRefresh(loading, onRefresh)
            }
            val room = Modifier.fillMaxWidth().weight(1f)
            LunaHermesLook {
                Column(
                    room.verticalScrollWithBar().padding(start = LunaHermesEdge, end = LunaHermesEdge, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    content = content,
                )
            }
        }
    }
}

/** What ends a head: the key that reads the page again, turning while it does. */
@Composable
private fun AdminRefresh(loading: Boolean, onRefresh: (() -> Unit)?) {
    when {
        loading -> Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) { Spinner(Modifier.size(18.dp)) }
        onRefresh != null -> IconButton(Glyphs.RefreshCw, contentDescription = stringResource(Res.string.gwadmin_refresh), onClick = onRefresh)
    }
}

/** The world of the entry a page is about, at the end of its head, over the margin the page's values end on. */
@Composable
internal fun AdminHeadWorld(seed: String, state: WorldMark? = null) =
    World(seed, Modifier.padding(start = 6.dp, end = if (LocalDesktopLayout.current) 8.dp else 14.dp), size = 44.dp, mark = state)

/**
 * A page that is all text, a log or what a command printed: under the head a well takes the rest of the screen, from side
 * to side and with nothing round it. A [foot], such as the line one types in, stands on the horizon at the end of the
 * page, and the text scrolls on under it; [page] is told how much of its end that covers.
 */
@Composable
internal fun AdminTextPage(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    loading: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    page: @Composable (end: Dp) -> Unit,
) {
    var footHeight by remember { mutableIntStateOf(0) }
    val shape = RoundedCornerShape(topStart = Theme[radii][radiusLarge], topEnd = Theme[radii][radiusLarge])
    Column(
        Modifier
            .fillMaxSize()
            .background(Theme[colors][background])
            .halo()
            .opensOver()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        LunaHermesBar(title, onBack = onBack, subtitle = subtitle, large = false) {
            actions()
            AdminRefresh(loading, onRefresh)
        }
        Box(Modifier.fillMaxWidth().weight(1f).imePadding().clip(shape).background(Theme[colors][well])) {
            val under = if (foot != null) with(LocalDensity.current) { footHeight.toDp() } else WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
            page(under)
            if (foot != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { footHeight = it.height }
                        .horizon(veil = 40.dp)
                        // A tap beside the keys stays on the foot, rather than reach the text under it.
                        .pointerInput(Unit) { }
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(top = HorizonRise + 6.dp, bottom = 10.dp), content = foot)
                }
            }
        }
    }
}

/**
 * The scroll of a text that is read from its end, as a log is: it opens there, and stays there as more comes in, until the
 * reader has gone up in it.
 */
@Composable
internal fun rememberScrollFromEnd(): ScrollState {
    val scroll = remember { ScrollState(0) }
    val near = with(LocalDensity.current) { 40.dp.roundToPx() }
    LaunchedEffect(scroll, near) {
        var atEnd = true
        launch { snapshotFlow { scroll.isScrollInProgress }.drop(1).collect { going -> if (!going) atEnd = scroll.value >= scroll.maxValue - near } }
        // Not known until it is laid out. A finger on the text at that moment has its own way.
        snapshotFlow { scroll.maxValue }.collect { most -> if (atEnd && most != Int.MAX_VALUE) runCatching { scroll.scrollTo(most) } }
    }
    return scroll
}

/** A text on its way: lines of light, as long and as short as lines are. */
@Composable
internal fun AdminTextLoading(side: Dp = PageGutter) {
    val loading = stringResource(Res.string.app_loading)
    Column(Modifier.fillMaxWidth().padding(horizontal = side, vertical = 24.dp).clearAndSetSemantics { contentDescription = loading }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(9) { i -> Skeleton(Modifier.fillMaxWidth(TEXT_WIDTHS[i % TEXT_WIDTHS.size]).height(9.dp), CircleShape) }
    }
}

private val TEXT_WIDTHS = listOf(0.92f, 0.7f, 0.84f, 0.5f, 0.96f, 0.62f, 0.78f)

/** Quiet words where a text page has no text yet: what to do there, or that there is nothing. */
@Composable
internal fun AdminTextNote(words: String) =
    Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(horizontal = PageGutter, vertical = 22.dp))

/**
 * The line a command is typed on, at the foot of an [AdminTextPage]: [lead] says what it is typed after, and the moon at
 * its end runs it, or stops what runs ([onStop]). While there is nothing to run the key is off and says so.
 */
@Composable
internal fun AdminCommandLine(
    state: TextFieldState,
    hint: String,
    runLabel: String,
    onRun: () -> Unit,
    enabled: Boolean,
    lead: String? = null,
    running: Boolean = false,
    stopLabel: String = runLabel,
    onStop: (() -> Unit)? = null,
) {
    val type = Theme[typography][code].copy(fontSize = Theme[typography][bodySmall].fontSize)
    Row(Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter - 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) Text(lead, style = type, color = Theme[colors][textTertiary], maxLines = 1)
        BasicTextField(
            state = state,
            modifier = Modifier.weight(1f).semantics { contentDescription = hint },
            textStyle = type.copy(color = Theme[colors][text]),
            cursorBrush = SolidColor(Theme[colors][accent]),
            lineLimits = TextFieldLineLimits.SingleLine,
            // A command, not a sentence: nothing put right in it.
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Send),
            onKeyboardAction = { if (enabled && state.text.isNotBlank()) onRun() },
            decorator = { words ->
                Box(Modifier.fillMaxWidth().heightIn(min = MinTouchTarget), contentAlignment = Alignment.CenterStart) {
                    // The field already says its hint.
                    if (state.text.isEmpty()) {
                        Text(hint, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
                    }
                    // Without the width as its least, the field is only as wide as what's typed.
                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { words() }
                }
            },
        )
        when {
            running && onStop != null -> TalkMoonButton(onStop, stopLabel, Glyphs.Square, size = 48.dp, disc = 42.dp)
            enabled && !running && state.text.isNotBlank() -> TalkMoonButton(onRun, runLabel, Glyphs.CornerDownLeft, size = 48.dp, disc = 42.dp)
            running -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Spinner(Modifier.size(20.dp)) }
            else -> IconButton(Glyphs.CornerDownLeft, contentDescription = runLabel, onClick = {}, enabled = false, tint = Theme[colors][onAccent], containerColor = Theme[colors][accent])
        }
    }
}

/**
 * A list and, over it, the page of the entry that is [open]. The list keeps its place while that page is up, and Back goes
 * to it before it leaves the list.
 */
@Composable
internal fun <T : Any> AdminEntryOver(open: T?, onClose: () -> Unit, entry: @Composable (T) -> Unit, list: @Composable () -> Unit) {
    val places = rememberSaveableStateHolder()
    PlatformBackHandler(enabled = open != null, onBack = onClose)
    if (open == null) places.SaveableStateProvider("list") { list() } else entry(open)
}

/** What a page has to say first, in the book's voice, with a quiet [line] under it. [aside] stands at its other side. */
@Composable
internal fun AdminStatement(words: String, line: String? = null, modifier: Modifier = Modifier, aside: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = LunaHermesTextInset),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(words, style = Theme[typography][headingStyle], color = Theme[colors][text])
            if (!line.isNullOrBlank()) Text(line, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        }
        aside?.invoke()
    }
}

/** An [AdminStatement] still being read: two lines of light where its words will be. */
@Composable
internal fun AdminStatementLoading(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = LunaHermesTextInset, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Skeleton(Modifier.fillMaxWidth(0.7f).height(18.dp), CircleShape)
        Skeleton(Modifier.fillMaxWidth(0.44f).height(11.dp), CircleShape)
    }
}

/** The mark and the words of an entry's row, as Home sets a chat's. */
internal val AdminWorldSize = 42.dp

/** Where the words of a row after an icon start, and after a world: what belongs to a row stands under its words. */
internal val AdminIconWords: Dp = LunaHermesInset + LunaMarkColumn + LunaMarkGap
internal val AdminWorldWords: Dp = LunaHermesInset + AdminWorldSize + 14.dp

/**
 * A row on the page itself, with nothing under or round it: its mark, its name, and a quiet [line] that says what state it
 * is in. An [icon] marks what one can do or where one can go, a [seed]'s world what has a name of its own, wearing its
 * [state]; without either, the words stand on the margin. Among worlds an icon takes a world's room ([wide]). [end] is
 * a figure or a control at the other side, and goes under the words where they'd be left too little.
 */
@Composable
internal fun AdminRow(
    title: String,
    line: String? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    seed: String? = null,
    state: WorldMark? = null,
    wide: Boolean = false,
    /** The line's colour, where the state is one that waits for the user or a failure. */
    lineInk: Color = Theme[colors][textTertiary],
    lineCode: Boolean = false,
    /** The line is still being read: a bar of light has its place. */
    lineAwaited: Boolean = false,
    /** A second line, for what stands beside the state: what it is for, the command it runs ([moreCode]). */
    more: String? = null,
    moreCode: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    end: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val ink = Theme[colors][if (danger) dev.hermeskotlin.designsystem.danger else if (enabled) text else textTertiary]
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    val mark: (@Composable () -> Unit)? = when {
        // The fitted row sets 12dp after its lead: the rest of the air is the mark's own.
        seed != null -> { { World(seed, Modifier.padding(end = 2.dp), size = AdminWorldSize, mark = state) } }
        icon != null && wide -> { { Box(Modifier.padding(end = 2.dp).size(AdminWorldSize), contentAlignment = Alignment.Center) { AdminGlyph(icon, danger) } } }
        icon != null -> { { Box(Modifier.padding(end = 4.dp)) { AdminGlyph(icon, danger) } } }
        else -> null
    }
    LunaHermesFittedRow(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier
                        .background(pressFill(press))
                        .handCursor(enabled)
                        .clickable(press, rememberHoverIndication(ink, shape), enabled = enabled, role = Role.Button, onClick = onClick)
                },
            )
            .heightIn(min = if (LocalDesktopLayout.current) 52.dp else 62.dp)
            .padding(horizontal = LunaHermesInset, vertical = 10.dp),
        lead = mark,
        controls = end,
    ) {
        Text(title, style = lunaRowWords, color = ink)
        when {
            lineAwaited -> Skeleton(Modifier.padding(vertical = 5.dp).fillMaxWidth(0.42f).height(10.dp), CircleShape)
            !line.isNullOrBlank() -> Text(line, style = Theme[typography][if (lineCode) code else bodySmall], color = lineInk)
        }
        if (!more.isNullOrBlank()) Text(more, style = Theme[typography][if (moreCode) code else bodySmall], color = Theme[colors][textTertiary])
    }
}

@Composable
private fun AdminGlyph(icon: ImageVector, danger: Boolean) {
    if (!danger) return LunaIconTile(icon)
    Box(Modifier.size(LunaMarkColumn), contentAlignment = Alignment.Center) {
        UnstyledIcon(icon.duotone(), contentDescription = null, tint = Theme[colors][dev.hermeskotlin.designsystem.danger], modifier = Modifier.size(26.dp))
    }
}

/** A page's own key, the one lit thing on it, from margin to margin. */
@Composable
internal fun AdminPageKey(words: String, onClick: () -> Unit, enabled: Boolean = true, loading: Boolean = false, icon: ImageVector? = null, variant: ButtonVariant = ButtonVariant.Primary) =
    Button(words, onClick, Modifier.padding(horizontal = LunaHermesInset).fillMaxWidth(), variant = variant, size = ButtonSize.Large, enabled = enabled, loading = loading, leadingIcon = icon)

/** What ends or deletes something, in the danger's words at the end of its page. The sheet it opens asks before anything goes. */
@Composable
internal fun AdminDangerWords(words: String, onClick: () -> Unit, enabled: Boolean = true) =
    AdminRow(words, danger = true, enabled = enabled, onClick = onClick)

/** How full a thing is, as a hairline of light over a faint one: its [name], the [figure] at the other margin. [strained], it is nearly out of room. */
@Composable
internal fun AdminMeter(name: String, figure: String, share: Float?, modifier: Modifier = Modifier, strained: Boolean = false) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(name, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.weight(1f).alignByBaseline())
            Text(figure, style = Theme[typography][bodySmall].tabular(), color = Theme[colors][if (strained) eclipse else text], modifier = Modifier.alignByBaseline())
        }
        if (share != null) AdminShare(share, strained = strained)
    }
}

/** The line of an [AdminMeter] alone. */
@Composable
internal fun AdminShare(share: Float, modifier: Modifier = Modifier, strained: Boolean = false, ink: Color = Theme[colors][if (strained) eclipse else accent]) {
    Box(modifier.fillMaxWidth().height(2.dp).background(Theme[colors][stroke], CircleShape)) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(2.dp).background(ink, CircleShape))
    }
}

/** How something went or how far it has come, in a sentence under what caused it, with the small moon that says the same; a failure has its own sign. */
@Composable
internal fun AdminOutcome(words: String, running: Boolean, failed: Boolean, modifier: Modifier = Modifier) {
    val first = Theme[typography][bodySmall]
    // The mark stands in the middle of the first line, however many there are.
    val drop = with(LocalDensity.current) { ((first.lineHeight.toDp() - MARK) / 2).coerceAtLeast(0.dp) }
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.padding(top = drop)) {
            if (failed) UnstyledIcon(Glyphs.CircleAlert, contentDescription = null, tint = Theme[colors][danger], modifier = Modifier.size(MARK))
            else PhaseMark(if (running) 0.5f else 1f, size = MARK, tone = if (running) PhaseTone.Working else PhaseTone.Lit)
        }
        Box(Modifier.weight(1f)) {
            CopyableOnDesktop { Text(words, style = first, color = Theme[colors][if (failed) text else textSecondary]) }
        }
    }
}

/** What the gateway said to something asked of it, under the words of the row that asked ([start]). */
@Composable
internal fun AdminSaid(notice: AdminNotice, start: Dp = AdminIconWords) =
    AdminOutcome(noticeText(notice), running = false, failed = notice.error, modifier = Modifier.padding(start = start, end = LunaHermesInset, top = 2.dp, bottom = 8.dp))

private val MARK = 13.dp

/** Quiet [words] that open a part of the page in place and close it again: what a run printed, the checks that are fine. */
@Composable
internal fun AdminFold(words: String, modifier: Modifier = Modifier, start: Dp = LunaHermesInset, openAtFirst: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(openAtFirst) }
    val state = stringResource(if (open) Res.string.app_expanded else Res.string.app_collapsed)
    val ink = Theme[colors][textSecondary]
    val shape = RoundedCornerShape(Theme[radii][radiusSmall])
    val press = remember { MutableInteractionSource() }
    Column(modifier.fillMaxWidth()) {
        Row(
            // The words stand on the line of what they belong to; the key reaches past them.
            Modifier
                .padding(start = (start - FOLD_REACH).coerceAtLeast(0.dp))
                .heightIn(min = MinTouchTarget)
                .clip(shape)
                .background(pressFill(press))
                .handCursor()
                .clickable(press, rememberHoverIndication(ink, shape), role = Role.Button) { open = !open }
                .semantics { stateDescription = state }
                .padding(horizontal = FOLD_REACH),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(words, style = Theme[typography][label], color = ink, modifier = Modifier.weight(1f, fill = false))
            UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(14.dp).rotate(if (open) 180f else 0f))
        }
        if (open) content()
    }
}

private val FOLD_REACH = 12.dp

/** What a command printed, in a well with a pane's corners, from the pages' pane edge. */
@Composable
internal fun AdminWell(lines: List<String>, modifier: Modifier = Modifier) = AdminOutput(lines, modifier.clip(RoundedCornerShape(Theme[radii][radiusMedium])))

/** What a run printed, folded behind how much it is; open, it can be copied whole, as a phone can't select it. */
@Composable
internal fun AdminPrinted(lines: List<String>, start: Dp = LunaHermesInset, openAtFirst: Boolean = false) {
    if (lines.isEmpty()) return
    AdminFold(pluralStringResource(Res.plurals.moon_admin_printed, lines.size, lines.size), start = start, openAtFirst = openAtFirst) {
        AdminWell(lines)
        AdminCopyKey(lines.joinToString("\n"))
    }
}

/** Whether some words were just copied, and what copies them. */
private class Copying(val done: Boolean, val copy: () -> Unit)

/** Copies [words]; a [secret] goes past the clipboard's preview and the keyboard's suggestions. */
@Composable
private fun rememberCopying(words: String, secret: Boolean = false): Copying {
    var done by remember(words) { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return Copying(done) {
        done = true
        scope.launch { clipboard.setClipEntry(if (secret) sensitiveTextClipEntry(words) else plainTextClipEntry(words)) }
    }
}

/** Copies [words], and says so in its own place. */
@Composable
internal fun AdminCopyKey(words: String, modifier: Modifier = Modifier) {
    val copying = rememberCopying(words)
    Button(
        stringResource(if (copying.done) Res.string.app_copied else Res.string.app_copy),
        onClick = copying.copy,
        modifier = modifier,
        variant = ButtonVariant.Ghost,
        size = ButtonSize.Small,
        leadingIcon = if (copying.done) Glyphs.Check else Glyphs.Copy,
    )
}

/** The same as a glyph, for the end of a line. [label] is what it's called where "Copy" alone wouldn't say what. */
@Composable
internal fun AdminCopyGlyph(words: String, secret: Boolean = false, label: String? = null) {
    val copying = rememberCopying(words, secret)
    IconButton(
        if (copying.done) Glyphs.Check else Glyphs.Copy,
        contentDescription = if (copying.done) stringResource(Res.string.app_copied) else label ?: stringResource(Res.string.app_copy),
        onClick = copying.copy,
    )
}

/** One line to type or to find elsewhere (a command, a path, an address), in a well of its own with the key that copies it. */
@Composable
internal fun AdminCodeLine(words: String, modifier: Modifier = Modifier, copyLabel: String? = null) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Theme[radii][radiusMedium])).background(Theme[colors][well]).padding(start = LunaHermesInset, end = AdminRowEnd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
            CopyableOnDesktop { Text(words, style = Theme[typography][code], color = Theme[colors][text]) }
        }
        AdminCopyGlyph(words, label = copyLabel)
    }
}

/** Rows on their way, on the page itself as the entries will stand: a world's place, a name, a quieter line. */
@Composable
internal fun AdminRowsLoading(rows: Int = 5) {
    val loading = stringResource(Res.string.app_loading)
    Column(Modifier.fillMaxWidth().padding(horizontal = LunaHermesInset).clearAndSetSemantics { contentDescription = loading }) {
        repeat(rows) { i ->
            Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Skeleton(Modifier.size(AdminWorldSize), CircleShape)
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Skeleton(Modifier.fillMaxWidth(ROW_WIDTHS[i % ROW_WIDTHS.size]).height(12.dp), CircleShape)
                    Skeleton(Modifier.fillMaxWidth(ROW_WIDTHS[(i + 2) % ROW_WIDTHS.size] * 0.7f).height(9.dp), CircleShape)
                }
            }
        }
    }
}

private val ROW_WIDTHS = listOf(0.5f, 0.7f, 0.42f, 0.6f)

/**
 * A secret the app holds, such as one the gateway has just made: in code type behind dots until it is asked for, and
 * copied as a secret is, past the clipboard's preview and the keyboard's suggestions.
 */
@Composable
internal fun AdminSecret(name: String, secret: String, modifier: Modifier = Modifier) {
    var shown by remember(secret) { mutableStateOf(false) }
    LunaHermesFittedRow(
        modifier.fillMaxWidth().heightIn(min = 62.dp).padding(start = LunaHermesInset, end = AdminRowEnd, top = 8.dp, bottom = 8.dp),
        controls = {
            IconButton(
                if (shown) Glyphs.EyeOff else Glyphs.Eye,
                contentDescription = stringResource(if (shown) Res.string.moon_admin_hide else Res.string.moon_admin_show, name),
                onClick = { shown = !shown },
            )
            AdminCopyGlyph(secret, secret = true)
        },
    ) {
        Text(name, style = lunaRowWords, color = Theme[colors][text])
        CopyableOnDesktop { Text(if (shown) secret else SECRET_DOTS, style = Theme[typography][code], color = Theme[colors][textSecondary]) }
    }
}

/** Always as many, so the dots don't tell how long the secret is. */
private const val SECRET_DOTS = "••••••••••••••••"

/** Scrolls into view as it comes, and again when what it is about ([of]) changes: what caused it may stand far down the page. */
@Composable
internal fun Modifier.comesIntoSight(of: Any): Modifier {
    val sight = remember { BringIntoViewRequester() }
    LaunchedEffect(of) {
        // Once it is laid out.
        withFrameNanos {}
        runCatching { sight.bringIntoView() }
    }
    return bringIntoViewRequester(sight)
}

/** What the last change left, at the head of a page. */
@Composable
internal fun AdminNews(notice: AdminNotice?) {
    if (notice != null) AdminNoticeLine(notice, Modifier.comesIntoSight(notice))
}

/**
 * What goes on somewhere else and waits for the user there, such as a sign-in in the browser: the one thing on its page
 * that needs them now, so it has a pane of its own and comes into sight as it starts ([of]). A [code] to type over there is
 * large enough to read across. [keys] go on with it or give it up.
 */
@Composable
internal fun AdminWaiting(of: Any, title: String, words: String, code: String? = null, keys: @Composable ColumnScope.() -> Unit) {
    LunaHermesCard(Modifier.comesIntoSight(of), padding = LunaHermesInset, spacing = 10.dp) {
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Theme[typography][headingStyle], color = Theme[colors][text], modifier = Modifier.weight(1f))
            PhaseMark(0.5f, size = 14.dp, tone = PhaseTone.Working)
        }
        if (code != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f, fill = false)) {
                    CopyableOnDesktop { Text(code, style = Theme[typography][dev.hermeskotlin.designsystem.code].copy(fontSize = 25.sp, lineHeight = 32.sp), color = Theme[colors][text]) }
                }
                AdminCopyGlyph(code)
            }
        }
        Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = keys)
    }
}

/** What [state] asks before a change ([AdminAskSheet]). With [commandLast], what its message ends with after an empty line is the command that would run. */
@Composable
internal fun AdminConfirmSheet(state: AdminConfirmState, commandLast: Boolean = false) {
    val ask = state.asking
    AdminAskSheet(
        if (commandLast) ask?.let { it.copy(message = it.message.substringBeforeLast("\n\n")) } else ask,
        onDismiss = state::dismiss,
        command = if (commandLast) ask?.message?.substringAfterLast("\n\n", "") else null,
    ) { asked ->
        state.dismiss()
        asked.run()
    }
}

/**
 * A question before a change, in a sheet: the question in the serif, what will happen or be gone under it, with the
 * [command] that would run as it is, and at the foot the key that does it over the whole width. The change runs from that
 * key alone ([onConfirm]).
 */
@Composable
internal fun AdminAskSheet(ask: AdminAsk?, onDismiss: () -> Unit, command: String? = null, onConfirm: (AdminAsk) -> Unit) = AdminSheet(
    ask?.let { it to command }, onDismiss,
    keys = { (asked, _) ->
        AdminSheetKey(asked.confirm, onClick = { onConfirm(asked) }, variant = if (asked.destructive) ButtonVariant.Danger else ButtonVariant.Primary)
        AdminSheetKey(stringResource(Res.string.common_cancel), onClick = onDismiss, variant = ButtonVariant.Ghost)
    },
) { (asked, line) ->
    LunaSheetTitle(asked.title)
    if (asked.message.isNotBlank()) AdminSheetWords(asked.message)
    if (!line.isNullOrBlank()) AdminCodeLine(line, Modifier.padding(start = LunaSheetCardEdge, end = LunaSheetCardEdge, top = 14.dp))
}

/**
 * A sheet about one thing ([of]), there while there is one: what it says scrolls where a small screen is short of room,
 * and its [keys] stay at the foot, each over the whole width, what the sheet was opened for first.
 */
@Composable
internal fun <T : Any> AdminSheet(of: T?, onDismiss: () -> Unit, keys: (@Composable ColumnScope.(T) -> Unit)? = null, content: @Composable ColumnScope.(T) -> Unit) {
    // Kept while the sheet slides out, so its words don't go blank.
    var shown by remember { mutableStateOf(of) }
    if (of != null) shown = of
    val thing = shown ?: return
    LunaChatSheet(visible = of != null, onDismiss = onDismiss) {
        LunaHermesLook {
            Column(Modifier.weight(1f, fill = false).verticalScrollWithBar()) { content(thing) }
            if (keys != null) {
                Column(Modifier.fillMaxWidth().padding(start = LunaSheetEdge, end = LunaSheetEdge, top = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { keys(thing) }
            }
        }
    }
}

/** One key at a sheet's foot. The first is the sheet's own size; the ones after it are quieter. */
@Composable
internal fun AdminSheetKey(words: String, onClick: () -> Unit, variant: ButtonVariant = ButtonVariant.Primary, enabled: Boolean = true, loading: Boolean = false, icon: ImageVector? = null) =
    Button(
        words, onClick, Modifier.fillMaxWidth(), variant = variant, enabled = enabled, loading = loading, leadingIcon = icon,
        size = if (variant == ButtonVariant.Primary || variant == ButtonVariant.Danger) ButtonSize.Large else ButtonSize.Medium,
    )

/** What a sheet has to say under its title, in the text one reads in, on the sheet's margin. */
@Composable
internal fun AdminSheetWords(words: String) =
    Text(words, style = Theme[typography][body], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = LunaSheetEdge))

/** With figures of one width, for a column of them. */
internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum, lnum")

/** What somebody asked, set over its answer as a headline is. A longer one steps down, so that it reads as words and not as a poster. */
@Composable
internal fun askedStyle(words: String): TextStyle = Theme[typography][if (words.length <= 90) prompt else if (words.length <= 280) headingStyle else section]
