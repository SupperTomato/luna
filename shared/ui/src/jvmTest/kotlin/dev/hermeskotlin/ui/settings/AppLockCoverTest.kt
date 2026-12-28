package dev.hermeskotlin.ui.settings

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.MoonlightDawn
import dev.hermeskotlin.designsystem.MoonlightNight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppLockCoverTest {
    @Test
    fun theKeyIsInViewInEveryWindowAndAsksToUnlock() {
        // A phone and a flip phone's outer screen, both with large letters, and a desktop's window.
        for ((window, fontScale) in listOf(Size(360f, 780f) to 1.3f, Size(340f, 350f) to 1.3f, Size(1200f, 800f) to 1f)) {
            for (scheme in listOf(MoonlightNight, MoonlightDawn)) {
                runSkikoComposeUiTest(size = window, density = Density(1f, fontScale)) {
                    var asked = 0
                    setContent { HermesTheme(scheme) { AppLockCover(onUnlock = { asked++ }) } }
                    onNodeWithText("Luna is locked").assertIsDisplayed()
                    val key = onNodeWithText("Unlock").assertIsDisplayed().getUnclippedBoundsInRoot()
                    assertTrue(key.top >= 0.dp && key.bottom <= window.height.dp, "In $window the key is at $key")
                    onNodeWithText("Unlock").performClick()
                    runOnIdle { assertEquals(1, asked) }
                }
            }
        }
    }
}
