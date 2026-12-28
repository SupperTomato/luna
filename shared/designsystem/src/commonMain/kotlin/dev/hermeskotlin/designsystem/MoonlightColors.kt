package dev.hermeskotlin.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import com.composeunstyled.theme.ColorScheme
import com.composeunstyled.theme.ThemeToken

/** Luna at night: the dark side of the default look ([DarkStyle.Moonlight]). */
val MoonlightNight = ColorScheme("moonlight_night")

/** Luna by day: the light side of the default look, for whoever picked Moonlight as the dark style. */
val MoonlightDawn = ColorScheme("moonlight_dawn")

/**
 * Night is a true black sky. What stands on it is warm glass, moonlight at a few percent, so black pixels stay off right
 * up to the edge of a card, and the words are the colour of moonlit paper. Day is a silver print: cool grey ground,
 * white paper, ink for the accent. Only cards and controls are translucent; sheets, dialogs, menus and the bar are
 * opaque, so nothing shows through under their words.
 * Kept apart from HermesTheme.kt, which loads the fonts, so tests can read the colours without Android resources.
 */
internal object Moonlight {
    /** Moonlight itself: every pane and hairline at night is this at a few percent. */
    val Light = Color(0xFFFFF7E8)

    val NightGround = Color.Black
    val NightText = Color(0xFFF7F2E8)
    val NightText2 = Color(0xFFCFC9BD)
    // Quiet words still read at 7:1 on a sheet's lightest ground, not only on black.
    val NightText3 = Color(0xFFB8B2A6)
    val NightText4 = Color(0xFFA09A8E)
    val NightElevated = Color(0xFF161513)
    val NightHigh = Color(0xFF23211D)
    val NightMid = Color(0xFF121110)
    val NightLow = Color(0xFF0A0A0A)
    val NightLimb = Color(0xFFFFF1D2)
    val NightEclipse = Color(0xFFF2906A)
    val NightEarthshine = Color(0xFFB4C8DC)
    val NightDanger = Color(0xFFFF8A80)
    val NightSuccess = Color(0xFF9CCBA6)
    val NightWarning = Color(0xFFEBBE7C)

    val DayInk = Color(0xFF16171A)
    val DayGround = Color(0xFFECEDEF)
    val DayTop = Color(0xFFF3F4F5)
    val DayBottom = Color(0xFFE7E9EC)
    val DayText = Color(0xFF16171A)
    val DayText2 = Color(0xFF3F4249)
    val DayText3 = Color(0xFF4E525B)
    val DayText4 = Color(0xFF5A5E68)
    val DayElevated = Color(0xFFFAFAFB)
    val DayHigh = Color.White
    val DayMid = Color(0xFFF9F9FA)
    val DayLow = Color(0xFFF6F6F7)
    val DayEclipse = Color(0xFF9A3912)
    val DayEarthshine = Color(0xFF2F5F92)
    val DayDanger = Color(0xFFB3261E)
    val DaySuccess = Color(0xFF23774A)
    val DayWarning = Color(0xFF8A5D0C)
}

/** The seven category tints, the same in every scheme: the small worlds' own colours, as pale minerals. */
internal val LunaTints: Map<ThemeToken<Color>, Color> = mapOf(
    tintPeriwinkle to Color(0xFF8FB0EA),
    tintLilac to Color(0xFFC3A8E6),
    tintMint to Color(0xFF8BC9A2),
    tintRose to Color(0xFFE88C98),
    tintAmber to Color(0xFFF0B45E),
    tintSky to Color(0xFF7CC5CB),
    tintSilver to Color(0xFFC5C8CF),
)

/** Night's colours in the accent [a] (its [AccentPalette.night] side). Every colour token is set. */
internal fun moonlightNightColors(a: AccentColors): Map<ThemeToken<Color>, Color> = mapOf(
    background to Moonlight.NightGround,
    surface to Moonlight.Light.copy(alpha = 0.066f),
    surface2 to Moonlight.Light.copy(alpha = 0.10f),
    surface3 to Moonlight.Light.copy(alpha = 0.155f),
    // On black there is nothing to sink into: what is recessed is outlined by its own faint light instead.
    well to Moonlight.Light.copy(alpha = 0.045f),
    thumb to Moonlight.Light.copy(alpha = 0.19f),
    surfaceElevated to Moonlight.NightElevated,
    input to Moonlight.Light.copy(alpha = 0.09f),
    sidebar to Moonlight.NightGround,
    userBubble to Moonlight.Light.copy(alpha = 0.10f),
    userBubbleStroke to Color.Transparent,
    onUserBubble to Moonlight.NightText,
    text to Moonlight.NightText,
    textSecondary to Moonlight.NightText2,
    textTertiary to Moonlight.NightText3,
    textMuted to Moonlight.NightText4,
    accent to a.accent,
    onAccent to a.onAccent,
    accentText to a.text,
    accentSoft to a.soft,
    inverse to Moonlight.NightText,
    onInverse to Moonlight.NightGround,
    stroke to Moonlight.Light.copy(alpha = 0.10f),
    strokeStrong to Moonlight.Light.copy(alpha = 0.20f),
    danger to Moonlight.NightDanger,
    success to Moonlight.NightSuccess,
    warning to Moonlight.NightWarning,
    dangerSoft to Moonlight.NightDanger.copy(alpha = 0.14f),
    successSoft to Moonlight.NightSuccess.copy(alpha = 0.13f),
    warningSoft to Moonlight.NightWarning.copy(alpha = 0.13f),
    accentHigh to a.high,
    accentLow to a.low,
    accentStroke to a.stroke,
    accentGlow to a.glow,
    navGlass to Moonlight.NightElevated.copy(alpha = 0.97f),
    scrim to Color(0xD6000000),
    moonDark to Color(0xFF1C1B19),
    highlight to Moonlight.NightLimb.copy(alpha = 0.62f),
    sheen to Moonlight.Light.copy(alpha = 0.05f),
    horizonHigh to Moonlight.NightHigh,
    horizonMid to Moonlight.NightMid,
    horizonLow to Moonlight.NightLow,
    limb to Moonlight.NightLimb,
    eclipse to Moonlight.NightEclipse,
    earthshine to Moonlight.NightEarthshine,
    cardShadow to Color.Transparent,
    lift to Color.Black.copy(alpha = 0.55f),
    skyTop to Moonlight.NightGround,
    skyMid to Moonlight.NightGround,
    skyBottom to Moonlight.NightGround,
    // Nothing is lit on black but the Moon and the stars; this only says that the scheme has a sky.
    skyGlow to Moonlight.NightLimb.copy(alpha = 0.10f),
    switchTrackOff to Moonlight.Light.copy(alpha = 0.15f),
    switchThumbOff to Moonlight.NightText3,
    switchThumbOn to a.onAccent,
) + LunaTints

/** Day's colours in the accent [a] (its [AccentPalette.dawn] side). Every colour token is set. */
internal fun moonlightDawnColors(a: AccentColors): Map<ThemeToken<Color>, Color> = mapOf(
    background to Moonlight.DayGround,
    surface to Color.White.copy(alpha = 0.84f),
    surface2 to Moonlight.DayInk.copy(alpha = 0.06f),
    surface3 to Moonlight.DayInk.copy(alpha = 0.105f),
    well to Moonlight.DayInk.copy(alpha = 0.045f),
    thumb to Color.White,
    surfaceElevated to Moonlight.DayElevated,
    input to Moonlight.DayInk.copy(alpha = 0.055f),
    sidebar to Moonlight.DayTop,
    userBubble to Moonlight.DayInk.copy(alpha = 0.07f),
    userBubbleStroke to Color.Transparent,
    onUserBubble to Moonlight.DayText,
    text to Moonlight.DayText,
    textSecondary to Moonlight.DayText2,
    textTertiary to Moonlight.DayText3,
    textMuted to Moonlight.DayText4,
    accent to a.accent,
    onAccent to a.onAccent,
    accentText to a.text,
    accentSoft to a.soft,
    inverse to Moonlight.DayText,
    onInverse to Color.White,
    stroke to Moonlight.DayInk.copy(alpha = 0.11f),
    strokeStrong to Moonlight.DayInk.copy(alpha = 0.22f),
    danger to Moonlight.DayDanger,
    success to Moonlight.DaySuccess,
    warning to Moonlight.DayWarning,
    dangerSoft to Moonlight.DayDanger.copy(alpha = 0.10f),
    successSoft to Moonlight.DaySuccess.copy(alpha = 0.10f),
    warningSoft to Moonlight.DayWarning.copy(alpha = 0.11f),
    accentHigh to a.high,
    accentLow to a.low,
    accentStroke to a.stroke,
    accentGlow to a.glow,
    navGlass to Color.White.copy(alpha = 0.97f),
    scrim to Color(0x73101114),
    moonDark to Color(0xFFD3D5DA),
    highlight to Color.Transparent,
    sheen to Color.White.copy(alpha = 0.5f),
    horizonHigh to Moonlight.DayHigh,
    horizonMid to Moonlight.DayMid,
    horizonLow to Moonlight.DayLow,
    limb to Color.White,
    eclipse to Moonlight.DayEclipse,
    earthshine to Moonlight.DayEarthshine,
    cardShadow to Moonlight.DayInk.copy(alpha = 0.10f),
    lift to Moonlight.DayInk.copy(alpha = 0.22f),
    skyTop to Moonlight.DayTop,
    skyMid to Moonlight.DayGround,
    skyBottom to Moonlight.DayBottom,
    skyGlow to Color.White.copy(alpha = 0.7f),
    switchTrackOff to Moonlight.DayInk.copy(alpha = 0.15f),
    switchThumbOff to Moonlight.DayText3,
    switchThumbOn to a.onAccent,
) + LunaTints

/**
 * The Luna tokens an older scheme (graphite, light, pure black, the editor styles) doesn't set, worked out from its
 * own colours so it keeps its look: no sky, no light on its panes, a switch in its accent, and a horizon in the colour
 * of its sheets with its own words' colour on the edge. [dark] says which side the scheme is.
 */
internal fun withLunaExtras(base: Map<ThemeToken<Color>, Color>, dark: Boolean): Map<ThemeToken<Color>, Color> {
    val fill = base.getValue(accent)
    val ground = base.getValue(background)
    val sheet = base.getValue(surfaceElevated).compositeOver(ground)
    return base + mapOf(
        accentHigh to lerp(fill, Color.White, if (dark) 0.35f else 0.18f),
        accentLow to lerp(fill, Color.Black, 0.22f),
        accentStroke to fill.copy(alpha = 0.34f),
        accentGlow to fill.copy(alpha = 0.3f),
        navGlass to base.getValue(surfaceElevated),
        scrim to Color.Black.copy(alpha = if (dark) 0.6f else 0.45f),
        moonDark to base.getValue(surface3).compositeOver(ground),
        highlight to Color.Transparent,
        sheen to Color.Transparent,
        horizonHigh to if (dark) lerp(sheet, Color.White, 0.045f) else sheet,
        horizonMid to sheet,
        horizonLow to if (dark) lerp(sheet, ground, 0.5f) else sheet,
        limb to if (dark) base.getValue(text) else Color.White,
        eclipse to base.getValue(warning),
        earthshine to if (dark) Moonlight.NightEarthshine else Moonlight.DayEarthshine,
        cardShadow to Color.Transparent,
        lift to Color.Black.copy(alpha = if (dark) 0.4f else 0.16f),
        skyTop to ground,
        skyMid to ground,
        skyBottom to ground,
        skyGlow to Color.Transparent,
        switchTrackOff to base.getValue(surface3).compositeOver(ground),
        switchThumbOff to base.getValue(textTertiary),
        switchThumbOn to base.getValue(onAccent),
    ) + LunaTints
}

/**
 * This colour at [fraction] of its own opacity. Use it rather than `copy(alpha = x)` on a theme colour: Luna's glass
 * tokens are already translucent (moonlight at 6.6 % at Night), and setting their alpha outright turns them solid.
 */
fun Color.fade(fraction: Float): Color = copy(alpha = alpha * fraction)
