package dev.hermeskotlin.wear

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import dev.hermeskotlin.wearlink.WatchAccent

/*
 * Luna on the wrist: the night side of the phone's look, a real Moon over true black. One light, the Moon's, on the one
 * key a page is for; words in two steps of ink; soft panes without a rim. The watch has no design system of its own, so
 * the values are the phone's (designsystem MoonlightColors.kt and AccentPalette.kt), and both draw one picture.
 */

/** True black: its pixels are off, right up to the edge of whatever stands on it. */
internal val WatchNight = Color(0xFF000000)

/** Words, in two steps: what is said, and what is said about it. */
internal val Ink = Color(0xFFF7F2E8)
internal val InkQuiet = Color(0xFFB8B2A6)

/** The Moon's light, near white and warm: its own colour, its highlight and its shade, itself as words, and the ink on it. */
internal val Moonlight = Color(0xFFF5EAD3)
internal val MoonlightHigh = Color(0xFFFFFBF1)
internal val MoonlightLow = Color(0xFFD6C39D)
internal val MoonlightText = Color(0xFFF8E9CB)
internal val OnMoonlight = Color(0xFF17130B)

/** A pane is moonlight at a few percent. [SoftKey] is the step above it that a finger presses. */
internal val Pane = Color(0xFFFFF7E8).copy(alpha = 0.10f)
internal val SoftKey = Color(0xFFFFF7E8).copy(alpha = 0.17f)

/** Something waits for the user: the copper of an eclipsed Moon. This and the colours below never follow the phone's accent. */
internal val Eclipse = Color(0xFFF2906A)

/** Something is under way: the cool light the Earth throws on the Moon's dark side. */
internal val Earthshine = Color(0xFFB4C8DC)
internal val Danger = Color(0xFFFF8A80)
internal val Warning = Color(0xFFEBBE7C)

internal val LunaWatchColors = ColorScheme(
    primary = MoonlightText,
    primaryDim = MoonlightLow,
    primaryContainer = Moonlight,
    onPrimary = OnMoonlight,
    onPrimaryContainer = OnMoonlight,
    background = WatchNight,
    onBackground = Ink,
    surfaceContainerLow = Pane.compositeOver(WatchNight),
    surfaceContainer = Pane.compositeOver(WatchNight),
    surfaceContainerHigh = SoftKey.compositeOver(WatchNight),
    onSurface = Ink,
    onSurfaceVariant = InkQuiet,
    error = Danger,
)

/** The watch's colours: moonlight until the phone sends an accent of its own, which then takes the light's place. */
internal fun watchColors(accent: WatchAccent?): ColorScheme =
    if (accent == null) LunaWatchColors else LunaWatchColors.copy(
        primary = Color(accent.text),
        primaryDim = Color(accent.dim),
        primaryContainer = Color(accent.fill),
        onPrimaryContainer = Color(accent.onFill),
    )

/** Everything the watch draws stands in here: the app, the assistant over the watch face, and a ring. */
@Composable
internal fun LunaWatchTheme(accent: WatchAccent?, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = watchColors(accent)) { content() }
}

// ── The dial ────────────────────────────────────────────────────────────────────────────────────────────────────────

/**
 * How much larger this dial is than the smallest round one ([SmallestDial]), by a fifth at most. Words, keys and margins
 * grow with it, so that every watch shows the same page rather than the same page with more black round it.
 */
internal val LocalDial = compositionLocalOf { 1f }

/** This length, given for the smallest dial, on the one at hand. */
internal val Dp.onDial: Dp
    @Composable @ReadOnlyComposable get() = this * LocalDial.current

/** One screen of the watch: black to its edge, with [LocalDial] set from its width. */
@Composable
internal fun WatchPage(modifier: Modifier = Modifier, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize().background(WatchNight)) {
        val dial = (maxWidth / SmallestDial).coerceIn(1f, 1.2f)
        CompositionLocalProvider(LocalDial provides dial) { content() }
    }
}

private val SmallestDial = 192.dp

/** The least a finger is given to hit. */
internal val WatchTarget = 48.dp

/**
 * The page's one margin: names, quiet lines and headings start on it, and small moons end on it. At 15 % of the dial a
 * line of words clears the bezel all the way from the clock down to the Moon's edge.
 */
internal val WatchGutter = 29.dp

/** How far beyond the words the light of a pressed row reaches, on each side. */
internal val RowReach = 10.dp

internal val WatchKeyShape = RoundedCornerShape(18.dp)
internal val WatchRowShape = RoundedCornerShape(16.dp)

// ── Type ────────────────────────────────────────────────────────────────────────────────────────────────────────────

/** Hanken Grotesk: every word that is read or tapped, as on the phone. */
internal val WatchText = FontFamily(
    Font(R.font.hanken_regular, FontWeight.Normal),
    Font(R.font.hanken_medium, FontWeight.Medium),
    Font(R.font.hanken_semibold, FontWeight.SemiBold),
)

/** Newsreader: what a page or a person says. Never under 16 sp, where its hairlines thin out. */
internal val WatchSerif = FontFamily(Font(R.font.newsreader_display, FontWeight.Normal))

/** A line in the sans; [size] and [line] are sp on the smallest dial ([LocalDial]). */
@Composable
@ReadOnlyComposable
internal fun sans(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Ink, line: Int = size * 13 / 10): TextStyle = TextStyle(
    color = color,
    fontSize = (size * LocalDial.current).sp,
    fontWeight = weight,
    fontFamily = WatchText,
    textDirection = TextDirection.Content,
    lineHeight = (line * LocalDial.current).sp,
)

/** A line in the book serif, broken so that its lines come out about as long as each other. Sizes as in [sans]. */
@Composable
@ReadOnlyComposable
internal fun serif(size: Int, color: Color = Ink, line: Int = size * 5 / 4): TextStyle = TextStyle(
    color = color,
    fontSize = (size * LocalDial.current).sp,
    fontWeight = FontWeight.Normal,
    fontFamily = WatchSerif,
    letterSpacing = (-0.014).em,
    textDirection = TextDirection.Content,
    lineHeight = (line * LocalDial.current).sp,
    lineBreak = LineBreak.Heading,
)

// ── Keys ────────────────────────────────────────────────────────────────────────────────────────────────────────────

/** How a key stands on the page: [Lit], the one thing the page is for; [Soft], a pane to press; [Bare], its sign alone. */
internal enum class KeyLook { Lit, Soft, Bare }

@Composable
private fun keyInk(look: KeyLook, enabled: Boolean): Color = when {
    !enabled -> InkQuiet
    look == KeyLook.Lit -> MaterialTheme.colorScheme.onPrimaryContainer
    else -> Ink
}

/**
 * Light falls on a lit key from above. An accent the phone sent stays flat: its ink is only known to read on the accent
 * itself, not on a lighter step of it.
 */
private fun litFace(fill: Color): Brush =
    if (fill != Moonlight) SolidColor(fill)
    else Brush.verticalGradient(listOf(lerp(Moonlight, MoonlightHigh, 0.85f), lerp(Moonlight, MoonlightLow, 0.22f)))

/**
 * A key with a word on it. The whole word shows, over as many lines as large type needs: the page scrolls, the key never
 * cuts. With an [icon] the word is only said to a screen reader.
 */
@Composable
internal fun WatchKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    look: KeyLook = KeyLook.Soft,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    shape: Shape = WatchKeyShape,
) {
    val face = when {
        look == KeyLook.Bare -> SolidColor(Color.Transparent)
        look == KeyLook.Lit && enabled -> litFace(MaterialTheme.colorScheme.primaryContainer)
        else -> SolidColor(SoftKey)
    }
    val ink = if (look == KeyLook.Bare && enabled) MaterialTheme.colorScheme.primary else keyInk(look, enabled)
    Box(
        modifier
            .sizeIn(minWidth = WatchTarget.onDial, minHeight = WatchTarget.onDial)
            .clip(shape)
            .background(face)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(24.dp.onDial), tint = ink)
        else Text(label, style = sans(14, FontWeight.SemiBold, ink), textAlign = TextAlign.Center)
    }
}

/**
 * A round key with a sign on it. [KeyLook.Lit] is a full moon to press, with a little of its light on the ground round it.
 * [label] is what a screen reader says.
 */
@Composable
internal fun MoonKey(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    look: KeyLook = KeyLook.Soft,
    enabled: Boolean = true,
) {
    val fill = MaterialTheme.colorScheme.primaryContainer
    val disc = 42.dp.onDial
    Box(
        modifier
            .size(WatchTarget.onDial)
            // Outside the clip: the glow is wider than what a finger hits.
            .drawBehind { if (look == KeyLook.Lit) drawKeyGlow(fill, disc.toPx() / 2) }
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(disc).drawBehind {
                when (look) {
                    KeyLook.Lit -> drawLitDisc(fill)
                    KeyLook.Soft -> drawCircle(SoftKey)
                    KeyLook.Bare -> Unit
                }
            },
        )
        Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(22.dp.onDial), tint = keyInk(look, enabled))
    }
}

private fun DrawScope.drawLitDisc(fill: Color) {
    if (fill != Moonlight) return drawCircle(fill)
    val across = size.minDimension
    drawCircle(
        Brush.radialGradient(
            0f to MoonlightHigh, 0.55f to Moonlight, 1f to MoonlightLow,
            center = Offset(across * 0.34f, across * 0.28f), radius = across * 0.86f,
        ),
    )
}

private fun DrawScope.drawKeyGlow(fill: Color, disc: Float) {
    val reach = disc * 1.7f
    drawCircle(
        Brush.radialGradient(0.5f to fill.copy(alpha = 0.28f), 0.72f to fill.copy(alpha = 0.10f), 1f to fill.copy(alpha = 0f), center = center, radius = reach),
        radius = reach,
    )
}
