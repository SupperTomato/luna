package dev.hermeskotlin.ui.admin

import dev.hermeskotlin.core.admin.Docker5Action
import dev.hermeskotlin.core.admin.Docker5Commands
import dev.hermeskotlin.core.admin.Docker5Failure
import dev.hermeskotlin.core.admin.Docker5Host
import dev.hermeskotlin.core.desktop4.HostClipboardRun
import dev.hermeskotlin.core.desktop4.HostClipboardSsh
import dev.hermeskotlin.core.transport.TransportSsh
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Docker panel's view model against a fake SSH host. */
@OptIn(ExperimentalCoroutinesApi::class)
class Docker5ViewModelTest {

    private val ssh = TransportSsh(host = "pc.fixture.example", user = "demo", hostKey = "ssh-ed25519 AAAAfixture")
    private val gateway = "https://hermes.fixture.example"
    private val list = """
        {"ID":"0f0f0f0f0f0f","Image":"postgres:16","Names":"db","State":"exited","Status":"Exited (0) 2 days ago"}
        {"ID":"a1b2c3d4e5f6","Image":"ghcr.io/example/web:1","Names":"web","State":"running","Status":"Up 3 hours"}
    """.trimIndent()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private class FakeSsh(val answer: suspend (String) -> HostClipboardRun) : HostClipboardSsh {
        val commands = mutableListOf<String>()
        override suspend fun run(ssh: TransportSsh, command: String, maxOutputBytes: Int): HostClipboardRun {
            commands += command
            return answer(command)
        }
    }

    @Test
    fun opensWithTheListRunningFirstAndTheHostNamed() = runTest {
        val fake = FakeSsh { HostClipboardRun(0, list) }
        val model = Docker5ViewModel(Docker5Host(fake) { ssh })

        model.bind(gateway)
        val state = model.state.first { it.containers != null }

        assertEquals(listOf("web", "db"), state.containers?.map { it.name })
        assertEquals("demo@pc.fixture.example", model.state.first { it.sshLabel != null }.sshLabel)
        assertEquals(listOf(Docker5Commands.LIST), fake.commands)
    }

    @Test
    fun aChangeRunsOnceAndTheListIsReadAgain() = runTest {
        val gate = CompletableDeferred<Unit>()
        val fake = FakeSsh { command -> if (command.startsWith("docker stop")) gate.await(); HostClipboardRun(0, list) }
        val model = Docker5ViewModel(Docker5Host(fake) { ssh })
        model.bind(gateway)
        model.state.first { it.containers != null }

        assertEquals("docker stop web", model.commandFor(Docker5Action.Stop, "web"))
        assertNull(model.commandFor(Docker5Action.Stop, "web; reboot"))
        model.act(Docker5Action.Stop, "web")
        // A second tap while the first runs sends nothing.
        model.act(Docker5Action.Restart, "db")
        gate.complete(Unit)
        val done = model.state.first { it.done != null }.done

        assertEquals(Docker5Action.Stop, done?.action)
        assertNull(done?.problem)
        model.state.first { !it.loading }
        assertEquals(listOf(Docker5Commands.LIST, "docker stop web", Docker5Commands.LIST), fake.commands)
    }

    @Test
    fun logsAreReadOnRequest() = runTest {
        val fake = FakeSsh { command -> if (command.startsWith("docker logs")) HostClipboardRun(0, "a\nb\n") else HostClipboardRun(0, list) }
        val model = Docker5ViewModel(Docker5Host(fake) { ssh })
        model.bind(gateway)
        model.state.first { it.containers != null }

        model.openLogs("db")
        assertEquals(listOf("a", "b"), model.state.first { it.logs != null }.logs)
        model.refreshLogs()
        model.state.first { !it.logsLoading }
        model.closeLogs()

        assertNull(model.state.value.logsFor)
        assertEquals(2, fake.commands.count { it == "docker logs --tail 200 --timestamps db 2>&1" })
    }

    @Test
    fun dockerMissingIsSaidInWords() = runTest {
        val model = Docker5ViewModel(Docker5Host(FakeSsh { HostClipboardRun(127, "", "bash: docker: command not found") }) { ssh })

        model.bind(gateway)
        val problem = model.state.first { it.problem != null }.problem

        assertEquals(Docker5Failure.Missing, problem?.kind)
        assertTrue(model.state.value.containers == null)
    }
}
