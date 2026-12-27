package dev.hermeskotlin.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.designsystem.components.rememberSidebarState
import dev.hermeskotlin.ui.shell.LunaShellLayout
import dev.hermeskotlin.ui.shell.LunaShellState
import dev.hermeskotlin.ui.shell.rememberLunaShellState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * F5-1: the Sessions button over a phone's chat covers it, which tells the chat it is off screen; a docked list beside
 * the chat (a desktop, a tablet) covers nothing. The chat is drawn as App.kt hands it the cover: Home over it
 * ([LunaShellState.listOver]) through [chatCovered5].
 */
@OptIn(ExperimentalTestApi::class)
class ChatCover5Test {
    private class Shell(val state: LunaShellState, val scope: CoroutineScope, val told: List<Boolean>)

    private fun androidx.compose.ui.test.ComposeUiTest.shell(docksFrom: Dp, desktop: Boolean): Shell {
        val told = mutableListOf<Boolean>()
        var made: Shell? = null
        setContent {
            HermesTheme(ColorScheme.Light) {
                val state = rememberLunaShellState(rememberSidebarState(), desktop = desktop)
                val scope = rememberCoroutineScope()
                if (made == null) made = Shell(state, scope, told)
                LunaShellLayout(state, dockedBreakpoint = docksFrom, dockedWidth = 304.dp, onDockedWidthChange = null, list = { Text("Chats") }) {
                    val homeOver by remember { derivedStateOf { state.listOver } }
                    val covered = chatCovered5(homeOver, settingsOpen = false, pluginOpen = false, editorOpen = false)
                    // What ChatScreen hands ChatViewModel.onCovered.
                    SideEffect { if (told.lastOrNull() != covered) told += covered }
                    Box(Modifier.fillMaxSize()) { Text("Chat") }
                }
            }
        }
        waitForIdle()
        return made!!
    }

    @Test
    fun theSessionsListOverAPhonesChatTakesItOffScreen() = runDesktopComposeUiTest(width = 360, height = 640) {
        val shell = shell(docksFrom = 10_000.dp, desktop = false)
        // A phone opens on Home, over the chat.
        assertEquals(listOf(true), shell.told)
        runOnIdle { shell.state.showContent() }
        waitForIdle()
        assertEquals(listOf(true, false), shell.told)
        // The chat's Sessions button.
        runOnIdle { shell.scope.launch { shell.state.toggleList() } }
        waitForIdle()
        assertTrue(shell.state.homeShown)
        assertEquals(listOf(true, false, true), shell.told)
        runOnIdle { shell.scope.launch { shell.state.toggleList() } }
        waitForIdle()
        assertEquals(listOf(true, false, true, false), shell.told)
    }

    @Test
    fun aDockedListBesideTheChatCoversNothing() = runDesktopComposeUiTest(width = 1280, height = 800) {
        val shell = shell(docksFrom = 0.dp, desktop = true)
        assertTrue(shell.state.docked)
        val open = shell.state.sidebar.isOpen
        runOnIdle { shell.scope.launch { shell.state.toggleList() } }
        waitForIdle()
        assertEquals(!open, shell.state.sidebar.isOpen)
        runOnIdle { shell.scope.launch { shell.state.toggleList() } }
        waitForIdle()
        assertEquals(open, shell.state.sidebar.isOpen)
        assertEquals(listOf(false), shell.told)
        assertFalse(shell.state.listOver)
    }

    @Test
    fun pagesDrawnOverTheWholeAppCoverItEverywhere() {
        assertFalse(chatCovered5(homeOver = false, settingsOpen = false, pluginOpen = false, editorOpen = false))
        assertTrue(chatCovered5(homeOver = false, settingsOpen = true, pluginOpen = false, editorOpen = false))
        assertTrue(chatCovered5(homeOver = false, settingsOpen = false, pluginOpen = true, editorOpen = false))
        assertTrue(chatCovered5(homeOver = false, settingsOpen = false, pluginOpen = false, editorOpen = true))
    }
}
