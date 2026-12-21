package dev.hermeskotlin.core.terminal

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.ApiResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
/** Which reply code blocks get Run on the gateway's computer, and exactly what goes down the terminal. */
class HostRun5CommandTest {

    @Test
    fun shellBlocksRunAsWritten() {
        assertEquals("ls -la\ncd src", HostRun5Command.of("bash", "ls -la\ncd src\n\n"))
        assertEquals("make test", HostRun5Command.of("sh", "make test"))
        assertEquals("echo hi", HostRun5Command.of("ZSH", "echo hi\n"))
        assertNull(HostRun5Command.of("bash", "   \n"))
    }

    @Test
    fun aConsoleTranscriptRunsOnlyItsPromptedLines() {
        val transcript = "$ git status\nOn branch main\n$ git log -1\ncommit abc"
        assertEquals("git status\ngit log -1", HostRun5Command.of("console", transcript))
        // Without prompts it is taken as commands.
        assertEquals("uptime", HostRun5Command.of("console", "uptime"))
    }

    @Test
    fun aBlockWithoutALanguageRunsOnlyWhenItIsOneCommandLine() {
        assertEquals("git pull", HostRun5Command.of(null, "git pull\n"))
        assertEquals("docker ps", HostRun5Command.of("", "$ docker ps"))
        assertEquals("./scripts/build.sh --fast", HostRun5Command.of(null, "./scripts/build.sh --fast"))
        assertNull(HostRun5Command.of(null, "Hello there"))
        assertNull(HostRun5Command.of(null, "git pull\ngit push"))
        assertNull(HostRun5Command.of(null, "gitter is a word"))
        assertNull(HostRun5Command.of(null, "ls " + "x".repeat(500)))
    }

    @Test
    fun otherLanguagesGetNoRun() {
        assertNull(HostRun5Command.of("kotlin", "println(1)"))
        assertNull(HostRun5Command.of("python", "print(1)"))
        assertNull(HostRun5Command.of("json", "{\"ls\": 1}"))
    }

    @Test
    fun severalLinesGoAsOneBracketedPasteThenEnter() {
        assertEquals("ls\r", HostRun5Command.input("ls", bracketed = true))
        assertEquals("\u001b[200~a\rb\u001b[201~\r", HostRun5Command.input("a\nb", bracketed = true))
        assertEquals("a\rb\r", HostRun5Command.input("a\r\nb", bracketed = false))
        // A paste end marker inside the command can't close the paste early.
        assertEquals("\u001b[200~a\rb\u001b[201~\r", HostRun5Command.input("a\n\u001b[201~b", bracketed = true))
        assertEquals("\u0003", HostRun5Command.INTERRUPT)
    }

    @Test
    fun aNewHostShellIsDialledInTheFolderAsked() = runTest {
        val seen = mutableListOf<TerminalDial>()
        val gateway = TerminalGateway(
            mintTicket = { _, _ -> ApiResult.Success("ticket") },
            dial = { _, how, _ ->
                seen += how
                throw TerminalRefusedException(TerminalRefusal.NotSupported)
            },
        )
        val session = TerminalSession(TerminalKind.HostShell, GatewayUrl.parse("https://hermes.fixture.example"), null, gateway, backgroundScope, startCwd = "/srv/app")

        session.start()
        runCurrent()

        assertEquals("/srv/app", seen.single().cwd)
        assertNull(seen.single().attach)
        assertEquals(TerminalSessionState.Phase.Ended, session.state.value.phase)
        assertEquals(TerminalProblem.NotSupported, session.state.value.problem)
    }
}
