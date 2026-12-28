package dev.hermeskotlin.ui.proactive

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.caption
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.components.PhaseTone
import dev.hermeskotlin.designsystem.components.RealMoon
import dev.hermeskotlin.designsystem.components.color
import dev.hermeskotlin.designsystem.components.lunaMotionAllowed
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography
import dev.hermeskotlin.ui.components.LocalMoment
import dev.hermeskotlin.ui.components.PageGutter
import dev.hermeskotlin.ui.components.TimeWords
import dev.hermeskotlin.ui.components.clockTime
import dev.hermeskotlin.ui.components.uses24HourClock
import dev.hermeskotlin.ui.home.ledgerTime
import dev.hermeskotlin.ui.resources.Res
import dev.hermeskotlin.ui.resources.moon_feed_day_from_to
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource

/**
 * The day as the Moon's path: one thin arc from its first thing to its last, with the Moon where the day is by now. Each
 * thing is a point on it, lit while it waits for the user, in earthshine where Hermes sees to it alone, dim once it is
 * past. A screen reader hears when the day starts and ends; what is on it stands in the lists below.
 */
@Composable
internal fun TodayMoonPath(day: TodayDay, modifier: Modifier = Modifier) {
    val path = remember(day) { day.path() }
    val place = path.along(day.minute)
    // It glides to its place when what the day holds comes in, and on with the day.
    val along by animateFloatAsState(place, if (lunaMotionAllowed()) tween(MOON_GLIDES_MILLIS, easing = FastOutSlowInEasing) else snap())
    val light = PhaseTone.Lit.color()
    val alone = PhaseTone.Working.color()
    val past = PhaseTone.Quiet.color()
    val spoken = if (path.whole) null else stringResource(Res.string.moon_feed_day_from_to, todayClock(path.from), todayClock(path.to), todayClock(day.minute))
    Column(modifier.fillMaxWidth().clearAndSetSemantics { if (spoken != null) contentDescription = spoken }) {
        Box(Modifier.widthIn(max = PathMost).fillMaxWidth().aspectRatio(PATH_WIDE / PATH_TALL)) {
            Canvas(Modifier.matchParentSize()) {
                // The day runs the way the app reads.
                scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                    val wide = size.width
                    val moon = todayPathPoint(along, wide)
                    val behind = Path().apply { addOval(Rect(moon, PathMoon.toPx() / 2 - 1f)) }
                    clipPath(behind, ClipOp.Difference) {
                        val r = PATH_RADIUS * wide / PATH_WIDE
                        drawArc(
                            pathLight(light, moon.x / wide, wide),
                            startAngle = 270f - PATH_HALF, sweepAngle = 2 * PATH_HALF, useCenter = false,
                            topLeft = Offset(PATH_X * wide / PATH_WIDE - r, PATH_Y * wide / PATH_WIDE - r), size = Size(2 * r, 2 * r),
                            style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
                        )
                        for (thing in day.gone + day.done) drawCircle(past, 4.dp.toPx(), todayPathPoint(path.along(thing.minute), wide))
                        for (thing in day.ahead) drawCircle(if (thing.item != null) light else alone, 4.5.dp.toPx(), todayPathPoint(path.along(thing.minute), wide))
                    }
                }
            }
            RealMoon(
                PathMoon,
                Modifier.layout { measurable, constraints ->
                    val moon = measurable.measure(Constraints())
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val at = todayPathPoint(along, constraints.maxWidth.toFloat())
                        moon.placeRelative((at.x - moon.width / 2f).roundToInt(), (at.y - moon.height / 2f).roundToInt())
                    }
                },
            )
        }
        // The line is there while it says nothing too, so that nothing moves when it does.
        Row(Modifier.widthIn(max = PathMost).fillMaxWidth().padding(horizontal = PageGutter, vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            PathEnd(path.from, shown = !path.whole && place > END_CLEAR)
            PathEnd(path.to, shown = !path.whole && place < 1f - END_CLEAR)
        }
    }
}

/** When the day starts or ends, under that end of its path; not [shown] where the Moon stands there itself. */
@Composable
private fun PathEnd(minute: Int, shown: Boolean) =
    Text(todayClock(minute), style = Theme[typography][caption], color = Theme[colors][textTertiary], singleLine = true, modifier = Modifier.alpha(if (shown) 1f else 0f))

/** Where [along] the path (0 to 1) is, on a drawing [width] wide: the board's circle, whose top third the path is. */
internal fun todayPathPoint(along: Float, width: Float): Offset {
    val angle = (-PATH_HALF + 2 * PATH_HALF * along) * PI.toFloat() / 180f
    return Offset(PATH_X + PATH_RADIUS * sin(angle), PATH_Y - PATH_RADIUS * cos(angle)) * (width / PATH_WIDE)
}

/** The path's light: it gathers toward the [moon] (its place across, 0 to 1) and is faint where the day hasn't been yet. */
private fun pathLight(light: Color, moon: Float, wide: Float): Brush {
    val before = (moon - 0.015f).coerceIn(0.002f, 0.99f)
    val after = (moon + 0.035f).coerceIn(before + 0.002f, 0.996f)
    return Brush.horizontalGradient(0f to light.fade(0.15f), before to light, after to light.fade(0.38f), 1f to light.fade(0.08f), startX = 0f, endX = wide)
}

/** [minute] of the day on the device's clock: "19:00", or "7:00 PM". */
@Composable
internal fun todayClock(minute: Int): String = clockTime(clockAt(minute), uses24HourClock(), TimeWords.current)

/** The same for the ledger's column of times, which has no room for an AM or PM. */
@Composable
internal fun todayLedgerClock(minute: Int): String = clockAt(minute).let { ledgerTime(it, it, uses24HourClock()) }

private fun clockAt(minute: Int) = LocalMoment(epochDay = 0, year = 1970, month = 1, day = 1, dayOfWeek = 4, hour = minute / 60 % 24, minute = minute % 60)

/**
 * The path on a page 412 wide: a circle's centre and radius, and how far to each side of its top it goes, in degrees. At
 * its height the Moon reaches a little out of the drawing, into the air the page's head keeps under it.
 */
private const val PATH_WIDE = 412f
private const val PATH_TALL = 114f
private const val PATH_X = 206f
private const val PATH_Y = 250f
private const val PATH_RADIUS = 232f
private const val PATH_HALF = 52f

/** Wider than this it would be a hill, not a path across a page. */
private val PathMost = 560.dp

private val PathMoon = 42.dp
private const val MOON_GLIDES_MILLIS = 900

/** This near an end of the path the Moon stands over that end's time. */
private const val END_CLEAR = 0.045f
