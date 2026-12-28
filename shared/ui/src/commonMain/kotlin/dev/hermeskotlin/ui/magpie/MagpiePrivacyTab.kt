package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.PrivacyApp
import dev.hermeskotlin.core.magpie.PrivacyFoundBy
import dev.hermeskotlin.core.magpie.PrivacyMore
import dev.hermeskotlin.core.magpie.PrivacyRange
import dev.hermeskotlin.core.magpie.PrivacyReply
import dev.hermeskotlin.core.magpie.PrivacySetup
import dev.hermeskotlin.core.magpie.PrivacyTotals
import dev.hermeskotlin.core.magpie.PrivacyTrend
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.privacyDate
import dev.hermeskotlin.core.magpie.privacyKindSlices
import dev.hermeskotlin.core.magpie.privacyTrendOf
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.Beside
import dev.hermeskotlin.designsystem.icons.ExternalLink
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.admin.LunaHermesStat
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.lunaRowWords
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

// The Privacy tab: what Magpie masked (swapped for placeholders) before a request left for an AI vendor. It leads with how
// many values that was and the days they came on, says which never came back and shows masking in the text itself; then who
// and what it was for, at which hours, and how it is set up. Counts and kinds only: the plugin never passes a masked value
// on, and nothing here shows one.

/** How many providers the list starts with. */
private const val PROVIDERS_FIRST = 7

/** What a masked name looks like to a vendor, and in a reply where it was never put back. */
private const val PLACEHOLDER = "{{PERSON_…}}"

/** The Privacy tab. */
@OptIn(ExperimentalTime::class)
@Composable
internal fun MagpiePrivacyTab() {
    var range by rememberSaveable { mutableStateOf(PrivacyRange.Week) }
    val query = mapOf("days" to range.days.toString())
    val load = rememberMagpie("privacy", query) { it.decodeMagpie<PrivacyReply>() }
    val moreLoad = rememberMagpie("privacy-more", query) { it.decodeMagpie<PrivacyMore>() }
    // A new range keeps the last one's numbers on screen until its own arrive.
    var last by remember { mutableStateOf<PrivacyReply?>(null) }
    var lastMore by remember { mutableStateOf<PrivacyMore?>(null) }
    load.value?.let { last = it }
    moreLoad.value?.let { lastMore = it }
    val hourNow = localMoment(Clock.System.now().toEpochMilliseconds()).hour
    MagpieLoaded(load.copy(value = load.value ?: last), Modifier.fillMaxSize()) { reply ->
        MagpiePrivacyView(
            reply = reply,
            more = (moreLoad.value ?: lastMore)?.takeIf { it.grid != null },
            range = range,
            onRange = { range = it },
            notes = load.notes,
            moreNotes = moreLoad.notes,
            moreError = moreLoad.error,
            hourNow = hourNow,
            updating = load.loading || load.value == null,
            onRetry = load.retry,
        )
    }
}

/**
 * The tab drawn from decoded replies: [reply] the summary, [more] the day-by-hour grid and trends (null while it's
 * read or when it couldn't be), [hourNow] the local hour, so today's later hours show as not yet known.
 */
@Composable
internal fun MagpiePrivacyView(
    reply: PrivacyReply,
    more: PrivacyMore? = null,
    range: PrivacyRange = PrivacyRange.Week,
    onRange: (PrivacyRange) -> Unit = {},
    notes: List<String> = emptyList(),
    moreNotes: List<String> = emptyList(),
    moreError: String? = null,
    hourNow: Int? = null,
    updating: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    val totals = reply.totals
    val setup = reply.setup
    val trend = privacyTrendOf(more, range.days)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 792.dp
        MagpieTabScroll {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MagpieChoices(PrivacyRange.entries, range, onRange, {
                    stringResource(if (it == PrivacyRange.Week) Res.string.magpie_privacy_range_7 else Res.string.magpie_privacy_range_30)
                })
                val covers = stringResource(Res.string.moon_magpiea_privacy_covers, range.days)
                if (updating) MagpieQuiet(covers + ", " + stringResource(Res.string.magpie_privacy_updating)) else MagpieCovers(covers, reply.fetchedAt)
            }
            if (totals == null) {
                PrivacyUnreadable(notes, onRetry)
            } else {
                MagpieNotes(notes)
                // With masking off every number under this is a record of before, so that comes first.
                if (setup != null && setup.off) MagpieNotice(stringResource(Res.string.magpie_privacy_nothing_is_masked), MagpieTone.Warn)
                if (wide) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MagpieColumnAir)) {
                        Column(Modifier.weight(1.6f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                            PrivacyLead(reply, totals, more, trend)
                            PrivacyAfter(totals, more, trend)
                            PrivacyApps(reply, totals, more, trend, range.days)
                            PrivacyWhen(reply, more, hourNow, moreNotes, moreError)
                            if (setup != null) PrivacySetUp(setup, reply.dashboardUrl)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MagpieGap)) {
                            PrivacyMasked(reply)
                            PrivacyProviders(reply, totals)
                            PrivacyFound(reply.by)
                        }
                    }
                } else {
                    PrivacyLead(reply, totals, more, trend)
                    PrivacyAfter(totals, more, trend)
                    PrivacyMasked(reply)
                    PrivacyApps(reply, totals, more, trend, range.days)
                    PrivacyWhen(reply, more, hourNow, moreNotes, moreError)
                    PrivacyProviders(reply, totals)
                    PrivacyFound(reply.by)
                    if (setup != null) PrivacySetUp(setup, reply.dashboardUrl)
                }
                val since = magpieDay(reply.since)
                TrafficFootnote(
                    listOfNotNull(
                        stringResource(Res.string.magpie_privacy_counts_only),
                        if (since.isBlank()) null else stringResource(Res.string.magpie_privacy_records_since, since),
                    ).joinToString(" "),
                )
            }
        }
    }
}

/** The numbers couldn't be read: that, why, and a way to ask again. */
@Composable
private fun PrivacyUnreadable(notes: List<String>, onRetry: (() -> Unit)?) {
    val why = notes.joinToString("\n").ifBlank { stringResource(Res.string.magpie_privacy_no_answer) }
    MagpieNotice(
        stringResource(Res.string.magpie_privacy_unreadable) + "\n" + why,
        MagpieTone.Warn,
        action = if (onRetry == null) null else ({ MagpieLink(stringResource(Res.string.magpie_retry), onRetry) }),
    )
}

// ── days, hours and before ──────────────────────────────────────────────────────────────────

/** A day as its short weekday and date: "Mon 14". */
private fun privacyDayName(day: String): String {
    val d = privacyDate(day) ?: return day
    return TimeWords.current.weekdaysShort[d.weekday - 1] + " " + d.day
}

private fun privacyHour(h: Int): String = h.toString().padStart(2, '0') + ":00"

/**
 * How [now] compares with the period [before]: how much more or less a day, or simply what it was where both are so small that
 * a percentage would only alarm. Null with nothing to compare.
 */
@Composable
private fun privacyCompared(trend: PrivacyTrend?, now: Long, before: Long?): String? {
    if (trend == null || before == null) return null
    if (trend.small(now, before)) {
        return if (trend.full) stringResource(Res.string.magpie_privacy_was, magpieCount(before))
        else stringResource(Res.string.magpie_privacy_was_in_days, magpieCount(before), trend.beforeDays)
    }
    val change = trend.change(now, before) ?: return null
    return when {
        abs(change) < 0.02 -> stringResource(Res.string.moon_magpiea_privacy_day_same)
        change > 0 -> stringResource(Res.string.moon_magpiea_privacy_day_more, magpieChangeSize(change))
        else -> stringResource(Res.string.moon_magpiea_privacy_day_less, magpieChangeSize(change))
    }
}

/**
 * One part of what was masked (a kind, an app, a provider, a way it was found): how much it was, a thin line lit to its share
 * of [total] with [said] after that share, and [words] under it. With its [days], how it went over them at the far end.
 */
@Composable
private fun PrivacyPart(
    name: String,
    n: Long,
    total: Long,
    said: List<String> = emptyList(),
    words: String = "",
    color: Color = Theme[colors][accent],
    days: List<Long>? = null,
) {
    val share = if (total > 0) n.toDouble() / total else 0.0
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            MagpieShareLines(name, magpieCount(n), share, (listOf(magpiePercent(share)) + said).joinToString(", "), color)
            if (words.isNotBlank()) Text(words, style = Theme[typography][caption].magpieFigures(), color = Theme[colors][textTertiary])
        }
        if (days != null) MagpieSparkline(days.map { it.toDouble() }, Modifier.width(PRIVACY_DAYS_WIDE), color, height = 26.dp)
    }
}

/** How wide an app's days are drawn at the end of its row. */
private val PRIVACY_DAYS_WIDE = 120.dp

// ── the period, and what became of the values ───────────────────────────────────────────────

/**
 * How many private values were taken out of the period's requests, as the tab's one large figure, and the days they came on as
 * its one chart. A tapped day takes the figure and the words under it over, until it is tapped again.
 */
@Composable
private fun PrivacyLead(reply: PrivacyReply, totals: PrivacyTotals, more: PrivacyMore?, trend: PrivacyTrend?) {
    if (totals.n <= 0) {
        MagpieSentence(stringResource(Res.string.magpie_privacy_nothing_masked), Modifier.padding(top = 8.dp))
        return
    }
    val series = reply.series
    val hermes = reply.hermes
    var picked by remember(reply) { mutableStateOf<Int?>(null) }
    val day = picked?.let { series.getOrNull(it) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LunaHermesStat(
                magpieCount(if (day != null) day.n else totals.n),
                if (day != null) {
                    stringResource(Res.string.moon_magpiea_privacy_taken_on, magpieDay(day.day))
                } else {
                    pluralStringResource(Res.plurals.moon_magpiea_privacy_taken_out, totals.requests.toInt(), magpieCount(totals.requests))
                },
                big = true,
            )
            MagpieQuiet(
                if (day != null) {
                    listOf(
                        stringResource(Res.string.moon_magpiea_privacy_of_them, magpieCount(day.distinct)),
                        stringResource(Res.string.magpie_privacy_in_requests, magpieCount(day.requests)),
                    ).joinToString(", ")
                } else {
                    listOfNotNull(
                        stringResource(Res.string.moon_magpiea_privacy_of_them, magpieCount(totals.distinct)),
                        if (hermes == null || hermes.n <= 0) stringResource(Res.string.moon_magpiea_privacy_none_from_hermes)
                        else stringResource(Res.string.moon_magpiea_privacy_from_hermes, magpieCount(hermes.n), magpiePercent(hermes.n.toDouble() / totals.n)),
                        privacyCompared(trend, totals.n, more?.previous?.n),
                    ).joinToString(", ")
                },
            )
        }
        if (series.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_privacy_no_daily))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MagpieChart(
                    values = series.map { it.n.toDouble() },
                    name = { magpieCount(series[it].n) + ", " + magpieDay(series[it].day) },
                    ends = listOf(magpieDay(series.first().day), magpieDay(series.last().day)).distinct(),
                    description = stringResource(Res.string.magpie_privacy_daily_title),
                    selected = picked,
                    onSelect = { picked = it },
                )
                MagpieQuiet(stringResource(if (day != null) Res.string.moon_magpiea_traffic_day_back else Res.string.moon_magpiea_privacy_tap_day))
            }
        }
    }
}

/** What became of the values once they were out: how many a reply never got back, and how many requests didn't leave at all. */
@Composable
private fun PrivacyAfter(totals: PrivacyTotals, more: PrivacyMore?, trend: PrivacyTrend?) {
    val back = totals.putBackShare
    if (back == null && totals.blocked <= 0) return
    Column(Modifier.padding(top = 8.dp)) {
        if (back != null) {
            val lost = totals.notPutBack
            val line = listOfNotNull(
                privacyCompared(trend, lost, more?.previous?.notPutBack),
                stringResource(Res.string.magpie_privacy_put_back, magpieCount(totals.putBack)) + " (" + magpiePercent(back) + ")",
            ).joinToString(", ")
            if (lost > 0) {
                MagpieState(pluralStringResource(Res.plurals.moon_magpiea_privacy_never_back, lost.toInt(), magpieCount(lost)), line = line, tone = MagpieTone.Warn)
            } else {
                MagpieState(stringResource(Res.string.moon_magpiea_privacy_all_back), line = line)
            }
        }
        if (totals.blocked > 0) {
            MagpieState(pluralStringResource(Res.plurals.moon_magpiea_privacy_held, totals.blocked.toInt(), magpieCount(totals.blocked)), tone = MagpieTone.Warn)
        }
    }
}

// ── what was masked ─────────────────────────────────────────────────────────────────────────

/** What masking does to a text, then the kinds of values it was done to. Secrets have the stronger lines, and say what they are. */
@Composable
private fun PrivacyMasked(reply: PrivacyReply) {
    val kinds = remember(reply) { privacyKindSlices(reply.kinds) }
    val total = kinds.sumOf { it.n }
    MagpieCard(title = stringResource(Res.string.magpie_privacy_kinds_title)) {
        PrivacySpecimen()
        Column {
            kinds.forEach { kind ->
                PrivacyPart(
                    if (kind.rest) stringResource(Res.string.magpie_privacy_everything_else) else kind.label,
                    kind.n,
                    total,
                    listOfNotNull(
                        if (kind.rest) null else stringResource(Res.string.moon_magpiea_privacy_n_different, magpieCount(kind.distinct)),
                        if (kind.secret) stringResource(Res.string.magpie_privacy_secret) else null,
                    ),
                    color = if (kind.rest) trafficOtherColor() else privacyLine(kind.secret),
                )
            }
        }
    }
}

/** A part's line: in the page's full light for the ones that matter most in their list, a step back for the others. */
@Composable
private fun privacyLine(matters: Boolean): Color = (if (matters) MagpieTone.Accent else MagpieTone.Neutral).color()

/**
 * Masking in the text itself: a sentence as one writes it and as the vendor reads it, what was swapped marked in both. Only
 * counts ever come from Magpie, so the sentence is made up.
 */
@Composable
private fun PrivacySpecimen() {
    val sentence = stringResource(Res.string.moon_magpiea_privacy_sample)
    val ink = Theme[colors][accent]
    val serif = Theme[typography][section]
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            MagpieLabel(stringResource(Res.string.moon_magpiea_privacy_you_write), maxLines = 2)
            MagpieMarked(magpieMarkIn(sentence, stringResource(Res.string.moon_magpiea_privacy_sample_name), ink), style = serif, color = Theme[colors][text])
        }
        Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            MagpieLabel(stringResource(Res.string.moon_magpiea_privacy_vendor_reads), maxLines = 2)
            MagpieMarked(magpieMarkIn(sentence, PLACEHOLDER, ink, code = true), style = serif, color = Theme[colors][textSecondary])
        }
        MagpieMarked(magpieMarkIn(stringResource(Res.string.magpie_privacy_intro), PLACEHOLDER, null, code = true), style = Theme[typography][bodySmall])
    }
}

// ── for whom ────────────────────────────────────────────────────────────────────────────────

/**
 * Each app with what was masked for it, against the period before, and how many of its requests were looked through; where there
 * is room, how it went over the days too. Before the trends are read, only how much each had.
 */
@Composable
private fun PrivacyApps(reply: PrivacyReply, totals: PrivacyTotals, more: PrivacyMore?, trend: PrivacyTrend?, days: Int) {
    val apps = more?.apps.orEmpty()
    val mine = stringResource(Res.string.magpie_privacy_hermes)
    MagpieCard(title = stringResource(Res.string.magpie_privacy_apps_title), subtitle = stringResource(Res.string.magpie_privacy_apps_hint, reply.hermesName)) {
        when {
            apps.isNotEmpty() -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                val room = maxWidth >= 480.dp
                Column {
                    if (room) {
                        Text(
                            stringResource(Res.string.magpie_privacy_col_days, days),
                            style = Theme[typography][caption],
                            color = Theme[colors][textTertiary],
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    apps.forEach { app ->
                        PrivacyPart(
                            app.name,
                            app.n,
                            totals.n,
                            listOfNotNull(if (app.hermes) mine else null, privacyAppCompared(app, trend)),
                            words = listOfNotNull(
                                if (app.looked > 0) stringResource(Res.string.moon_magpiea_privacy_checked, magpieCount(app.looked), magpiePercent(app.maskedShare)) else null,
                                if (app.rules > 0) stringResource(Res.string.magpie_privacy_rules_alone_n, magpieCount(app.rules)) else null,
                            ).joinToString(", "),
                            color = privacyLine(app.hermes),
                            days = if (room) app.series else null,
                        )
                    }
                }
            }
            reply.clients.isNotEmpty() -> Column {
                reply.clients.forEach { PrivacyPart(it.name, it.n, totals.n, if (it.hermes) listOf(mine) else emptyList(), color = privacyLine(it.hermes)) }
            }
            else -> MagpieEmpty(stringResource(Res.string.magpie_privacy_no_apps))
        }
    }
}

/** How an app compares with the period before; one that had nothing masked then is new, and one nobody knew then says nothing. */
@Composable
private fun privacyAppCompared(app: PrivacyApp, trend: PrivacyTrend?): String? =
    if (app.before == 0L) stringResource(Res.string.magpie_privacy_new).takeIf { app.n > 0 } else privacyCompared(trend, app.n, app.before)

/** The vendors that would have seen the values. */
@Composable
private fun PrivacyProviders(reply: PrivacyReply, totals: PrivacyTotals) {
    val providers = remember(reply) { reply.providers.sortedByDescending { it.n } }
    var all by remember { mutableStateOf(false) }
    val more = if (all) 0 else providers.size - PROVIDERS_FIRST
    MagpieCard(title = stringResource(Res.string.magpie_privacy_providers_title), subtitle = stringResource(Res.string.magpie_privacy_providers_hint)) {
        if (providers.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_privacy_no_providers))
        } else {
            Column {
                providers.take(if (all) providers.size else PROVIDERS_FIRST).forEach { PrivacyPart(it.name, it.n, totals.n) }
                if (more > 0) MagpieLink(pluralStringResource(Res.plurals.magpie_privacy_more_providers, more, more), { all = true })
            }
        }
    }
}

/** How Magpie came upon the different values, and what each way means. */
@Composable
private fun PrivacyFound(by: PrivacyFoundBy) {
    MagpieCard(title = stringResource(Res.string.magpie_privacy_found_title), subtitle = stringResource(Res.string.magpie_privacy_found_hint)) {
        if (by.total <= 0) {
            MagpieEmpty(stringResource(Res.string.magpie_privacy_no_detections))
        } else {
            Column {
                PrivacyPart(stringResource(Res.string.magpie_privacy_found_known), by.known, by.total, words = stringResource(Res.string.magpie_privacy_found_known_hint))
                PrivacyPart(stringResource(Res.string.magpie_privacy_found_model), by.model, by.total, words = stringResource(Res.string.magpie_privacy_found_model_hint))
                PrivacyPart(stringResource(Res.string.magpie_privacy_found_rule), by.rule, by.total, words = stringResource(Res.string.magpie_privacy_found_rule_hint))
            }
        }
    }
}

// ── when ────────────────────────────────────────────────────────────────────────────────────

/** The hours masking comes at: day by day, or, where that couldn't be read ([error]), the hours of all the days together. */
@Composable
private fun PrivacyWhen(reply: PrivacyReply, more: PrivacyMore?, hourNow: Int?, notes: List<String>, error: String?) {
    if (more != null) {
        PrivacyDays(more, hourNow)
        if (notes.isNotEmpty()) MagpieNotice(stringResource(Res.string.magpie_privacy_partly_read, notes.joinToString(", ")), MagpieTone.Neutral)
    } else {
        if (reply.hours.size == 24) PrivacyHours(reply.hours)
        if (error != null) MagpieNotice(stringResource(Res.string.magpie_privacy_more_failed, error), MagpieTone.Neutral)
    }
}

/** Every hour of the period as a dot, and in words the busiest of them, or the one tapped in its place. */
@Composable
private fun PrivacyDays(more: PrivacyMore, hourNow: Int?) {
    val days = more.grid.orEmpty()
    val cells = remember(more, hourNow) { more.cells(hourNow) }
    val dots = remember(cells) { cells.map { hours -> hours.map { it?.toDouble() } } }
    var picked by remember(more) { mutableStateOf<Pair<Int, Int>?>(null) }
    val title = stringResource(Res.string.magpie_privacy_heatmap_title)
    MagpieCard(title = title, subtitle = stringResource(Res.string.moon_magpiea_privacy_when_hint)) {
        if (days.isEmpty()) {
            MagpieEmpty(stringResource(Res.string.magpie_privacy_no_daily))
        } else {
            MagpieHours(rows = dots, names = days.map { privacyDayName(it.day) }, description = title, picked = picked, onPick = { picked = it })
            val at = picked
            val peak = more.peak?.takeIf { it.n > 0 }
            val said = when {
                at != null -> stringResource(
                    Res.string.moon_magpiea_privacy_hour,
                    privacyDayName(days[at.first].day),
                    privacyHour(at.second),
                    magpieCount(cells[at.first][at.second] ?: 0L),
                )
                peak != null -> stringResource(Res.string.moon_magpiea_privacy_busiest, privacyDayName(peak.day), privacyHour(peak.hour), magpieCount(peak.n))
                else -> null
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (said != null) Text(said, style = Theme[typography][bodySmall].magpieFigures(), color = Theme[colors][if (at != null) text else textSecondary])
                if (days.any { !it.known }) MagpieQuiet(stringResource(Res.string.moon_magpiea_privacy_when_unknown))
            }
        }
    }
}

/** The day's [hours], all days of the period together. */
@Composable
private fun PrivacyHours(hours: List<Long>) {
    var picked by remember(hours) { mutableStateOf<Int?>(null) }
    val title = stringResource(Res.string.magpie_privacy_hours_title)
    MagpieCard(title = title, subtitle = stringResource(Res.string.magpie_privacy_hours_hint)) {
        MagpieChart(
            values = hours.map { it.toDouble() },
            name = { magpieCount(hours[it]) + ", " + privacyHour(it) },
            ends = listOf(privacyHour(0), privacyHour(23)),
            description = title,
            height = 84.dp,
            selected = picked,
            onSelect = { picked = it },
        )
    }
}

// ── how it is set up ────────────────────────────────────────────────────────────────────────

/** One thing about how masking is set up: how it stands ([tone]), its [name], what it is set to ([value]) and [words] on what that means. */
private class PrivacyFact(val tone: MagpieTone, val name: String, val value: String, val words: String)

/** How masking is set up, to read: Magpie's own page is where it changes. */
@Composable
private fun PrivacySetUp(setup: PrivacySetup, url: String) {
    val uri = LocalUriHandler.current
    MagpieCard(title = stringResource(Res.string.magpie_privacy_setup_title), subtitle = stringResource(Res.string.magpie_privacy_setup_hint)) {
        TrafficGrid(privacyFacts(setup), minWidth = 260.dp, maxPerRow = 2, spacing = 28.dp, rowSpacing = 0.dp) { fact, modifier -> PrivacyFactRow(fact, modifier) }
        if (url.isNotBlank()) {
            MagpieLink(
                stringResource(Res.string.magpie_privacy_open_in_magpie),
                { runCatching { uri.openUri(url.trimEnd('/') + "/?view=masking") } },
                icon = Glyphs.ExternalLink,
            )
        }
    }
}

/** A [fact] with its small moon before its name and what it is set to at the far end, or under the name where both don't fit. */
@Composable
private fun PrivacyFactRow(fact: PrivacyFact, modifier: Modifier = Modifier) {
    val first = with(LocalDensity.current) { lunaRowWords.lineHeight.toDp() }
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
        Box(Modifier.width(MagpieStateWords).height(first), contentAlignment = Alignment.CenterStart) { MagpieDot(fact.tone) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Beside(
                start = { Text(fact.name, style = lunaRowWords, color = Theme[colors][text]) },
                end = { Text(fact.value, style = lunaRowWords.copy(fontWeight = FontWeight.Normal), color = Theme[colors][textSecondary]) },
            )
            if (fact.words.isNotBlank()) MagpieQuiet(fact.words)
        }
    }
}

/** What is on has a lit moon and what is off a dark one; copper is for what lets text through that one may think is masked. */
@Composable
private fun privacyFacts(s: PrivacySetup): List<PrivacyFact> {
    val masked = stringResource(Res.string.magpie_privacy_masked)
    val off = stringResource(Res.string.magpie_privacy_off)
    val warns = stringResource(Res.string.magpie_privacy_action_warn)
    val blocks = stringResource(Res.string.magpie_privacy_action_block)
    val reader = s.images.reader
    val lists = listOfNotNull(
        if (s.words > 0) pluralStringResource(Res.plurals.magpie_privacy_masked_words, s.words.toInt(), s.words.toInt()) else null,
        if (s.allow > 0) pluralStringResource(Res.plurals.magpie_privacy_exceptions, s.allow.toInt(), s.allow.toInt()) else null,
        if (s.rules > 0) pluralStringResource(Res.plurals.magpie_privacy_custom_rules, s.rules.toInt(), s.rules.toInt()) else null,
    )
    return listOf(
        PrivacyFact(
            privacyTone(s.secrets),
            stringResource(Res.string.magpie_privacy_secrets),
            if (s.secrets) masked else off,
            stringResource(Res.string.magpie_privacy_secrets_sub),
        ),
        PrivacyFact(
            privacyTone(s.personal),
            stringResource(Res.string.magpie_privacy_personal),
            if (s.personal) masked else off,
            stringResource(Res.string.magpie_privacy_personal_sub),
        ),
        PrivacyFact(
            privacyTone(s.model.on),
            stringResource(Res.string.magpie_privacy_model),
            if (s.model.on) s.model.name.ifBlank { stringResource(Res.string.magpie_privacy_on) } else off,
            if (s.model.on) {
                listOfNotNull(
                    if (s.model.device.isNotBlank()) stringResource(Res.string.magpie_privacy_runs_on, s.model.device) else null,
                    if (s.model.auto) stringResource(Res.string.magpie_privacy_started_when_needed) else null,
                ).joinToString(", ")
            } else {
                stringResource(Res.string.magpie_privacy_model_off_sub)
            },
        ),
        PrivacyFact(
            if (s.images.on && reader.isBlank()) MagpieTone.Warn else privacyTone(s.images.on),
            stringResource(Res.string.magpie_privacy_images),
            when {
                !s.images.on -> off
                reader.isBlank() -> stringResource(Res.string.magpie_privacy_images_no_reader)
                else -> stringResource(Res.string.magpie_privacy_images_read)
            },
            if (s.images.on) {
                listOfNotNull(
                    reader.takeIf { it.isNotBlank() },
                    if (s.images.strict) stringResource(Res.string.magpie_privacy_images_strict) else null,
                ).joinToString(", ")
            } else {
                stringResource(Res.string.magpie_privacy_images_off_sub)
            },
        ),
        PrivacyFact(
            privacyTone(lists.isNotEmpty()),
            stringResource(Res.string.magpie_privacy_lists),
            lists.joinToString(", ").ifBlank { stringResource(Res.string.magpie_privacy_none) },
            stringResource(Res.string.magpie_privacy_lists_sub),
        ),
        PrivacyFact(
            privacyTone(!s.off),
            stringResource(Res.string.magpie_privacy_when_found),
            if (s.actions.isEmpty()) {
                stringResource(Res.string.magpie_privacy_every_kind_masked)
            } else {
                s.actions.joinToString(", ") { it.kind + " " + when (it.action) { "block" -> blocks; "warn" -> warns; else -> it.action } }
            },
            stringResource(Res.string.magpie_privacy_when_found_sub),
        ),
        PrivacyFact(
            privacyTone(s.routeTo.isNotBlank()),
            stringResource(Res.string.magpie_privacy_instead),
            s.routeTo.ifBlank { off },
            stringResource(if (s.routeTo.isNotBlank()) Res.string.magpie_privacy_instead_on_sub else Res.string.magpie_privacy_instead_off_sub),
        ),
        PrivacyFact(
            if (s.unmasked.isEmpty()) MagpieTone.Good else MagpieTone.Warn,
            stringResource(Res.string.magpie_privacy_unmasked),
            if (s.unmasked.isEmpty()) stringResource(Res.string.magpie_privacy_no_provider) else s.unmasked.joinToString(", "),
            stringResource(Res.string.magpie_privacy_unmasked_sub),
        ),
    )
}

private fun privacyTone(on: Boolean): MagpieTone = if (on) MagpieTone.Good else MagpieTone.Neutral
