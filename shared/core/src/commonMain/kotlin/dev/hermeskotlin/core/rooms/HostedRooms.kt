package dev.hermeskotlin.core.rooms

import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.JsonRpcClient
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlin.coroutines.coroutineContext

/** The exact route of a browser result. Only a single-profile fallback can use the implicit launch profile. */
data class RoomRoute(
    val gateway: GatewayUrl,
    val profile: String?,
    // The grant (including what an implicit launch profile means) may change on the next socket.
    internal val listedOn: JsonRpcClient? = null,
) {
    fun matches(state: ConnectionState): Boolean = state is ConnectionState.Connected && state.gateway == gateway &&
        (listedOn == null || state.client === listedOn)
}

enum class RoomListFallback { Unsupported, Restricted }

/** [unreadProfiles] could not be read this time. It says nothing about unread messages. */
data class HostedRooms(
    val rooms: List<Room>,
    val unreadProfiles: List<String> = emptyList(),
    val fallback: RoomListFallback? = null,
)

// hermes_constants.PROFILE_ID_RE and gateway.hosted_rooms_common.identifier. Neither id can contain '|'.
private val PROFILE = Regex("[a-z0-9][a-z0-9_-]{0,63}")
private val ROOM_ID = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")
private const val MAX_PAGES = 100

private fun malformed(): Nothing = throw RpcException(0, "The gateway returned an invalid room list.")
private fun JsonElement?.profileName(): String = (this as? JsonPrimitive)?.takeIf { it.isString }
    ?.content?.takeIf(PROFILE::matches) ?: malformed()

/** One deliberate read. Every page and the compatibility read use the same socket and asking profile. */
internal suspend fun ConnectionState.Connected.hostedRooms(profile: String?): HostedRooms {
    if (profile != null && !PROFILE.matches(profile)) malformed()
    val rooms = linkedMapOf<String, Room>()
    val unread = linkedSetOf<String>()
    var offset = 0
    var fallback: RoomListFallback? = null
    repeat(MAX_PAGES) {
        coroutineContext.ensureActive()
        val params = buildJsonObject {
            profile?.let { put("profile", it) }
            put("limit", 100)
            put("offset", offset)
        }
        val response = try {
            client.request(if (fallback == null) "groups.list_all" else "groups.list", params)
        } catch (e: RpcException) {
            // Never switch scope in the middle of a read, on a timeout, or for a regular gateway failure.
            if (offset != 0 || fallback != null) throw e
            fallback = when {
                e.code == -32601 || e.reason == "unknown_method" -> RoomListFallback.Unsupported
                e.reason == "permission_denied" || e.message == "permission_denied" -> RoomListFallback.Restricted
                else -> throw e
            }
            coroutineContext.ensureActive()
            client.request("groups.list", params)
        }
        val page = response as? JsonObject ?: malformed()
        for (row in page["rooms"] as? JsonArray ?: malformed()) {
            val obj = row as? JsonObject ?: malformed()
            val room = try {
                HermesJson.decodeFromJsonElement(Room.serializer(), obj)
            } catch (_: SerializationException) {
                malformed()
            }
            if (room.disbandedAt != null) continue
            if (!ROOM_ID.matches(room.roomId)) malformed()
            // A host row without its owner must never become a launch-profile room. Roster members are not owners.
            val owner = if (fallback == null) obj["profile"].profileName() else profile
            if (fallback != null && "profile" in obj && obj["profile"].profileName() != profile) malformed()
            val bound = room.copy(route = RoomRoute(gateway, owner, client))
            rooms.getOrPut(bound.localKey) { bound }
        }
        if (fallback == null) {
            val missing = page["unread_profiles"]
            if (missing != null && missing !is JsonNull) {
                for (name in missing as? JsonArray ?: malformed()) unread += name.profileName()
            }
        }
        val next = page["next_offset"]
        // Old groups.list replies may omit next_offset. The host-wide contract requires it, even when null.
        if (next is JsonNull || (fallback != null && next == null)) return HostedRooms(rooms.values.toList(), unread.toList(), fallback)
        offset = (next as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it > offset } ?: malformed()
    }
    throw RpcException(0, "The gateway returned too many pages of rooms.")
}

/** Shared by both room APIs. A route is immutable, not a global profile setting or a retry preference. */
internal class RoomRpc(private val connection: GatewayConnection, private val route: RoomRoute?) {
    fun connected(): ConnectionState.Connected {
        val current = connection.state.value as? ConnectionState.Connected
            ?: throw RpcException(0, "Not connected to the gateway.")
        if (route != null && !route.matches(current)) throw RpcException(0, "The connection changed. Browse rooms again.")
        return current
    }

    suspend fun request(method: String, params: JsonObject, timeoutMs: Long = 30_000): JsonElement {
        val profile = route?.profile
        val scoped = if (profile == null) params else {
            if (!PROFILE.matches(profile)) throw RpcException(0, "Invalid room profile.")
            JsonObject(params + ("profile" to JsonPrimitive(profile)))
        }
        return connected().client.request(method, scoped, timeoutMs)
    }

    /** The ordinary room schema omits the owner. Retain the route that actually answered, not a new hint. */
    fun bind(room: Room, roomId: String, raw: JsonElement?): Room {
        if (room.roomId != roomId || room.disbandedAt != null) throw RpcException(0, "The gateway did not return the requested room.")
        val reported = (raw as? JsonObject)?.get("profile")
        if (route != null && reported != null && reported.profileName() != route.profile) {
            throw RpcException(0, "The gateway returned a different room profile.")
        }
        return room.copy(route = route)
    }
}
