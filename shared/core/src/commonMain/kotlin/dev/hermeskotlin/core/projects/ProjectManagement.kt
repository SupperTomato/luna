package dev.hermeskotlin.core.projects

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put

/** The stored record, not a tree node: folders are objects here and archived projects still exist. */
@Serializable
data class StoredProject(
    val id: String,
    val name: String,
    val folders: List<ProjectFolder> = emptyList(),
    @SerialName("primary_path") val primaryPath: String? = null,
    val archived: Boolean = false,
) {
    val primary: String? get() = primaryPath?.takeIf { it.isNotBlank() } ?: folders.firstOrNull { it.isPrimary }?.path
}

@Serializable
data class ProjectFolder(val path: String, val label: String? = null, @SerialName("is_primary") val isPrimary: Boolean = false)

data class ProjectRecords(val projects: List<StoredProject>, val canArchive: Boolean = true)

/** One socket and profile for the entire operation, including any read fallback. Writes are never retried. */
class ProjectManagement(private val rpc: JsonRpcClient, private val profile: String?) {
    @Serializable private data class Listing(val projects: List<StoredProject>)
    @Serializable private data class Result(val project: StoredProject)

    /** Only a gateway that can list archived projects offers a way back after archiving the last one. */
    suspend fun records(projectId: String? = null): ProjectRecords = try {
        listing("projects.list", request("projects.list"))
    } catch (e: RpcException) {
        if (e.code != METHOD_NOT_FOUND || projectId == null) throw e
        ProjectRecords(listOf(project("projects.get", projectId)), canArchive = false)
    }

    suspend fun addFolder(id: String, path: String, label: String? = null, isPrimary: Boolean = false): StoredProject =
        project("projects.add_folder", id, path.trim()) {
            label?.trim()?.takeIf { it.isNotEmpty() }?.let { put("label", it) }
            put("is_primary", isPrimary)
        }.also { row ->
            // The gateway normalizes the path (notably ~/), so it need not echo the spelling typed.
            if (row.folders.isEmpty() || (isPrimary && row.primary == null)) invalid("projects.add_folder")
        }

    // The handler returns a project even if the DB ignored a stale path. Check what actually changed.
    suspend fun removeFolder(id: String, path: String): StoredProject =
        project("projects.remove_folder", id, path).also { row ->
            if (row.folders.any { it.path == path } || row.primary == path) invalid("projects.remove_folder")
        }

    suspend fun setPrimary(id: String, path: String): StoredProject =
        project("projects.set_primary", id, path).also { if (it.primary != path) invalid("projects.set_primary") }

    suspend fun archive(id: String, restore: Boolean): ProjectRecords {
        val reply = request("projects.archive", id) { put("restore", restore) }
        return listing("projects.archive", reply).also { records ->
            if (records.projects.none { it.id == id && it.archived == !restore }) invalid("projects.archive")
        }
    }

    private suspend fun project(
        method: String, id: String, path: String? = null, extra: JsonObjectBuilder.() -> Unit = {},
    ): StoredProject {
        val reply = request(method, id) {
            if (path != null) {
                require(path.isNotBlank())
                put("path", path)
            }
            extra()
        }
        val row = decode<Result>(method, reply).project
        if (row.id != id || !row.valid()) invalid(method)
        return row
    }

    private suspend fun request(method: String, id: String? = null, extra: JsonObjectBuilder.() -> Unit = {}): JsonElement =
        rpc.request(method, buildJsonObject {
            profile?.let { put("profile", it) }
            if (id != null) {
                require(id.isNotBlank() && id != ProjectsApi.NO_PROJECT_ID)
                put("id", id)
            }
            extra()
        })

    private fun listing(method: String, reply: JsonElement): ProjectRecords {
        val rows = decode<Listing>(method, reply).projects
        if (rows.any { !it.valid() } || rows.distinctBy { it.id }.size != rows.size) invalid(method)
        return ProjectRecords(rows)
    }

    private fun StoredProject.valid() = id.isNotBlank() && id != ProjectsApi.NO_PROJECT_ID && folders.all { it.path.isNotBlank() }

    private inline fun <reified T> decode(method: String, reply: JsonElement): T = try {
        HermesJson.decodeFromJsonElement<T>(reply)
    } catch (_: SerializationException) {
        invalid(method)
    }

    private fun invalid(method: String): Nothing = throw RpcException(0, "Unexpected $method reply.")

    companion object {
        const val METHOD_NOT_FOUND = -32601
    }
}
