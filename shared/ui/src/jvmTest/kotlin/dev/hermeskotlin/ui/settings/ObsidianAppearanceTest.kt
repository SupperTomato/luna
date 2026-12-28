package dev.hermeskotlin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.core.settings.AppSettings
import dev.hermeskotlin.designsystem.DarkStyle
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.designsystem.components.skyBackground
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ObsidianAppearanceTest {
    @Test fun darkStyleNamesAreVisibleAndSelectableOnNarrowScreens() = runComposeUiTest {
        var settings by mutableStateOf(AppSettings())
        setContent {
            HermesTheme(MoonlightNight) {
                Column(Modifier.size(288.dp, 460.dp).verticalScroll(rememberScrollState())) {
                    PortDarkStyleRow(settings) { update -> settings = update(settings) }
                }
            }
        }
        for (style in DarkStyle.entries) {
            onNodeWithText(style.name).performScrollTo().assertIsDisplayed().performClick()
            runOnIdle { assertEquals(style.key, settings.darkStyle) }
        }
    }

    @Test fun glowCannotTintTheNightCanvas() = runComposeUiTest {
        setContent {
            HermesTheme(MoonlightNight) {
                Box(Modifier.size(160.dp, 240.dp).testTag("canvas").skyBackground(stars = false))
            }
        }
        val pixels = onNodeWithTag("canvas").captureToImage().toPixelMap()
        for (y in 0 until pixels.height step 7) {
            for (x in 0 until pixels.width step 7) assertEquals(Color.Black, pixels[x, y])
        }
    }
}
