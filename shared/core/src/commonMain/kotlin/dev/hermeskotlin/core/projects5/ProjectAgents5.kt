package dev.hermeskotlin.core.projects5

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Which profiles share each project (Hermes 1.0.8's `projects.set_agents`; from hermes-mobile's ProjectsRepository,
 * Apache-2.0). A gateway that has it lists each project's `agents` in `projects.list`; one that doesn't leaves the
 * key out (and answers `projects.set_agents` with -32601), and the app then hides the chips and says why.
 */
data class ProjectAgents5State(
    /** Null until asked; false on a gateway older than 1.0.8. */
    val supported: Boolean? = null,
    /** The profiles sharing each project, by project id, from the last read. */
    val byProject: Map<String, List<String>> = emptyMap(),
)

class ProjectAgents5(
    private val call: suspend (method: String, params: JsonObject) -> JsonElement?,
    private val scope: CoroutineScope,
) {
    constructor(connection: GatewayConnection, scope: CoroutineScope) : this(
        call = { method, params ->
            val client = (connection.state.value as? ConnectionState.Connected)?.client
                ?: throw RpcException(0, "Not connected to the gateway.")
            client.request(method, params)
        },
        scope = scope,
    )

    private val _state = MutableStateFlow(ProjectAgents5State())
    val state: StateFlow<ProjectAgents5State> = _state.asStateFlow()

    /** Reads `projects.list` again in the background; a failed read keeps what was known. */
    fun refreshLater(profile: String?) {
        scope.launch { runCatching { refresh(profile) }.onFailure { if (it is CancellationException) throw it } }
    }

    /** Reads which profiles share each project; answers whether this gateway can share projects at all. */
    suspend fun refresh(profile: String?): Boolean {
        val reply = call("projects.list", buildJsonObject { profile?.let { put("profile", it) } }) as? JsonObject
        val rows = (reply?.get("projects") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val parsed = parseProjectAgents(rows)
        // No row saying `agents` (or no projects at all): judged by the rows only when there are some.
        val supported = parsed != null || (rows.isEmpty() && _state.value.supported == true)
        _state.update { ProjectAgents5State(supported = supported, byProject = parsed ?: emptyMap()) }
        return supported
    }

    /**
     * Shares project [id] with exactly [agents] (never none). Answers why it couldn't, or null; on a gateway without
     * the method, marks sharing unsupported.
     */
    suspend fun set(profile: String?, id: String, agents: List<String>): String? {
        val chosen = agents.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (chosen.isEmpty()) return "A project is shared with one profile at least."
        return try {
            call(
                "projects.set_agents",
                buildJsonObject {
                    profile?.let { put("profile", it) }
                    put("id", id)
                    putJsonArray("agents") { chosen.forEach { add(it) } }
                },
            )
            _state.update { it.copy(supported = true, byProject = it.byProject + (id to chosen)) }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: RpcException) {
            if (e.code == METHOD_NOT_FOUND) {
                _state.update { it.copy(supported = false) }
                UNSUPPORTED
            } else {
                e.message
            }
        } catch (e: Exception) {
            e.message ?: "The project couldn't be shared."
        }
    }

    companion object {
        const val METHOD_NOT_FOUND = -32601
        const val UNSUPPORTED = "Sharing a project with several profiles needs Hermes 1.0.8 or newer (projects.set_agents)."

        /** Each row's `agents` by its `id`; null when no row has the key (a gateway older than 1.0.8). */
        fun parseProjectAgents(rows: List<JsonObject>): Map<String, List<String>>? {
            if (rows.none { "agents" in it }) return null
            return rows.mapNotNull { row ->
                val id = (row["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val agents = (row["agents"] as? JsonArray).orEmpty().mapNotNull { entry ->
                    when (entry) {
                        is JsonPrimitive -> entry.contentOrNull
                        // A richer row (`{"profile": ...}` or `{"name": ...}`) is read by its name too.
                        is JsonObject -> ((entry["profile"] ?: entry["name"]) as? JsonPrimitive)?.contentOrNull
                        else -> null
                    }?.trim()?.takeIf { it.isNotEmpty() }
                }.distinct()
                id to agents
            }.toMap()
        }
    }
}
