package dev.hermeskotlin.designsystem.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.composeunstyled.theme.ThemeToken
import dev.hermeskotlin.designsystem.*
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * How the shared controls are drawn, worked out from the theme's tokens: their words read on them in every scheme, only
 * the thing to do and the thing that is picked are lit, what's off lies flat, and the shapes and slides hold at any size
 * and in both directions.
 */
class ObsidianControlsTest {

    /** Black on white with no glass, light or tint, and a segment's pick in the same ink as its words: an E Ink look. */
    private val inkOnPaper: Map<String, Color> =
        listOf(background, surface, surface2, well, input, surfaceElevated, onAccent, onInverse).associate { it.name to Color.White } +
            listOf(thumb, text, textSecondary, textTertiary, accent, accentText, accentHigh, accentLow, accentStroke, inverse, stroke, strokeStrong, danger)
                .associate { it.name to Color.Black } +
            listOf(accentSoft, dangerSoft, highlight, cardShadow, lift).associate { it.name to Color.Transparent } +
            (surface3.name to Color(0xFFEDEDED))

    private fun schemesOf(p: AccentPalette): Map<String, Map<ThemeToken<Color>, Color>> = mapOf(
        "${p.name} night" to moonlightNightColors(p.night),
        "${p.name} dawn" to moonlightDawnColors(p.dawn),
        "${p.name} light" to withLunaExtras(lightColors(p.light), dark = false),
        "${p.name} dark" to withLunaExtras(darkColors(p.dark), dark = true),
        "${p.name} black" to withLunaExtras(pureBlackColors(p.black), dark = true),
    )

    /** Every scheme the app can be drawn in: each accent on each ground, the styles with their own colours, and E Ink. */
    private val schemes: Map<String, Map<ThemeToken<Color>, Color>> = buildMap {
        for (p in AccentPalette.all + AccentPalette.custom(Color(0xFF33AA77))) putAll(schemesOf(p))
        for (style in DarkStyle.entries) style.colorsFor(AccentPalette.Moonlight)?.let { put(style.name, it) }
        put("ink on paper", lookColors(moonlightNightColors(AccentPalette.Moonlight.night), inkOnPaper))
    }

    private fun Map<ThemeToken<Color>, Color>.controls() = controlColorsFrom { getValue(it) }

    /** What a control sits on: the page, a card on it, a sheet over it. */
    private fun Map<ThemeToken<Color>, Color>.grounds(): List<Color> {
        val page = getValue(background)
        return listOf(page, getValue(surface).compositeOver(page), getValue(surfaceElevated).compositeOver(page))
    }

    private fun assertReads(ink: Color, fill: Color, on: List<Color>, least: Float, what: String) {
        for (ground in on) {
            val ratio = accentContrast(ink, fill.compositeOver(ground))
            assertTrue(ratio >= least, "$what reads at $ratio:1 on ${accentHex(ground)}")
        }
    }

    // ── Buttons ─────────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun aButtonsWordsReadOnItsKeyInEveryScheme() {
        for ((name, tokens) in schemes) for (variant in ButtonVariant.entries) {
            val on = buttonLook(variant, true, tokens.controls())
            assertReads(on.ink, on.fill, tokens.grounds(), 4.5f, "$name: $variant")
            // Off, they are quiet, but can still be read.
            val off = buttonLook(variant, false, tokens.controls())
            assertReads(off.ink, off.fill, tokens.grounds(), 3f, "$name: $variant while off")
        }
    }

    @Test
    fun onlyThePrimaryIsFilledWithTheAccent() {
        // Lit from above, so its fill is a step brighter than the accent and its foot a step deeper.
        fun near(a: Color, b: Color) = abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < 0.4f
        for ((name, tokens) in schemesOf(AccentPalette.Blue)) {
            val c = tokens.controls()
            val filled = ButtonVariant.entries.filter { variant -> buttonLook(variant, true, c).let { it.fill.alpha == 1f && near(it.fill, c.accent) && near(it.foot, c.accent) } }
            assertEquals(listOf(ButtonVariant.Primary), filled, name)
        }
    }

    @Test
    fun aButtonThatIsOffLiesFlatWithNoAccentInIt() {
        for ((name, tokens) in schemesOf(AccentPalette.Moonlight)) {
            val c = tokens.controls()
            val lit = setOf(c.accent, c.accentText, c.accentHigh, c.accentLow)
            for (variant in ButtonVariant.entries) {
                val off = buttonLook(variant, false, c)
                for (drawn in listOf(off.fill, off.foot, off.ink, off.rim)) assertFalse(drawn in lit, "$name: $variant keeps the accent while off")
                assertEquals(off.fill, off.foot, "$name: $variant catches light while off")
            }
        }
    }

    // ── Picks ───────────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun aChipsWordsReadWhetherOrNotItIsPicked() {
        for ((name, tokens) in schemes) {
            val c = tokens.controls()
            for (look in listOf(chipLook(false, false, c), chipLook(true, false, c), chipLook(true, true, c))) {
                assertReads(look.ink, look.fill, tokens.grounds(), 4.5f, "$name: a chip")
            }
        }
    }

    @Test
    fun aPickedChipStandsOutFromTheOnesBesideItInEveryScheme() {
        for ((name, tokens) in schemes) {
            val c = tokens.controls()
            for (ground in tokens.grounds()) {
                val picked = chipLook(true, false, c).fill.compositeOver(ground)
                val other = chipLook(false, false, c).fill.compositeOver(ground)
                assertTrue(accentContrast(picked, other) >= 2f, "$name: a picked chip is only ${accentContrast(picked, other)}:1 from one that isn't")
            }
        }
    }

    @Test
    fun aSegmentsLabelReadsOnItsThumbAndInItsTrack() {
        for ((name, tokens) in schemes) {
            val c = tokens.controls()
            val look = segmentLook(c, enabled = true)
            val card = c.surface.compositeOver(c.ground)
            val track = look.track.compositeOver(card)
            assertReads(look.picked, look.thumb, listOf(track), 4.5f, "$name: the picked segment")
            assertReads(look.other, look.track, listOf(card), 4.5f, "$name: another segment")
        }
    }

    @Test
    fun aSegmentsThumbStandsOutFromItsTrackOnADarkGround() {
        for ((name, tokens) in schemes) {
            val c = tokens.controls()
            if (c.ground.luminance() > 0.5f) continue
            val look = segmentLook(c, enabled = true)
            val track = look.track.compositeOver(c.surface.compositeOver(c.ground))
            val ratio = accentContrast(look.thumb.compositeOver(track), track)
            assertTrue(ratio >= 1.1f, "$name: the thumb is only $ratio:1 from its track")
        }
    }

    @Test
    fun theThumbSlidesTowardTheOptionInEitherDirection() {
        assertEquals(0f, segmentStart(0f, count = 3, width = 300f, rtl = false))
        assertEquals(200f, segmentStart(2f, count = 3, width = 300f, rtl = false))
        // Right to left, the first option is at the right end.
        assertEquals(200f, segmentStart(0f, count = 3, width = 300f, rtl = true))
        assertEquals(0f, segmentStart(2f, count = 3, width = 300f, rtl = true))
        // Halfway through a slide it is halfway between the two.
        assertEquals(50f, segmentStart(0.5f, count = 3, width = 300f, rtl = false))
        assertEquals(150f, segmentStart(0.5f, count = 3, width = 300f, rtl = true))
    }

    @Test
    fun anArrowKeyGoesTowardTheOptionItPointsAt() {
        assertEquals(1, segmentStep(towardRight = true, rtl = false))
        assertEquals(-1, segmentStep(towardRight = false, rtl = false))
        assertEquals(-1, segmentStep(towardRight = true, rtl = true))
        assertEquals(1, segmentStep(towardRight = false, rtl = true))
    }

    @Test
    fun theSwitchsThumbRestsAsFarFromEitherEnd() {
        assertEquals(15f, switchThumbCentre(0f, width = 50f, end = 15f, rtl = false))
        assertEquals(35f, switchThumbCentre(1f, width = 50f, end = 15f, rtl = false))
        assertEquals(35f, switchThumbCentre(0f, width = 50f, end = 15f, rtl = true))
        assertEquals(15f, switchThumbCentre(1f, width = 50f, end = 15f, rtl = true))
    }

    // ── Fields ──────────────────────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun aFocusedFieldsEdgeIsSeenOnThePageInEveryScheme() {
        for ((name, tokens) in schemes) {
            val c = tokens.controls()
            val edge = fieldLook(c, enabled = true, wrong = false).focused
            val ratio = accentContrast(edge, c.ground)
            assertTrue(ratio >= 3f, "$name: the focused edge is $ratio:1 on the page")
        }
    }

    @Test
    fun aWrongFieldSaysSoAndOneThatIsOffIsQuiet() {
        val c = schemesOf(AccentPalette.Moonlight).values.first().controls()
        val rest = fieldLook(c, enabled = true, wrong = false)
        val wrong = fieldLook(c, enabled = true, wrong = true)
        assertEquals(c.danger, wrong.focused, "typing in it doesn't make it right")
        assertTrue(wrong.fill != rest.fill, "it is as calm as one that's right")
        for ((name, tokens) in schemes) {
            val own = tokens.controls()
            val ratio = accentContrast(fieldLook(own, enabled = true, wrong = true).edge.compositeOver(own.ground), own.ground)
            assertTrue(ratio >= 3f, "$name: a wrong field's edge is $ratio:1 on the page")
        }
        val off = fieldLook(c, enabled = false, wrong = false)
        assertEquals(c.text3, off.ink)
        assertTrue(off.fill != rest.fill && off.ink != rest.ink, "a field that's off must not look ready to type in")
    }

    // ── The finish they share ───────────────────────────────────────────────────────────────────────────────────────

    @Test
    fun anInkReadsOnAnyFillAPaletteCanBring() {
        val steps = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        // Two greys that read on almost nothing: the worst pair a palette could bring.
        for (r in steps) for (g in steps) for (b in steps) {
            val fill = Color(r, g, b)
            val ink = controlInk(fill, Color(0xFF777777), Color(0xFF888888))
            assertTrue(accentContrast(ink, fill) >= 4.5f, "${accentHex(ink)} on ${accentHex(fill)}: ${accentContrast(ink, fill)}:1")
        }
        // A pair that already reads is left as it is.
        assertEquals(Color.White, controlInk(Color.Black, Color.White, Color.Black))
    }

    @Test
    fun aPaneHasAnOutlineOnlyWhereLightCantRaiseIt() {
        val hair = Color.White.copy(alpha = 0.10f)
        val firm = Color.White.copy(alpha = 0.20f)
        fun rim(night: Boolean, floating: Boolean, paper: Boolean) = glassRim(hair, firm, night, floating, paper)
        assertEquals(Color.Transparent, rim(night = true, floating = false, paper = false))
        // A floating one at night has no shadow to be told by; on paper a hairline does it.
        assertTrue(rim(night = true, floating = true, paper = false).alpha > rim(night = false, floating = true, paper = false).alpha)
        assertTrue(rim(night = false, floating = false, paper = true).alpha > 0f)
        // A look that outlines things (high contrast, E Ink) keeps every pane's.
        assertEquals(Color.White, glassRim(Color.White, Color.White, night = true, floating = false, paper = false))
    }

    @Test
    fun aKeyIsNeverAPillAndItsInnerCurveRunsParallel() {
        for (height in listOf(20f, 30f, 36f, 44f, 48f, 52f, 96f)) {
            val corner = controlCorner(height, most = 16f)
            assertTrue(corner < height / 2f && corner <= 16f, "a key $height tall has corners of $corner")
        }
        assertEquals(12f, controlCorner(36f, most = 16f))
        assertEquals(16f, controlCorner(52f, most = 16f))
        // A thumb 3 inside a 42 tall track: 14 outside, 11 inside.
        assertEquals(controlCorner(42f, most = 16f) - 3f, controlCorner(36f, most = 16f, inset = 3f))
        assertEquals(0f, controlCorner(2f, most = 16f, inset = 8f))
    }

    @Test
    fun aPressMovesAWideKeysEdgesNoFurtherThanANarrowOnes() {
        for (width in listOf(80f, 160f, 328f)) {
            assertEquals(2f, (1f - settledScale(Size(width, 44f), by = 1f)) * width, 0.01f, "$width wide")
        }
        assertEquals(1f, settledScale(Size.Zero, by = 1f))
        assertTrue(settledScale(Size(12f, 12f), by = 1f) >= 0.9f, "a tiny key must not shrink away")
    }

    @Test
    fun aLoadingBarShowsOnACardAndTheLightCrossingItIsLighter() {
        for ((name, tokens) in schemes) {
            val c = tokens.controls()
            val night = c.ground.luminance() < 0.5f
            val card = c.surface.compositeOver(c.ground)
            val (bar, light) = skeletonTones(c.surface2, c.surface3, night)
            val rest = bar.compositeOver(card)
            assertTrue(accentContrast(rest, card) >= 1.02f, "$name: a resting bar can't be seen on a card")
            assertTrue(light.compositeOver(card).luminance() > rest.luminance(), "$name: the light crossing it is darker")
        }
    }

    @Test
    fun anyAccentAndAnyStatusColourMakesAReadableDisc() {
        for ((name, tokens) in schemes) {
            val night = tokens.getValue(background).luminance() < 0.5f
            for (token in listOf(accent, danger, success, warning)) {
                val (disc, glyph) = tintedIconColors(tokens.getValue(token), night, Color.White, Color.White)
                assertTrue(accentContrast(disc, glyph) >= 3f, "$name: ${token.name} is ${accentContrast(disc, glyph)}:1 on its disc")
            }
        }
    }

    @Test
    fun aTintWithNoHueGetsNone() {
        for (tint in listOf(Color.Black, Color.White, Color(0xFF808080))) for (night in listOf(true, false)) {
            val (disc, glyph) = tintedIconColors(tint, night, Color.White, Color.White)
            for (c in listOf(disc, glyph)) {
                val spread = maxOf(abs(c.red - c.green), abs(c.green - c.blue), abs(c.red - c.blue))
                assertTrue(spread < 0.01f, "${accentHex(tint)} night=$night came out as ${accentHex(c)}")
            }
        }
    }
}
