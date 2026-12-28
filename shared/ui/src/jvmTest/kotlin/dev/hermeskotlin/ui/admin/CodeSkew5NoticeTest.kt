package dev.hermeskotlin.ui.admin

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.hermeskotlin.core.admin.CodeSkew5
import dev.hermeskotlin.core.admin.RestartWait5State
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.ProvideAppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "Updated but not restarted": said in words, checked again every 20 seconds, and the restart that waits offered. */
@OptIn(ExperimentalTestApi::class)
class CodeSkew5NoticeTest {

    private val gateway = GatewayUrl.parse("https://hermes.fixture.example")

    @Test
    fun theStaleCodeErrorIsKnownByItsCodeAndItsRestWords() {
        assertTrue(CodeSkew5.isRpc(5098))
        assertFalse(CodeSkew5.isRpc(5033))
        assertFalse(CodeSkew5.isRpc(null))
        assertTrue(CodeSkew5.isRest(503, "Restart required: This gateway is running code from a1 but the checkout on disk is now b2."))
        assertFalse(CodeSkew5.isRest(503, "Service Unavailable"))
        assertFalse(CodeSkew5.isRest(500, "Restart required: x"))
        assertEquals(20_000L, CodeSkew5.RECHECK_MS)
    }

    @Test
    fun itChecksAgainEveryTwentySecondsAndOffersTheRestart() = runComposeUiTest {
        var checks = 0
        var restarts = 0
        mainClock.autoAdvance = false
        setContent {
            ProvideAppLanguage("en") {
                hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) {
                    CodeSkew5View(null, gateway, canRestart = true, onRecheck = { checks++ }, onRestart = { restarts++ }, onCancel = {})
                }
            }
        }
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Hermes was updated but still runs the old code").assertExists()
        assertEquals(0, checks)
        mainClock.advanceTimeBy(20_000)
        assertEquals(1, checks)
        mainClock.advanceTimeBy(20_000)
        assertEquals(2, checks)

        // The restart asks first, then waits for live chats.
        onNodeWithText("Restart when chats finish").performClick()
        mainClock.advanceTimeBy(1_000)
        assertEquals(0, restarts)
        onNodeWithText("Restarts the gateway once no chat is mid-reply", substring = true).assertExists()
    }

    @Test
    fun whileTheRestartWaitsItSaysSoAndOffersCancel() = runComposeUiTest {
        var cancels = 0
        setContent {
            ProvideAppLanguage("en") {
                hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) {
                    CodeSkew5View(RestartWait5State.Waiting(gateway, null, 2, 0, 1), gateway, canRestart = true, onRecheck = {}, onRestart = {}, onCancel = { cancels++ })
                }
            }
        }
        onNodeWithText("The restart waits for 2 live chats or jobs.").assertExists()
        onNodeWithText("Cancel").performClick()
        assertEquals(1, cancels)
    }
}
