package dev.hermeskotlin.ui.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import dev.hermeskotlin.designsystem.MoonlightNight
import dev.hermeskotlin.ui.settings.AppLanguages
import java.util.Locale
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The bar at the foot of the main pages: said once, each place a thumb's size, in every language, both ways round. */
@OptIn(ExperimentalTestApi::class)
class ObsidianHomeDockTest {
    private val systemLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    @Test
    fun eachButtonSaysItsNameOnce() = runSkikoComposeUiTest(size = phone(360f)) {
        showDock()
        val places = onAllNodes(isPlace, useUnmergedTree = true).fetchSemanticsNodes().sortedBy { it.boundsInRoot.left }
        assertEquals(listOf("Chats", "Inbox, 2 unread", "Today", "Bots", "Menu"), places.map { it.config[SemanticsProperties.ContentDescription].single() })
        // The line and Talk over them are the only other things to press, and only the line is read out as it stands: a
        // place says its name and its count itself.
        onAllNodes(hasClickAction()).assertCountEquals(7)
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(1)
    }

    @Test
    fun placesKeepAThumbsSizeAndTheirDistanceInEveryLanguage() {
        for (language in AppLanguages) for (width in listOf(320f, 360f)) runSkikoComposeUiTest(size = phone(width)) {
            showDock(language.tag, fontScale = 1.3f)
            val at = "${language.tag} at $width"
            val places = onAllNodes(isPlace).fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.left }
            assertEquals(5, places.size, at)
            assertTrue(places.first().left >= 0f && places.last().right <= width, "$at: past the window, $places")
            assertTrue(places.all { it.width >= 48f && it.height >= 48f }, "$at: too small to hit, $places")
            assertTrue(places.zipWithNext().all { (a, b) -> a.right <= b.left + 1f }, "$at: on top of each other, $places")
        }
    }

    @Test
    fun aWindowWithLittleHeightKeepsThePlacesAndTalk() = runSkikoComposeUiTest(size = Size(640f, 340f)) {
        showDock()
        onAllNodes(isPlace).assertCountEquals(5)
        val talk = bounds("Talk to Hermes")
        val menu = bounds("Menu")
        assertTrue(talk.left >= menu.right - 1f && abs(talk.center.y - menu.center.y) < 4f, "Talk at $talk isn't beside Menu at $menu")
        onAllNodes(hasClickAction()).assertCountEquals(6)
    }

    @Test
    fun rightToLeftTheBarIsMirrored() = runSkikoComposeUiTest(size = phone(360f)) {
        showDock(direction = LayoutDirection.Rtl)
        val across = listOf("Menu", "Bots", "Today", "Inbox, 2 unread", "Chats").map { bounds(it).center.x }
        assertEquals(across.sorted(), across)
        assertTrue(bounds("Talk to Hermes").center.x < 60f)
    }

    @Test
    fun talkTakesEachTapOnce() = runSkikoComposeUiTest(size = phone(360f)) {
        var calls = 0
        showDock(onTalk = { calls++ })
        val talk = bounds("Talk to Hermes")
        onRoot().performTouchInput { click(Offset(talk.left + 3f, talk.center.y)) }
        runOnIdle { assertEquals(1, calls) }
        onNodeWithContentDescription("Talk to Hermes").performTouchInput { click() }
        runOnIdle { assertEquals(2, calls) }
    }

    @Test
    fun aTapOnTheBarBetweenItsButtonsNeverOpensWhatIsUnderIt() = runSkikoComposeUiTest(size = phone(360f)) {
        var under = 0
        showDock(onUnder = { under++ })
        val talk = bounds("Talk to Hermes")
        onRoot().performTouchInput { click(Offset(talk.right + 6f, talk.center.y)) }
        runOnIdle { assertEquals(0, under) }
        // Over the bar the list is still there to tap.
        onRoot().performTouchInput { click(Offset(40f, 200f)) }
        runOnIdle { assertEquals(1, under) }
    }

    private fun ComposeUiTest.showDock(
        language: String = "en",
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        onTalk: () -> Unit = {},
        onUnder: (() -> Unit)? = null,
    ) {
        setContent {
            LunaShellTestTheme(MoonlightNight, null, language, fontScale) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        if (onUnder != null) Box(Modifier.fillMaxSize().clickable(onClick = onUnder))
                        LunaHomeDock(LunaDockPlace.Chats, inboxUnread = 2, onPlace = {}, onAsk = {}, onTalk = onTalk, onMenu = {})
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.bounds(name: String): Rect = onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot

    private val isPlace = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun phone(width: Float) = Size(width, 640f)
}
