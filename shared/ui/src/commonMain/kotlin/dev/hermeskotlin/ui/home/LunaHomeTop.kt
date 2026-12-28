package dev.hermeskotlin.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.atMost
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.bodySmall
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.MinTouchTarget
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.MoonPhaseName
import dev.hermeskotlin.designsystem.components.PhaseMark
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.handCursor
import dev.hermeskotlin.designsystem.display
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.eyebrow
import dev.hermeskotlin.designsystem.icons.ChevronDown
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.title
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.localMoment
import dev.hermeskotlin.ui.resources.*
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.shell.moonrise
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** How far the chat list keeps from the screen's sides: where a row lights up to, and where cards end. */
internal val LunaListSide = 14.dp

/** From there to the words of a row or a heading: 24dp in from the screen's side. */
internal val LunaGutter = 10.dp

/** The part of the day Home greets by. */
enum class LunaGreeting(val words: StringResource) {
    Morning(Res.string.luna_shell_greeting_morning),
    Afternoon(Res.string.luna_shell_greeting_afternoon),
    Evening(Res.string.luna_shell_greeting_evening),
    Night(Res.string.luna_shell_greeting_night),
}

/** The greeting for a local [hour] (0..23): morning from 5, afternoon from 12, evening from 18, night from 23. */
fun lunaGreetingFor(hour: Int): LunaGreeting = when (hour) {
    in 5..11 -> LunaGreeting.Morning
    in 12..17 -> LunaGreeting.Afternoon
    in 18..22 -> LunaGreeting.Evening
    else -> LunaGreeting.Night
}

/** [words] parted at its `*…*`, without the stars: what comes before, the key word, what comes after. */
fun lunaGreetingParts(words: String): Triple<String, String, String> {
    val open = words.indexOf('*')
    val close = if (open >= 0) words.indexOf('*', open + 1) else -1
    if (open < 0 || close < 0) return Triple(words, "", "")
    return Triple(words.substring(0, open), words.substring(open + 1, close), words.substring(close + 1))
}

/** A greeting as Home sets it, its key word on a line of its own: only where the language has a space to break at. */
internal fun lunaGreetingLines(words: String): String {
    val (before, key, after) = lunaGreetingParts(words)
    return if (before.isNotBlank() && before.last().isWhitespace()) before.trimEnd() + "\n" + key + after else before + key + after
}

/** A moon phase's name in the app's language. */
fun MoonPhaseName.words(): StringResource = when (this) {
    MoonPhaseName.New -> Res.string.luna_shell_moon_new
    MoonPhaseName.WaxingCrescent -> Res.string.luna_shell_moon_waxing_crescent
    MoonPhaseName.FirstQuarter -> Res.string.luna_shell_moon_first_quarter
    MoonPhaseName.WaxingGibbous -> Res.string.luna_shell_moon_waxing_gibbous
    MoonPhaseName.Full -> Res.string.luna_shell_moon_full
    MoonPhaseName.WaningGibbous -> Res.string.luna_shell_moon_waning_gibbous
    MoonPhaseName.LastQuarter -> Res.string.luna_shell_moon_last_quarter
    MoonPhaseName.WaningCrescent -> Res.string.luna_shell_moon_waning_crescent
}

/** Whether the scheme in force is a night one (Luna's Night, any dark style). */
@Composable
internal fun lunaNight(): Boolean = Theme[colors][background].luminance() < 0.5f

/** What Home says first: the time of day's [greeting] and tonight's [moon] (null while Follow the real moon is off). */
data class LunaHomeHello(val greeting: LunaGreeting, val moon: MoonPhase?)

/** Where the chats are from: the gateway (and profile) in use, how its connection stands, and what is wrong with it if anything. */
internal class LunaWhereabouts(val label: String, val connected: Boolean?, val trouble: String? = null)

/**
 * The top of Home: where Hermes is, the greeting in the page's one large voice, and beside it the Moon as it stands
 * tonight, half out of the frame. [now] is the card of what goes on at this moment, over the Moon's foot. On a short
 * window ([roomy] false) the greeting keeps to one line and the Moon stays out.
 */
@Composable
internal fun LunaHomeHero(
    where: LunaWhereabouts,
    hello: LunaHomeHello,
    onWhere: () -> Unit,
    modifier: Modifier = Modifier,
    roomy: Boolean = true,
    /** Connected, with nothing that waits or works: said in words, as the card that would say otherwise isn't there. */
    quiet: Boolean = false,
    now: (@Composable () -> Unit)? = null,
) {
    val words = stringResource(hello.greeting.words)
    // With no card over its foot the Moon stands higher, so that the list follows it closely.
    val down = if (now != null) HERO_DOWN else HERO_DOWN_ALONE
    Box(modifier.fillMaxWidth()) {
        if (roomy) {
            // Beside the words, not above them: it takes no room of its own.
            Box(Modifier.matchParentSize().wrapContentSize(Alignment.TopEnd, unbounded = true)) {
                RealMoon(HERO_MOON, Modifier.offset(x = LunaListSide + HERO_PAST, y = down).moonrise(), phase = hello.moon ?: MoonPhase.CalmCrescent)
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(min = if (roomy && now == null) down + HERO_MOON - 6.dp else 0.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = LunaGutter)) {
                LunaWhere(where, onWhere, Modifier.padding(top = 2.dp))
                Text(
                    if (roomy) lunaGreetingLines(words) else lunaGreetingParts(words).let { it.first + it.second + it.third },
                    style = if (roomy) Theme[typography][display].atMost(74.dp) else Theme[typography][title],
                    color = Theme[colors][text],
                    modifier = Modifier.padding(top = if (roomy) 12.dp else 0.dp).semantics {
                        heading()
                        contentDescription = lunaGreetingParts(words).let { it.first + it.second + it.third }
                    },
                )
                hello.moon?.let {
                    Text(lunaMoonLine(it), style = Theme[typography][bodySmall], color = Theme[colors][textSecondary], modifier = Modifier.padding(top = if (roomy) 8.dp else 2.dp).clearOfMoon(roomy))
                }
                if (quiet) {
                    Text(stringResource(Res.string.moon_home_quiet), style = Theme[typography][bodySmall], color = Theme[colors][textTertiary], modifier = Modifier.padding(top = 2.dp).clearOfMoon(roomy))
                }
            }
            if (now != null) {
                Spacer(Modifier.height(18.dp))
                now()
            }
        }
    }
}

/** The gateway in use with its connection's small moon, as one button to the account and gateways. */
@Composable
internal fun LunaWhere(where: LunaWhereabouts, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spoken = stringResource(Res.string.luna_shell_menu_account, listOfNotNull(where.label, where.trouble).joinToString(", "))
    val shape = RoundedCornerShape(14.dp)
    val ink = Theme[colors][if (where.trouble != null) eclipse else textSecondary]
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .offset(x = (-LunaGutter))
            .heightIn(min = MinTouchTarget)
            .clip(shape)
            .handCursor()
            .clickable(interaction, rememberHoverIndication(ink, shape), role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(horizontal = LunaGutter),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (lit, tone) = when (where.connected) {
            true -> 1f to PhaseTone.Good
            false -> 0f to PhaseTone.NeedsYou
            null -> 0.5f to PhaseTone.Quiet
        }
        PhaseMark(lit, size = 8.dp, tone = tone)
        Text(
            listOfNotNull(where.label, where.trouble).joinToString(", "), style = Theme[typography][eyebrow], color = ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        UnstyledIcon(Glyphs.ChevronDown, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
    }
}

/** What tonight's moon looks like, and the night it is full when that is within the week: "Moon 85% lit, full on Thursday". */
@Composable
internal fun lunaMoonLine(moon: MoonPhase, nowMillis: Long = dev.hermeskotlin.designsystem.components.lunaNowMillis()): String {
    val lit = (moon.litFraction * 100).roundToInt()
    val days = moon.daysToFull
    return when {
        moon.name == MoonPhaseName.Full -> stringResource(Res.string.moon_home_full_tonight)
        moon.waxing && days in 1..6 -> {
            val day = localMoment(nowMillis + days * 86_400_000L).dayOfWeek
            stringResource(Res.string.moon_home_full_on, lit, TimeWords.current.weekdays[day - 1])
        }
        else -> stringResource(Res.string.moon_home_lit, stringResource(moon.name.words()), lit)
    }
}

/** Keeps a line under the greeting off the Moon's edge: it takes a second line before it runs into the light. */
private fun Modifier.clearOfMoon(roomy: Boolean): Modifier = if (roomy) layout { measurable, constraints ->
    val most = (constraints.maxWidth - (HERO_MOON - HERO_PAST - LunaListSide - LunaGutter).roundToPx()).coerceAtLeast(MOON_LINE_LEAST.roundToPx())
    val line = measurable.measure(constraints.copy(minWidth = 0, maxWidth = minOf(most, constraints.maxWidth)))
    layout(line.width, line.height) { line.placeRelative(0, 0) }
} else this

/** Home's Moon, how far past the screen's side it reaches, and how far down it stands over the card or [alone][HERO_DOWN_ALONE]. */
private val HERO_MOON: Dp = 268.dp
private val HERO_PAST = 82.dp
private val HERO_DOWN = 4.dp
private val HERO_DOWN_ALONE = (-26).dp
private val MOON_LINE_LEAST = 150.dp

/** What Home's list can be narrowed to. Bots and Archived show those lists in the chats' place. */
enum class LunaHomeFilter(val words: StringResource) {
    All(Res.string.luna_shell_filter_all),
    Unread(Res.string.luna_shell_filter_unread),
    Pinned(Res.string.luna_shell_filter_pinned),
    Bots(Res.string.luna_shell_filter_bots),
    Archived(Res.string.luna_shell_filter_archived),
}
