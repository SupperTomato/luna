package dev.hermeskotlin.designsystem.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ThemeToken
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.DarkStyle
import dev.hermeskotlin.designsystem.background
import dev.hermeskotlin.designsystem.darkColors
import dev.hermeskotlin.designsystem.lightColors
import dev.hermeskotlin.designsystem.moonlightDawnColors
import dev.hermeskotlin.designsystem.moonlightNightColors
import dev.hermeskotlin.designsystem.pureBlackColors
import dev.hermeskotlin.designsystem.surfaceElevated
import dev.hermeskotlin.designsystem.withLunaExtras
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The rules sheets, menus and dialogs lay themselves out by, apart from Compose. */
class ObsidianSheetsTest {

    @Test
    fun tilesShareTheirRowsEvenlyWithTheFullerRowsFirst() {
        assertEquals(emptyList(), sheetTileRows(0, 3))
        assertEquals(listOf(1), sheetTileRows(1, 3))
        assertEquals(listOf(3), sheetTileRows(3, 3))
        // Four never leave one alone on a row of its own.
        assertEquals(listOf(2, 2), sheetTileRows(4, 3))
        assertEquals(listOf(3, 2), sheetTileRows(5, 3))
        assertEquals(listOf(5), sheetTileRows(5, 6))
        for (count in 1..12) for (across in 3..6) {
            val rows = sheetTileRows(count, across)
            assertEquals(count, rows.sum(), "$count tiles, $across across")
            assertTrue(rows.all { it in 1..across }, "$count tiles, $across across: $rows")
            assertTrue(rows.first() - rows.last() <= 1, "$count tiles, $across across: $rows")
        }
    }

    @Test
    fun threeTilesFitTheNarrowestPhoneAndLargeTextIsListedInstead() {
        // The width between a sheet's gutters on a 320 and a 360 dp phone, and on one turned sideways.
        assertEquals(3, sheetTilesAcross(272.dp, 1f))
        assertEquals(3, sheetTilesAcross(312.dp, 1f))
        assertTrue(sheetTilesAcross(592.dp, 1f) >= 5)
        assertEquals(0, sheetTilesAcross(312.dp, 1.3f))
        assertEquals(0, sheetTilesAcross(272.dp, 2f))
        assertEquals(0, sheetTilesAcross(200.dp, 1f))
    }

    @Test
    fun aMenusChoicesPairUpOnlyOnAPhoneAtItsUsualTextSize() {
        assertTrue(menuTilesFit(desktop = false, fontScale = 1f))
        assertTrue(menuTilesFit(desktop = false, fontScale = 1.15f))
        assertFalse(menuTilesFit(desktop = false, fontScale = 1.3f))
        assertFalse(menuTilesFit(desktop = true, fontScale = 1f))
    }

    @Test
    fun anEdgeFadesOnlyWhileThereIsMorePastIt() {
        assertEquals(0f to 0f, scrollFades(at = 0, max = 0, reach = 40f))
        // A list not measured yet says it can scroll for ever.
        assertEquals(0f to 0f, scrollFades(at = 0, max = Int.MAX_VALUE, reach = 40f))
        assertEquals(0f to 1f, scrollFades(at = 0, max = 500, reach = 40f))
        assertEquals(0.5f to 1f, scrollFades(at = 20, max = 500, reach = 40f))
        assertEquals(1f to 0f, scrollFades(at = 500, max = 500, reach = 40f))
        assertEquals(0f to 0.25f, scrollFades(at = 0, max = 10, reach = 40f))
    }

    @Test
    fun aLongMessageLeavesADialogsContentMostOfTheRoom() {
        assertEquals(40, dialogMessageShare(wants = 40, room = 500))
        assertEquals(80, dialogMessageShare(wants = 900, room = 200))
        assertEquals(0, dialogMessageShare(wants = 900, room = 0))
    }

    @Test
    fun aDialogClosesInOnTheEdgesOfASmallWindow() {
        assertEquals(24.dp, dialogMargin(800.dp, least = 8.dp))
        assertEquals(18.dp, dialogMargin(360.dp, least = 8.dp))
        assertEquals(8.dp, dialogMargin(120.dp, least = 8.dp))
        assertEquals(16.dp, dialogMargin(320.dp, least = 16.dp))
    }

    @Test
    fun nothingShowsThroughAPanelInAnyScheme() {
        for ((name, colors) in schemes()) {
            val panel = opaquePanel(colors.getValue(surfaceElevated), colors.getValue(background))
            assertEquals(1f, panel.alpha, "$name: the page's words would ghost behind the panel's own")
        }
        // One that is opaque already keeps its colour exactly.
        assertEquals(Color(0xFF123456), opaquePanel(Color(0xFF123456), Color.Black))
    }

    private fun schemes(): Map<String, Map<ThemeToken<Color>, Color>> = buildMap {
        for (palette in AccentPalette.all) {
            put("${palette.name} night", moonlightNightColors(palette.night))
            put("${palette.name} dawn", moonlightDawnColors(palette.dawn))
            put("${palette.name} light", withLunaExtras(lightColors(palette.light), dark = false))
            put("${palette.name} dark", withLunaExtras(darkColors(palette.dark), dark = true))
            put("${palette.name} black", withLunaExtras(pureBlackColors(palette.black), dark = true))
            for (style in DarkStyle.entries) style.colorsFor(palette)?.let { put("${palette.name} ${style.name}", it) }
        }
    }
}
