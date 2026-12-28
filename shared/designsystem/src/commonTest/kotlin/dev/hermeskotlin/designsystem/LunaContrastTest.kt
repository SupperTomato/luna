package dev.hermeskotlin.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.composeunstyled.theme.ThemeToken
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Luna's Moonlight, worked out from its tokens: body text reads at 4.5:1 or more on every glass it sits on (the glass
 * composited over the sky's top and over its ground), in Night and Dawn, in every accent; text on the accent and on
 * the user's bubble reads too; and every scheme, old and new, sets every colour token.
 */
class LunaContrastTest {

    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
    }

    private fun moonlight(palette: AccentPalette) = listOf(
        "night" to moonlightNightColors(palette.night),
        "dawn" to moonlightDawnColors(palette.dawn),
    )

    /** Every glass a text sits on: each surface over the ground and over the top of the sky, opaque. */
    private fun grounds(colors: Map<ThemeToken<Color>, Color>): Map<String, Color> {
        val skies = mapOf("ground" to colors.getValue(background), "sky top" to colors.getValue(skyTop))
        val out = LinkedHashMap<String, Color>()
        for ((skyName, sky) in skies) {
            out[skyName] = sky
            for (glass in listOf(surface, surface2, surface3, surfaceElevated, input, well)) {
                out["${glass.name} over $skyName"] = colors.getValue(glass).compositeOver(sky)
            }
        }
        out["sidebar"] = colors.getValue(sidebar)
        return out
    }

    @Test
    fun bodyTextReadsOnEveryGlassAtNightAndAtDawn() {
        for (palette in AccentPalette.all) {
            for ((mode, colors) in moonlight(palette)) {
                for (ink in listOf(text, textSecondary, textTertiary)) {
                    for ((where, ground) in grounds(colors)) {
                        val ratio = contrast(colors.getValue(ink), ground)
                        assertTrue(ratio >= 4.5f, "${palette.name} $mode: ${ink.name} on $where is $ratio:1")
                    }
                }
            }
        }
    }

    @Test
    fun accentTextReadsOnGlassAndOnTheAccentsOwnTint() {
        for (palette in AccentPalette.all) {
            for ((mode, colors) in moonlight(palette)) {
                val ink = colors.getValue(accentText)
                val tinted = listOf(background, skyTop).map { colors.getValue(accentSoft).compositeOver(colors.getValue(surface).compositeOver(colors.getValue(it))) }
                for ((where, ground) in grounds(colors) + tinted.mapIndexed { i, c -> "accent soft over glass $i" to c }) {
                    val ratio = contrast(ink, ground)
                    assertTrue(ratio >= 4.5f, "${palette.name} $mode: accent text on $where is $ratio:1")
                }
            }
        }
    }

    @Test
    fun textOnTheAccentAndOnTheUsersBubbleReads() {
        for (palette in AccentPalette.all) {
            for ((mode, colors) in moonlight(palette)) {
                val onFill = contrast(colors.getValue(onAccent), colors.getValue(accent))
                assertTrue(onFill >= 4.5f, "${palette.name} $mode: on-accent text is $onFill:1")
                for (sky in listOf(background, skyTop)) {
                    val bubble = colors.getValue(userBubble).compositeOver(colors.getValue(sky))
                    val ratio = contrast(colors.getValue(onUserBubble), bubble)
                    assertTrue(ratio >= 4.5f, "${palette.name} $mode: the user's bubble text is $ratio:1")
                }
            }
        }
    }

    @Test
    fun statusColoursReadAsLargeTextAndIcons() {
        for ((mode, colors) in moonlight(AccentPalette.Moonlight)) {
            for (status in listOf(danger, success, warning)) {
                for ((where, ground) in grounds(colors)) {
                    val ratio = contrast(colors.getValue(status), ground)
                    assertTrue(ratio >= 3f, "$mode: ${status.name} on $where is $ratio:1")
                }
            }
        }
    }

    @Test
    fun theMoonsLightIsTheDesignsOwnValues() {
        val night = moonlightNightColors(AccentPalette.Moonlight.night)
        assertEquals(Color(0xFFF5EAD3), night.getValue(accent))
        assertEquals(Color(0xFFF8E9CB), night.getValue(accentText))
        assertEquals(Color.Black, night.getValue(background))
        // By day the one lit key is ink.
        val dawn = moonlightDawnColors(AccentPalette.Moonlight.dawn)
        assertEquals(Color(0xFF1B1C20), dawn.getValue(accent))
        assertEquals(Color(0xFF1B1C20), dawn.getValue(accentText))
        assertEquals(Color.White, dawn.getValue(onAccent))
    }

    @Test
    fun whatWaitsForTheUserReadsWhereverItStands() {
        for ((mode, colors) in moonlight(AccentPalette.Moonlight)) for ((where, ground) in grounds(colors)) {
            val ratio = contrast(colors.getValue(eclipse), ground)
            assertTrue(ratio >= 4.5f, "$mode: ${eclipse.name} on $where is $ratio:1")
        }
    }

    // Every colour token in Tokens.kt: a scheme without one crashes when a component reads it.
    private val allTokens = setOf(
        background, surface, surface2, surface3, well, thumb, surfaceElevated, input, sidebar,
        userBubble, userBubbleStroke, onUserBubble, text, textSecondary, textTertiary, textMuted,
        accent, onAccent, accentText, accentSoft, inverse, onInverse, stroke, strokeStrong,
        danger, success, warning, dangerSoft, successSoft, warningSoft,
        accentHigh, accentLow, accentStroke, accentGlow, navGlass, scrim, moonDark, highlight, sheen, cardShadow, lift,
        horizonHigh, horizonMid, horizonLow, limb, eclipse, earthshine,
        skyTop, skyMid, skyBottom, skyGlow, switchTrackOff, switchThumbOff, switchThumbOn,
        tintPeriwinkle, tintLilac, tintMint, tintRose, tintAmber, tintSky, tintSilver,
    )

    @Test
    fun everySchemeOldAndNewSetsEveryColourToken() {
        for (palette in AccentPalette.all + AccentPalette.custom(Color(0xFF33AA77))) {
            assertEquals(allTokens, moonlightNightColors(palette.night).keys, "${palette.name} night")
            assertEquals(allTokens, moonlightDawnColors(palette.dawn).keys, "${palette.name} dawn")
            assertEquals(allTokens, withLunaExtras(lightColors(palette.light), dark = false).keys, "${palette.name} light")
            assertEquals(allTokens, withLunaExtras(darkColors(palette.dark), dark = true).keys, "${palette.name} dark")
            assertEquals(allTokens, withLunaExtras(pureBlackColors(palette.black), dark = true).keys, "${palette.name} black")
            for (style in DarkStyle.entries) {
                style.colorsFor(palette)?.let { assertEquals(allTokens, it.keys, "${palette.name} ${style.name}") }
            }
        }
    }

    @Test
    fun aLookWithItsOwnBackgroundHasNoSkyAndItsOwnAccentGetsItsOwnHighlights() {
        val base = moonlightNightColors(AccentPalette.Moonlight.night)
        val look = lookColors(base, mapOf(background.name to Color.Black, accent.name to Color(0xFF00FF88)))
        assertEquals(Color.Black, look.getValue(skyTop))
        assertEquals(0f, look.getValue(skyGlow).alpha)
        assertEquals(Color(0xFF00FF88).copy(alpha = 0.34f), look.getValue(accentStroke))
        // A look that changes nothing leaves the sky alone.
        assertEquals(base, lookColors(base, emptyMap()))
    }

    @Test
    fun moonlightIsTheDefaultStyleWithDawnAsItsLightSide() {
        assertEquals(DarkStyle.Moonlight, DarkStyle.of("moonlight"))
        assertEquals(DarkStyle.Moonlight, DarkStyle.of("a-style-from-a-newer-version"))
        assertEquals(DarkStyle.Graphite, DarkStyle.of("graphite"))
        assertEquals(MoonlightNight, DarkStyle.Moonlight.scheme)
        assertEquals(MoonlightDawn, DarkStyle.Moonlight.lightScheme)
        assertEquals(com.composeunstyled.theme.ColorScheme.Light, DarkStyle.Ayu.lightScheme)
        assertEquals(AccentPalette.Moonlight, AccentPalette.all.first())
    }
}
