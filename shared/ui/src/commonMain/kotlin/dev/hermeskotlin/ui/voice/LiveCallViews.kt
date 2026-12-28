package dev.hermeskotlin.ui.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.ChatMessage
import dev.hermeskotlin.core.chat.ReplyMedia
import dev.hermeskotlin.core.chat.extractReplyMedia
import dev.hermeskotlin.core.voice.LiveCallSpan
import dev.hermeskotlin.core.voice.LiveCallSpans
import dev.hermeskotlin.core.voice.LiveCallSummary
import dev.hermeskotlin.core.voice.LiveFragment
import dev.hermeskotlin.core.voice.isLiveCallRecord
import dev.hermeskotlin.core.voice.liveCallClock
import dev.hermeskotlin.core.voice.liveEngineName
import dev.hermeskotlin.core.voice.parseLiveCallRecord
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.sidewaysScroll
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.ChevronUp
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Moon
import dev.hermeskotlin.designsystem.icons.Phone
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.chat.LunaSheetGroup
import dev.hermeskotlin.ui.chat.LunaSheetRow
import dev.hermeskotlin.ui.chat.ReplyImage
import dev.hermeskotlin.ui.chat.usd
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.LunaMarkGap
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/* What round 3's live calls draw: the call's end, its record and markers in the chat, and its call-screen extras. */

/**
 * After a live call, what one would write about it: how long you talked and why it ended, in the serif, and under that its
 * exact length, whose voice it was and about what it cost (R3-13-12; Hermes Live's SummaryLine).
 */
@Composable
internal fun LiveCallSummaryCard(summary: LiveCallSummary, onDismiss: () -> Unit) {
    val minutes = ((summary.durationMs + 30_000) / 60_000).toInt()
    val talked = if (minutes < 1) stringResource(Res.string.moon_voice_summary_moment) else pluralStringResource(Res.plurals.moon_voice_summary_minutes, minutes, minutes)
    val ended = stringResource(liveEndReasonText(summary.reason))
    val quiet = Theme[colors][textTertiary]
    Row(
        Modifier
            .padding(horizontal = PageCardSide, vertical = 4.dp)
            .fillMaxWidth()
            // The sheet's near-solid glass: over a chat, its words don't show through.
            .glass(RoundedCornerShape(Theme[radii][radiusLarge]), Theme[colors][surfaceElevated])
            .padding(start = PageGutter - PageCardSide)
            .semantics(mergeDescendants = true) {},
    ) {
        Column(Modifier.weight(1f).padding(top = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                buildAnnotatedString {
                    append(talked)
                    if (!talked.endsWith('。')) append(' ')
                    withStyle(SpanStyle(color = quiet)) { append(ended) }
                },
                style = Theme[typography][section],
                color = Theme[colors][textColor],
            )
            Text(
                stringResource(Res.string.moon_voice_summary_figures, liveCallClock(summary.durationMs), liveEngineName(summary.engine), usd(summary.costUsd)),
                style = Theme[typography][bodySmall],
                color = Theme[colors][textSecondary],
            )
        }
        IconButton(Glyphs.X, contentDescription = stringResource(Res.string.lc3_summary_dismiss), onClick = onDismiss, tint = Theme[colors][textTertiary], iconSize = 18.dp)
    }
}

/**
 * A call's record in the chat (R3-10-1): one line on the page with how long it was and how it began, which opens on the
 * words as they were said, yours in quiet ink.
 */
@Composable
internal fun LiveCallRecordRow(message: String) {
    val record = remember(message) { parseLiveCallRecord(message) } ?: return
    var open by rememberSaveable(message) { mutableStateOf(false) }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    val state = stringResource(if (open) Res.string.chat_expanded else Res.string.chat_collapsed)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .outset(ROW_LIGHT)
                .fillMaxWidth()
                .clip(shape)
                .background(pressFill(press))
                .handCursor()
                .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button) { open = !open }
                .semantics { stateDescription = state }
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = ROW_LIGHT, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LunaMarkGap),
        ) {
            TintedIcon(Glyphs.Phone, Theme[colors][textSecondary], size = TintedIconSize.Medium)
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.moon_voice_record), style = lunaRowWords, color = Theme[colors][textColor])
                val first = record.lines.firstOrNull()?.second
                if (!open && !first.isNullOrBlank()) {
                    Text(first, style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(liveCallClock(record.durationMs), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1)
            UnstyledIcon(if (open) Glyphs.ChevronUp else Glyphs.ChevronDown, contentDescription = null, tint = Theme[colors][textMuted], modifier = Modifier.size(16.dp))
        }
        if (open) {
            Column(Modifier.padding(top = 10.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                for ((speaker, words) in record.lines) {
                    val yours = speaker == LiveFragment.Speaker.User
                    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(if (yours) Res.string.voice_you else Res.string.lc3_record_voice), style = Theme[typography][caption], color = Theme[colors][textTertiary])
                        Text(
                            words,
                            style = Theme[typography][section].copy(fontSize = 18.sp, lineHeight = 26.sp),
                            color = Theme[colors][if (yours) textSecondary else textColor],
                        )
                    }
                }
            }
        }
    }
}

/** Lets a row's light reach [by] past the page's margin on both sides, so that its words stay on it. */
private fun Modifier.outset(by: Dp): Modifier = layout { measurable, constraints ->
    val out = by.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * out))
    layout(placeable.width - 2 * out, placeable.height) { placeable.placeRelative(-out, 0) }
}

private val ROW_LIGHT = 12.dp

/**
 * What frames a call's turns in the chat (R3-9-13): over the first ([above]) that a call starts and how long it was, under
 * the last that it ended. The words stand on the page's margin and a hairline carries on from them. Only where
 * Settings › Voice has call markers on.
 */
@Composable
internal fun LiveCallMarker(messages: List<ChatMessage>, index: Int, above: Boolean) {
    if (!LocalAppSettings.current.liveCalls3.callMarkers) return
    val spans by LiveCallSpans.spans.collectAsState()
    LaunchedEffect(Unit) { loadLiveCallSpans() }
    val marks = liveCallMarksCached(messages, spans)
    val ms = (if (above) marks.starts[index] else marks.ends[index]) ?: return
    val words = stringResource(if (above) Res.string.moon_voice_marker_start else Res.string.moon_voice_marker_end, liveCallClock(ms))
    Row(
        Modifier.fillMaxWidth().padding(top = if (above) 0.dp else 12.dp, bottom = if (above) 12.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(words, style = Theme[typography][caption], color = Theme[colors][textTertiary])
        Box(Modifier.weight(1f).height(1.dp).background(Theme[colors][stroke]))
    }
}

/**
 * The voice's words of this turn in a live call, as they are heard. What it never got to say after a barge-in is struck out
 * as well as quieter, so it reads as unsaid without its colour. Screen readers hear finished sentences, not every word as
 * it appears.
 */
@Composable
internal fun TimedCaptionLine(who: String, caption: TimedCaption, across: Dp, roomy: Boolean) {
    val heard = remember(caption) { tail(caption.heard, NOW_MOST) }
    // Only the beginning of what was cut off: the words that were heard stay in view over it.
    val unsaid = remember(caption) {
        val rest = caption.unsaid.orEmpty()
        if (rest.length <= UNSAID_MOST) rest else rest.take(UNSAID_MOST).substringBeforeLast(' ') + "…"
    }
    LunaVoiceWords(who, heard, across, roomy, follow = true, unsaid = unsaid, spoken = caption.finishedSentences, live = true)
}

/**
 * What a live call shows between its words and the Moon's edge: standby, and what its replies held that's better seen than
 * heard (R3-4-3); nothing while there's neither. [onWake] brings a call on standby back. A phone call's pause is said at
 * the top ([label]), and the call's tasks are in More ([LiveTaskRows]).
 */
@Composable
internal fun LiveCallScreenExtras(state: VoiceChatState, visuals: LiveCallVisuals?, onWake: () -> Unit) {
    if (state.calls3.standby) StandbyLine(onWake)
    if (visuals != null && !visuals.empty) LiveCallVisualStrip(visuals)
}

/** The call is on standby, and a tap anywhere on the line wakes it. */
@Composable
private fun StandbyLine(onWake: () -> Unit) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val wake = stringResource(Res.string.lc3_standby_wake)
    val press = remember { MutableInteractionSource() }
    LunaVoiceNotice(
        Glyphs.Moon,
        stringResource(Res.string.lc3_standby),
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pressFill(press))
            .handCursor()
            .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button, onClickLabel = wake, onClick = onWake)
            .heightIn(min = MinTouchTarget)
            .padding(horizontal = PageGutter - PageCardSide, vertical = 6.dp),
    ) {
        Text(wake, style = Theme[typography][label], color = Theme[colors][accentText], maxLines = 1)
    }
}

/** The call's tasks for More, each with what it's at (R3-4-9): half lit while it runs, full once done, dark when it stopped. */
@Composable
internal fun LiveTaskRows(tasks: List<LiveTaskView>) {
    if (tasks.isEmpty()) return
    val working = stringResource(Res.string.moon_voice_task_working)
    LunaSheetGroup(stringResource(Res.string.lc3_tasks_title), count = tasks.size) {
        for (task in tasks) {
            LunaSheetRow(
                task.name,
                subtitle = when {
                    task.running -> task.tool?.let { stringResource(Res.string.moon_voice_pair, working, it) } ?: working
                    task.failed -> stringResource(Res.string.moon_voice_task_stopped)
                    else -> stringResource(Res.string.moon_voice_task_done)
                },
                titleMaxLines = 2,
                leading = {
                    Box(Modifier.size(TintedIconSize.Row.size), contentAlignment = Alignment.Center) {
                        PhaseMark(
                            if (task.running) 0.5f else if (task.failed) 0f else 1f,
                            size = 16.dp,
                            tone = if (task.running) PhaseTone.Working else if (task.failed) PhaseTone.Quiet else PhaseTone.Lit,
                        )
                    }
                },
            )
        }
    }
}

/** Pictures in a row (each its own shape, "+N" past four), then tables, code and links; a tap opens a picture or a link. */
@Composable
private fun LiveCallVisualStrip(visuals: LiveCallVisuals) {
    val uri = LocalUriHandler.current
    var allowWeb by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    Row(
        Modifier.fillMaxWidth().sidewaysScroll(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shown = visuals.pictures.take(MAX_PICTURES)
        for (picture in shown) {
            Box(Modifier.width(120.dp).heightIn(max = 120.dp).clip(shape)) {
                ReplyImage(picture, webImageAllowed = allowWeb, onAllowWebImage = { allowWeb = true })
            }
        }
        val more = visuals.pictures.size - shown.size
        if (more > 0) Text(stringResource(Res.string.lc3_visuals_more, more), style = Theme[typography][section], color = Theme[colors][textSecondary], modifier = Modifier.padding(horizontal = 8.dp))
        for (block in visuals.blocks) {
            Text(
                remember(block) { block.lines().take(BLOCK_LINES).joinToString("\n") },
                style = Theme[typography][code],
                color = Theme[colors][textSecondary],
                maxLines = BLOCK_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 260.dp).clip(shape).background(Theme[colors][well]).padding(12.dp),
            )
        }
        for ((title, url) in visuals.links) {
            val press = remember(url) { MutableInteractionSource() }
            Column(
                Modifier
                    .widthIn(max = 220.dp)
                    .clip(shape)
                    .background(pressFill(press))
                    .handCursor()
                    .clickable(press, rememberHoverIndication(Theme[colors][textColor], shape), role = Role.Button) { runCatching { uri.openUri(url) } }
                    .heightIn(min = MinTouchTarget)
                    .padding(horizontal = PageGutter - PageCardSide, vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(title, style = Theme[typography][bodySmall], fontWeight = FontWeight.Medium, color = Theme[colors][accentText], maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(url.substringAfter("://").substringBefore('/'), style = Theme[typography][caption], color = Theme[colors][textTertiary], maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** What a call's replies held that's better seen than heard. */
internal data class LiveCallVisuals(val pictures: List<ReplyMedia>, val blocks: List<String>, val links: List<Pair<String, String>>) {
    val empty: Boolean get() = pictures.isEmpty() && blocks.isEmpty() && links.isEmpty()
}

/** The visuals of [messages]' replies from the call's start ([since], epoch seconds) on. */
@Composable
internal fun rememberLiveCallVisuals(messages: List<ChatMessage>, since: Long?): LiveCallVisuals? {
    if (since == null || !LocalAppSettings.current.liveCalls3.showVisuals) return null
    val replies = liveCallReplies(messages, since)
    return remember(replies) { liveCallVisuals(replies) }
}

/** The replies written since [since] (epoch seconds): those after the last message from before it. */
internal fun liveCallReplies(messages: List<ChatMessage>, since: Long): List<String> {
    val before = messages.indexOfLast { message ->
        val at = when (message) {
            is ChatMessage.User -> message.timestamp
            is ChatMessage.Assistant -> message.timestamp
            is ChatMessage.Event -> message.timestamp
            else -> null
        }
        at != null && at < since
    }
    return messages.drop(before + 1).filterIsInstance<ChatMessage.Assistant>().map { it.text }.filter { it.isNotBlank() }
}

/**
 * Splits [replies] into what speech leaves out (conduit-android's SpokenVisualSplitter, MIT, Hermes-Conduit-Android
 * @69c7f56: blocks vs. prose, links by title): pictures and files, code fences, tables, and links.
 */
internal fun liveCallVisuals(replies: List<String>): LiveCallVisuals {
    val pictures = LinkedHashMap<String, ReplyMedia>()
    val blocks = mutableListOf<String>()
    val links = LinkedHashMap<String, String>()
    for (reply in replies) {
        val (text, media) = extractReplyMedia(reply)
        media.filter { it.isImage }.forEach { pictures.putIfAbsent(it.source, it) }
        var fence: StringBuilder? = null
        var table: StringBuilder? = null
        for (line in text.lines()) {
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("```") -> if (fence == null) fence = StringBuilder() else {
                    blocks += fence.toString().trimEnd()
                    fence = null
                }
                fence != null -> fence.append(line).append('\n')
                trimmed.startsWith("|") -> (table ?: StringBuilder().also { table = it }).append(trimmed).append('\n')
                else -> {
                    table?.let { blocks += it.toString().trimEnd() }
                    table = null
                }
            }
        }
        table?.let { blocks += it.toString().trimEnd() }
        for (match in MARKDOWN_LINK.findAll(text)) links.putIfAbsent(match.groupValues[2], match.groupValues[1].ifBlank { match.groupValues[2] })
        for (match in BARE_URL.findAll(MARKDOWN_LINK.replace(text, ""))) links.putIfAbsent(match.value, match.value.substringAfter("://").substringBefore('/'))
    }
    return LiveCallVisuals(
        pictures.values.toList(),
        blocks.filter { it.isNotBlank() }.takeLast(MAX_BLOCKS),
        links.entries.map { it.value to it.key }.takeLast(MAX_LINKS),
    )
}

/** Where calls start and end among [messages]: the index of the first turn and its length, of the last and the call's. */
internal data class LiveCallMarks(val starts: Map<Int, Long> = emptyMap(), val ends: Map<Int, Long> = emptyMap())

/**
 * The call spans that frame turns of [messages]: this device's [spans], and those its call records give (any device's).
 * A span frames the messages written in it, from its first prompt on; the record itself, written after, isn't framed.
 */
internal fun liveCallMarks(messages: List<ChatMessage>, spans: List<LiveCallSpan>): LiveCallMarks {
    val all = spans.toMutableList()
    for (message in messages) {
        if (message is ChatMessage.User) parseLiveCallRecord(message.text)?.let { all += LiveCallSpan(it.startedAt, it.startedAt + it.durationMs / 1000) }
    }
    if (all.isEmpty()) return LiveCallMarks()
    fun at(message: ChatMessage): Double? = when (message) {
        is ChatMessage.User -> message.timestamp.takeUnless { isLiveCallRecord(message.text) }
        is ChatMessage.Assistant -> message.timestamp
        is ChatMessage.Event -> message.timestamp
        else -> null
    }
    val starts = mutableMapOf<Int, Long>()
    val ends = mutableMapOf<Int, Long>()
    for (span in all.distinct()) {
        val inside = messages.indices.filter { i -> at(messages[i])?.let { it >= span.start - SLACK_S && it <= span.end + SLACK_S } == true }
        val first = inside.firstOrNull { messages[it] is ChatMessage.User } ?: continue
        val last = inside.last()
        val ms = (span.end - span.start) * 1000
        starts[first] = ms
        ends[last] = ms
    }
    return LiveCallMarks(starts, ends)
}

private object MarkCache {
    var messages: List<ChatMessage>? = null
    var spans: List<LiveCallSpan>? = null
    var marks = LiveCallMarks()
}

/** [liveCallMarks], worked out once per list and spans however many rows ask. Main thread. */
internal fun liveCallMarksCached(messages: List<ChatMessage>, spans: List<LiveCallSpan>): LiveCallMarks {
    if (MarkCache.messages !== messages || MarkCache.spans !== spans) {
        MarkCache.marks = liveCallMarks(messages, spans)
        MarkCache.messages = messages
        MarkCache.spans = spans
    }
    return MarkCache.marks
}

private val MARKDOWN_LINK = Regex("""(?<!!)\[([^\]\n]+)]\((https?://[^)\s]+)\)""")
private val BARE_URL = Regex("""https?://[^\s)>\]]+""")
private const val SLACK_S = 2

/** How much shows of what a barge-in left unsaid, and of a table or a piece of code. */
private const val UNSAID_MOST = 120
private const val BLOCK_LINES = 8
private const val MAX_PICTURES = 4
private const val MAX_BLOCKS = 6
private const val MAX_LINKS = 8
