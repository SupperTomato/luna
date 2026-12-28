package dev.hermeskotlin.ui.chatnav4

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.BottomSheet
import dev.hermeskotlin.designsystem.components.Button
import dev.hermeskotlin.designsystem.components.ButtonSize
import dev.hermeskotlin.designsystem.components.ButtonVariant
import dev.hermeskotlin.designsystem.components.FadingColumn
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.SheetGutter
import dev.hermeskotlin.designsystem.components.SheetHeader
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textMuted
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.sessions.RowStatus
import dev.hermeskotlin.ui.sessions.SheetKeys
import dev.hermeskotlin.ui.sessions.ageOf
import dev.hermeskotlin.ui.sessions.agoPhrase
import dev.hermeskotlin.ui.sessions.rowStatusWords
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * Catch up (chatnav4, R4-2-11): the chats that wait on the user or have a reply not yet read, set like a letter. Each stands
 * under its name with the first two sentences it has to say and a key that opens it; one key at the foot marks them all as
 * read. A swipe does the same for one of them, right for read and left to keep it unread.
 */

/** What was done with a chat, so Undo can take it back. */
enum class CatchUpVerdict { Read, Kept }

/**
 * The chats to go through and what was done with them. [cards] are fixed when the deck is dealt, so a chat marked read
 * doesn't reshuffle what's left.
 */
data class CatchUpDeck(
    val cards: List<SessionSummary> = emptyList(),
    /** What was done, the latest last. */
    val done: List<Pair<SessionSummary, CatchUpVerdict>> = emptyList(),
) {
    /** The chats nothing was done with yet. */
    val open: List<SessionSummary> get() = cards.filter { verdict(it) == null }

    /** The first of them; null once all are through. */
    val top: SessionSummary? get() = open.firstOrNull()

    /** How many are left. */
    val left: Int get() = open.size

    /** What was done with [card]; null while nothing was. */
    fun verdict(card: SessionSummary): CatchUpVerdict? = done.find { it.first.id == card.id }?.second

    /** Deals with [card], the first one left unless it's given. What was done with it before counts no more. */
    fun decide(verdict: CatchUpVerdict, card: SessionSummary? = top): CatchUpDeck =
        card?.let { c -> copy(done = done.filterNot { it.first.id == c.id } + (c to verdict)) } ?: this

    /** Every chat that is left, read. */
    fun readAll(): CatchUpDeck = open.fold(this) { deck, card -> deck.decide(CatchUpVerdict.Read, card) }

    /** Takes back the last thing done, and says what it was. */
    fun undo(): Pair<CatchUpDeck, Pair<SessionSummary, CatchUpVerdict>?> =
        if (done.isEmpty()) this to null else copy(done = done.dropLast(1)) to done.last()

    companion object {
        /** The chats to catch up on: waiting on the user first, then unread replies, newest first within each. */
        fun deal(rows: List<SessionSummary>, statuses: Map<String, RowStatus>): CatchUpDeck = CatchUpDeck(
            rows.filter { !it.archived && statuses[it.id]?.needsAttention == true }
                .distinctBy { it.id }
                .sortedWith(
                    compareBy<SessionSummary> { if (statuses[it.id]?.waiting != null) 0 else 1 }
                        .thenByDescending { it.activityAt ?: Double.NEGATIVE_INFINITY },
                ),
        )
    }
}

/**
 * The first [most] sentences of [text], on one line. A stop inside a number, a version or an address ends none, nor does the
 * one after a list's number.
 */
internal fun firstSentences(text: String, most: Int = 2): String {
    val line = text.replace(BLANKS, " ").trim()
    var found = 0
    for (i in line.indices) {
        val ends = when (line[i]) {
            in WIDE_STOPS -> true
            in STOPS -> {
                val word = line.substring(line.lastIndexOf(' ', i) + 1, i)
                (i == line.lastIndex || line[i + 1] == ' ') && !(word.length in 1..2 && word.all(Char::isDigit))
            }
            else -> false
        }
        if (ends && ++found == most) return line.substring(0, i + 1)
    }
    return line
}

private val BLANKS = Regex("\\s+")
private const val STOPS = ".!?\u2026"

/** The stops of Chinese and Japanese, which no space follows. */
private const val WIDE_STOPS = "\u3002\uFF01\uFF1F"

/** The letter, over the chat list. It is written afresh each time it opens, and nothing is marked until the user says so. */
@Composable
internal fun CatchUpSheet(
    visible: Boolean,
    rows: List<SessionSummary>,
    statuses: Map<String, RowStatus>,
    onOpen: (SessionSummary) -> Unit,
    onSetUnread: (SessionSummary, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var deck by remember { mutableStateOf(CatchUpDeck()) }
    // How many of the last things done were one step, which Undo takes back together: all that "All read" marked.
    var step by remember { mutableIntStateOf(1) }
    LaunchedEffect(visible) { if (visible) deck = CatchUpDeck.deal(rows, statuses) }
    BottomSheet(visible = visible, onDismiss = onDismiss) {
        CatchUpDeckView(
            deck = deck,
            statuses = statuses,
            onDecide = { card, verdict ->
                val before = deck.verdict(card)
                deck = deck.decide(verdict, card)
                step = 1
                when {
                    verdict == CatchUpVerdict.Read -> onSetUnread(card, false)
                    // One that wasn't marked read still is unread: there's nothing to write.
                    before == CatchUpVerdict.Read -> onSetUnread(card, true)
                }
            },
            onAllRead = {
                val read = deck.open
                deck = deck.readAll()
                step = read.size
                read.forEach { onSetUnread(it, false) }
            },
            onUndo = {
                repeat(step) {
                    val (back, last) = deck.undo()
                    deck = back
                    // A chat marked read is unread again; one kept was never changed.
                    if (last != null && last.second == CatchUpVerdict.Read) onSetUnread(last.first, true)
                }
                step = 1
            },
            onOpen = { onDismiss(); onOpen(it) },
            onDone = onDismiss,
        )
    }
}

/** The letter as drawn, from plain data (snapshots draw this). */
@Composable
internal fun ColumnScope.CatchUpDeckView(
    deck: CatchUpDeck,
    statuses: Map<String, RowStatus>,
    onDecide: (SessionSummary, CatchUpVerdict) -> Unit,
    onAllRead: () -> Unit,
    onUndo: () -> Unit,
    onOpen: (SessionSummary) -> Unit,
    onDone: () -> Unit,
) {
    val left = deck.left
    SheetHeader(
        stringResource(Res.string.port4_chatnav4_catchup_title),
        subtitle = when {
            deck.cards.isEmpty() -> stringResource(Res.string.port4_chatnav4_catchup_none)
            left == 0 -> stringResource(Res.string.port4_chatnav4_catchup_all_done)
            else -> pluralStringResource(Res.plurals.moon_lists_catchup_intro, left, left)
        },
    )
    if (deck.cards.isNotEmpty()) {
        FadingColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(30.dp),
        ) {
            items(deck.cards, key = { it.id }) { card ->
                CatchUpPassage(card, statuses[card.id], deck.verdict(card), onDecide = { onDecide(card, it) }, onOpen = { onOpen(card) })
            }
            item(key = "catch-up-swipe") {
                Text(
                    stringResource(Res.string.port4_chatnav4_catchup_swipe),
                    style = Theme[typography][bodySmall],
                    color = Theme[colors][textTertiary],
                    modifier = Modifier.padding(horizontal = SheetGutter),
                )
            }
        }
    }
    SheetKeys(quiet = {
        if (deck.done.isNotEmpty()) {
            Button(stringResource(Res.string.port4_chatnav4_catchup_undo), onClick = onUndo, variant = ButtonVariant.Ghost, size = ButtonSize.Large)
        }
    }) {
        if (left > 0) Button(stringResource(Res.string.moon_lists_catchup_all_read), onClick = onAllRead, size = ButtonSize.Large)
        else Button(stringResource(Res.string.port4_chatnav4_filter_done), onClick = onDone, size = ButtonSize.Large)
    }
}

/**
 * One chat of the letter: its name, why it is here and since when, and what it has to say. Dragged to the right it is read,
 * to the left it stays unread; it settles back in its place, quieter once it's read.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatchUpPassage(session: SessionSummary, status: RowStatus?, verdict: CatchUpVerdict?, onDecide: (CatchUpVerdict) -> Unit, onOpen: () -> Unit) {
    val scope = rememberCoroutineScope()
    val drag = remember(session.id) { Animatable(0f) }
    val moves = lunaMotionAllowed()
    val decide by rememberUpdatedState(onDecide)
    val openLabel = stringResource(Res.string.port4_chatnav4_catchup_open)
    val readLabel = stringResource(Res.string.port4_chatnav4_catchup_read)
    val keepLabel = stringResource(Res.string.port4_chatnav4_catchup_keep)
    val read = verdict == CatchUpVerdict.Read
    val waits = !read && status?.waiting != null
    val standing = when (verdict) {
        CatchUpVerdict.Read -> stringResource(Res.string.moon_lists_catchup_was_read)
        CatchUpVerdict.Kept -> stringResource(Res.string.moon_lists_catchup_was_kept)
        null -> rowStatusWords(status, draft = false).firstOrNull()?.let { stringResource(it) }
    }
    val since = ageOf(session.activityAt)?.let { agoPhrase(it) }
    val said = remember(session.snippet, session.preview) { firstSentences(session.snippet ?: session.preview.orEmpty()) }
    val name = Theme[typography][headingStyle]
    Column(
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(drag.value.roundToInt(), 0) }
            .pointerInput(session.id, moves) {
                val enough = 96.dp.toPx()
                suspend fun settle() = if (moves) drag.animateTo(0f) else drag.snapTo(0f)
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val x = drag.value
                        if (abs(x) > enough) decide(if (x > 0) CatchUpVerdict.Read else CatchUpVerdict.Kept)
                        scope.launch { settle() }
                    },
                    onDragCancel = { scope.launch { settle() } },
                ) { change, amount ->
                    change.consume()
                    scope.launch { drag.snapTo(drag.value + amount) }
                }
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(readLabel) { decide(CatchUpVerdict.Read); true },
                    CustomAccessibilityAction(keepLabel) { decide(CatchUpVerdict.Kept); true },
                )
            }
            .padding(horizontal = SheetGutter),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                session.displayTitle,
                style = name,
                color = Theme[colors][if (read) textTertiary else textColor],
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Box(Modifier.height(with(LocalDensity.current) { name.lineHeight.toDp() }), contentAlignment = Alignment.Center) {
                PhaseMark(if (read) 0f else 1f, tone = if (read) PhaseTone.Quiet else if (waits) PhaseTone.NeedsYou else PhaseTone.Lit)
            }
        }
        if (standing != null || since != null) {
            Text(
                listOfNotNull(standing, since).joinToString(", "),
                style = Theme[typography][bodySmall],
                color = if (waits) PhaseTone.NeedsYou.color() else Theme[colors][textTertiary],
            )
        }
        if (said.isNotEmpty()) {
            Text(said, style = Theme[typography][body], color = Theme[colors][if (read) textMuted else textSecondary], maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(
                openLabel, onClick = onOpen, variant = ButtonVariant.Secondary, size = ButtonSize.Small,
                accessibleLabel = stringResource(Res.string.sessions_with_detail, openLabel, session.displayTitle),
            )
            val other = if (read) keepLabel else readLabel
            Button(
                other, onClick = { onDecide(if (read) CatchUpVerdict.Kept else CatchUpVerdict.Read) }, variant = ButtonVariant.Ghost, size = ButtonSize.Small,
                accessibleLabel = stringResource(Res.string.sessions_with_detail, other, session.displayTitle),
            )
        }
    }
}
