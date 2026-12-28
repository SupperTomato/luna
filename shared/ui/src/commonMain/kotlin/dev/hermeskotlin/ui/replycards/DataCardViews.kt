package dev.hermeskotlin.ui.replycards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.replycards.ReplyDataCard
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.ReplyFence
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.plainTextClipEntry
import dev.hermeskotlin.designsystem.icons.ChartColumn
import dev.hermeskotlin.designsystem.icons.CloudSun
import dev.hermeskotlin.designsystem.icons.Contact
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.IdCard
import dev.hermeskotlin.designsystem.icons.ListOrdered
import dev.hermeskotlin.designsystem.icons.Mail
import dev.hermeskotlin.designsystem.icons.MapPin
import dev.hermeskotlin.designsystem.icons.Milestone
import dev.hermeskotlin.designsystem.icons.Palette
import dev.hermeskotlin.designsystem.icons.Phone
import dev.hermeskotlin.designsystem.icons.Scale
import dev.hermeskotlin.designsystem.icons.SquareStack
import dev.hermeskotlin.designsystem.icons.Star
import dev.hermeskotlin.ui.chat.hostOf
import dev.hermeskotlin.ui.chat.placeUri
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.seconds

/** A data card from a ```chart / ```timeline / ```progress / ```swatch / ```card fence, in its frame. */
@Composable
internal fun DataCardFence(card: ReplyDataCard, fence: ReplyFence) {
    val (title, icon) = dataCardTitle(card)
    // Wider than this a chart is only flatter.
    val large: (@Composable () -> Unit)? = if (card is ReplyDataCard.Chart) ({ Box(Modifier.widthIn(max = 880.dp)) { ChartView(card, tall = true) } }) else null
    FenceCardFrame(title, icon, fence.code, fence.language, fence.style, fullScreen = large) {
        DataCardBody(card)
    }
}

@Composable
internal fun dataCardTitle(card: ReplyDataCard): Pair<String, ImageVector> = when (card) {
    is ReplyDataCard.Chart -> card.title.ifEmpty { stringResource(Res.string.rcards_chart) } to Glyphs.ChartColumn
    is ReplyDataCard.Timeline -> card.title.ifEmpty { stringResource(Res.string.rcards_timeline) } to Glyphs.Milestone
    is ReplyDataCard.Progress -> card.title.ifEmpty { stringResource(Res.string.rcards_progress) } to Glyphs.ListOrdered
    is ReplyDataCard.Swatches -> stringResource(Res.string.rcards_swatches) to Glyphs.Palette
    is ReplyDataCard.Card -> card.title.ifEmpty { stringResource(Res.string.rcards_card) } to Glyphs.IdCard
    is ReplyDataCard.Stats -> card.title.ifEmpty { stringResource(Res.string.rcards_stats) } to Glyphs.SquareStack
    is ReplyDataCard.Steps -> card.title.ifEmpty { stringResource(Res.string.rcards_steps) } to Glyphs.ListOrdered
    is ReplyDataCard.Comparison -> card.title.ifEmpty { stringResource(Res.string.rcards_comparison) } to Glyphs.Scale
    is ReplyDataCard.Weather -> card.place.ifEmpty { stringResource(Res.string.rcards_weather) } to Glyphs.CloudSun
    is ReplyDataCard.Places -> card.title.ifEmpty { stringResource(Res.string.rcards_places) } to Glyphs.MapPin
    is ReplyDataCard.Contacts -> stringResource(Res.string.rcards_contacts) to Glyphs.Contact
}

/** The card's content alone, for a fence's frame or a tool result's card. */
@Composable
internal fun DataCardBody(card: ReplyDataCard) {
    when (card) {
        is ReplyDataCard.Chart -> ChartView(card)
        is ReplyDataCard.Timeline -> TimelineView(card)
        is ReplyDataCard.Progress -> ProgressView(card)
        is ReplyDataCard.Swatches -> SwatchesView(card)
        is ReplyDataCard.Card -> PlainCardView(card)
        is ReplyDataCard.Stats -> CardStats(card.stats.map { StatWords(it.value, it.label, it.delta, it.trend) })
        is ReplyDataCard.Steps -> StepsView(card)
        is ReplyDataCard.Comparison -> ComparisonView(card)
        is ReplyDataCard.Weather -> WeatherView(card)
        is ReplyDataCard.Places -> PlacesView(card)
        is ReplyDataCard.Contacts -> ContactsView(card)
    }
}

/** Whether [count] columns of at least [each] fit in [width], [gap] apart. Where they don't, the card stacks them. */
internal fun fitsSideBySide(width: Dp, count: Int, each: Dp, gap: Dp): Boolean =
    count > 0 && each * count + gap * (count - 1) <= width

// ── What happens when ────────────────────────────────────────────────────────────────────────────────────────────

/** The longest date that stands at a row's end; a longer one goes under its words. */
private const val DATE_ASIDE = 12

/**
 * The events down one rail of moons, their dates at the rows' ends. Where one date is long or the words get little room,
 * all of them go under their words instead, so the card keeps one shape from top to bottom.
 */
@Composable
private fun TimelineView(timeline: ReplyDataCard.Timeline) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val aside = timeline.events.all { it.date.length <= DATE_ASIDE } && (maxWidth - CardMarkColumn - CardMarkGap).atTextSize() >= 200.dp
        Column(Modifier.widthIn(max = CardRowsWidth)) {
            timeline.events.forEachIndexed { i, event ->
                CardRailRow(
                    first = i == 0,
                    last = i == timeline.events.lastIndex,
                    mark = { StateMoon(event.done) },
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f).alignByBaseline()) {
                            CardWords(event.text, color = Theme[colors][if (event.done == false) textSecondary else text])
                            if (!aside && event.date.isNotEmpty()) CardQuiet(event.date, Modifier.padding(top = 1.dp))
                        }
                        if (aside && event.date.isNotEmpty()) CardCaption(event.date, Modifier.alignByBaseline(), lines = 1)
                    }
                }
            }
        }
    }
}

/** What to do, one after the other: moons where the list says how far it has come, else the steps' numbers in the serif. */
@Composable
private fun StepsView(steps: ReplyDataCard.Steps) {
    val numbered = steps.steps.all { it.done == null }
    val number = with(LocalDensity.current) { 21.sp.toDp() }
    Column(Modifier.widthIn(max = CardRowsWidth)) {
        steps.steps.forEachIndexed { i, step ->
            CardRailRow(
                first = i == 0,
                last = i == steps.steps.lastIndex,
                mark = {
                    when {
                        numbered -> StepNumber(i + 1)
                        // In a list with states, a step without one simply hasn't begun.
                        step.done == null -> PhaseMark(0f, size = CardRailMark, tone = PhaseTone.Quiet)
                        else -> StateMoon(step.done)
                    }
                },
                modifier = Modifier.semantics(mergeDescendants = true) {},
                size = if (numbered) number else CardRailMark,
            ) {
                Column {
                    CardWords(step.title)
                    if (step.detail.isNotEmpty()) CardQuiet(step.detail, Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

/** How far things have come, a thin line each. One alone is what the card is about, so its figure stands large. */
@Composable
private fun ProgressView(progress: ReplyDataCard.Progress) {
    val only = progress.bars.singleOrNull()
    if (only != null) {
        Column(Modifier.widthIn(max = CardRowsWidth).semantics(mergeDescendants = true) {}) {
            CardFigure(only.shown)
            if (only.label.isNotEmpty()) CardQuiet(only.label, Modifier.padding(top = 4.dp))
            CardShareLine(only.fraction.toFloat(), Modifier.padding(top = 14.dp), thickness = 3.dp)
        }
    } else {
        Column(Modifier.widthIn(max = CardRowsWidth), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            progress.bars.forEach { CardShareRow(it.label, it.shown, it.fraction.toFloat(), thickness = 3.dp) }
        }
    }
}

// ── Colours ──────────────────────────────────────────────────────────────────────────────────────────────────────

/** The colours side by side as one strip, the way they'd be used, then each by name; a tap copies its value. */
@Composable
private fun SwatchesView(swatches: ReplyDataCard.Swatches) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val words = LocalDesignWords.current
    var copied by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(copied) {
        delay(1.6.seconds)
        copied = null
    }
    val edge = Theme[colors][strokeStrong]
    val strip = RoundedCornerShape(Theme[radii][radiusSmall])
    Column {
        // The colours are the reply's own, which is the point of them; the hairline keeps one like the pane's in sight.
        Row(Modifier.fillMaxWidth().height(76.dp).clip(strip).border(1.dp, edge, strip)) {
            swatches.swatches.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(Color(it.argb))) }
        }
        Column(Modifier.widthIn(max = CardRowsWidth).padding(top = 6.dp)) {
            swatches.swatches.forEachIndexed { i, swatch ->
                CardRow(
                    swatch.name.ifEmpty { swatch.hex },
                    mark = { Box(Modifier.size(16.dp).clip(CircleShape).background(Color(swatch.argb)).border(1.dp, edge, CircleShape)) },
                    end = {
                        if (copied == i) {
                            CardQuiet(words.copied)
                        } else if (swatch.name.isNotEmpty()) {
                            Text(swatch.hex, style = Theme[typography][code], color = Theme[colors][textSecondary])
                        }
                    },
                    onClickLabel = words.copy,
                ) {
                    scope.launch { clipboard.setClipEntry(plainTextClipEntry(swatch.hex)) }
                    copied = i
                }
            }
        }
    }
}

// ── One thing, or a choice of some ───────────────────────────────────────────────────────────────────────────────

@Composable
private fun PlainCardView(card: ReplyDataCard.Card) {
    val uris = LocalUriHandler.current
    Column {
        if (card.subtitle.isNotEmpty()) CardQuiet(card.subtitle, Modifier.padding(bottom = 6.dp))
        if (card.body.isNotEmpty()) CardProse(card.body, Modifier.padding(bottom = 6.dp))
        if (card.fields.isNotEmpty()) CardFacts(card.fields)
        card.url?.let { url -> CardOpenRow(Glyphs.ExternalLink, hostOf(url)) { runCatching { uris.openUri(url) } } }
    }
}

/**
 * The options next to each other where every one fits, else one under the other with a hairline between, so none waits
 * off the card's edge to be found.
 */
@Composable
private fun ComparisonView(comparison: ReplyDataCard.Comparison) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (fitsSideBySide(maxWidth.atTextSize(), comparison.options.size, each = 168.dp, gap = 28.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                comparison.options.forEach { ComparisonOption(it, Modifier.weight(1f)) }
            }
        } else {
            Column {
                comparison.options.forEachIndexed { i, option ->
                    if (i > 0) CardHairline(Modifier.padding(vertical = 16.dp))
                    ComparisonOption(option)
                }
            }
        }
    }
}

/** An option under its name in the serif, the one to take with a full moon; what speaks for it and against it as signs in quiet ink. */
@Composable
private fun ComparisonOption(option: ReplyDataCard.Option, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(option.name, style = Theme[typography][section], color = Theme[colors][text])
        if (option.picked) {
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                PhaseMark(1f, size = 10.dp)
                CardQuiet(stringResource(Res.string.rcards_recommended), color = Theme[colors][text])
            }
        }
        if (option.summary.isNotEmpty()) CardQuiet(option.summary, Modifier.padding(top = 4.dp))
        if (option.pros.isNotEmpty() || option.cons.isNotEmpty()) {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                option.pros.forEach { ComparisonPoint("+", it) }
                option.cons.forEach { ComparisonPoint("−", it) }
            }
        }
        if (option.facts.isNotEmpty()) CardFacts(option.facts, Modifier.padding(top = 6.dp))
    }
}

/** A point for or against: a second line starts under the first word, not under the sign. */
@Composable
private fun ComparisonPoint(sign: String, words: String) {
    Row(Modifier.semantics(mergeDescendants = true) {}) {
        CardQuiet(sign, Modifier.width(18.dp), color = Theme[colors][textTertiary])
        CardQuiet(words, Modifier.weight(1f), color = Theme[colors][text])
    }
}

// ── The weather ──────────────────────────────────────────────────────────────────────────────────────────────────

private val DEGREES = Regex("""[-−+]?\d+(?:[.,]\d+)?""")

/** The number in a temperature as it was written ("−3°", "18 °C"), for its place on the line. */
internal fun degrees(words: String): Float? = DEGREES.find(words)?.value?.replace('−', '-')?.replace(',', '.')?.toFloatOrNull()

/** The temperature large, the sky under it, and the days to come: beside it on a wide pane, under it on a phone. */
@Composable
private fun WeatherView(weather: ReplyDataCard.Weather) {
    val now: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.semantics(mergeDescendants = true) {}) {
            if (weather.now.isNotEmpty()) CardFigure(weather.now)
            if (weather.condition.isNotEmpty()) CardQuiet(weather.condition, Modifier.padding(top = 4.dp))
        }
    }
    val said = weather.now.isNotEmpty() || weather.condition.isNotEmpty()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        when {
            weather.days.isEmpty() -> now(Modifier)
            !said -> WeatherDays(weather.days)
            maxWidth.atTextSize() >= 520.dp -> Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                now(Modifier.weight(2f))
                WeatherDays(weather.days, Modifier.weight(5f))
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                now(Modifier)
                WeatherDays(weather.days)
            }
        }
    }
}

/** A day a row: from its low to its high on one line for the whole week, so a warm spell shows as a shift to the side. */
@Composable
private fun WeatherDays(days: List<ReplyDataCard.Day>, modifier: Modifier = Modifier) {
    val spans = remember(days) { days.map { day -> degrees(day.low)?.let { low -> degrees(day.high)?.let { high -> low to high } } } }
    val coldest = spans.mapNotNull { it?.first }.minOrNull() ?: 0f
    val warmest = spans.mapNotNull { it?.second }.maxOrNull() ?: 0f
    val drawn = spans.all { it != null } && warmest > coldest
    Column(modifier.widthIn(max = CardRowsWidth).fillMaxWidth()) {
        days.forEachIndexed { i, day ->
            if (i > 0) CardHairline()
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CardWords(day.day, lines = 1)
                CardQuiet(day.condition, Modifier.weight(1f), lines = 2)
                Degrees(day.low, quiet = true)
                if (drawn) {
                    val (low, high) = spans[i] ?: (coldest to coldest)
                    val width = warmest - coldest
                    CardRangeLine((low - coldest) / width, (high - coldest) / width, Modifier.width(64.dp))
                }
                Degrees(day.high, quiet = false)
            }
        }
    }
}

@Composable
private fun Degrees(words: String, quiet: Boolean) {
    // One width for all of them at any text size, so the lines between them start and end under each other.
    val width = with(LocalDensity.current) { 34.sp.toDp() }
    Text(
        words,
        style = Theme[typography][bodySmall].tabularFigures(),
        color = Theme[colors][if (quiet) textTertiary else text],
        textAlign = TextAlign.End,
        maxLines = 1,
        modifier = Modifier.widthIn(min = width),
    )
}

// ── Places and people ────────────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun PlacesView(places: ReplyDataCard.Places) {
    val uris = LocalUriHandler.current
    Column {
        places.places.forEach { place ->
            // A tap opens the place in the maps app (Android) or a maps search (desktop): nothing is fetched to draw it.
            CardRow(
                place.name,
                detail = place.address,
                note = place.note,
                mark = { CardMark(Glyphs.MapPin) },
                end = if (place.rating.isEmpty()) null else ({ Rating(place.rating) }),
            ) {
                runCatching { uris.openUri(placeUri(listOf(place.name, place.address).filter { it.isNotEmpty() }.joinToString(", "), geo = !isDesktop)) }
            }
        }
    }
}

/** How good a place is said to be, at its row's end. */
@Composable
internal fun Rating(words: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        UnstyledIcon(Glyphs.Star, contentDescription = null, tint = Theme[colors][textTertiary], modifier = Modifier.size(13.dp))
        Text(words, style = Theme[typography][bodySmall].tabularFigures(), color = Theme[colors][textSecondary])
    }
}

@Composable
private fun ContactsView(contacts: ReplyDataCard.Contacts) {
    val uris = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        contacts.people.forEach { person ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                World(person.name, size = 42.dp)
                Column(Modifier.weight(1f)) {
                    CardWords(person.name)
                    if (person.role.isNotEmpty()) CardQuiet(person.role)
                    // Each opens the phone's own app filled in; the user still presses Call or Send there.
                    person.phone?.let { CardOpenRow(Glyphs.Phone, it) { runCatching { uris.openUri("tel:" + it.filter { c -> c.isDigit() || c == '+' }) } } }
                    person.email?.let { CardOpenRow(Glyphs.Mail, it) { runCatching { uris.openUri("mailto:$it") } } }
                    person.url?.let { CardOpenRow(Glyphs.ExternalLink, hostOf(it)) { runCatching { uris.openUri(it) } } }
                }
            }
        }
    }
}
