package dev.hermeskotlin.ui.skilltools

import dev.hermeskotlin.core.capabilities.McpServer
import dev.hermeskotlin.core.capabilities.McpTestResult
import dev.hermeskotlin.core.capabilities.McpTool
import kotlin.test.Test
import kotlin.test.assertEquals

class ServerSignTest {
    private val server = McpServer("notes", transport = "http", enabled = true)

    @Test
    fun aSignInWaitingInTheBrowserComesBeforeWhatATestFound() {
        val refused = mapOf("notes" to McpTestResult(ok = false, error = "Unauthorized"))
        assertEquals(ServerSign.SigningIn, serverSign(server, refused, signingIn = "notes"))
        assertEquals(ServerSign.Failed, serverSign(server, refused, signingIn = "calendar"))
    }

    @Test
    fun aTestWithoutAnAnswerIsStillConnecting() {
        assertEquals(ServerSign.Connecting, serverSign(server, mapOf("notes" to null), signingIn = null))
    }

    @Test
    fun aServerThatAnswersOrWasNeverAskedStandsAsItIsSwitched() {
        val answers = mapOf("notes" to McpTestResult(ok = true, tools = listOf(McpTool("read_note"))))
        assertEquals(ServerSign.On, serverSign(server, answers, signingIn = null))
        assertEquals(ServerSign.Off, serverSign(server.copy(enabled = false), answers, signingIn = null))
        assertEquals(ServerSign.Off, serverSign(server.copy(enabled = false), emptyMap(), signingIn = null))
    }
}
