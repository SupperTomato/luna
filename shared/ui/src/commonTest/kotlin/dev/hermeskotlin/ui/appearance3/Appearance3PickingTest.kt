package dev.hermeskotlin.ui.appearance3

import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.appearance3.Appearance3Tokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** What the Appearance pages set side by side to pick from, and what a colour of the palette is shown with. */
class Appearance3PickingTest {
    @Test
    fun asManyLightsGoInARowAsHaveATargetEachUpToSeven() {
        assertEquals(5, lightsAcross(276.dp))
        assertEquals(6, lightsAcross(316.dp))
        assertEquals(7, lightsAcross(340.dp))
        // A wide pane doesn't spread them out, and a sliver of one still has a column.
        assertEquals(7, lightsAcross(900.dp))
        assertEquals(1, lightsAcross(30.dp))
    }

    @Test
    fun skiesStandAsCloseAsTheirNamesLetThem() {
        assertEquals(3, skiesAcross(312.dp, fontScale = 1f))
        assertEquals(2, skiesAcross(312.dp, fontScale = 1.3f))
        // Small letters don't squeeze them, and there are never more than four or fewer than two.
        assertEquals(3, skiesAcross(400.dp, fontScale = 0.85f))
        assertEquals(4, skiesAcross(900.dp, fontScale = 1f))
        assertEquals(2, skiesAcross(200.dp, fontScale = 2f))
    }

    @Test
    fun everyColourIsSeenInItsOwnSample() {
        for (token in Appearance3Tokens.editable) {
            val (ink, ground) = paletteInkAndGround(token)
            assertTrue(ink in Appearance3Tokens.editable && ground in Appearance3Tokens.editable, "$token is shown as $ink on $ground")
            assertNotEquals(ink, ground, token)
            // The border is drawn round the sample, whatever that is for.
            if (token != Appearance3Tokens.STROKE) assertTrue(token == ink || token == ground, "$token isn't in its own sample")
        }
        assertEquals(Appearance3Tokens.ON_ACCENT to Appearance3Tokens.ACCENT, paletteInkAndGround(Appearance3Tokens.ACCENT))
        assertEquals(Appearance3Tokens.TEXT to Appearance3Tokens.SURFACE_2, paletteInkAndGround(Appearance3Tokens.SURFACE_2))
        assertEquals(Appearance3Tokens.DANGER to Appearance3Tokens.BACKGROUND, paletteInkAndGround(Appearance3Tokens.DANGER))
    }

    @Test
    fun whereAPaletteBeganIsSaidWithAComma() {
        assertEquals("Hermes Desktop, Midnight", paletteSourceWords("Hermes Desktop · Midnight"))
        assertEquals("Midnight", paletteSourceWords("Midnight"))
    }
}
