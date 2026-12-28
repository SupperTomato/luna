package dev.hermeskotlin.ui.terminal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import dev.hermeskotlin.core.terminal.TerminalGateway
import dev.hermeskotlin.core.terminal.TerminalKind
import dev.hermeskotlin.core.terminal.TerminalRefusal
import dev.hermeskotlin.core.terminal.TerminalRefusedException
import dev.hermeskotlin.core.terminal.TerminalSession
import dev.hermeskotlin.designsystem.*
import dev.hermeskotlin.ui.ProvideAppLanguage
import dev.hermeskotlin.ui.admin.admin5Shoot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Run on the gateway's computer: the folder check, the confirmation with its double-tap guard, and the sheet's look. */
@OptIn(ExperimentalTestApi::class)
class HostRun5Test {

    @Test
    fun theShellRunsOnlyInTheFolderAsked() {
        assertTrue(hostRun5SameFolder(null, "/home/demo"))
        assertTrue(hostRun5SameFolder("/srv/app/", "/srv/app"))
        assertTrue(hostRun5SameFolder("~/proj", "/home/demo/proj"))
        assertTrue(hostRun5SameFolder("proj", "/home/demo/proj"))
        assertTrue(hostRun5SameFolder("~", "/home/demo"))
        // The gateway fell back to home: no such folder there.
        assertFalse(hostRun5SameFolder("/srv/gone", "/home/demo"))
        assertFalse(hostRun5SameFolder("~/proj", "/home/demo/other"))
        assertFalse(hostRun5SameFolder("/srv/app", null))
    }

    @Test
    fun theConfirmationShowsCommandComputerAndFolderAndRunsOnce() = runComposeUiTest {
        var runs = 0
        setContent {
            ProvideAppLanguage("en") {
                hermesTheme(AccentPalette.Moonlight, HermesLook.Default)(MoonlightNight) {
                    HostRun5Confirm("make test", "pc.fixture.example", "/srv/app", onDismiss = {}, onRun = { runs++ })
                }
            }
        }
        onNodeWithText("make test").assertExists()
        onNodeWithText("pc.fixture.example").assertExists()
        onNodeWithText("/srv/app").assertExists()
        onNodeWithText("Run").performClick()
        onNodeWithText("Run").performClick()
        assertEquals(1, runs)
    }

    /** A shell that never connects, with some output fed to its screen, for the sheet's look. */
    private fun shell(): TerminalSession {
        val gateway = TerminalGateway({ _, _ -> ApiResult.Success("t") }, { _, _, _ -> throw TerminalRefusedException(TerminalRefusal.NotSupported) })
        return TerminalSession(TerminalKind.HostShell, GatewayUrl.parse("https://hermes.fixture.example"), null, gateway, CoroutineScope(Dispatchers.Unconfined), cols = 60, rows = 14).also {
            it.emulator.feed("demo@pc:/srv/app$ make test\r\nrunning 42 tests\r\n........................................\r\nok: 42 passed\r\ndemo@pc:/srv/app$ ")
        }
    }

    @Test
    fun theSheetAndTheConfirmation() {
        for (cover in listOf(false, true)) {
            val w = if (cover) 340 else 360
            val h = if (cover) 350 else 700
            val suffix = if (cover) "-cover" else ""
            admin5Shoot("hostrun-sheet$suffix", widthDp = w, heightDp = h) {
                Column(Modifier.fillMaxWidth()) {
                    HostRun5SheetBody(shell(), "make test", "pc.fixture.example", "/srv/app", HostRun5Step.Sent, canStop = true, onStop = {}, onClose = {}, onRunAnyway = {})
                }
            }
            admin5Shoot("hostrun-confirm$suffix", widthDp = w, heightDp = if (cover) 350 else 560) {
                HostRun5Confirm("cd web && npm ci\nnpm run build", "pc.fixture.example", "/srv/app", onDismiss = {}, onRun = {})
            }
        }
        admin5Shoot("hostrun-other-folder", heightDp = 700) {
            Column(Modifier.fillMaxWidth()) {
                HostRun5SheetBody(shell(), "make test", "pc.fixture.example", "/srv/gone", HostRun5Step.OtherFolder("/home/demo"), canStop = true, onStop = {}, onClose = {}, onRunAnyway = {})
            }
        }
    }
}
