package dev.hermeskotlin.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import dev.hermeskotlin.designsystem.components.LocalLunaMotion
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** What moves when a page is closed or turned, and when the Moon comes up ([comesBack], [turnsPage], [moonrise]). */
@OptIn(ExperimentalTestApi::class)
class LunaPageMotionTest {
    private fun ComposeUiTest.redInTheMiddle(): Float = onRoot().captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2].red }

    /** Where the red bar's left edge stands along the middle of the window. */
    private fun ComposeUiTest.barFrom(): Int = onRoot().captureToImage().toPixelMap().let { map ->
        (0 until map.width).first { map[it, map.height / 2].red > 0.04f }
    }

    @Test
    fun whatWasUnderAClosedPageSettlesBack() = runDesktopComposeUiTest(width = 300, height = 300) {
        var covered by mutableStateOf(false)
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalLunaMotion provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) { Box(Modifier.fillMaxSize().comesBack(covered).background(Color.Red)) }
            }
        }
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() > 0.95f, "nothing covered it yet, and it isn't there")
        covered = true
        repeat(3) { mainClock.advanceTimeByFrame() }
        assertTrue(redInTheMiddle() > 0.95f, "it moved as the page opened over it")
        covered = false
        repeat(2) { mainClock.advanceTimeByFrame() }
        assertTrue(redInTheMiddle() < 0.9f, "it is simply there as the page closes")
        mainClock.advanceTimeBy(600)
        assertTrue(redInTheMiddle() > 0.95f, "it never settles")
    }

    @Test
    fun aPageFurtherInComesFromTheEndAndTheOneBeforeFromTheStart() = runDesktopComposeUiTest(width = 300, height = 300) {
        var stack by mutableStateOf(listOf("root"))
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalLunaMotion provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().turnsPage(stack.last(), stack.size), contentAlignment = Alignment.Center) {
                        Box(Modifier.width(100.dp).fillMaxHeight().background(Color.Red))
                    }
                }
            }
        }
        mainClock.advanceTimeByFrame()
        val place = barFrom()
        stack = listOf("root", "page")
        repeat(6) { mainClock.advanceTimeByFrame() }
        assertTrue(barFrom() > place + 2, "a page further in should come from the end: ${barFrom()} against $place")
        mainClock.advanceTimeBy(600)
        assertTrue(abs(barFrom() - place) <= 1)
        stack = listOf("root")
        repeat(6) { mainClock.advanceTimeByFrame() }
        assertTrue(barFrom() < place - 2, "the page before should come from the start: ${barFrom()} against $place")
        mainClock.advanceTimeBy(600)
        assertTrue(abs(barFrom() - place) <= 1)
    }

    @Test
    fun aPageIsInSightFromItsFirstFrame() = runDesktopComposeUiTest(width = 300, height = 300) {
        var stack by mutableStateOf(listOf("root"))
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalLunaMotion provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().comesForward(stack.last()).turnsPage(stack.last(), stack.size).background(Color.Red))
                }
            }
        }
        mainClock.advanceTimeByFrame()
        stack = listOf("root", "page")
        repeat(8) {
            mainClock.advanceTimeByFrame()
            assertTrue(redInTheMiddle() > 0.1f, "frame $it is the empty ground")
        }
    }

    @Test
    fun withoutMotionNothingMoves() = runDesktopComposeUiTest(width = 300, height = 300) {
        var covered by mutableStateOf(true)
        var stack by mutableStateOf(listOf("root"))
        Moonrise.seen = false
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalLunaMotion provides false) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().comesBack(covered).turnsPage(stack.last(), stack.size).moonrise().background(Color.Red))
                }
            }
        }
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() > 0.95f)
        covered = false
        stack = listOf("root", "page")
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() > 0.95f)
    }

    @Test
    fun theMoonComesUpOnceEachTimeLunaStarts() = runDesktopComposeUiTest(width = 300, height = 300) {
        var shown by mutableStateOf(true)
        Moonrise.seen = false
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalLunaMotion provides true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    if (shown) Box(Modifier.fillMaxSize().moonrise().background(Color.Red))
                }
            }
        }
        mainClock.advanceTimeByFrame()
        assertTrue(redInTheMiddle() < 0.9f, "the moon is simply there when Luna starts")
        mainClock.advanceTimeBy(2_000)
        assertTrue(redInTheMiddle() > 0.95f, "the moon never comes up")
        shown = false
        repeat(2) { mainClock.advanceTimeByFrame() }
        shown = true
        repeat(2) { mainClock.advanceTimeByFrame() }
        assertTrue(redInTheMiddle() > 0.95f, "the moon comes up again on the way back to Home")
    }
}
