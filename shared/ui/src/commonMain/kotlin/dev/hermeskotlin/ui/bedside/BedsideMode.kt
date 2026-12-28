package dev.hermeskotlin.ui.bedside

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.core.chat.AppLink
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.composer4.DeskGlance
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.designsystem.components.*
import dev.hermeskotlin.designsystem.components.faint
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Mic
import dev.hermeskotlin.designsystem.icons.X
import dev.hermeskotlin.ui.KeepScreenOn
import dev.hermeskotlin.ui.PlatformBackHandler
import dev.hermeskotlin.ui.components.PageCardSide
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.composer4.deskGlanceShown
import dev.hermeskotlin.ui.composer4.deskScreenNightNow
import dev.hermeskotlin.ui.composer4.rememberDeskWake
import dev.hermeskotlin.ui.darkStyleScheme
import dev.hermeskotlin.ui.rememberAppAccent
import dev.hermeskotlin.ui.resources.*
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.mp.KoinPlatform

/**
 * Bedside mode: a full-screen, always-on face for a phone on a stand or charger (a Flip half folded on the desk): the time
 * as large as the window lets it be, tonight's Moon as its light, and what comes next. A tap at its foot starts a voice
 * chat, and the same line says when a reply is being worked on. At night ([bedsideNight]) it dims, the window's brightness
 * too where the platform lets it; the screen stays on while it shows ([AppSettings.bedsideKeepScreenOn]).
 */
object BedsideMode {
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    fun show() {
        _open.value = true
    }

    fun close() {
        _open.value = false
    }
}

/** What goes on while the face shows: nothing, a reply that is being worked on, or the night. */
enum class BedsideMood { Idle, Working, Night }

/** The local time as bedside mode shows it: the hour (0–23), the time and the date, in the device's own formats. */
data class BedsideTime(val hour: Int, val clock: String, val date: String)

expect fun bedsideTime(epochMillis: Long): BedsideTime

/** Turns the window's brightness down while [dim] (Android); nothing where the platform has no such control. */
@Composable
expect fun BedsideBrightness(dim: Boolean)

/** Night for bedside mode: from 22:00 to 07:00. */
fun bedsideNight(hour: Int): Boolean = hour >= BEDSIDE_NIGHT_FROM || hour < BEDSIDE_NIGHT_UNTIL

private const val BEDSIDE_NIGHT_FROM = 22
private const val BEDSIDE_NIGHT_UNTIL = 7

/** Bedside mode over the app while it's open; App.kt draws it last. */
@Composable
fun BedsideOverlay(settings: AppSettings) {
    val open by BedsideMode.open.collectAsState()
    AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
        val sources = remember {
            runCatching {
                val koin = KoinPlatform.getKoinOrNull()
                koin?.getOrNull<ChatHost>() to koin?.getOrNull<ChatLinks>()
            }.getOrNull()
        }
        val session by (sources?.first?.session ?: BEDSIDE_NO_CHAT).collectAsState()
        val chatState = session?.state?.collectAsState()?.value
        var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
        LaunchedEffect(Unit) {
            while (true) {
                now = Clock.System.now().toEpochMilliseconds()
                // To the next minute's turn, so the clock changes with the minute.
                delay(BEDSIDE_TICK_MILLIS - now % BEDSIDE_TICK_MILLIS + 50)
            }
        }
        val time = remember(now / BEDSIDE_TICK_MILLIS) { bedsideTime(now) }
        // The desk screen (composer4/DeskScreen.kt): night follows the theme schedule; a tap at night lifts the dimming.
        val night = settings.bedsideDimAtNight && deskScreenNightNow(settings, now)
        val wake = rememberDeskWake()
        val dimNow = night && !wake.awake()
        val working = chatState?.running == true
        KeepScreenOn(settings.bedsideKeepScreenOn)
        BedsideBrightness(dimNow)
        PlatformBackHandler(enabled = true) { BedsideMode.close() }
        // Always the night sky, as calls are: a bright Dawn page has no place by a bed in the dark.
        val palette = rememberAppAccent(settings.accent)
        hermesTheme(palette)(darkStyleScheme(settings)) {
            CompositionLocalProvider(LocalAccentPalette provides palette) {
                BedsideView(
                    time = time,
                    mood = when {
                        working -> BedsideMood.Working
                        night -> BedsideMood.Night
                        else -> BedsideMood.Idle
                    },
                    dim = dimNow,
                    onTalk = sources?.second?.let { links ->
                        {
                            BedsideMode.close()
                            links.follow(AppLink.VoiceChat)
                        }
                    },
                    onClose = BedsideMode::close,
                    glance = deskGlanceShown(settings),
                    onWake = { wake.poke() },
                )
            }
        }
    }
}

private val BEDSIDE_NO_CHAT = MutableStateFlow(null)
private const val BEDSIDE_TICK_MILLIS = 60_000L

/**
 * Bedside mode's face, drawn from what it shows (for the app and for snapshots): one margin from the date at the top down to
 * the foot, where a tap talks to Hermes, and on it the clock in the book serif, dim, with what comes next in a line under
 * it. The only light is tonight's Moon, over the clock and partly past the window's edge, or beside it in a wide window. At
 * night ([dim]) the stars go and everything is drawn fainter.
 */
@Composable
internal fun BedsideView(
    time: BedsideTime,
    mood: BedsideMood,
    dim: Boolean,
    onTalk: (() -> Unit)?,
    onClose: () -> Unit,
    /** What Hermes read for the face (composer4/DeskScreen.kt); null: nothing. */
    glance: DeskGlance? = null,
    /** A tap anywhere: at night it lifts the dimming for a while. */
    onWake: () -> Unit = {},
) {
    // The sky without its moonglow and washes: a clean night, no warm patch in a corner by the bed.
    CompositionLocalProvider(LocalLunaSky provides LocalLunaSky.current.copy(glow = false)) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .skyBackground(stars = !dim)
                // Every press stops here, never reaching the app beneath.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onWake() }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .alpha(if (dim) BEDSIDE_DIM_ALPHA else 1f),
        ) {
            val face = bedsideFace(maxWidth, maxHeight)
            val ink = Theme[colors][if (dim) textMuted else textSecondary]
            val quiet = Theme[colors][if (dim) textMuted else textTertiary]
            // The Moon is large: in the dark a hand that only wants the time lands on it, and then it wakes the screen as
            // every other place does.
            val moonTalks = onTalk.takeUnless { dim }
            val aside = if (face.beside) face.moon + PageGutter * 2 else 0.dp
            val room = maxWidth - aside - PageGutter * 2
            if (face.beside) BedsideMoon(face.moon, dim, moonTalks, Modifier.align(Alignment.CenterEnd).padding(end = PageGutter))
            Column(Modifier.fillMaxSize().padding(end = aside, top = if (face.compact) 0.dp else 8.dp, bottom = if (face.compact) 4.dp else 16.dp)) {
                // Clear of the key that closes the face.
                Box(Modifier.heightIn(min = 48.dp).padding(start = PageGutter, end = if (face.beside) 0.dp else 64.dp), contentAlignment = Alignment.CenterStart) {
                    Text(time.date, style = Theme[typography][section], color = quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                // The Moon hangs in what is left over the clock, so in a short window it is the first to give way.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val moon = minOf(face.moon, maxHeight)
                    if (!face.beside && moon >= BEDSIDE_LEAST_MOON) {
                        BedsideMoon(moon, dim, moonTalks, Modifier.align(Alignment.CenterEnd).offset(x = moon * BEDSIDE_MOON_PAST))
                    }
                }
                BedsideClock(time.clock, face.clock, room, ink, Modifier.padding(horizontal = PageGutter))
                BedsideNext(glance, face.compact, ink, quiet, Modifier.padding(start = PageGutter, end = PageGutter, top = 4.dp))
                Spacer(Modifier.weight(BEDSIDE_AIR))
                BedsideFoot(working = mood == BedsideMood.Working, compact = face.compact, ink = ink, onTalk = onTalk)
            }
            IconButton(
                Glyphs.X,
                stringResource(Res.string.port2_bedside_close),
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = if (face.compact) 0.dp else 8.dp, end = PageCardSide),
                tint = quiet,
            )
        }
    }
}

/** How the face is set in a window: the most its clock and its Moon get, and whether the Moon hangs [beside] the words. */
@Immutable
internal data class BedsideFace(val clock: Dp, val moon: Dp, val beside: Boolean, val compact: Boolean)

/** [BedsideFace] for a window [width] by [height]. A phone on its side has its room beside the clock, not over it. */
internal fun bedsideFace(width: Dp, height: Dp): BedsideFace {
    val beside = width > height * 1.25f
    return BedsideFace(
        clock = (height * if (beside) 0.38f else 0.26f).coerceIn(56.dp, 240.dp),
        moon = if (beside) minOf(height * 0.7f, width * 0.3f) else minOf(width * 0.66f, 420.dp),
        beside = beside,
        compact = height < BEDSIDE_COMPACT_HEIGHT,
    )
}

/** Tonight's Moon, the face's one light. A tap on it talks to Hermes as the foot does; a screen reader has that one key only. */
@Composable
private fun BedsideMoon(size: Dp, dim: Boolean, onTalk: (() -> Unit)?, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    RealMoon(
        size,
        modifier
            .faint(if (dim) 0.5f else 0.92f)
            .then(if (onTalk == null) Modifier else Modifier.clearAndSetSemantics {}.clickable(press, indication = null, onClick = onTalk)),
    )
}

/**
 * The time, up to [tall] and no wider than [room]. Its size goes by the widest figures in the same places, so it stays the
 * same from one minute to the next, and by the window alone: it is far larger than any text size asks for.
 */
@Composable
private fun BedsideClock(clock: String, tall: Dp, room: Dp, ink: Color, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = Theme[typography][display]
    val words = remember(clock) { clockWords(clock) }
    val full = with(density) { tall.toSp() }
    val part = remember(clock, style, full, room, measurer) {
        val widest = clockWords(clock.map { if (it.isDigit()) '0' else it }.joinToString(""))
        val across = listOf(words, widest).maxOf {
            measurer.measure(it, style.copy(fontSize = full, lineHeight = full * CLOCK_LINE), softWrap = false, maxLines = 1).size.width
        }
        // A hair less than the room, so that rounding never breaks the line.
        (with(density) { room.toPx() } * 0.98f / across.coerceAtLeast(1)).coerceAtMost(1f)
    }
    val size = full * part
    Text(
        words,
        style = style.copy(fontSize = size, lineHeight = size * CLOCK_LINE),
        color = ink,
        maxLines = 1,
        // Large figures bring air of their own at the side; without it they stand on the margin with the words.
        modifier = modifier.offset(x = tall * part * -CLOCK_BEARING),
    )
}

/** [clock] with its figures at full size, and what stands round them ("PM") small on the same line. */
internal fun clockWords(clock: String): AnnotatedString = buildAnnotatedString {
    append(clock)
    val first = clock.indexOfFirst { it.isDigit() }
    val last = clock.indexOfLast { it.isDigit() }
    if (first < 0) return@buildAnnotatedString
    val small = SpanStyle(fontSize = 0.3.em)
    if (first > 0) addStyle(small, 0, first)
    if (last < clock.lastIndex) addStyle(small, last + 1, clock.length)
}

/** What comes next, as Hermes read it: the next event in one line of the serif, and under it, quietly, the mail that waits. */
@Composable
private fun BedsideNext(glance: DeskGlance?, compact: Boolean, ink: Color, quiet: Color, modifier: Modifier = Modifier) {
    if (glance == null || glance.isEmpty) return
    Column(modifier) {
        glance.eventTitle?.let { title ->
            // The time as Hermes gave it, so a day it names ("tomorrow 08:00") shows too.
            val start = glance.eventStart?.replaceFirstChar { it.uppercaseChar() }
            Text(
                if (start == null) title else stringResource(Res.string.moon_voice_pair, start, title),
                style = if (compact) Theme[typography][section].copy(fontSize = 17.sp, lineHeight = 22.sp) else Theme[typography][section],
                color = ink,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        glance.unreadMail?.let { count ->
            Text(
                if (count == 0) stringResource(Res.string.composer4_desk_no_unread) else pluralStringResource(Res.plurals.composer4_desk_unread, count, count),
                style = Theme[typography][bodySmall],
                color = quiet,
            )
        }
    }
}

/**
 * The face's foot. All of it talks to Hermes, so a hand finds it in the dark. While a reply is being worked on it says so
 * in the same place, so the clock above it stands still.
 */
@Composable
private fun BedsideFoot(working: Boolean, compact: Boolean, ink: Color, onTalk: (() -> Unit)?) {
    val shape = RoundedCornerShape(Theme[radii][radiusMedium])
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier
            .padding(horizontal = PageCardSide)
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onTalk == null) {
                    Modifier
                } else {
                    Modifier
                        .background(pressFill(press))
                        .handCursor()
                        .clickable(
                            press, rememberHoverIndication(ink, shape), role = Role.Button,
                            onClickLabel = stringResource(Res.string.port2_bedside_talk), onClick = onTalk,
                        )
                },
            )
            .heightIn(min = if (compact) 48.dp else 56.dp)
            .padding(horizontal = PageGutter - PageCardSide),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (working || onTalk != null) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                if (working) PhaseMark(0.5f, size = 14.dp, tone = PhaseTone.Working) else UnstyledIcon(Glyphs.Mic, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            }
            Text(stringResource(if (working) Res.string.port2_bedside_working else Res.string.port2_bedside_tap), style = Theme[typography][body], color = ink)
        }
    }
}

/** At night everything is drawn this faint, on top of the window's own brightness going down. */
private const val BEDSIDE_DIM_ALPHA = 0.8f

/** Below this height bedside mode draws its compact face. */
private val BEDSIDE_COMPACT_HEIGHT = 480.dp

/** A Moon smaller than this is left out: it would be a dot by the clock. */
private val BEDSIDE_LEAST_MOON = 56.dp

/** How much of the Moon is past the window's edge, and how much of the free height is air over the foot. */
private const val BEDSIDE_MOON_PAST = 0.16f
private const val BEDSIDE_AIR = 0.22f

/** The clock's line height and the air at a large figure's side, of its size. */
private const val CLOCK_LINE = 1.04f
private const val CLOCK_BEARING = 0.03f
