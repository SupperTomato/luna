package dev.hermeskotlin.ui.composer4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.composer4.DESK_GLANCE_EVERY_MS
import dev.hermeskotlin.core.composer4.DESK_GLANCE_PROMPT
import dev.hermeskotlin.core.composer4.DeskGlance
import dev.hermeskotlin.core.composer4.DeskGlanceCache
import dev.hermeskotlin.core.look4.Look4Slots
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.heading as headingStyle
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.PlugZap
import dev.hermeskotlin.designsystem.icons.Sparkles
import dev.hermeskotlin.designsystem.label as labelStyle
import dev.hermeskotlin.designsystem.section
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.bedside.bedsideNight
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.isDesktop
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.settings.Divider
import dev.hermeskotlin.ui.settings.LunaRowInset
import dev.hermeskotlin.ui.settings.SwitchRow
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform
import kotlin.time.Clock

/*
 * The ambient desk screen (glance4, R4-3-4), built onto bedside mode (bedside/BedsideMode.kt): its night follows the
 * theme schedule's Night part where one is set (look4), a tap at night lifts the dimming for a while, and with
 * Hermes's glance on it shows the next event and the unread mail count from [DeskGlanceCache], asked only while it
 * shows. Plugging the phone in can open it (androidApp composer4/DeskScreenOnCharge.kt).
 */

/**
 * Night for the desk screen at [minuteOfDay]: with the theme schedule on, its Night part, from the Night slot's start
 * to the next part's start; else bedside mode's 22:00 to 07:00.
 */
fun deskScreenNight(settings: AppSettings, minuteOfDay: Int): Boolean {
    val look = settings.look4
    if (look.schedule && !settings.eInk4.enabled) {
        val slots = look.slots.sortedBy { it.startMinute }
        val night = slots.firstOrNull { it.id == Look4Slots.NIGHT }
        val after = slots.filter { it.id != Look4Slots.NIGHT }
        if (night != null && after.isNotEmpty()) {
            val from = night.startMinute
            val until = (after.firstOrNull { it.startMinute > from } ?: after.first()).startMinute
            return if (from <= until) minuteOfDay in from until until else minuteOfDay >= from || minuteOfDay < until
        }
    }
    return bedsideNight(minuteOfDay / 60)
}

/** [deskScreenNight] now, in local time. */
fun deskScreenNightNow(settings: AppSettings, epochMillis: Long): Boolean {
    val moment = localMoment(epochMillis)
    return deskScreenNight(settings, moment.hour * 60 + moment.minute)
}

/** A tap at night lifts the dimming for [DESK_WAKE_MS]. */
@Stable
class DeskWake {
    private var until by mutableLongStateOf(0L)

    fun poke(now: Long = Clock.System.now().toEpochMilliseconds()) {
        until = now + DESK_WAKE_MS
    }

    /** Woken by a tap and not yet faded back. */
    @Composable
    fun awake(): Boolean {
        val end = until
        var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
        LaunchedEffect(end) {
            now = Clock.System.now().toEpochMilliseconds()
            if (end > now) {
                delay(end - now)
                now = Clock.System.now().toEpochMilliseconds()
            }
        }
        return end > now
    }
}

const val DESK_WAKE_MS: Long = 20_000L

@Composable
fun rememberDeskWake(): DeskWake = remember { DeskWake() }

/**
 * The glance while the desk screen shows, with Hermes's glance on: asked now if due and again every
 * [DESK_GLANCE_EVERY_MS] while it stays open; null while off or before anything was read.
 */
@Composable
fun deskGlanceShown(settings: AppSettings): DeskGlance? {
    val cache = remember { runCatching { KoinPlatform.getKoinOrNull()?.getOrNull<DeskGlanceCache>() }.getOrNull() } ?: return null
    val on = settings.composer4.deskGlance
    LaunchedEffect(cache, on) {
        if (!on) {
            cache.forget()
            return@LaunchedEffect
        }
        while (true) {
            runCatching { cache.refresh() }
            delay(DESK_GLANCE_EVERY_MS)
        }
    }
    val state by cache.state.collectAsState()
    return state.glance.takeIf { on }
}

/**
 * Under the clock and centred like it: the next event in the page's serif with its time under it, then how much mail is
 * unread. The time is shown as Hermes gave it, so a day it names ("tomorrow 08:00") shows too, capitalised. A short
 * window ([compact]) has one line for each.
 */
@Composable
fun DeskGlanceLines(glance: DeskGlance?, compact: Boolean = false, dim: Boolean = false, modifier: Modifier = Modifier) {
    if (glance == null || glance.isEmpty) return
    // At night below the clock's warm light, never brighter than it.
    val ink = Theme[colors][if (dim) textSecondary else textColor]
    val quiet = Theme[colors][if (dim) textTertiary else textSecondary]
    val small = Theme[typography][if (compact) bodySmall else body]
    Column(
        modifier.widthIn(max = 360.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 14.dp),
    ) {
        glance.eventTitle?.let { event ->
            val start = glance.eventStart?.replaceFirstChar { it.uppercaseChar() }
            if (compact) {
                GlanceLine(listOfNotNull(start, event).joinToString(", "), small, ink, lines = 1)
            } else {
                Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    GlanceLine(event, Theme[typography][headingStyle], ink, lines = 2)
                    if (start != null) GlanceLine(start, small, quiet, lines = 1)
                }
            }
        }
        glance.unreadMail?.let { count ->
            GlanceLine(
                if (count == 0) stringResource(Res.string.composer4_desk_no_unread) else pluralStringResource(Res.plurals.composer4_desk_unread, count, count),
                small, quiet, lines = 1,
            )
        }
    }
}

@Composable
private fun GlanceLine(words: String, style: TextStyle, color: Color, lines: Int) {
    Text(words, style = style, color = color, textAlign = TextAlign.Center, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** Settings › Voice › Bedside mode: Hermes's glance (with the prompt it sends) and opening on charge. */
@Composable
fun DeskScreenSettingsRows(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    Divider()
    SwitchRow(
        title = stringResource(Res.string.composer4_desk_glance),
        detail = stringResource(Res.string.composer4_desk_glance_detail),
        checked = settings.composer4.deskGlance,
        onCheckedChange = { on -> onUpdate { it.copy(composer4 = it.composer4.copy(deskGlance = on)) } },
        icon = Glyphs.Sparkles,
    )
    if (settings.composer4.deskGlance) DeskGlancePrompt()
    if (!isDesktop) {
        Divider()
        SwitchRow(
            title = stringResource(Res.string.composer4_desk_on_charge),
            detail = stringResource(Res.string.composer4_desk_on_charge_detail),
            checked = settings.composer4.deskOnCharge,
            onCheckedChange = { on -> onUpdate { it.copy(composer4 = it.composer4.copy(deskOnCharge = on)) } },
            icon = Glyphs.PlugZap,
        )
    }
}

/**
 * What the glance asks Hermes, word for word, under the switch that turns it on: set in the serif as everything said is,
 * on the rows' own edge, with no box inside the settings pane.
 */
@Composable
internal fun DeskGlancePrompt() {
    Column(Modifier.fillMaxWidth().padding(start = LunaRowInset, end = LunaRowInset, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(Res.string.composer4_desk_prompt_label), style = Theme[typography][labelStyle], color = Theme[colors][textSecondary])
        Text(DESK_GLANCE_PROMPT, style = Theme[typography][section].copy(fontSize = 16.sp, lineHeight = 23.sp), color = Theme[colors][textSecondary])
    }
}
