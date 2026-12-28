package dev.hermeskotlin.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composeunstyled.Text
import com.composeunstyled.UnstyledIcon
import com.composeunstyled.theme.Theme
import dev.hermeskotlin.designsystem.LocalDesktopLayout
import dev.hermeskotlin.designsystem.accent
import dev.hermeskotlin.designsystem.accentGlow
import dev.hermeskotlin.designsystem.accentHigh
import dev.hermeskotlin.designsystem.accentLow
import dev.hermeskotlin.designsystem.body
import dev.hermeskotlin.designsystem.colors
import dev.hermeskotlin.designsystem.eclipse
import dev.hermeskotlin.designsystem.fade
import dev.hermeskotlin.designsystem.icons.AudioLines
import dev.hermeskotlin.designsystem.icons.Glyphs
import dev.hermeskotlin.designsystem.icons.Search
import dev.hermeskotlin.designsystem.inverse
import dev.hermeskotlin.designsystem.label
import dev.hermeskotlin.designsystem.onAccent
import dev.hermeskotlin.designsystem.onInverse
import dev.hermeskotlin.designsystem.rememberHoverIndication
import dev.hermeskotlin.designsystem.text as textColor
import dev.hermeskotlin.designsystem.textSecondary
import dev.hermeskotlin.designsystem.textTertiary
import dev.hermeskotlin.designsystem.typography

/**
 * One of the app's places in a [HorizonBar]: its [name], short enough to stand beside four others, whether it is the
 * [selected] one, what a tap does, and how many things wait there ([count], in copper). [spoken] is what screen readers
 * say, with the count in words.
 */
@Immutable
class BarPlace(val name: String, val selected: Boolean, val onClick: () -> Unit, val count: Int = 0, val spoken: String = name)

/** How tall a [HorizonBar] is over the system's own bar, whole and [compact][HorizonBar]: the room a page leaves at its foot. */
val HorizonBarHeight = 146.dp
val HorizonBarCompactHeight = 84.dp

/** How far over the bar what scrolls behind it goes dark: a page's last words end this far above it. */
val HorizonBarVeil = 44.dp

/**
 * The foot of every main page: a dark horizon with a line of light on its curve. On it stands one line to ask or find
 * anything ([askLabel], [onAsk]) with Talk at its end, and under that the app's places in words, the current one lit with
 * a small moon beneath it, which rolls along to the next. [compact], for a window with little height, keeps the places and Talk and leaves the line out.
 *
 * It runs from edge to edge and under the system's bar; the page scrolls behind it into the dark ([Modifier.horizon]'s
 * veil), and leaves [HorizonBarHeight] clear at its end.
 */
@Composable
fun HorizonBar(
    places: List<BarPlace>,
    askLabel: String,
    onAsk: () -> Unit,
    onTalk: () -> Unit,
    talkLabel: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    talkIcon: ImageVector = Glyphs.AudioLines,
) {
    Box(
        modifier
            .fillMaxWidth()
            .horizon(veil = HorizonBarVeil)
            // A tap between two places stays on the bar, rather than opening the row under it.
            .pointerInput(Unit) { }
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = BAR_WIDTH).fillMaxWidth()) {
            if (!compact) AskLine(askLabel, onAsk, onTalk, talkLabel, talkIcon)
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = if (compact) 16.dp else 8.dp, top = if (compact) HorizonRise + 6.dp else 0.dp, bottom = if (compact) 6.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Places(places, Modifier.weight(1f))
                if (compact) TalkMoonButton(onTalk, talkLabel, talkIcon, size = 48.dp, disc = 44.dp)
            }
        }
    }
}

@Composable
private fun AskLine(label: String, onAsk: () -> Unit, onTalk: () -> Unit, talkLabel: String, talkIcon: ImageVector) {
    val interaction = remember { MutableInteractionSource() }
    val ink = Theme[colors][textSecondary]
    val shape = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 18.dp, top = HorizonRise + 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .height(56.dp)
                .clip(shape)
                .handCursor()
                .navPressTint(interaction, ink)
                .clickable(interaction, rememberHoverIndication(ink, shape), role = Role.Button, onClick = onAsk)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UnstyledIcon(Glyphs.Search, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            Text(label, style = Theme[typography][body].copy(fontSize = 17.sp), color = ink, singleLine = true, modifier = Modifier.weight(1f))
        }
        TalkMoonButton(onTalk, talkLabel, talkIcon, size = 56.dp, disc = 52.dp)
    }
}

@Composable
private fun Places(places: List<BarPlace>, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val room = maxWidth / places.size.coerceAtLeast(1)
        val style = placeStyle(places, room)
        Row(Modifier.fillMaxWidth().height(PLACE_HEIGHT).placeMoon(places.indexOfFirst { it.selected }, places.size).selectableGroup()) {
            places.forEach { Place(it, style, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Place(place: BarPlace, style: TextStyle, modifier: Modifier) {
    val still = !lunaMotionAllowed()
    val ink by animateColorAsState(Theme[colors][if (place.selected) textColor else textTertiary], if (still) snap() else tween(PLACE_LIGHTS_MILLIS), label = "place")
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxSize()
            .handCursor()
            .clip(shape)
            .navPressTint(interaction, ink)
            .clickable(interaction, rememberHoverIndication(ink, shape), role = Role.Tab, onClick = place.onClick)
            .semantics {
                selected = place.selected
                contentDescription = place.spoken
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            // The place already says its whole name.
            BasicText(
                place.name,
                modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics { },
                style = style.copy(color = ink, fontWeight = if (place.selected) FontWeight.SemiBold else FontWeight.Medium),
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
            if (place.count > 0) Badge(place.count, Modifier.clearAndSetSemantics { })
        }
    }
}

/**
 * The small moon under the place [at] of [of]: to the next one it rolls along the horizon, its front ahead of its back, so
 * it draws out on the way and is round again when it arrives. With no place lit (-1) it goes out where it stood.
 */
@Composable
private fun Modifier.placeMoon(at: Int, of: Int): Modifier {
    val still = !lunaMotionAllowed()
    val stood = remember { mutableIntStateOf(at.coerceAtLeast(0)) }
    if (at >= 0) stood.intValue = at
    val there = stood.intValue.toFloat()
    val quick by animateFloatAsState(there, if (still) snap() else spring(dampingRatio = 0.9f, stiffness = 700f), label = "moon, its front")
    val slow by animateFloatAsState(there, if (still) snap() else spring(dampingRatio = 1f, stiffness = 240f), label = "moon, its back")
    val shines by animateFloatAsState(if (at >= 0) 1f else 0f, if (still) snap() else tween(PLACE_LIGHTS_MILLIS), label = "moon, its light")
    val lit = Theme[colors][accent]
    return drawWithContent {
        drawContent()
        if (of == 0 || shines == 0f) return@drawWithContent
        val room = size.width / of
        val across = PLACE_MOON.toPx()
        val from = (minOf(quick, slow) + 0.5f) * room
        val to = (maxOf(quick, slow) + 0.5f) * room
        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - to else from
        drawRoundRect(
            lit,
            topLeft = Offset(left - across / 2, size.height - PLACE_MOON_UP.toPx() - across),
            size = Size(to - from + across, across),
            cornerRadius = CornerRadius(across / 2),
            alpha = shines,
        )
    }
}

/** The one size all [places] are named in: the design's, or as much smaller as the longest needs to fit its [room]. */
@Composable
private fun placeStyle(places: List<BarPlace>, room: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    val base = Theme[typography][label]
    return with(LocalDensity.current) {
        val wanted = minOf(PLACE_SIZE.toPx(), PLACE_MOST.toPx())
        fun sized(px: Float) = base.copy(fontSize = px.toSp(), lineHeight = (px * 1.35f).toSp())
        // Measured in the heavier weight a selected name has, so choosing a place never changes the size.
        val style = sized(wanted).copy(fontWeight = FontWeight.SemiBold)
        val widths = places.map { measurer.measure(it.name, style = style, maxLines = 1, softWrap = false).size.width.toFloat() }
        val rooms = places.map { (room - PLACE_AIR - if (it.count > 0) BADGE_ROOM else 0.dp).toPx() }
        val least = (PLACE_LEAST.toPx() / wanted).coerceAtMost(1f)
        sized(wanted * (dockTitleScale(widths, rooms, least) ?: least))
    }
}

/**
 * How much smaller names of these [widths] must all be drawn for each to fit its own of [rooms]: 1 when they fit as
 * they are, null when one would need less than [least].
 */
internal fun dockTitleScale(widths: List<Float>, rooms: List<Float>, least: Float): Float? {
    val scale = widths.zip(rooms).minOfOrNull { (width, room) -> if (width > room) room / width else 1f } ?: 1f
    return scale.takeIf { it >= least }
}

/**
 * A light tint of [ink] while a finger holds a navigation control: [rememberHoverIndication] draws a press only for a
 * desktop's mouse. It goes after the clip to the control's shape.
 */
@Composable
fun Modifier.navPressTint(interaction: InteractionSource, ink: Color): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    return if (pressed && !LocalDesktopLayout.current) background(ink.fade(PRESS_TINT)) else this
}

/**
 * Talk: a full moon to press, on the bar and in the composer (at a smaller [size], where it also sends). A disc lit from
 * its upper left, with a little light round it, darker while held, and [icon] in the ink that reads on it. [label] is
 * what screen readers say. A [disc] smaller than [size] stands in the middle of its touch target.
 */
@Composable
fun TalkMoonButton(
    onClick: () -> Unit,
    label: String,
    icon: ImageVector = Glyphs.AudioLines,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    disc: Dp = size,
) {
    val on = Theme[colors][onAccent]
    val high = Theme[colors][accentHigh]
    val mid = Theme[colors][accent]
    val low = Theme[colors][accentLow]
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .size(size)
            .handCursor()
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(disc)
                .glow(CircleShape, Shadow(radius = 24.dp, color = Theme[colors][accentGlow]))
                .clip(CircleShape)
                .drawWithCache {
                    val across = this.size.minDimension
                    val face = Brush.radialGradient(0f to high, 0.55f to mid, 1f to low, center = Offset(across * 0.34f, across * 0.28f), radius = across * 0.86f)
                    onDrawBehind {
                        drawRect(face)
                        if (pressed) drawRect(low.fade(0.55f))
                    }
                }
                // The keyboard's ring in the icon's colour: the accent wouldn't show on the accent.
                .indication(interaction, rememberHoverIndication(on, ring = on, shape = CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            UnstyledIcon(icon, contentDescription = null, tint = on, modifier = Modifier.size(disc * 0.46f))
        }
    }
}

/** On a wide window the places stay within a thumb's reach of each other. */
private val BAR_WIDTH = 560.dp
private val PLACE_HEIGHT = 48.dp
private val PLACE_SIZE = 14.5.sp
private val PLACE_MOST = 18.dp
private val PLACE_LEAST = 11.5.dp
private val PLACE_AIR = 6.dp

/** The moon under the current place: how large, and how far over the bar's foot. */
private val PLACE_MOON = 5.dp
private val PLACE_MOON_UP = 3.dp
private const val PLACE_LIGHTS_MILLIS = 180
private val BADGE_ROOM = 24.dp

private const val PRESS_TINT = 0.08f
