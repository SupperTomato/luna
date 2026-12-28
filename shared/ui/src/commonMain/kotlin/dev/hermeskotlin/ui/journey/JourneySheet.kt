package dev.hermeskotlin.ui.journey

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.journey.JourneyNode
import dev.hermeskotlin.core.journey.JourneyNodeDetail
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.Dialog
import dev.hermeskotlin.designsystem.components.IconButton
import dev.hermeskotlin.designsystem.components.LocalLunaSky
import dev.hermeskotlin.designsystem.components.MarkdownText
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.ScrollbarBox
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.Skeleton
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.components.rememberShownMoon
import dev.hermeskotlin.designsystem.components.verticalScrollWithBar
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.ChevronLeft
import dev.hermeskotlin.designsystem.icons.CloudOff
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.RefreshCw
import dev.hermeskotlin.designsystem.radii
import dev.hermeskotlin.designsystem.radiusMedium
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title as titleStyle
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.chat.LunaSheetCardEdge
import dev.hermeskotlin.ui.chat.LunaSheetEmpty
import dev.hermeskotlin.ui.chat.LunaSheetLabel
import dev.hermeskotlin.ui.chat.LunaSheetRowEdge
import dev.hermeskotlin.ui.chat.LunaSheetSkeleton
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.PageTitle
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.home.words
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.memorybots.JourneyMemoryMarks
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.sessions.lineInView
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaMirrored
import dev.hermeskotlin.ui.settings.lunaRowWords
import dev.hermeskotlin.ui.shell.roomyWindow
import kotlin.math.roundToInt
import kotlin.time.Clock
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/**
 * `/journey`: the skills the agent wrote and the memories it keeps, as a ledger of the days it came by them, newest first.
 * A line opens the text it stands for.
 */
@Composable
fun JourneySheet(visible: Boolean, controller: JourneyController, onLoad: () -> Unit, onDismiss: () -> Unit) {
    var ready by remember(controller, visible) { mutableStateOf(false) }
    LaunchedEffect(controller, visible) {
        if (visible) {
            onLoad()
            ready = true
        }
    }
    if (visible) DisposableEffect(controller) { onDispose { controller.close() } }
    val state by controller.state.collectAsStateWithLifecycle()
    JourneySheetView(visible && ready, state, controller::detail, onDismiss, edits = controller, onRetry = onLoad)
}

/**
 * The sheet, apart from its controller, so previews can draw it from sample data. The Moon stands over its horizon as it stood
 * on the night the reader is at: scrolling back through the ledger takes it back through its phases, and an entry has the Moon
 * of its own night. It goes down for the time a text is being rewritten, which needs the room.
 */
@Composable
internal fun JourneySheetView(
    visible: Boolean,
    state: JourneyState,
    detail: suspend (JourneyNode) -> JourneyNodeDetail?,
    onDismiss: () -> Unit,
    /** Given, a memory or skill can be rewritten or deleted from its page. */
    edits: JourneyEdits? = null,
    /** Given, a list that couldn't be read can be asked for again. */
    onRetry: (() -> Unit)? = null,
) {
    val owner = edits?.versionScope
    var open by remember(owner) { mutableStateOf<JourneyNodeEditing?>(null) }
    var hidden by remember(owner, visible) { mutableStateOf(false) }
    // What the last change said (the gateway's words, or Done), over the list it went back to.
    var changed by remember(owner) { mutableStateOf<String?>(null) }
    LaunchedEffect(visible) {
        if (!visible) {
            open = null
            changed = null
        }
    }
    // The list is let go as soon as the sheet is told to close; while it fades it still shows what it had.
    val last = remember { arrayOf(state) }
    if (visible) last[0] = state
    val shown = last[0]
    // A phone reports dismissal *after* the sheet has slid away. Keep the editor outside it while asking,
    // so Keep editing can reopen it without reloading the document or losing any text.
    val editor = open
    val back: () -> Unit = { editor?.leave { open = null } }
    val discard = editor?.discard
    if (editor != null && discard != null) {
        val keep = { editor.discard = null; hidden = false }
        Dialog(
            visible = true,
            onDismissRequest = keep,
            title = stringResource(Res.string.af2_edit_discard_title),
            message = stringResource(Res.string.af2_edit_discard_detail, editor.node.title.take(48)),
            actions = {
                Button(stringResource(Res.string.af2_edit_keep_editing), onClick = keep, variant = ButtonVariant.Ghost, size = ButtonSize.Small)
                Button(stringResource(Res.string.af2_edit_discard), onClick = {
                    if (editor.discard != null) {
                        editor.discard = null
                        discard()
                    }
                }, variant = ButtonVariant.Danger, size = ButtonSize.Small)
            },
        )
    }
    val graph = shown.graph
    val lines = remember(graph) { journeyLines(graph?.nodes.orEmpty()) }
    // Kept out here, so that coming back from an entry finds the ledger where it was.
    val list = remember(graph) { LazyListState() }
    val reached = remember(lines, list) {
        derivedStateOf {
            val view = list.layoutInfo.visibleItemsInfo
            if (view.isEmpty()) nightInView(lines, 0, 0) else nightInView(lines, view.first().index, view.last().index)
        }
    }
    val real = LocalLunaSky.current.realMoon
    // Asked for where it is drawn, so that scrolling takes along the Moon and its line and nothing else.
    val night: () -> Long? = { if (!real) null else if (editor != null) editor.node.timestamp else reached.value }
    val desktop = LocalDesktopLayout.current
    val sky = !desktop && roomyWindow(640.dp)
    val risen by animateDpAsState(if (editor?.editing == true) 0.dp else SKY_MOON_RISEN, if (lunaMotionAllowed()) tween(360) else snap())
    BottomSheet(
        visible = visible && !hidden,
        onDismiss = {
            if (editor?.dirty == true) {
                hidden = true
                editor.leave(onDismiss)
            } else onDismiss()
        },
        onEscape = if (editor != null) back else null,
        rising = if (sky) ({ NightMoon(SKY_MOON, night()) }) else null,
        risingHeight = risen,
    ) {
        if (editor != null) {
            val done = stringResource(Res.string.af2_journey_changed)
            EntryPage(editor, detail, edits, onBack = back) { words ->
                changed = words ?: done
                open = null
            }
            return@BottomSheet
        }
        JourneyHead(
            when {
                graph == null -> null
                graph.nodes.isEmpty() -> stringResource(Res.string.journey_empty)
                else -> stringResource(
                    Res.string.journey_detail,
                    pluralStringResource(Res.plurals.journey_skills, graph.skills, graph.skills),
                    pluralStringResource(Res.plurals.journey_memories, graph.memories, graph.memories),
                )
            },
            night.takeIf { sky || desktop },
        )
        changed?.let { JourneyNote(it) }
        when {
            graph != null -> {
                // What has no date comes last, so the first line knows whether any of them has one.
                val dated = lines.firstOrNull()?.at != null
                ScrollbarBox(list) {
                    LazyColumn(Modifier.fillMaxWidth(), list) {
                        items(lines) { line ->
                            Column(Modifier.fillMaxWidth()) {
                                if (dated && line.inMonth > 0) LunaSheetLabel(monthName(line.at), count = line.inMonth)
                                JourneyRow(line, dated) { if (visible) open = JourneyNodeEditing(line.node) }
                            }
                        }
                    }
                }
            }
            shown.loading -> LunaSheetSkeleton()
            else -> {
                val failed = stringResource(Res.string.journey_error)
                LunaSheetEmpty(
                    Glyphs.CloudOff, failed, shown.error?.takeIf { it != failed }, error = true,
                    action = if (onRetry == null) null else ({
                        Button(stringResource(Res.string.sessions_try_again), onClick = onRetry, variant = ButtonVariant.Secondary, leadingIcon = Glyphs.RefreshCw)
                    }),
                )
            }
        }
    }
}

/** The Moon over the sheet: how large it is, and how much of its frame ([NightMoon]) stands clear of the horizon. */
private val SKY_MOON = 168.dp
private val SKY_MOON_RISEN = 142.dp

/**
 * A line of the journey's ledger: what was learned, and when ([at], null where the gateway doesn't know). [startsDay] says
 * that its day begins with it; [inMonth], over 0 where its month begins, is how many lines that month has.
 */
internal class JourneyLine(val node: JourneyNode, val at: LocalMoment?, val startsDay: Boolean, val inMonth: Int)

/** [nodes] as the ledger tells them: the newest first, by the device's own calendar, and what has no date last. */
internal fun journeyLines(nodes: List<JourneyNode>, moment: (epochSeconds: Long) -> LocalMoment = { localMoment(it * 1000) }): List<JourneyLine> {
    val told = nodes.sortedByDescending { it.timestamp ?: Long.MIN_VALUE }.map { it to it.timestamp?.let(moment) }
    val months = told.groupingBy { (_, at) -> monthOf(at) }.eachCount()
    return told.mapIndexed { i, (node, at) ->
        val before = told.getOrNull(i - 1)?.second
        val startsMonth = i == 0 || monthOf(before) != monthOf(at)
        JourneyLine(node, at, startsDay = at != null && before?.epochDay != at.epochDay, inMonth = if (startsMonth) months.getValue(monthOf(at)) else 0)
    }
}

/** A month, counted on through the years; null without a date. */
private fun monthOf(at: LocalMoment?): Int? = at?.let { it.year * 12 + it.month }

/**
 * The night a reader is at with the lines [first] to [last] in view, in epoch seconds; null where none has a date. What has no
 * date, at the ledger's end, leaves the reader at the last night there is.
 */
internal fun nightInView(lines: List<JourneyLine>, first: Int, last: Int): Long? =
    (lineInView(first, last, lines.size).coerceAtMost(lines.lastIndex) downTo 0).firstNotNullOfOrNull { lines[it].node.timestamp }

/** The Moon on the night of [epochSeconds], to the sixteenth of a month it is drawn in: two nights that look the same are the same. */
internal fun moonOf(epochSeconds: Long): MoonPhase {
    val step = MoonPhase.SYNODIC_DAYS / 16
    return MoonPhase.ofAge((MoonPhase.at(epochSeconds * 1000).ageDays / step).roundToInt() * step)
}

/** The Moon of [night], tonight's without one, turning softly from one night into the next. */
@Composable
private fun NightMoon(size: Dp, night: Long?, modifier: Modifier = Modifier) {
    val tonight = rememberShownMoon()
    val phase = remember(night, tonight) { if (night == null) tonight else moonOf(night) }
    // By day a moon rests on a shade that goes a little past its edge, so it fades in a frame larger than itself.
    Crossfade(phase, modifier.size(size * 1.25f), animationSpec = if (lunaMotionAllowed()) tween(420) else snap()) { shown ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { RealMoon(size, phase = shown) }
    }
}

/**
 * The journey's name, what there is of it ([words]), and which [night] the Moon is of. A desktop's sheet has no sky, so there
 * the Moon stands at the end of these words.
 */
@Composable
private fun JourneyHead(words: String?, night: (() -> Long?)?) {
    val desktop = LocalDesktopLayout.current
    val at = night?.invoke()
    Row(
        Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = if (desktop) 0.dp else 4.dp, bottom = if (desktop) 8.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                stringResource(Res.string.journey_title),
                style = Theme[typography][if (desktop) headingStyle else titleStyle],
                color = Theme[colors][textColor],
                modifier = Modifier.semantics { heading() },
            )
            if (words != null) Text(words, style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
            if (at != null) {
                val said = stringResource(Res.string.moon_pages_journey_moon, dayWords(remember(at) { localMoment(at * 1000) }))
                val phase = stringResource(remember(at) { MoonPhase.at(at * 1000) }.name.words())
                Text(said, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.semantics { contentDescription = "$said, $phase" })
            }
        }
        if (desktop && at != null) NightMoon(76.dp, at)
    }
}

/**
 * What was learned: its name and what it is, with the number of its day in the margin where that day begins. [dated] keeps
 * that margin; without any dates the words start on the sheet's own.
 */
@Composable
private fun JourneyRow(line: JourneyLine, dated: Boolean, onClick: () -> Unit) {
    val node = line.node
    val ink = Theme[colors][textColor]
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = LunaSheetCardEdge)
            .clip(shape)
            .handCursor()
            .clickable(interactionSource = null, indication = rememberHoverIndication(ink, shape), role = Role.Button, onClick = onClick)
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = LunaSheetRowEdge, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
    ) {
        if (dated) {
            val at = line.at
            val day = if (at != null) dayWords(at) else null
            Text(
                if (at != null && line.startsDay) "${at.day}" else "",
                // Two figures of it are as wide as the margin, however large the text is.
                style = Theme[typography][section].copy(fontFeatureSettings = "tnum, lnum").atMost(24.dp),
                color = Theme[colors][textTertiary],
                singleLine = true,
                // Every line says its day aloud, though only a day's first one shows it.
                modifier = Modifier.width(LunaMarkColumn).alignByBaseline().semantics { if (day != null) contentDescription = day },
            )
        }
        Column(Modifier.weight(1f).alignByBaseline(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                node.title,
                style = lunaRowWords,
                color = if (node.state == "archived") Theme[colors][textSecondary] else ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(node.facts(), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary])
        }
    }
}

/** An entry as a page of its own: a memory is its words, set to be read; a skill has its name over its document. */
@Composable
private fun ColumnScope.EntryPage(
    editing: JourneyNodeEditing,
    read: suspend (JourneyNode) -> JourneyNodeDetail?,
    edits: JourneyEdits?,
    onBack: () -> Unit,
    onChanged: (String?) -> Unit,
) {
    val node = editing.node
    LaunchedEffect(editing) {
        if (editing.detail == null) editing.detail = runCatching { read(node) }
    }
    val detail = editing.detail
    val content = detail?.getOrNull()?.content?.takeIf { it.isNotBlank() }
    // The row that opened this page is gone, so on the desktop Back takes the focus: Escape then
    // still reaches the sheet and goes back to the list instead of closing it.
    val back = remember { FocusRequester() }
    LaunchedEffect(node.id) { if (isDesktop) runCatching { back.requestFocus() } }
    val desktop = LocalDesktopLayout.current
    Row(
        // The arrow's tip and the last key's glyph meet the margin, not the room round them.
        Modifier.fillMaxWidth().padding(start = if (desktop) 10.dp else 5.dp, end = if (desktop) 16.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(Glyphs.ChevronLeft, contentDescription = stringResource(Res.string.journey_back), onClick = onBack, modifier = Modifier.focusRequester(back).lunaMirrored())
        Spacer(Modifier.weight(1f))
        if (edits != null) JourneyNodeActions(node, editing, content, edits)
    }
    Column(Modifier.fillMaxWidth().padding(start = SheetGutter, end = SheetGutter, top = 2.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PageTitle(if (node.isMemory) stringResource(Res.string.journey_memory) else node.title, Theme[typography][if (desktop) headingStyle else titleStyle], maxLines = 3)
        val learned = remember(node) { node.timestamp?.let { localMoment(it * 1000) } }
        // A memory's page is already headed by what it is.
        Text(node.facts(kind = !node.isMemory, learned = learned), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary])
    }
    if (edits != null) {
        // A memory's pin and where it came from, with the memory guard plugin (memorybots/JourneyHooks.kt).
        if (node.isMemory && content != null && !editing.editing) JourneyMemoryMarks(node, content, edits)
        JourneyNodeEditor(node, editing, edits, onChanged)
    }
    if (editing.editing) return
    if (detail != null && content == null) JourneyNote(stringResource(Res.string.journey_unreadable), trouble = true)
    // Until all of a memory is here, or when it can't be had, there are the words the list knows it by.
    val said = content ?: node.title.takeIf { node.isMemory }
    if (said != null) {
        Box(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScrollWithBar().padding(horizontal = SheetGutter, vertical = 8.dp)) {
            SelectionContainer { MarkdownText(said, textStyle = if (node.isMemory) memoryStyle(said) else null) }
        }
    } else if (detail == null) {
        TextOnItsWay()
    }
}

/** The lines of a document that is being read. */
@Composable
private fun TextOnItsWay() {
    val loading = stringResource(Res.string.app_loading)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = SheetGutter, vertical = 14.dp).semantics(mergeDescendants = true) { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        for (width in listOf(0.92f, 1f, 0.86f, 0.54f)) Skeleton(Modifier.fillMaxWidth(width).height(12.dp), CircleShape)
    }
}

/** The serif a memory is read and rewritten in: a sentence or two larger than a long note. */
@Composable
internal fun memoryStyle(words: String): TextStyle = Theme[typography][if (words.length <= SHORT_MEMORY) headingStyle else section]

private const val SHORT_MEMORY = 240

/** A quiet line on the sheet's margin; with [trouble], in the colour of what went wrong. */
@Composable
internal fun JourneyNote(words: String, trouble: Boolean = false) {
    Text(
        words,
        style = Theme[typography][bodySmall],
        color = Theme[colors][if (trouble) danger else textSecondary],
        modifier = Modifier.padding(horizontal = SheetGutter, vertical = 6.dp),
    )
}

/** What there is to know of it besides its name: which [kind] it is, where it is kept, how much it is used, and the day it was [learned]. */
@Composable
private fun JourneyNode.facts(kind: Boolean = true, learned: LocalMoment? = null): String = listOfNotNull(
    if (kind) stringResource(if (isMemory) Res.string.journey_memory else Res.string.journey_skill) else null,
    if (isMemory) memoryFile else category?.takeIf { it.isNotBlank() && it != "uncategorized" },
    if (!isMemory && useCount > 0) pluralStringResource(Res.plurals.journey_used, useCount, useCount) else null,
    if (!isMemory && state == "archived") stringResource(Res.string.journey_archived) else null,
    if (pinned) stringResource(Res.string.moon_pages_journey_pinned) else null,
    learned?.let { dayWords(it) },
).joinToString(", ")

/** A day by its date, and by its year too where that isn't this one: "Dec 26", "Sep 3, 2024". */
@Composable
private fun dayWords(at: LocalMoment): String {
    val words = TimeWords.current
    val thisYear = remember { localMoment(Clock.System.now().toEpochMilliseconds()).year }
    val date = fill(words.monthDay, words.monthsShort[at.month - 1], at.day)
    return if (at.year == thisYear) date else fill(words.withYear, date, at.year)
}

/** "October 2026", in the app's language; without a date, the name of those that have none. */
@Composable
private fun monthName(at: LocalMoment?): String {
    if (at == null) return stringResource(Res.string.journey_undated)
    val name = stringArrayResource(Res.array.journey_months).getOrNull(at.month - 1) ?: at.month.toString()
    return stringResource(Res.string.journey_month_year, name, at.year.toString())
}
