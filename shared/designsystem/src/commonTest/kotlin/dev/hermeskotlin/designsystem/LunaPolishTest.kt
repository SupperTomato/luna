package dev.hermeskotlin.designsystem

import androidx.compose.ui.graphics.Color
import dev.hermeskotlin.designsystem.components.MoonPhase
import dev.hermeskotlin.designsystem.components.moonPicture
import dev.hermeskotlin.designsystem.components.moonPictureIndex
import dev.hermeskotlin.designsystem.components.scrollThumb
import dev.hermeskotlin.designsystem.components.tintedIconColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Luna's polish: the OKLCH maths, the tinted icons' mixes, the month's pictures and the phone's thumb. */
class LunaPolishTest {

    private fun close(a: Color, b: Color, tolerance: Float = 1.5f / 255f) =
        abs(a.red - b.red) <= tolerance && abs(a.green - b.green) <= tolerance && abs(a.blue - b.blue) <= tolerance

    @Test
    fun oklchRoundTripsSrgbColours() {
        for (c in listOf(Color(0xFF9DB4FF), Color(0xFFF3C27E), Color(0xFF060912), Color(0xFFFFFFFF), Color(0xFF808080))) {
            val back = LunaOklch.of(c).toColor()
            assertTrue(close(c, back), "$c came back as $back")
        }
    }

    @Test
    fun oklchMatchesPublishedValues() {
        // White is L 1 with no chroma; pure red is L 0.628, C 0.258 (CSS Color 4's oklch()).
        val white = LunaOklch.of(Color.White)
        assertEquals(1f, white.l, 0.001f)
        assertEquals(0f, white.c, 0.001f)
        val red = LunaOklch.of(Color.Red)
        assertEquals(0.628f, red.l, 0.002f)
        assertEquals(0.258f, red.c, 0.002f)
    }

    private val tints = listOf(
        Color(0xFF9DB4FF), Color(0xFFC6A8FF), Color(0xFF82DCC6), Color(0xFFF2A7C3),
        Color(0xFFF3C27E), Color(0xFF8FD3F5), Color(0xFFB8C2D6),
    )

    @Test
    fun everyTintKeepsItsGlyphReadableOnItsCircle() {
        for (night in listOf(true, false)) {
            for (t in tints) {
                val (fill, glyph) = tintedIconColors(t, night, Color.White, Color.White)
                assertTrue(accentContrast(fill, glyph) >= 3f, "${accentHex(t)} night=$night: ${accentContrast(fill, glyph)}")
            }
        }
    }

    @Test
    fun theSevenCirclesStayApart() {
        for (night in listOf(true, false)) {
            val fills = tints.map { tintedIconColors(it, night, Color.White, Color.White).first }
            for (i in fills.indices) for (j in i + 1 until fills.size) {
                val d = abs(fills[i].red - fills[j].red) + abs(fills[i].green - fills[j].green) + abs(fills[i].blue - fills[j].blue)
                assertTrue(d > 0.04f, "night=$night: tints $i and $j look alike")
            }
        }
    }

    @Test
    fun theMonthRunsThroughAllSixteenPicturesInOrder() {
        val month = MoonPhase.SYNODIC_DAYS
        assertEquals((0..15).toList(), (0..15).map { moonPictureIndex(MoonPhase.ofAge(month * it / 16)) })
        // Halfway is full, and the last hours before a new moon already show the new one.
        assertEquals(8, moonPictureIndex(MoonPhase.ofAge(month / 2)))
        assertEquals(0, moonPictureIndex(MoonPhase.ofAge(month - 0.1)))
        assertEquals("moon_08", moonPicture(MoonPhase.Full, small = false, day = false))
        assertEquals("moon_ds_08", moonPicture(MoonPhase.Full, small = true, day = true))
    }

    @Test
    fun thePhonesThumbFollowsTheScroll() {
        assertNull(scrollThumb(800f, 0f, 0f, 800f))
        val (top0, h) = scrollThumb(800f, 0f, 800f, 800f)!!
        assertEquals(0f, top0)
        assertEquals(400f, h)
        val (top1, _) = scrollThumb(800f, 800f, 800f, 800f)!!
        assertEquals(400f, top1)
        // A very long list keeps a thumb big enough to see.
        assertTrue(scrollThumb(800f, 0f, 1_000_000f, 800f)!!.second >= 48f)
    }
}
