package dev.hermeskotlin.ui.magpie

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.magpie.MagpieVoiceBurn
import dev.hermeskotlin.core.magpie.MagpieVoiceChart
import dev.hermeskotlin.core.magpie.MagpieVoiceFilter
import dev.hermeskotlin.core.magpie.MagpieVoiceHermes
import dev.hermeskotlin.core.magpie.MagpieVoiceModels
import dev.hermeskotlin.core.magpie.MagpieVoiceNote
import dev.hermeskotlin.core.magpie.MagpieVoiceProvider
import dev.hermeskotlin.core.magpie.MagpieVoiceReply
import dev.hermeskotlin.core.magpie.MagpieVoiceRequests
import dev.hermeskotlin.core.magpie.MagpieVoiceSide
import dev.hermeskotlin.core.magpie.MagpieVoiceStatus
import dev.hermeskotlin.core.magpie.MagpieVoiceWho
import dev.hermeskotlin.core.magpie.decodeMagpie
import dev.hermeskotlin.core.magpie.magpieVoiceAny
import dev.hermeskotlin.core.magpie.magpieVoiceBurn
import dev.hermeskotlin.core.magpie.magpieVoiceChart
import dev.hermeskotlin.core.magpie.magpieVoiceDefaultWho
import dev.hermeskotlin.core.magpie.magpieVoiceMatching
import dev.hermeskotlin.core.magpie.magpieVoiceMillis
import dev.hermeskotlin.core.magpie.magpieVoiceNextReset
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.World
import dev.hermeskotlin.designsystem.components.WorldMark
import dev.hermeskotlin.designsystem.danger
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.ListFilter
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.ui.chat.LunaSheetTitle
import dev.hermeskotlin.ui.components.ListSkeleton
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.fill
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.resources.*
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How many providers the list opens with; the rest come with a tap. */
private const val VOICE_FIRST = 12

/** How many of a provider's own numbers its line tells. */
private const val NUMBERS_TOLD = 2

/** Up to how many letters a provider's note stands at the end of its line; a longer one is a sentence under it. */
private const val FEW_LETTERS = 24

/** The Voice tab: how long the credit lasts with each voice provider, what went through them, and how Hermes hears and speaks. */
@Composable
internal fun MagpieVoiceTab() {
    val load = rememberMagpie("voice", every = 5.minutes) { it.decodeMagpie<MagpieVoiceReply>() }
    MagpieLoaded(load, skeleton = { ListSkeleton() }) { reply -> MagpieVoiceView(reply, notes = load.notes, fetchedAt = load.fetchedAt) }
}

/** The Voice tab drawn from its [reply], at [now]. */
@Composable
internal fun MagpieVoiceView(
    reply: MagpieVoiceReply,
    notes: List<String> = emptyList(),
    fetchedAt: String? = null,
    now: Instant = Clock.System.now(),
    initialFilter: MagpieVoiceFilter = MagpieVoiceFilter.All,
) {
    val usage = reply.usage
    if (reply.providers.isEmpty() && reply.models.total == 0 && reply.hermes == null && reply.requests == null && !usage.magpieVoiceAny) {
        HandbookNothing(MagpieTab.Voice, stringResource(Res.string.magpie_voice_no_providers), over = { MagpieNotes(notes) })
        return
    }
    // What the reader picks is kept out here: a window that grows wide enough for two columns composes both of them anew.
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    var all by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var asked by rememberSaveable { mutableStateOf<MagpieVoiceWho?>(null) }
    val who = asked ?: usage.magpieVoiceDefaultWho()
    var day by remember(usage.days, who) { mutableStateOf<Int?>(null) }
    var kinds by remember { mutableStateOf(emptySet<MagpieVoiceFilter>()) }
    val nowMs = now.toEpochMilliseconds()
    MagpieTabScroll {
        MagpieNotes(notes)
        VoiceLead(reply.providers, nowMs)
        MagpieColumns(
            left = {
                if (reply.providers.isNotEmpty()) {
                    VoiceProviders(reply.providers, filter, { filter = it }, all, { all = !all }, nowMs) { open = it }
                }
                VoiceDays(reply, who, { asked = it }, day, { day = it })
            },
            right = {
                VoiceSetup(reply.hermes)
                VoiceRequests(reply.requests)
                VoiceModels(reply.models, kinds) { kinds = if (it in kinds) kinds - it else kinds + it }
            },
        )
        MagpieUpdated(fetchedAt, Modifier.padding(horizontal = HandbookInset, vertical = 6.dp))
    }
    HandbookSheet(reply.providers.firstOrNull { it.id == open }, onDismiss = { open = null }) { MagpieVoiceProviderPage(it, nowMs) }
}

@Composable
private fun voiceFilterLabel(filter: MagpieVoiceFilter): String = stringResource(
    when (filter) {
        MagpieVoiceFilter.All -> Res.string.magpie_voice_filter_all
        MagpieVoiceFilter.Speech -> Res.string.magpie_voice_service_speech
        MagpieVoiceFilter.Transcription -> Res.string.magpie_voice_service_transcription
        MagpieVoiceFilter.Realtime -> Res.string.magpie_voice_filter_realtime
    },
)

/** What a provider does, as words within a line. */
@Composable
private fun voiceService(service: String): String = when (service) {
    "speech" -> stringResource(Res.string.moon_magpieb_voice_speech)
    "transcription" -> stringResource(Res.string.moon_magpieb_voice_transcription)
    "realtime" -> stringResource(Res.string.moon_magpieb_voice_realtime)
    "agent" -> stringResource(Res.string.moon_magpieb_voice_agent)
    else -> service
}

@Composable
private fun voiceStatusLabel(status: MagpieVoiceStatus): String = stringResource(
    when (status) {
        MagpieVoiceStatus.Bad -> Res.string.magpie_voice_status_bad
        MagpieVoiceStatus.Warn -> Res.string.magpie_voice_status_warn
        MagpieVoiceStatus.Empty -> Res.string.magpie_voice_status_empty
        MagpieVoiceStatus.Error -> Res.string.magpie_voice_status_error
        MagpieVoiceStatus.Ok -> Res.string.magpie_voice_status_ok
        MagpieVoiceStatus.Info -> Res.string.magpie_voice_status_info
        MagpieVoiceStatus.Unknown -> Res.string.magpie_voice_status_unknown
        MagpieVoiceStatus.None -> Res.string.magpie_voice_status_none
    },
)

/** A credit amount: whole numbers compact ("12.4K"), others with one decimal. */
private fun voiceAmount(v: Double?): String = when {
    v == null || !v.isFinite() -> "—"
    v == floor(v) -> magpieCount(v.toLong())
    else -> magpieFixed(v, 1)
}

/** The day of a time, in the order and the words of the reader's language: "Dec 17". */
private fun voiceDay(ms: Long, words: TimeWords = TimeWords.current): String = localMoment(ms).let { fill(words.monthDay, words.monthsShort[it.month - 1], it.day) }

/** "in 3 d 4 h", or "now" for what is due. */
@Composable
private fun voiceUntil(ms: Long, nowMs: Long): String =
    if (ms > nowMs) stringResource(Res.string.magpie_in, magpieDuration((ms - nowMs).toDouble())) else stringResource(Res.string.magpie_now)

/** Broken or used up, running low (or about to at its pace), or neither. */
private fun voiceTone(p: MagpieVoiceProvider, burn: MagpieVoiceBurn?): MagpieTone = when {
    p.state.bad -> MagpieTone.Bad
    p.state == MagpieVoiceStatus.Warn || burn?.runsOutMs != null -> MagpieTone.Warn
    else -> MagpieTone.Neutral
}

/** The small moon at a provider's world: copper for what needs a look, full for one with plenty left, dark for one that is off; none where nobody knows. */
private fun voiceMark(p: MagpieVoiceProvider, tone: MagpieTone): WorldMark? = when {
    tone == MagpieTone.Bad -> WorldMark(1f, PhaseTone.NeedsYou)
    tone == MagpieTone.Warn -> WorldMark(0.5f, PhaseTone.NeedsYou)
    p.off -> WorldMark(0f, PhaseTone.Quiet)
    p.state == MagpieVoiceStatus.Ok -> WorldMark(1f, PhaseTone.Lit)
    else -> null
}

/**
 * The providers in the order the page lists them: what broke or is used up, what runs low, then those that show how much
 * credit is left, those that only tell what was used, and last those that say nothing of it.
 */
internal fun voiceInOrder(providers: List<MagpieVoiceProvider>, nowMs: Long): List<MagpieVoiceProvider> = providers.sortedBy { p ->
    when (voiceTone(p, p.magpieVoiceBurn(nowMs))) {
        MagpieTone.Bad -> 0
        MagpieTone.Warn -> 1
        else -> if (p.hasMeter) 2 else if (p.state != MagpieVoiceStatus.None) 3 else 4
    }
}

// The providers.

/** How the page opens: how many providers need a look, or that none does; then how many show their credit, and whose is renewed next. */
@Composable
private fun VoiceLead(providers: List<MagpieVoiceProvider>, nowMs: Long) {
    if (providers.isEmpty()) {
        HandbookLead(stringResource(Res.string.magpie_voice_no_providers))
        return
    }
    val look = providers.count { voiceTone(it, it.magpieVoiceBurn(nowMs)) != MagpieTone.Neutral }
    val next = providers.magpieVoiceNextReset(nowMs)
    HandbookLead(
        if (look > 0) pluralStringResource(Res.plurals.moon_magpieb_voice_look, look, look) else stringResource(Res.string.moon_magpieb_voice_well),
        line = listOfNotNull(
            pluralStringResource(Res.plurals.moon_magpieb_voice_meters, providers.size, providers.count { it.hasMeter }, providers.size),
            next?.let { (p, at) -> stringResource(Res.string.moon_magpieb_voice_next, p.name.ifBlank { p.id }, voiceUntil(at, nowMs), voiceDay(at)) },
        ).joinToString(" "),
    )
}

/** Every voice provider, or those that offer one service; what needs a look stands first. */
@Composable
private fun VoiceProviders(
    providers: List<MagpieVoiceProvider>,
    filter: MagpieVoiceFilter,
    onFilter: (MagpieVoiceFilter) -> Unit,
    all: Boolean,
    onAll: () -> Unit,
    nowMs: Long,
    onOpen: (String) -> Unit,
) {
    val found = voiceInOrder(providers.magpieVoiceMatching(filter), nowMs)
    HandbookPart(
        stringResource(Res.string.magpie_voice_stat_providers),
        count = found.size,
        end = {
            HandbookPick(
                MagpieVoiceFilter.entries, filter, onFilter, { voiceFilterLabel(it) },
                spoken = voiceFilterLabel(filter),
                icon = Glyphs.ListFilter,
                count = { providers.magpieVoiceMatching(it).size },
            )
        },
    ) {
        if (found.isEmpty()) HandbookWords(stringResource(Res.string.magpie_voice_no_offer))
        (if (all) found else found.take(VOICE_FIRST)).forEach { p -> VoiceProviderRow(p, nowMs) { onOpen(p.id) } }
        if (found.size > VOICE_FIRST) HandbookMore(all, found.size, onAll)
        val silent = found.count { it.state == MagpieVoiceStatus.None }
        if (silent > 0) HandbookWords(pluralStringResource(Res.plurals.moon_magpieb_voice_silent, silent, silent), ink = Theme[colors][textTertiary])
    }
}

/** A provider's line: what it does and when its credit is renewed, at the end what is left of it, then what is wrong or soon will be. */
@Composable
private fun VoiceProviderRow(p: MagpieVoiceProvider, nowMs: Long, onClick: () -> Unit) {
    val burn = p.magpieVoiceBurn(nowMs)
    val tone = voiceTone(p, burn)
    val pct = p.pct?.takeIf { it.isFinite() }
    val about = listOfNotNull(
        voiceServices(p).ifEmpty { null },
        if (p.off) stringResource(Res.string.magpie_voice_off) else null,
        magpieVoiceMillis(p.resetsAt)?.let { stringResource(Res.string.magpie_voice_resets_line, voiceUntil(it, nowMs), voiceDay(it)) },
    ).joinToString(", ").replaceFirstChar { it.uppercase() }
    val numbers = if (pct == null) p.notes.filter { voiceNumber(it) }.take(NUMBERS_TOLD).joinToString(", ") { "${it.label}: ${voiceAmount(it.value)}" } else ""
    HandbookRow(
        p.name.ifBlank { p.id },
        line = listOf(about, numbers).filter { it.isNotEmpty() }.joinToString("\n"),
        lines = 4,
        figure = voiceLeft(p),
        tone = tone,
        share = pct?.let { it / 100 },
        under = pct?.let { stringResource(Res.string.magpie_voice_amount_used, "${it.roundToInt()}%") },
        trouble = voiceTrouble(p, burn, nowMs),
        waits = tone != MagpieTone.Bad,
        dim = p.off,
        onClick = onClick,
        mark = { World(p.id, Modifier.alpha(if (p.off) 0.5f else 1f), size = 42.dp, mark = voiceMark(p, tone)) },
    )
}

@Composable
private fun voiceServices(p: MagpieVoiceProvider): String = p.services.map { voiceService(it) }.joinToString(", ")

/** "18K left"; of a provider that only tells what was used, that. */
@Composable
private fun voiceLeft(p: MagpieVoiceProvider): String? {
    val left = p.left?.takeIf { it.isFinite() }
    val used = p.used?.takeIf { it.isFinite() }
    return when {
        left != null -> stringResource(Res.string.magpie_voice_amount_left, voiceAmount(left))
        used != null -> stringResource(Res.string.magpie_voice_amount_used, voiceAmount(used))
        else -> null
    }
}

/** What is wrong with a provider, or will be before its credit is renewed; null where nothing is. */
@Composable
private fun voiceTrouble(p: MagpieVoiceProvider, burn: MagpieVoiceBurn?, nowMs: Long): String? = listOfNotNull(
    when (p.state) {
        MagpieVoiceStatus.Empty -> stringResource(Res.string.magpie_voice_lead_empty)
        MagpieVoiceStatus.Error -> stringResource(Res.string.magpie_voice_lead_error)
        MagpieVoiceStatus.Bad, MagpieVoiceStatus.Warn -> voiceStatusLabel(p.state)
        else -> null
    },
    burn?.let { voiceRunsOut(it, nowMs) },
    p.error.ifBlank { null },
).joinToString("\n").ifEmpty { null }

/** When the credit is gone at its pace, if that is before it's renewed. */
@Composable
private fun voiceRunsOut(burn: MagpieVoiceBurn, nowMs: Long): String? {
    val at = burn.runsOutMs ?: return null
    return stringResource(
        Res.string.magpie_voice_runs_out,
        stringResource(Res.string.magpie_in, magpieDuration((at - nowMs).coerceAtLeast(0).toDouble())),
        magpieDuration(maxOf(3_600_000L, burn.resetMs - at).toDouble()),
    )
}

/** Where the credit is heading at its pace. */
@Composable
private fun voicePace(burn: MagpieVoiceBurn, nowMs: Long): String =
    voiceRunsOut(burn, nowMs)
        ?: if (burn.projected < 1) stringResource(Res.string.magpie_voice_barely) else stringResource(Res.string.magpie_voice_pace, magpiePercent(burn.projected / 100))

private fun voiceNumber(note: MagpieVoiceNote): Boolean =
    note.value != null && note.text.isNotBlank() && note.text.all { it.isDigit() || it == '.' || it == ',' || it.isWhitespace() }

/** One of a provider's own notes: a number or a few words at the end of its line, a sentence under it. */
private fun voiceFact(note: MagpieVoiceNote): HandbookFact = when {
    voiceNumber(note) -> HandbookFact(note.label, voiceAmount(note.value))
    note.text.length <= FEW_LETTERS -> HandbookFact(note.label, note.text)
    else -> HandbookFact(note.label, "", note.text)
}

/** One provider's page: where its credit is heading, three figures, the credit beside the month, then its plan and what it tells of itself. */
@Composable
internal fun MagpieVoiceProviderPage(p: MagpieVoiceProvider, nowMs: Long) {
    val burn = p.magpieVoiceBurn(nowMs)
    val tone = voiceTone(p, burn)
    val pct = p.pct?.takeIf { it.isFinite() }
    val left = p.left?.takeIf { it.isFinite() }
    val used = p.used?.takeIf { it.isFinite() }
    val total = p.total?.takeIf { it.isFinite() }
    val reset = magpieVoiceMillis(p.resetsAt)
    val says = when (p.state) {
        MagpieVoiceStatus.Empty -> stringResource(Res.string.magpie_voice_lead_empty)
        MagpieVoiceStatus.Error -> stringResource(Res.string.magpie_voice_lead_error)
        else -> burn?.let { voicePace(it, nowMs) } ?: if (p.state == MagpieVoiceStatus.Unknown) stringResource(Res.string.magpie_voice_lead_unknown) else null
    }
    val about = listOfNotNull(
        voiceStatusLabel(p.state),
        voiceServices(p).ifEmpty { null },
        if (p.models > 0) pluralStringResource(Res.plurals.magpie_voice_models_n, p.models, p.models) else null,
        when {
            p.accounts <= 1 -> null
            p.accountsFailing > 0 -> stringResource(Res.string.magpie_voice_accounts_failing, p.accounts, p.accountsFailing)
            else -> stringResource(Res.string.magpie_voice_accounts, p.accounts)
        },
        if (p.off) stringResource(Res.string.magpie_voice_off) else null,
    ).joinToString(", ")
    // The unit stands under the number, where the same words hold the number in a line.
    val figures = listOfNotNull(
        pct?.let { "${it.roundToInt()}%" to stringResource(Res.string.magpie_voice_used_short) },
        when {
            left != null -> voiceAmount(left) to stringResource(Res.string.magpie_voice_amount_left, p.unit).trim()
            used != null -> voiceAmount(used) to stringResource(Res.string.magpie_voice_amount_used, p.unit).trim()
            else -> null
        },
        reset?.takeIf { it > nowMs }?.let { magpieDuration((it - nowMs).toDouble()) to stringResource(Res.string.moon_magpieb_voice_to_reset, voiceDay(it)) },
    )
    Column(Modifier.fillMaxWidth()) {
        LunaSheetTitle(
            p.name.ifBlank { p.id },
            subtitle = about,
            leading = { World(p.id, Modifier.alpha(if (p.off) 0.5f else 1f), size = 44.dp, mark = voiceMark(p, tone)) },
        )
        HandbookLeaf {
            if (says != null) HandbookSays(says)
            if (p.error.isNotBlank()) HandbookWords(p.error, ink = Theme[colors][danger])
            if (figures.isNotEmpty()) HandbookFigures(figures, Modifier.padding(top = 10.dp))
            if (pct != null) {
                Column(Modifier.padding(horizontal = HandbookInset).padding(top = 14.dp)) {
                    HandbookUsed(
                        stringResource(Res.string.moon_magpieb_voice_credit),
                        if (used != null && total != null) "${stringResource(Res.string.magpie_voice_amount_of, voiceAmount(used), voiceAmount(total))} ${p.unit}".trim() else "${pct.roundToInt()}%",
                        pct / 100,
                        tone = tone,
                    )
                    // Credit that runs ahead of the month is the longer of the two lines.
                    if (burn != null) HandbookUsed(stringResource(Res.string.moon_magpieb_voice_month), magpiePercent(burn.elapsed), burn.elapsed)
                }
            }
            HandbookFacts(
                listOfNotNull(if (p.plan.isBlank()) null else HandbookFact(stringResource(Res.string.pt4_plan), p.plan)) + p.notes.filter { it.text.isNotBlank() }.map { voiceFact(it) },
                Modifier.padding(top = 14.dp),
            )
        }
    }
}

// What went through them.

/** Voice requests day by day, of every app or of Hermes alone, and what each provider took of the [picked] day, or of all of them. */
@Composable
private fun VoiceDays(reply: MagpieVoiceReply, who: MagpieVoiceWho, onWho: (MagpieVoiceWho) -> Unit, picked: Int?, onPick: (Int?) -> Unit) {
    val usage = reply.usage
    val chart = remember(usage, who) { usage.magpieVoiceChart(who) }
    val some = usage.magpieVoiceAny
    HandbookPart(
        stringResource(Res.string.moon_magpieb_voice_usage),
        line = if (some) pluralStringResource(Res.plurals.moon_magpieb_last_days, chart.days.size, chart.days.size) + " " + stringResource(Res.string.magpie_voice_usage_hint) else null,
    ) {
        if (some) {
            MagpieChoices(
                MagpieVoiceWho.entries,
                who,
                onWho,
                { stringResource(if (it == MagpieVoiceWho.Gateway) Res.string.magpie_voice_who_gateway else Res.string.magpie_voice_who_hermes) },
            )
        }
        when {
            !some -> HandbookWords(stringResource(Res.string.magpie_voice_usage_none))
            chart.total <= 0 -> HandbookWords(stringResource(if (who == MagpieVoiceWho.Hermes) Res.string.magpie_voice_usage_empty_hermes else Res.string.magpie_voice_usage_empty))
            else -> VoiceMoons(chart, picked, onPick) { id -> reply.providers.firstOrNull { it.id == id }?.name?.ifBlank { null } ?: id }
        }
    }
}

@Composable
private fun VoiceMoons(chart: MagpieVoiceChart, picked: Int?, onPick: (Int?) -> Unit, nameOf: (String) -> String) {
    val totals = remember(chart) { chart.days.indices.map { day -> chart.series.sumOf { it.second[day] } } }
    val busiest = totals.indices.maxBy { totals[it] }
    val shown = picked?.takeIf { it in totals.indices }
    val each = chart.series
        .map { (id, calls) -> id to (if (shown == null) calls.sum() else calls[shown]) }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
    val whole = each.sumOf { it.second }
    HandbookWords(
        listOfNotNull(
            handbookRequests(chart.total),
            if (chart.cost > 0) magpieUsd(chart.cost) else null,
            if (chart.skipped > 0) stringResource(Res.string.magpie_voice_usage_before, chart.skipped) else null,
        ).joinToString(", "),
    )
    HandbookMoons(totals.map { it.toDouble() }, picked, onPick, { stringResource(Res.string.magpie_models_day_requests, handbookDay(chart.days[it]), magpieCount(totals[it])) })
    HandbookWords(
        if (shown != null) stringResource(Res.string.magpie_models_day_requests, handbookDay(chart.days[shown]), handbookRequests(totals[shown]))
        else pluralStringResource(Res.plurals.moon_magpieb_moons_requests, handbookMany(totals[busiest]), handbookDay(chart.days[busiest]), magpieCount(totals[busiest])),
    )
    each.forEach { (id, calls) ->
        val part = calls.toDouble() / whole
        HandbookRow(nameOf(id), figure = magpieCount(calls), share = part, under = trafficRate(part))
    }
}

// Hermes's own voice.

/** How Hermes hears and speaks, by its own settings: which provider and model does it, and whether that goes through Magpie. */
@Composable
private fun VoiceSetup(h: MagpieVoiceHermes?) {
    HandbookPart(stringResource(Res.string.magpie_voice_setup_title), line = stringResource(Res.string.magpie_voice_setup_hint)) {
        if (h == null) HandbookWords(stringResource(Res.string.magpie_voice_setup_unread)) else HandbookFacts(voiceSettings(h))
    }
}

@Composable
private fun voiceSettings(h: MagpieVoiceHermes): List<HandbookFact> {
    val hears = voiceSide(
        stringResource(Res.string.magpie_voice_service_transcription),
        h.stt,
        listOfNotNull(if (h.stt.streamingModel.isBlank()) null else stringResource(Res.string.magpie_voice_streaming, h.stt.streamingModel)),
    )
    val speaks = voiceSide(
        stringResource(Res.string.magpie_voice_service_speech),
        h.tts,
        listOfNotNull(
            if (h.tts.voiceSet) stringResource(Res.string.magpie_voice_voice_chosen) else null,
            stringResource(if (h.autoTts) Res.string.magpie_voice_auto_tts_on else Res.string.magpie_voice_auto_tts_off),
        ),
    )
    val live = h.live.map { HandbookFact(it.name.ifBlank { it.id }, it.model, if (it.viaMagpie) voiceLine(listOf(stringResource(Res.string.magpie_voice_via_magpie))) else null) }
    val mode = if (h.mode.isBlank()) null else HandbookFact(
        stringResource(Res.string.magpie_voice_mode),
        voiceLine(listOf(h.mode.replace('_', ' '))),
        if (h.streamingStt.isBlank()) null else voiceLine(listOf(stringResource(Res.string.magpie_voice_streaming_stt, h.streamingStt))),
    )
    return listOf(hears, speaks) + live + listOfNotNull(mode)
}

/** One direction of Hermes's voice: who does it, then whether it's on, how it gets there and what [more] is set. */
@Composable
private fun voiceSide(name: String, side: MagpieVoiceSide, more: List<String>): HandbookFact = HandbookFact(
    name,
    if (side.provider.isBlank()) stringResource(Res.string.magpie_voice_not_set) else listOf(side.provider, side.model).filter { it.isNotBlank() }.joinToString(", "),
    voiceLine(
        listOfNotNull(
            if (side.enabled) null else stringResource(Res.string.magpie_voice_off_short),
            if (side.viaMagpie) stringResource(Res.string.magpie_voice_via_magpie) else null,
        ) + more,
    ),
)

private fun voiceLine(words: List<String>): String = words.joinToString(", ").replaceFirstChar { it.uppercase() }

/** Hermes's voice requests in thirty days, and which provider answered how many of them. */
@Composable
private fun VoiceRequests(requests: MagpieVoiceRequests?) {
    HandbookPart(stringResource(Res.string.magpie_voice_requests_title)) {
        when {
            requests == null -> HandbookWords(stringResource(Res.string.magpie_voice_requests_unread))
            requests.calls <= 0 -> HandbookWords(stringResource(Res.string.magpie_voice_requests_none))
            else -> {
                HandbookWords(pluralStringResource(Res.plurals.moon_magpieb_voice_hermes, handbookMany(requests.calls), magpieCount(requests.calls), magpieCount(requests.errors)))
                requests.byProvider.forEach { r ->
                    val part = r.calls.toDouble() / requests.calls
                    HandbookRow(
                        r.name.ifBlank { r.id },
                        line = listOfNotNull(
                            if (r.errors > 0) pluralStringResource(Res.plurals.magpie_voice_errors_n, handbookMany(r.errors), handbookMany(r.errors)) else null,
                            r.cost?.takeIf { it.isFinite() }?.let { magpieUsd(it) },
                        ).joinToString(", "),
                        figure = magpieCount(r.calls),
                        share = part,
                        under = trafficRate(part),
                    )
                }
                if (!requests.scopeExact) HandbookWords(stringResource(Res.string.magpie_voice_scope_note), ink = Theme[colors][textTertiary])
            }
        }
    }
}

/** The voice models Magpie serves, by what they do; each kind opens where it stands. */
@Composable
private fun VoiceModels(models: MagpieVoiceModels, open: Set<MagpieVoiceFilter>, onToggle: (MagpieVoiceFilter) -> Unit) {
    val kinds = listOf(
        Triple(MagpieVoiceFilter.Speech, Res.string.magpie_voice_service_speech, models.speech),
        Triple(MagpieVoiceFilter.Transcription, Res.string.magpie_voice_service_transcription, models.transcription),
        Triple(MagpieVoiceFilter.Realtime, Res.string.magpie_voice_service_realtime, models.realtime),
    ).filter { (_, _, list) -> list.isNotEmpty() }
    HandbookPart(stringResource(Res.string.magpie_voice_models_title), count = models.total, line = stringResource(Res.string.magpie_voice_models_hint)) {
        if (kinds.isEmpty()) HandbookWords(stringResource(Res.string.magpie_voice_none).replaceFirstChar { it.uppercase() })
        kinds.forEach { (kind, name, list) ->
            HandbookFold(stringResource(name), open = kind in open, onToggle = { onToggle(kind) }, count = list.size) {
                list.forEach { m -> HandbookRow(m.name.ifBlank { m.id }, line = m.owner) }
            }
        }
    }
}
