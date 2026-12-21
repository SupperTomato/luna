package dev.hermeskotlin.core.admin

import dev.hermeskotlin.core.desktop4.HostClipboardRun
import dev.hermeskotlin.core.desktop4.HostClipboardSsh
import dev.hermeskotlin.core.transport.TransportSsh
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Docker panel's commands against a fake SSH host: fixed commands, listed names only, failures in kinds. */
class Docker5Test {

    private val host = TransportSsh(host = "pc.fixture.example", user = "demo", hostKey = "ssh-ed25519 AAAAfixture")

    private val listOutput = """
        {"Command":"\"/init\"","CreatedAt":"2026-12-01 10:00:00 +0000 UTC","ID":"a1b2c3d4e5f6","Image":"ghcr.io/example/web:1","Names":"web","Ports":"0.0.0.0:8080->80/tcp","RunningFor":"3 weeks ago","State":"running","Status":"Up 3 hours"}
        {"ID":"0f0f0f0f0f0f","Image":"postgres:16","Names":"db","Ports":"","RunningFor":"2 months ago","State":"exited","Status":"Exited (0) 2 days ago"}
        not json
        {"ID":"123456789abc","Image":"redis","Names":"cache","Status":"Up 5 minutes (Paused)"}
    """.trimIndent()

    private class FakeSsh(val answer: (String) -> HostClipboardRun) : HostClipboardSsh {
        val commands = mutableListOf<String>()
        override suspend fun run(ssh: TransportSsh, command: String, maxOutputBytes: Int): HostClipboardRun {
            commands += command
            return answer(command)
        }
    }

    private fun docker(fake: FakeSsh, ssh: TransportSsh? = host) = Docker5Host(fake) { ssh }

    @Test
    fun theListIsReadFromDockersOwnJson() {
        val list = docker5ParseList(listOutput)

        assertEquals(listOf("web", "db", "cache"), list.map { it.name })
        assertEquals(listOf("running", "exited", "paused"), list.map { it.state })
        assertEquals("0.0.0.0:8080->80/tcp", list[0].ports)
        assertTrue(list[0].running)
        assertEquals("Exited (0) 2 days ago", list[1].status)
    }

    @Test
    fun onlyAListedSafeNameGoesIntoACommand() {
        val list = docker5ParseList(listOutput)

        assertEquals("web", Docker5Commands.checked("web", list))
        assertEquals("a1b2c3d4e5f6", Docker5Commands.checked("a1b2c3d4e5f6", list))
        assertNull(Docker5Commands.checked("other", list))
        for (bad in listOf("web; rm -rf ~", "web && reboot", "\$(id)", "web'", "-rm", "", "web name", "web\nid")) {
            assertNull(Docker5Commands.checked(bad, list), bad)
        }
        // A listed container whose name breaks Docker's own rule is refused too.
        val odd = list + Docker5Container("ffffffffffff", "x;id", "i", "running", "Up", "", "")
        assertNull(Docker5Commands.checked("x;id", odd))
    }

    @Test
    fun theCommandsAreFixed() {
        assertEquals("docker ps -a --format '{{json .}}'", Docker5Commands.LIST)
        assertEquals("docker logs --tail 200 --timestamps web 2>&1", Docker5Commands.logs("web"))
        assertEquals("docker restart web", Docker5Commands.action(Docker5Action.Restart, "web"))
        assertEquals("docker stop db", Docker5Commands.action(Docker5Action.Stop, "db"))
        assertEquals("docker start db", Docker5Commands.action(Docker5Action.Start, "db"))
    }

    @Test
    fun listLogsAndAChangeRunExactlyTheseCommands() = runTest {
        val fake = FakeSsh { command ->
            when {
                command == Docker5Commands.LIST -> HostClipboardRun(0, listOutput)
                command.startsWith("docker logs") -> HostClipboardRun(0, (1..250).joinToString("\n") { "line $it" } + "\n")
                else -> HostClipboardRun(0, "web\n")
            }
        }
        val docker = docker(fake)

        val list = docker.list("https://hermes.fixture.example")
        val logs = docker.logs("https://hermes.fixture.example", "web", list)
        docker.act("https://hermes.fixture.example", Docker5Action.Restart, "web", list)

        assertEquals(200, logs.size)
        assertEquals("line 250", logs.last())
        assertEquals(
            listOf(Docker5Commands.LIST, "docker logs --tail 200 --timestamps web 2>&1", "docker restart web"),
            fake.commands,
        )
        assertEquals("docker stop web", docker.commandFor(Docker5Action.Stop, "web", list))
    }

    @Test
    fun aNameNotListedRunsNothing() = runTest {
        val fake = FakeSsh { HostClipboardRun(0, "") }
        val docker = docker(fake)
        val list = docker5ParseList(listOutput)

        val e = assertFailsWith<Docker5Exception> { docker.act("g", Docker5Action.Stop, "web;reboot", list) }
        assertEquals(Docker5Failure.NotListed, e.kind)
        assertFailsWith<Docker5Exception> { docker.logs("g", "ghost", list) }
        assertTrue(fake.commands.isEmpty())
        assertNull(docker.commandFor(Docker5Action.Stop, "ghost", list))
    }

    @Test
    fun failuresAreToldApart() {
        fun kind(code: Int?, err: String, out: String = "") = docker5Failure(HostClipboardRun(code, out, err))?.kind

        assertNull(kind(0, ""))
        assertEquals(Docker5Failure.Missing, kind(127, "bash: docker: command not found"))
        assertEquals(Docker5Failure.Missing, kind(127, "sh: 1: docker: not found"))
        assertEquals(
            Docker5Failure.Denied,
            kind(1, "permission denied while trying to connect to the Docker daemon socket at unix:///var/run/docker.sock"),
        )
        assertEquals(Docker5Failure.DaemonDown, kind(1, "Cannot connect to the Docker daemon at unix:///var/run/docker.sock. Is the docker daemon running?"))
        // docker logs joins stderr into stdout.
        assertEquals(Docker5Failure.Failed, kind(1, "", out = "Error response from daemon: No such container: web"))
    }

    @Test
    fun noTrustedSshHostMeansNoPanel() = runTest {
        val fake = FakeSsh { HostClipboardRun(0, "") }

        assertNull(docker(fake, ssh = null).sshFor("g"))
        assertNull(docker(fake, ssh = host.copy(hostKey = null)).sshFor("g"))
        assertEquals(host, docker(fake).sshFor("g"))
        assertNull(Docker5Host(null) { host }.sshFor("g"))
        val e = assertFailsWith<Docker5Exception> { docker(fake, ssh = null).list("g") }
        assertEquals(Docker5Failure.NoWay, e.kind)
        assertTrue(fake.commands.isEmpty())
    }

    @Test
    fun anUnreachableHostIsSaidAsSuch() = runTest {
        val docker = Docker5Host(HostClipboardSsh { _, _, _ -> throw IllegalStateException("Connection refused") }) { host }

        val e = assertFailsWith<Docker5Exception> { docker.list("g") }

        assertEquals(Docker5Failure.Unreachable, e.kind)
        assertEquals("Connection refused", e.detail)
    }
}
