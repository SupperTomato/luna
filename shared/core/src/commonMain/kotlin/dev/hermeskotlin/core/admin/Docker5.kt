package dev.hermeskotlin.core.admin

import dev.hermeskotlin.core.desktop4.HostClipboardRun
import dev.hermeskotlin.core.desktop4.HostClipboardSsh
import dev.hermeskotlin.core.transport.TransportSsh
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One container on the gateway's computer, as `docker ps -a` lists it. */
data class Docker5Container(
    val id: String,
    val name: String,
    val image: String,
    /** `running`, `exited`, `paused`, `restarting`, `created`, `dead`. */
    val state: String,
    /** Docker's own words: "Up 3 hours", "Exited (0) 2 days ago". */
    val status: String,
    val ports: String,
    val runningFor: String,
) {
    val running: Boolean get() = state == "running" || state == "restarting"
}

/** Start, stop or restart: the only changes the panel makes. */
enum class Docker5Action(val verb: String) { Start("start"), Stop("stop"), Restart("restart") }

/** Why a docker command didn't give an answer, each said in words on the page. */
enum class Docker5Failure {
    /** No SSH way in with a trusted host key is set up for this gateway. */
    NoWay,

    /** The SSH host didn't answer, or refused this device's key. */
    Unreachable,

    /** `docker` isn't installed (or not on the PATH of a non-interactive shell). */
    Missing,

    /** The SSH user may not use Docker (not in the `docker` group). */
    Denied,

    /** Docker is installed but its daemon isn't running. */
    DaemonDown,

    /** A name that isn't one of the listed containers: refused before anything ran. */
    NotListed,

    /** Docker answered with an error of its own. */
    Failed,
}

class Docker5Exception(val kind: Docker5Failure, val detail: String = "") : Exception(detail.ifBlank { kind.name })

/**
 * The fixed commands the Docker panel runs, and nothing else: no text the user typed reaches the shell. A container
 * goes into a command only when it is one of the containers the last list showed, by its name or id, and its name
 * matches Docker's own rule for names (`[a-zA-Z0-9][a-zA-Z0-9_.-]+`), so it can't carry quotes, spaces or `;`.
 */
object Docker5Commands {
    /** Every container, one JSON object per line (Docker's own format). */
    const val LIST = "docker ps -a --format '{{json .}}'"

    /** How many log lines a look brings. */
    const val LOG_LINES = 200

    private val SAFE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,254}")

    /** [target] when it is a listed container's name or id, safe to put in a command; null otherwise. */
    fun checked(target: String, listed: List<Docker5Container>): String? {
        if (!SAFE_NAME.matches(target)) return null
        return target.takeIf { t -> listed.any { it.name == t || it.id == t } }
    }

    /** The last [LOG_LINES] lines of [container]'s log, with times; stderr joined in, as `docker logs` writes both. */
    fun logs(container: String): String = "docker logs --tail $LOG_LINES --timestamps $container 2>&1"

    fun action(action: Docker5Action, container: String): String = "docker ${action.verb} $container"
}

private val docker5Json = Json { ignoreUnknownKeys = true; isLenient = true }

/** The containers in `docker ps -a --format '{{json .}}'` output; lines that aren't one are skipped. */
fun docker5ParseList(output: String): List<Docker5Container> = output.lineSequence().mapNotNull { line ->
    val obj = runCatching { docker5Json.parseToJsonElement(line.trim()) as? JsonObject }.getOrNull() ?: return@mapNotNull null
    fun field(key: String) = runCatching { obj[key]?.jsonPrimitive?.content }.getOrNull().orEmpty()
    val name = field("Names").split(',').first().trim()
    val id = field("ID")
    if (name.isBlank() && id.isBlank()) return@mapNotNull null
    val status = field("Status")
    // Docker before 20.10 left State out: read it from the status words.
    val state = field("State").ifBlank {
        when {
            status.startsWith("Up") && status.contains("Paused") -> "paused"
            status.startsWith("Up") -> "running"
            status.startsWith("Restarting") -> "restarting"
            status.startsWith("Created") -> "created"
            status.startsWith("Dead") -> "dead"
            else -> "exited"
        }
    }.lowercase()
    Docker5Container(id = id, name = name.ifBlank { id }, image = field("Image"), state = state, status = status, ports = field("Ports"), runningFor = field("RunningFor"))
}.toList()

/** What a failed run says, in [Docker5Failure]'s words; null when it ran fine. */
fun docker5Failure(run: HostClipboardRun): Docker5Exception? {
    if (run.exitCode == 0) return null
    val said = (run.error + "\n" + run.output).trim()
    val lower = said.lowercase()
    val kind = when {
        run.exitCode == 127 || "docker: command not found" in lower || "docker: not found" in lower -> Docker5Failure.Missing
        "permission denied" in lower && "docker" in lower -> Docker5Failure.Denied
        "cannot connect to the docker daemon" in lower || "is the docker daemon running" in lower -> Docker5Failure.DaemonDown
        else -> Docker5Failure.Failed
    }
    return Docker5Exception(kind, said.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(300))
}

/**
 * Docker on the gateway's computer, over the gateway's SSH way in (a host whose key the user trusted; desktop4's
 * one-command exec channel, [HostClipboardSsh]). Reads only when the panel asks; changes only after its confirmation.
 * Reimplemented from what knxxy205/Hermes-Home's Docker panel does (no licence: no code taken).
 */
class Docker5Host(
    private val ssh: HostClipboardSsh?,
    /** The SSH way in saved for a gateway (ReachStore's transport settings), if any. */
    private val sshOf: suspend (gateway: String) -> TransportSsh?,
) {
    /** The SSH host to use for [gateway]: one with a trusted key; null hides the panel. */
    suspend fun sshFor(gateway: String): TransportSsh? = runCatching { sshOf(gateway) }
        .getOrNull()?.takeIf { it.hostKey != null && it.host.isNotBlank() && ssh != null }

    /** Every container, running or not. Throws [Docker5Exception]. */
    suspend fun list(gateway: String): List<Docker5Container> {
        val run = run(gateway, Docker5Commands.LIST, LIST_MAX)
        docker5Failure(run)?.let { throw it }
        return docker5ParseList(run.output)
    }

    /** [container]'s last log lines; it must be one of [listed]. Throws [Docker5Exception]. */
    suspend fun logs(gateway: String, container: String, listed: List<Docker5Container>): List<String> {
        val name = Docker5Commands.checked(container, listed) ?: throw Docker5Exception(Docker5Failure.NotListed, container)
        val run = run(gateway, Docker5Commands.logs(name), LOGS_MAX)
        docker5Failure(run)?.let { throw it }
        return run.output.lines().dropLastWhile { it.isBlank() }.takeLast(Docker5Commands.LOG_LINES)
    }

    /** The exact command [act] would run, for the confirmation; null when [container] isn't listed. */
    fun commandFor(action: Docker5Action, container: String, listed: List<Docker5Container>): String? =
        Docker5Commands.checked(container, listed)?.let { Docker5Commands.action(action, it) }

    /** Starts, stops or restarts [container], one of [listed] (the page asked first). Throws [Docker5Exception]. */
    suspend fun act(gateway: String, action: Docker5Action, container: String, listed: List<Docker5Container>) {
        val command = commandFor(action, container, listed) ?: throw Docker5Exception(Docker5Failure.NotListed, container)
        docker5Failure(run(gateway, command, 16 * 1024))?.let { throw it }
    }

    private suspend fun run(gateway: String, command: String, max: Int): HostClipboardRun {
        val host = sshFor(gateway) ?: throw Docker5Exception(Docker5Failure.NoWay)
        return try {
            ssh!!.run(host, command, max)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw Docker5Exception(Docker5Failure.Unreachable, e.message.orEmpty())
        }
    }

    companion object {
        private const val LIST_MAX = 512 * 1024
        private const val LOGS_MAX = 256 * 1024
    }
}
