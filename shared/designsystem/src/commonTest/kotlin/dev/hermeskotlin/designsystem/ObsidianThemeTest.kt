package dev.hermeskotlin.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ObsidianThemeTest {
    @Test fun nightIsBlackFromTopToBottomInEveryAccent() {
        for (palette in AccentPalette.all) {
            val colors = moonlightNightColors(palette.night)
            for (token in listOf(background, skyTop, skyMid, skyBottom, sidebar)) {
                assertEquals(Color.Black, colors.getValue(token), "${palette.name}: ${token.name}")
            }
        }
    }

    @Test fun modalIsOpaqueAndElevationStillReadsOnOled() {
        for (scheme in listOf(moonlightNightColors(AccentPalette.Moonlight.night), moonlightDawnColors(AccentPalette.Moonlight.dawn))) {
            assertEquals(1f, scheme.getValue(surfaceElevated).alpha)
            assertTrue(scheme.getValue(navGlass).alpha >= 0.96f)
        }
        val night = moonlightNightColors(AccentPalette.Moonlight.night)
        val levels = listOf(background, surface, surface2, surface3).map { night.getValue(it).compositeOver(Color.Black).luminance() }
        assertTrue(levels.zipWithNext().all { (a, b) -> b > a })
        assertTrue(night.getValue(textTertiary).luminance() > 0.30f)
    }
}
