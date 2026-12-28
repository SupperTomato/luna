package dev.hermeskotlin.ui.inbox

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.inbox.InboxRun
import dev.hermeskotlin.core.proactive.ProactiveBriefJob
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Moon
import dev.hermeskotlin.ui.CopyableOnDesktop
import dev.hermeskotlin.ui.components.EmptyState
import dev.hermeskotlin.ui.components.LocalBarPlace
import dev.hermeskotlin.ui.components.LocalPageEnd
import dev.hermeskotlin.ui.components.LunaPageHead
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.proactive.briefAsReport
import dev.hermeskotlin.ui.proactive.briefHeadline
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.app_loading
import dev.hermeskotlin.ui.resources.sessions_row_not_selected
import dev.hermeskotlin.ui.resources.sessions_row_selected
import dev.hermeskotlin.ui.sessions.onSecondaryPress
import dev.hermeskotlin.ui.settings.LunaMarkColumn
import dev.hermeskotlin.ui.settings.LunaMarkGap
import org.jetbrains.compose.resources.stringResource

/*
 * What the Inbox, Today and Scheduled are set with. Two margins only: words start 24dp in from the page's side, and a
 * pane 12dp, holding its words another 12dp in, so both stand on one line under the page's title. What happened is a
 * line of the ledger on the page itself; a pane is kept for what needs the user and for settings changed together.
 */

/** How far a feed's list is padded from the screen's sides: where its panes end, and a row's light. */
internal val LunaFeedEdge: Dp = PageCardSide

/** From there to the words of a row, a label or a pane: on the page's margin. */
internal val LunaFeedInset: Dp = PageGutter - PageCardSide

/**
 * What a feed keeps clear round it, the shade over the bar at its foot included. [top] is only 0 for a list whose first
 * item always has something in it: a list counts an empty item as in view only where it is padded.
 */
@Composable
internal fun lunaFeedPadding(top: Dp = 4.dp): PaddingValues {
    val end = LocalPageEnd.current
    return remember(top, end) { PaddingValues(start = LunaFeedEdge, end = LunaFeedEdge, top = top, bottom = 16.dp + end) }
}

/** The head of a page that is one of the places on the phone's bar: it has no way back there, and one everywhere else. */
@Composable
internal fun LunaFeedHeader(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) = LunaPageHead(title, onBack.takeUnless { LocalBarPlace.current }, subtitle = subtitle, actions = actions)

/**
 * The name of a part of a feed, in the page's serif and on the margin of the words under it. [trailing], a key for what
 * follows, stands at the line's end, over the rows' marks.
 */
@Composable
internal fun LunaFeedLabel(words: String, modifier: Modifier = Modifier, trailing: (@Composable RowScope.() -> Unit)? = null) {
    Row(
        // A key's glyph stands on the margin, its target reaches past it.
        // More air over the name than under it: it belongs to what follows.
        modifier.fillMaxWidth().padding(start = LunaFeedInset, end = if (trailing == null) LunaFeedInset else 0.dp, top = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionLabel(words, Modifier.weight(1f))
        trailing?.invoke(this)
    }
}

/** A pane holding what belongs together, one under another. */
@Composable
internal fun LunaFeedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth(), content = content) }
}

/**
 * Makes a line of the ledger a key: the light it takes under a finger reaches the list's edge, a little past its words.
 * [onHold] is a long press, and a right click on the desktop. While several are being picked, [picked] says whether
 * this one is, and stands it on a soft pane.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.lunaFeedKey(
    onClick: () -> Unit,
    label: String? = null,
    onHold: (() -> Unit)? = null,
    holdLabel: String? = null,
    picked: Boolean? = null,
): Modifier {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val spoken = picked?.let { stringResource(if (it) Res.string.sessions_row_selected else Res.string.sessions_row_not_selected) }
    return this
        .fillMaxWidth()
        .clip(shape)
        .then(if (picked == true) Modifier.background(Theme[colors][surface3]) else Modifier)
        .then(if (isDesktop && onHold != null) Modifier.onSecondaryPress(onPress = onHold) else Modifier)
        .handCursor()
        .combinedClickable(
            onClick = onClick,
            onClickLabel = label,
            onLongClick = onHold,
            onLongClickLabel = holdLabel,
            interactionSource = null,
            indication = rememberHoverIndication(Theme[colors][text], shape),
        )
        .then(if (spoken != null) Modifier.semantics { stateDescription = spoken } else Modifier)
}

/**
 * A line of the ledger on the measures of the kit's [LedgerRow], for a title that is read nowhere else: that one keeps it
 * to one line, here it is whole however long. Without a [time] the words start on the margin, in a list that has none; a
 * [lead], the symbol of a page, stands in its place. [mark] ends the title's first line, [below] are the quieter lines under it.
 */
@Composable
internal fun LunaFeedLine(
    time: String?,
    title: String,
    modifier: Modifier = Modifier,
    fresh: Boolean = false,
    lead: (@Composable () -> Unit)? = null,
    mark: (@Composable () -> Unit)? = null,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    val line = 23.sp
    Row(modifier.fillMaxWidth().padding(horizontal = LunaFeedInset, vertical = 11.dp), verticalAlignment = Alignment.Top) {
        if (time != null) Text(
            time, style = Theme[typography][caption].copy(lineHeight = line), color = Theme[colors][if (fresh) textTertiary else textMuted],
            singleLine = true, overflow = TextOverflow.Clip, modifier = Modifier.width(ledgerTimeWidth()),
        ) else if (lead != null) {
            Box(Modifier.width(ledgerTimeWidth()).height(with(LocalDensity.current) { line.toDp() }), contentAlignment = Alignment.CenterStart) { lead() }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                title,
                style = Theme[typography][body].copy(fontSize = 16.5.sp, lineHeight = line, fontWeight = if (fresh) FontWeight.SemiBold else FontWeight.Medium),
                color = Theme[colors][text],
            )
            below()
        }
        if (mark != null) Box(Modifier.padding(start = 12.dp).height(with(LocalDensity.current) { line.toDp() }), contentAlignment = Alignment.Center) { mark() }
    }
}

/** [items] under the local day each happened on ([at], in epoch seconds): days and items in the order they come. */
internal fun <T> lunaFeedDays(items: List<T>, at: (T) -> Long): List<Pair<Long, List<T>>> =
    items.groupBy { localMoment(at(it) * 1000).epochDay }.toList()

/** The well a command sits in on its pane, sunken and as wide as the pane's words. */
@Composable
internal fun Modifier.lunaFeedWell(): Modifier =
    fillMaxWidth().background(Theme[colors][well], RoundedCornerShape(Theme[radii][radiusSmall])).padding(horizontal = 12.dp, vertical = 10.dp)

/**
 * Something that stands in a feed's way: the copper moon of what waits for the user, what it is in [words], and under
 * them the one thing to do about it.
 */
@Composable
internal fun LunaFeedNotice(words: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val style = Theme[typography][bodySmall]
    Surface(modifier.fillMaxWidth(), overMoon = true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = LunaFeedInset, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(LunaMarkGap)) {
            // Level with the first line beside it.
            Box(Modifier.width(LunaMarkColumn).height(with(LocalDensity.current) { style.lineHeight.toDp() }), contentAlignment = Alignment.Center) {
                PhaseMark(1f, tone = PhaseTone.NeedsYou)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CopyableOnDesktop { Text(words, style = style, color = Theme[colors][textSecondary]) }
                Button(action, onClick = onAction, variant = ButtonVariant.Secondary, size = ButtonSize.Small, modifier = Modifier.heightIn(min = MinTouchTarget))
            }
        }
    }
}

/**
 * A feed with nothing in it, or that couldn't be read ([error]), in place of its list: tonight's Moon where all is well,
 * a thin one where an [icon] says what isn't there yet.
 */
@Composable
internal fun LunaFeedEmpty(
    headline: String,
    detail: String?,
    icon: ImageVector? = null,
    error: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) = EmptyState(icon ?: Glyphs.Moon, headline, detail.orEmpty(), error = error, moon = icon == null, action = action)

/**
 * A feed on its way, set as it will be: [cards] parts under their names, each of [rows] lines of the ledger, a time and
 * then a title over a quieter line. [inset]: padded to the feed's edge itself (false inside a list that already is).
 */
@Composable
internal fun LunaFeedSkeleton(cards: Int = 1, rows: Int = 6, modifier: Modifier = Modifier, inset: Boolean = true) {
    val loading = stringResource(Res.string.app_loading)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = if (inset) LunaFeedEdge else 0.dp)
            .semantics(mergeDescendants = true) { contentDescription = loading },
    ) {
        repeat(cards) { card ->
            Skeleton(Modifier.padding(start = LunaFeedInset, top = 20.dp, bottom = 12.dp).width(96.dp).height(14.dp), CircleShape)
            repeat(rows) { i ->
                // Each a little fainter than the one above, as a list that nobody knows the end of.
                Row(Modifier.fillMaxWidth().alpha((1f - i * 0.13f).coerceAtLeast(0.2f)).padding(horizontal = LunaFeedInset, vertical = 14.dp)) {
                    Box(Modifier.width(ledgerTimeWidth())) { Skeleton(Modifier.padding(top = 1.dp).width(32.dp).height(10.dp), CircleShape) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Skeleton(Modifier.fillMaxWidth(SKELETON_WIDTHS[(card + i) % SKELETON_WIDTHS.size]).height(12.dp), CircleShape)
                        Skeleton(Modifier.fillMaxWidth(SKELETON_WIDTHS[(card + i + 3) % SKELETON_WIDTHS.size]).height(9.dp), CircleShape)
                    }
                }
            }
        }
    }
}

private val SKELETON_WIDTHS = listOf(0.62f, 0.44f, 0.76f, 0.9f, 0.7f, 0.82f)

/** A steady category tint for [key] (a job's or a bot's name): the same name always gets the same one of the seven. */
@Composable
internal fun lunaFeedTint(key: String): Color = Theme[colors][LUNA_FEED_TINTS[(key.hashCode() and 0x7fffffff) % LUNA_FEED_TINTS.size]]

private val LUNA_FEED_TINTS = listOf(tintPeriwinkle, tintMint, tintAmber, tintLilac, tintSky, tintRose, tintSilver)

/** A report's words for a row: Markdown markup dropped, lines joined, a table read as its cells. */
internal fun String.toPreview(): String = this
    .replace(Regex("```[^\\n]*\\n?"), "")
    // A Markdown table: its rule lines go, its cells read as "a, b, c".
    .replace(Regex("(?m)^[ \\t]*\\|[ \\t:|-]*$"), "")
    .replace(Regex("(?m)^[ \\t]*\\|[ \\t]*(.*?)[ \\t]*\\|?[ \\t]*$"), "$1")
    .replace(Regex("[ \\t]*\\|[ \\t]*"), ", ")
    .replace(Regex("(?m)^#{1,6}\\s+"), "")
    .replace(Regex("(\\*\\*|__)(.+?)\\1"), "$2")
    // Single marks too, *italic* and _italic_, but not a snake_case name or 2*3*4.
    .replace(Regex("(?<![\\w*])([*_])(?=\\S)(.+?)(?<=\\S)\\1(?![\\w*])"), "$2")
    .replace(Regex("`([^`]+)`"), "$1")
    .replace(Regex("(?m)^\\s*([-*]\\s+|━+|-{3,})\\s*"), "")
    .replace(Regex("\\s+"), " ")
    .trim()

/** This report without a heading it opens with (usually the job's own name, already said), unless that is all it has. */
private fun String.withoutOpeningHeading(): String {
    val rest = replaceFirst(Regex("""^\s*#{1,6}[^\n]*\n"""), "")
    return if (rest != this && rest.isNotBlank()) rest else this
}

/** A report's start for a row its job's name heads: [toPreview], without a heading it opens with. */
internal fun String.lunaRowPreview(): String = withoutOpeningHeading().toPreview()

/**
 * A report's start for a row of its own job's folder, where the job's name would head every row alike: its first line or
 * sentence to head the row, and what follows, null when that is all.
 */
internal fun String.lunaRowStart(): Pair<String, String?> {
    val lines = withoutOpeningHeading().lineSequence().map { it.toPreview() }.filter { it.isNotEmpty() }.toList()
    val first = lines.firstOrNull() ?: return "" to null
    val parted = FirstSentence.find(first)
    val start = (parted?.groupValues?.get(1) ?: first).trimEnd('.', ':', '。', '：')
    val rest = (listOfNotNull(parted?.groupValues?.get(2)) + lines.drop(1)).joinToString(" ")
    return start.ifEmpty { first } to rest.ifEmpty { null }
}

/** A sentence and what follows it. The shortest are left with the next, so that no row is headed "OK". */
private val FirstSentence = Regex("^(.{8,}?(?:[.!?:](?=\\s)|[。！？：]))\\s*(.+)$")

/** How this report starts, for a row its job's name heads ([lunaRowPreview]). */
internal fun InboxRun.rowPreview(): String = briefSays() ?: text.lunaRowPreview()

/** How this report starts, for a row of its own job's folder ([lunaRowStart]). */
internal fun InboxRun.rowStart(): Pair<String, String?> = briefSays()?.let { it to null } ?: text.lunaRowStart()

/** The daily brief answers in JSON, for the app to draw: what a row says of it is what the brief says first. */
private fun InboxRun.briefSays(): String? = if (ProactiveBriefJob.isBrief(title)) briefHeadline(text) else null

/** This report in full, as Markdown to read: its text, and for the daily brief the words in its JSON. */
internal fun InboxRun.reads(): String = (if (ProactiveBriefJob.isBrief(title)) briefAsReport(text) else null) ?: text
