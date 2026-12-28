package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomMember
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.Chip
import dev.hermeskotlin.designsystem.components.FindMarks
import dev.hermeskotlin.designsystem.components.LocalFindMarks
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.components.withFindMarks
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.Shortcut
import dev.hermeskotlin.ui.ShortcutHandler
import dev.hermeskotlin.ui.chat.FindBar
import dev.hermeskotlin.ui.chat.READING_WIDTH
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.stepChat
import org.jetbrains.compose.resources.stringResource

/**
 * Find in a group room (hermex's BotRoomView find, MIT): words looked for in the room's messages, optionally only one
 * speaker's ([speaker] a [roomFindSpeakerKey]), the match shown ([foundSeq]) brought on screen and marked.
 */
@Stable
internal class RoomFind5State {
    var open by mutableStateOf(false)
    val query = TextFieldState()
    var speaker by mutableStateOf<String?>(null)
    var foundSeq by mutableStateOf<Int?>(null)

    /** Older history is read to find a match before [olderThan] (a step past the oldest loaded one). */
    var seekOlderThan by mutableStateOf<Int?>(null)
    val focus = FocusRequester()

    fun close() {
        open = false
        foundSeq = null
        seekOlderThan = null
    }
}

/** The key the user's own lines are filed under among the speakers. */
internal const val ROOM_FIND_YOU = "you"

/** Who said [line], as the speaker chips file it: the user, or the speaking bot's profile (else its name). */
internal fun roomFindSpeakerKey(line: RoomLine.Message): String =
    if (line.fromUser) ROOM_FIND_YOU else "bot:" + (line.profile ?: line.speaker.orEmpty())

/** A member's key, matching its lines' [roomFindSpeakerKey]. */
internal fun roomFindSpeakerKey(member: RoomMember): String = "bot:" + (member.profile ?: member.label)

/** One speaker chip: [key] and what it's called; [label] null for the user (\"You\"). */
internal data class RoomFindSpeaker(val key: String, val label: String?)

/** The room's speakers for the chips: the user, each member, then anyone else who spoke in the lines read. */
internal fun roomFindSpeakers(lines: List<RoomLine>, members: List<RoomMember>): List<RoomFindSpeaker> {
    val out = linkedMapOf(ROOM_FIND_YOU to RoomFindSpeaker(ROOM_FIND_YOU, null))
    members.forEach { member -> out.getOrPut(roomFindSpeakerKey(member)) { RoomFindSpeaker(roomFindSpeakerKey(member), member.label) } }
    lines.filterIsInstance<RoomLine.Message>().filterNot { it.fromUser }.forEach { line ->
        val key = roomFindSpeakerKey(line)
        out.getOrPut(key) { RoomFindSpeaker(key, line.speaker ?: line.profile ?: "?") }
    }
    return out.values.toList()
}

/** Whether [line] holds [needle], ignoring case; only messages, not the gateway's own lines. */
private fun RoomLine.holds(needle: String): Boolean =
    this is RoomLine.Message && (text.contains(needle, ignoreCase = true) || attachments.any { it.name.contains(needle, ignoreCase = true) })

/** The seqs of the lines holding [query] (trimmed, ignoring case) said by [speaker] (null: anyone), oldest first. */
internal fun roomFindMatches(lines: List<RoomLine>, query: String, speaker: String?): List<Int> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyList()
    return lines.filter { line ->
        line.holds(needle) && (speaker == null || roomFindSpeakerKey(line as RoomLine.Message) == speaker)
    }.map { it.seq }
}

/** How many lines hold [query], by speaker key. */
internal fun roomFindCounts(lines: List<RoomLine>, query: String): Map<String, Int> {
    val needle = query.trim()
    if (needle.isEmpty()) return emptyMap()
    return lines.filter { it.holds(needle) }.groupingBy { roomFindSpeakerKey(it as RoomLine.Message) }.eachCount()
}

/** Whether Find reads older history for [query]: not for one character, which would match nearly everything. */
internal fun roomFindLoadsOlder(query: String): Boolean = query.trim().length >= 2

/** How many older pages Find reads at most for one search, so a word that isn't there stops somewhere. */
internal const val ROOM_FIND_MAX_PAGES = 40

/**
 * The match to show after [matches] changed: the one shown while it still matches; else, when looking further back
 * ([seekOlderThan]), the newest match before it; else the newest. Null when there are none.
 */
internal fun roomFindResolve(matches: List<Int>, current: Int?, seekOlderThan: Int?): Int? = when {
    seekOlderThan != null -> matches.lastOrNull { it < seekOlderThan } ?: current?.takeIf { it in matches } ?: matches.lastOrNull()
    current != null && current in matches -> current
    else -> matches.lastOrNull()
}

/**
 * The room's Find: Ctrl+F (⌘F) on a desktop, Back on a phone closes it. The bar with "3 of 12" and the way between
 * matches, a chip per speaker with its matches, older history read until there is one (at most [ROOM_FIND_MAX_PAGES]).
 */
@Composable
internal fun RoomFind5Panel(
    find: RoomFind5State,
    lines: List<RoomLine>,
    members: List<RoomMember>,
    canLoadEarlier: Boolean,
    loadingEarlier: Boolean,
    busy: Boolean,
    keysEnabled: Boolean,
    onLoadEarlier: () -> Unit,
) {
    ShortcutHandler(enabled = isDesktop && keysEnabled) { shortcut ->
        if (shortcut != Shortcut.FindInChat) return@ShortcutHandler false
        if (find.open) {
            runCatching { find.focus.requestFocus() }
            find.query.edit { selection = TextRange(0, length) }
        } else {
            find.open = true
        }
        true
    }
    PlatformBackHandler(enabled = !isDesktop && find.open, onBack = find::close)
    if (!find.open) return
    val words = find.query.text.toString()
    val matches = remember(lines, words, find.speaker) { roomFindMatches(lines, words, find.speaker) }
    val counts = remember(lines, words) { roomFindCounts(lines, words) }
    var pagesRead by remember(words, find.speaker) { mutableIntStateOf(0) }
    LaunchedEffect(matches, find.seekOlderThan) {
        val next = roomFindResolve(matches, find.foundSeq, find.seekOlderThan)
        if (find.seekOlderThan != null && next != null && next < find.seekOlderThan!!) find.seekOlderThan = null
        find.foundSeq = next
    }
    // Nothing found in what's read (or a step past the oldest): read further back, a page at a time.
    val wantsOlder = roomFindLoadsOlder(words) && (matches.isEmpty() || find.seekOlderThan != null)
    LaunchedEffect(wantsOlder, canLoadEarlier, loadingEarlier, busy, pagesRead) {
        if (!wantsOlder || loadingEarlier || busy) return@LaunchedEffect
        if (!canLoadEarlier || pagesRead >= ROOM_FIND_MAX_PAGES) {
            find.seekOlderThan = null
            return@LaunchedEffect
        }
        pagesRead++
        onLoadEarlier()
    }
    val index = matches.indexOf(find.foundSeq)
    Column(Modifier.widthIn(max = READING_WIDTH).fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FindBar(
            query = find.query,
            current = index.coerceAtLeast(0),
            total = matches.size,
            focus = find.focus,
            onStep = { older ->
                if (matches.isEmpty()) return@FindBar
                if (older && index == 0 && canLoadEarlier) {
                    // Past the oldest match read so far: read further back for one before it.
                    find.seekOlderThan = matches.first()
                } else {
                    find.foundSeq = matches[stepChat(index.coerceAtLeast(0), matches.size, forward = !older)]
                }
            },
            onClose = find::close,
            modifier = Modifier.padding(horizontal = PageCardSide),
        )
        val speakers = remember(lines, members) { roomFindSpeakers(lines, members) }
        // Runs out under both edges of the page, so names cut by one are seen to go on.
        Row(
            Modifier.fillMaxWidth().sidewaysScroll().padding(horizontal = PageCardSide),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val counting = words.isNotBlank()
            Chip(stringResource(Res.string.projects5_room_find_everyone), selected = find.speaker == null, onClick = { find.speaker = null },
                count = counts.values.sum().takeIf { counting })
            speakers.forEach { speaker ->
                Chip(
                    speaker.label ?: stringResource(Res.string.projects5_room_find_you),
                    selected = find.speaker == speaker.key,
                    onClick = { find.speaker = if (find.speaker == speaker.key) null else speaker.key },
                    count = (counts[speaker.key] ?: 0).takeIf { counting },
                )
            }
            if (loadingEarlier && wantsOlder) {
                PhaseMark(0.5f, Modifier.padding(start = 4.dp), tone = PhaseTone.Working)
                Text(stringResource(Res.string.projects5_room_find_older), style = Theme[typography][caption], color = Theme[colors][earthshine])
            }
        }
    }
}

/** Opens Find from the room's top bar; again while open, the words are selected to type over. */
internal fun RoomFind5State.openFromButton(prefill: String? = null) {
    prefill?.let { query.setTextAndPlaceCursorAtEnd(it) }
    if (open) runCatching { focus.requestFocus() } else open = true
}

/** Brings the line [seq] on screen, a little below the top so what came before it shows too. */
internal suspend fun roomFind5Scroll(listState: LazyListState, lines: List<RoomLine>, seq: Int?) {
    seq ?: return
    val index = lines.indexOfFirst { it.seq == seq }
    if (index >= 0) listState.animateScrollToItem(index)
}

/** Find's words for the transcript's marks, narrowed to the lines of the speaker chip picked ([speaker]). */
@androidx.compose.runtime.Immutable
internal data class RoomFind5Words(val words: String, val speaker: String?) {
    /** The words to mark in [line]: none in the gateway's own lines or another speaker's while a chip is picked. */
    fun on(line: RoomLine): String? = when {
        line !is RoomLine.Message -> null
        speaker == null || roomFindSpeakerKey(line) == speaker -> words
        else -> null
    }
}

/** What the transcript marks while Find is open with some words. */
internal fun RoomFind5State.marks(): RoomFind5Words? =
    query.text.toString().takeIf { open && it.isNotBlank() }?.let { RoomFind5Words(it, speaker) }

/** A line of the transcript with Find's [words] marked in it, strongly and on a soft pane when it is the one Find is on ([found]). */
@Composable
internal fun RoomFind5Mark(found: Boolean, words: String? = null, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFindMarks provides words?.let { FindMarks(it, strong = found) }) {
        if (found) FoundLine(content) else content()
    }
}

/** [words], drawn in [ink], with Find's marks under them. */
@Composable
internal fun roomFind5Marked(words: String, ink: Color): AnnotatedString =
    AnnotatedString(words).withFindMarks(LocalFindMarks.current, ink.fade(0.28f), ink.fade(0.5f))

/** The pane under the line Find is on, drawn as far out as a page's panes reach past its words: the line keeps its place. */
@Composable
private fun FoundLine(content: @Composable () -> Unit) {
    val ground = Theme[colors][surface2]
    val corner = Theme[radii][radiusMedium]
    Box(
        Modifier.fillMaxWidth().drawBehind {
            val aside = (PageGutter - PageCardSide).toPx()
            val over = 8.dp.toPx()
            drawRoundRect(ground, topLeft = Offset(-aside, -over), size = Size(size.width + 2 * aside, size.height + 2 * over), cornerRadius = CornerRadius(corner.toPx()))
        },
    ) { content() }
}
