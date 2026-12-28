package dev.hermeskotlin.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.AccentPalette
import dev.hermeskotlin.designsystem.hermesTheme
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The sidebar follows the finger, or the mouse on its edge, whichever side of the window it is on. */
@OptIn(ExperimentalTestApi::class)
class ObsidianSidebarTest {
    private val state = SidebarState()

    @Test
    fun aSwipeTowardsTheMiddleOpensTheDrawerAndBackShutsIt() = runSkikoComposeUiTest(size = PHONE) {
        show(LayoutDirection.Ltr)
        onRoot().performTouchInput { swipeRight() }
        waitForIdle()
        assertTrue(state.isOpen)

        onRoot().performTouchInput { swipeLeft() }
        waitForIdle()
        assertFalse(state.isOpen)
    }

    @Test
    fun rightToLeftTheSameSwipesAreMirrored() = runSkikoComposeUiTest(size = PHONE) {
        show(LayoutDirection.Rtl)
        onRoot().performTouchInput { swipeLeft() }
        waitForIdle()
        assertTrue(state.isOpen)

        onRoot().performTouchInput { swipeRight() }
        waitForIdle()
        assertFalse(state.isOpen)
    }

    @Test
    fun draggingTheDockedEdgeAwayFromTheListWidensIt() {
        for (direction in LayoutDirection.entries) runSkikoComposeUiTest(size = WINDOW) {
            var picked: Dp? = null
            show(direction) { picked = it }
            val rtl = direction == LayoutDirection.Rtl
            val edge = if (rtl) WINDOW.width - DOCKED_WIDTH.value else DOCKED_WIDTH.value
            val step = Offset(if (rtl) -30f else 30f, 0f)
            onRoot().performMouseInput {
                moveTo(Offset(edge, WINDOW.height / 2))
                press()
                moveBy(step)
                moveBy(step)
                release()
            }
            waitForIdle()
            assertTrue(assertNotNull(picked, "The edge didn't take the drag in $direction") > DOCKED_WIDTH, "$direction: dragged to $picked")
        }
    }

    private fun ComposeUiTest.show(direction: LayoutDirection, onWidth: ((Dp) -> Unit)? = null) {
        setContent {
            hermesTheme(AccentPalette.Blue)(ColorScheme.Dark) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    SidebarLayout(state, sidebar = {}, dockedBreakpoint = 600.dp, onDockedWidthChange = onWidth) { Box(Modifier.fillMaxSize()) }
                }
            }
        }
        waitForIdle()
    }

    private companion object {
        val PHONE = Size(360f, 640f)
        val WINDOW = Size(1000f, 640f)
    }
}
