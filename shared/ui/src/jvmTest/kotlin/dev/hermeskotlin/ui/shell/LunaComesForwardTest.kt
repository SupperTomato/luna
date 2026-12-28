package dev.hermeskotlin.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Pages taking each other's place ([comesForward], [LunaPageOver]). */
@OptIn(ExperimentalTestApi::class)
class LunaComesForwardTest {
    private fun ComposeUiTest.redInTheMiddle(): Float = onRoot().captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2].red }

    @Test
    fun theFirstPageIsThereAndTheNextComesForward() = runDesktopComposeUiTest(width = 300, height = 300) {
        var page by mutableStateOf("first")
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalLunaMotion provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().comesForward(page).background(Color.Red))
                }
            }
        }
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() > 0.95f, "the first page isn't there at once")
        page = "second"
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() < 0.9f, "the second page doesn't come forward")
        mainClock.advanceTimeBy(600)
        assertTrue(redInTheMiddle() > 0.95f, "the second page never arrives")
    }

    @Test
    fun withoutMotionAPageIsSimplyThere() = runDesktopComposeUiTest(width = 300, height = 300) {
        var page by mutableStateOf("first")
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalLunaMotion provides false) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().comesForward(page, opened = true).background(Color.Red))
                }
            }
        }
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() > 0.95f)
        page = "second"
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() > 0.95f)
    }

    @Test
    fun aPageOverTheAppLetsNothingThrough() = runDesktopComposeUiTest(width = 300, height = 300) {
        var under = 0
        var over by mutableStateOf(false)
        mainClock.autoAdvance = false
        setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalLunaMotion provides true) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().background(Color.Red).clickable { under++ })
                        if (over) LunaPageOver { Box(Modifier.fillMaxSize()) }
                    }
                }
            }
        }
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() > 0.95f)
        over = true
        repeat(20) {
            mainClock.advanceTimeByFrame()
            if (it > 0) assertTrue(redInTheMiddle() < 0.2f, "what is under the page shows in frame $it")
        }
        onRoot().performTouchInput { click(Offset(150f, 150f)) }
        mainClock.advanceTimeBy(500)
        assertEquals(0, under)
    }
}
