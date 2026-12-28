package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replyformats.ReplyFormatCard
import dev.hermeskotlin.core.replyformats.ReplyFormatLayout
import dev.hermeskotlin.core.replyformats.ReplyFormatSpec
import dev.hermeskotlin.core.replyformats.ReplyFormats
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.icons.Bus
import dev.hermeskotlin.designsystem.icons.Footprints
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.IdCard
import dev.hermeskotlin.designsystem.icons.LayoutTemplate
import dev.hermeskotlin.designsystem.icons.Plane
import dev.hermeskotlin.designsystem.icons.Sailboat
import dev.hermeskotlin.designsystem.icons.Table2
import dev.hermeskotlin.designsystem.icons.Ticket
import dev.hermeskotlin.designsystem.icons.TrainFront
import dev.hermeskotlin.designsystem.icons.TramFront
import dev.hermeskotlin.designsystem.icons.duotone
import dev.hermeskotlin.ui.LocalAppSettings
import dev.hermeskotlin.ui.proactive.LocalProactiveChat
import dev.hermeskotlin.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A ```luna-format block: drawn as its format's card when the format is one the user approved for this chat's gateway
 * and profile (or a built-in one), its source a tap away; otherwise, or when its data doesn't fit the format, as the
 * code it is. Claimed only when the block names a format; read and checked again when drawn.
 */
internal val ReplyFormatFenceRenderer = ReplyFenceRenderer { fence ->
    if (fence.streaming) return@ReplyFenceRenderer null
    val id = ReplyFormats.formatOf(fence.language, fence.code) ?: return@ReplyFenceRenderer null
    { ReplyFormatFence(id, fence) }
}

/** A ```luna-format-draft block (the agent's answer to "Design a format…"): a preview of the format with Approve. */
internal val ReplyFormatDraftRenderer = ReplyFenceRenderer { fence ->
    if (fence.streaming || fence.language?.lowercase()?.trim() != ReplyFormats.DRAFT_LANGUAGE) return@ReplyFenceRenderer null
    val spec = ReplyFormats.parseDraft(fence.code) ?: return@ReplyFenceRenderer null
    { ReplyFormatDraft(spec, fence) }
}

/** The key formats are kept under for the chat on screen, or null outside a chat. */
@Composable
internal fun replyFormatKey(): String? = LocalProactiveChat.current?.let { ReplyFormats.key(it.gateway.value, it.profile) }

@Composable
private fun ReplyFormatFence(id: String, fence: ReplyFence) {
    val settings = LocalAppSettings.current.replies4
    val key = replyFormatKey()
    val spec = if (settings.replyFormats) {
        ReplyFormats.available(settings.formats, settings.disabledBuiltInFormats, key).firstOrNull { it.id == id }
    } else null
    val card = remember(spec, fence.code) { spec?.let { runCatching { ReplyFormats.card(it, fence.code) }.getOrNull() } }
    if (card == null) {
        ReplyCardsCodeBlock(fence.code, fence.language, fence.style)
        return
    }
    FenceCardFrame(card.title.ifEmpty { card.spec.name }, layoutIcon(card.spec.layout), fence.code, fence.language, fence.style) {
        ReplyFormatCardBody(card)
    }
}

internal fun layoutIcon(layout: ReplyFormatLayout): ImageVector = when (layout) {
    ReplyFormatLayout.Tickets -> Glyphs.Ticket
    ReplyFormatLayout.Compare -> Glyphs.Table2
    ReplyFormatLayout.Fields -> Glyphs.IdCard
}

@Composable
internal fun layoutName(layout: ReplyFormatLayout): String = when (layout) {
    ReplyFormatLayout.Tickets -> stringResource(Res.string.replies4_format_layout_tickets)
    ReplyFormatLayout.Compare -> stringResource(Res.string.replies4_format_layout_compare)
    ReplyFormatLayout.Fields -> stringResource(Res.string.replies4_format_layout_fields)
}

/** A format's card from checked data. */
@Composable
internal fun ReplyFormatCardBody(card: ReplyFormatCard) {
    Column {
        if (card.summary.isNotEmpty()) CardQuiet(card.summary, Modifier.padding(bottom = 10.dp))
        when (card) {
            is ReplyFormatCard.Tickets -> TicketsView(card)
            is ReplyFormatCard.Compare -> CardTable(card.columns.map { it.label }, card.rows)
            is ReplyFormatCard.Fields -> FieldsView(card)
        }
    }
}

// ── A journey ────────────────────────────────────────────────────────────────────────────────────────────────────

private val ON_FOOT = setOf("walk", "walking", "foot")

/** The most stops on the way that are named; how many more there are is said after them. */
private const val STOPS_NAMED = 8

private fun modeIcon(mode: String): ImageVector = when (mode) {
    in ON_FOOT -> Glyphs.Footprints
    "bus", "coach" -> Glyphs.Bus
    "tram", "streetcar", "light rail" -> Glyphs.TramFront
    "flight", "plane", "air" -> Glyphs.Plane
    "ferry", "boat", "ship" -> Glyphs.Sailboat
    else -> Glyphs.TrainFront
}

/** One line of a journey: a place at its time, or the way from one to the next. */
private sealed interface JourneyLine {
    class At(val time: String, val place: String) : JourneyLine
    class Way(val leg: ReplyFormatCard.Leg) : JourneyLine
}

private fun journeyLines(legs: List<ReplyFormatCard.Leg>): List<JourneyLine> = buildList {
    legs.forEach { leg ->
        val walks = leg.mode in ON_FOOT
        if (!walks && (leg.depart.isNotEmpty() || leg.from.isNotEmpty())) add(JourneyLine.At(leg.depart, leg.from))
        add(JourneyLine.Way(leg))
        if (!walks && (leg.arrive.isNotEmpty() || leg.to.isNotEmpty())) add(JourneyLine.At(leg.arrive, leg.to))
    }
}

/**
 * A journey as one reads a timetable: when the next one leaves, large, then every stop at its time down one rail, with
 * the line one takes, or the walk, between two.
 */
@Composable
private fun TicketsView(card: ReplyFormatCard.Tickets) {
    val lines = remember(card) { journeyLines(card.legs) }
    val next = card.legs.firstOrNull { it.mode !in ON_FOOT && it.depart.isNotEmpty() }
    val longest = lines.maxOfOrNull { (it as? JourneyLine.At)?.time?.length ?: 0 } ?: 0
    val times = with(LocalDensity.current) { (if (longest <= 5) 48 else if (longest <= 8) 66 else 84).sp.toDp() }
    Column(Modifier.widthIn(max = CardRowsWidth)) {
        if (next != null) {
            Column(Modifier.padding(bottom = 18.dp).semantics(mergeDescendants = true) {}) {
                CardFigure(next.depart)
                val words = listOfNotNull(next.line.takeIf { it.isNotEmpty() }, platformWords(next))
                if (words.isNotEmpty()) CardQuiet(words.joinToString(", "), Modifier.padding(top = 4.dp))
            }
        }
        lines.forEachIndexed { i, line -> JourneyRow(line, first = i == 0, last = i == lines.lastIndex, times) }
    }
}

@Composable
private fun platformWords(leg: ReplyFormatCard.Leg): String? = leg.platform.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.replies4_leg_platform, it) }

@Composable
private fun JourneyRow(line: JourneyLine, first: Boolean, last: Boolean, times: Dp) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text((line as? JourneyLine.At)?.time.orEmpty(), style = cardRowStyle().tabularFigures(), color = Theme[colors][text], modifier = Modifier.width(times))
        when (line) {
            is JourneyLine.At -> CardRailRow(
                first,
                last,
                mark = { PhaseMark(1f, size = 10.dp, tone = PhaseTone.Quiet) },
                modifier = Modifier.weight(1f),
                size = 10.dp,
            ) { CardWords(line.place) }
            is JourneyLine.Way -> CardRailRow(
                first,
                last,
                mark = {
                    // On foot the words say it; any other way is named only by its picture.
                    val name = line.leg.mode.takeIf { it.isNotEmpty() && it !in ON_FOOT }
                    UnstyledIcon(modeIcon(line.leg.mode).duotone(), contentDescription = name, tint = Theme[colors][textSecondary], modifier = Modifier.size(17.dp))
                },
                modifier = Modifier.weight(1f),
                size = 17.dp,
            ) { WayWords(line.leg) }
        }
    }
}

/** What one takes from one stop to the next: the line, its platform, how long it is and the stops on the way. */
@Composable
private fun WayWords(leg: ReplyFormatCard.Leg) {
    val walks = leg.mode in ON_FOOT
    val name = if (walks) stringResource(Res.string.replies4_leg_walk_to, leg.to.ifEmpty { leg.from }) else leg.line
    val facts = listOfNotNull(platformWords(leg), leg.duration.takeIf { it.isNotEmpty() }) + leg.extras.map { (label, value) -> "$label: $value" }
    val stops = leg.stops.take(STOPS_NAMED).map { stop -> listOf(stop.name, stop.time).filter { it.isNotEmpty() }.joinToString(" ") }
    val more = leg.stops.size - stops.size
    Column {
        val head = (listOf(name) + facts).filter { it.isNotEmpty() }.joinToString(", ")
        if (head.isNotEmpty()) CardQuiet(head)
        if (stops.isNotEmpty()) {
            val words = if (more > 0) stops + stringResource(Res.string.replies4_leg_more_stops, more) else stops
            CardQuiet(words.joinToString(", "), Modifier.padding(top = 1.dp), color = Theme[colors][textTertiary])
        }
        if (leg.note.isNotEmpty()) CardQuiet(leg.note, Modifier.padding(top = 1.dp), color = Theme[colors][textTertiary])
    }
}

// ── One thing ────────────────────────────────────────────────────────────────────────────────────────────────────

/** The longest first value that is set as the card's figure; a longer one is a fact like the rest. */
private const val LEAD_VALUE = 24

/** A format names what matters first, so its first value is what the card is about and the others are its facts. */
@Composable
private fun FieldsView(card: ReplyFormatCard.Fields) {
    val lead = card.rows.firstOrNull()?.takeIf { it.second.length <= LEAD_VALUE }
    val rest = if (lead != null) card.rows.drop(1) else card.rows
    Column {
        if (lead != null) CardStat(StatWords(lead.second, lead.first), Modifier.padding(bottom = if (rest.isEmpty()) 0.dp else 10.dp), CardFigureSize.Display)
        if (rest.isNotEmpty()) CardFacts(rest)
    }
}

// ── Drafts ───────────────────────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun ReplyFormatDraft(spec: ReplyFormatSpec, fence: ReplyFence) {
    val settings = LocalAppSettings.current.replies4
    val key = replyFormatKey()
    val keeper = rememberReplyFormatKeeper()
    val scope = rememberCoroutineScope()
    var status by remember(spec) { mutableStateOf<String?>(null) }
    val kept = key?.let { k -> settings.formats.firstOrNull { it.key == k && it.id == spec.id } }
    val same = kept != null && kept.copy(key = "", enabled = true) == spec.copy(key = "", enabled = true)
    FenceCardFrame(stringResource(Res.string.replies4_format_draft_title, spec.name), Glyphs.LayoutTemplate, fence.code, fence.language, fence.style) {
        Column {
            if (spec.description.isNotEmpty()) CardProse(spec.description, Modifier.padding(bottom = 4.dp))
            val fields = spec.fields.joinToString(", ") { it.label }
            CardQuiet(listOfNotNull(layoutName(spec.layout), fields.takeIf { it.isNotEmpty() }?.let { stringResource(Res.string.replies4_format_fields, it) }).joinToString(", "))
            val preview = remember(spec) { if (spec.sample.isEmpty()) null else runCatching { ReplyFormats.card(spec, spec.sample) }.getOrNull() }
            // What a reply in this format will look like, between two hairlines: a sample, not part of what is asked.
            if (preview != null) {
                CardHairline(Modifier.padding(vertical = 14.dp))
                if (preview.title.isNotEmpty()) CardWords(preview.title, Modifier.padding(bottom = 6.dp))
                ReplyFormatCardBody(preview)
                CardHairline(Modifier.padding(vertical = 14.dp))
            } else {
                CardQuiet(stringResource(Res.string.replies4_format_no_sample), Modifier.padding(vertical = 10.dp), color = Theme[colors][textTertiary])
            }
            when {
                !settings.replyFormats -> CardQuiet(stringResource(Res.string.replies4_format_off))
                key == null -> CardQuiet(stringResource(Res.string.replies4_format_outside_chat))
                same -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CardMarkGap)) {
                    PhaseMark(1f, size = CardRailMark)
                    CardQuiet(stringResource(Res.string.replies4_format_approved), Modifier.weight(1f))
                }
                else -> {
                    val words = rememberReplyFormatSyncWords()
                    val outsideChat = stringResource(Res.string.replies4_format_outside_chat)
                    Button(
                        stringResource(if (kept != null) Res.string.replies4_format_update else Res.string.replies4_format_approve),
                        onClick = {
                            // Without the app's store (a preview) nothing can be kept: it says where to approve.
                            if (keeper != null) keeper.approve(spec.copy(key = key), scope) { status = words.say(it) } else status = outsideChat
                        },
                        modifier = Modifier.cardKey(),
                    )
                }
            }
            status?.let { CardQuiet(it, Modifier.padding(top = 8.dp)) }
        }
    }
}
