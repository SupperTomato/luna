package dev.hermeskotlin.core.projects5

import dev.hermeskotlin.core.chatlist4.GatewayLink
import dev.hermeskotlin.core.chatlist4.GatewayLinkSource
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** A bot another signed-in gateway can lend to a room: its gateway, its profile and the name it goes by. */
data class PeerBot5(val gateway: SavedGateway, val gatewayLabel: String, val profile: String, val label: String)

/** What happened when a bot from another gateway was asked into a room. */
sealed interface PeerSeat5 {
    data object Seated : PeerSeat5

    /** The other gateway can't lend bots to rooms: [reason] is its own word for what's missing (a room key, durable storage). */
    data class NotOffered(val reason: String?) : PeerSeat5

    /** A step failed; the roster was put back. [step] names the call, [message] the gateway's words. */
    data class Failed(val step: String, val message: String) : PeerSeat5
}

/**
 * Seats a bot that lives on another signed-in gateway in a room this gateway hosts (Hermes' RoomLink, from hermes-bot's
 * room actions, MIT): the room's roster gets a seat pinned to that gateway's catalog (`groups.members.update` with a
 * peer `target`), that gateway mints a grant scoped to this room and seat (`groups.peer.invite`), and this gateway
 * binds it (`groups.peer.register`). A grant that never binds leaves no seat behind: the roster goes back as it was.
 * Offered only when this gateway lists `groups.peer.register` and the other one lists `groups.peer.invite`.
 */
class RoomPeers5(
    /** One call on the gateway the room is on (the app's own socket). */
    private val home: suspend (method: String, params: JsonObject) -> JsonElement?,
    private val links: GatewayLinkSource,
    /** The other gateways the user is signed in to, the one in use (and its other addresses) left out. */
    private val others: suspend () -> List<SavedGateway>,
) {
    /** Whether this gateway can bind another's bot into its rooms, from its `groups.capabilities` [methods]. */
    fun homeCanBind(methods: List<String>): Boolean = REGISTER in methods && MEMBERS_UPDATE in methods

    /**
     * Whether a room here can take a bot from another gateway at all: this gateway binds ([homeCanBind], from its own
     * `groups.capabilities`) and the user is signed in to another gateway. Which of those lends bots is asked when the
     * list opens ([lendableBots]).
     */
    suspend fun offered(): Boolean = try {
        val caps = home("groups.capabilities", JsonObject(emptyMap())) as? JsonObject
        homeCanBind(caps.strings("methods")) && others().isNotEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    /** The bots each other gateway that can lend them has; a gateway that can't, or can't be reached, adds none. */
    suspend fun lendableBots(): List<PeerBot5> = others().flatMap { gateway ->
        (try { withLink(gateway) { link ->
            val caps = link.call("groups.capabilities", JsonObject(emptyMap()), TIMEOUT_MS) as? JsonObject
            if (INVITE !in caps.strings("methods")) return@withLink emptyList()
            val listed = link.call("profiles.list", buildJsonObject { put("include_sessions", false) }, TIMEOUT_MS) as? JsonObject
            val label = gateway.name?.takeIf { it.isNotBlank() } ?: gateway.gatewayUrl.value.substringAfter("://").substringBefore('/')
            (listed?.get("profiles") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { row ->
                val name = row.text("name") ?: return@mapNotNull null
                PeerBot5(gateway, label, name, row.text("display_name") ?: name)
            }
        } } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }) ?: emptyList()
    }

    /** Asks [bot] into the room [roomId]; see the class's note for the steps. */
    suspend fun seat(roomId: String, bot: PeerBot5): PeerSeat5 {
        var step = "groups.capabilities"
        return try {
            withLink(bot.gateway) { link ->
                val caps = link.call("groups.capabilities", buildJsonObject { put("profile", bot.profile) }, TIMEOUT_MS) as? JsonObject
                if (INVITE !in caps.strings("methods")) return@withLink PeerSeat5.NotOffered(null)
                val roomLink = caps?.get("room_link") as? JsonObject
                val catalog = roomLink?.get("catalog") as? JsonObject
                if (roomLink?.bool("enabled") != true || catalog == null) return@withLink PeerSeat5.NotOffered(roomLink?.text("reason"))
                step = "groups.state"
                val before = room(roomId)
                val member = peerMember5(before.members, bot, catalog)
                step = MEMBERS_UPDATE
                val seated = replaceMembers(roomId, before, before.members + member)
                try {
                    step = INVITE
                    val invitation = link.call(INVITE, peerInviteParams5(roomId, seated.authorityGatewayId, seated.authorityEpoch, member, bot.profile), TIMEOUT_MS) as? JsonObject
                    step = REGISTER
                    home(REGISTER, peerRegisterParams5(roomId, member, bot.profile, invitation))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The seat goes again, so a bot that never bound doesn't wait in the room.
                    runCatching {
                        val now = room(roomId)
                        replaceMembers(roomId, now, now.members.filter { it.text("member_id") != member.text("member_id") })
                    }
                    throw e
                }
                PeerSeat5.Seated
            } ?: PeerSeat5.Failed(step, "The other gateway couldn't be reached.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PeerSeat5.Failed(step, e.message ?: e.toString())
        }
    }

    private class RoomNow(val members: List<JsonObject>, val revision: Int, val authorityGatewayId: String, val authorityEpoch: Int)

    private suspend fun room(roomId: String): RoomNow {
        val reply = home("groups.state", buildJsonObject { put("room_id", roomId) }) as? JsonObject
        val room = reply?.get("room") as? JsonObject ?: throw RpcException(0, "The room couldn't be read.")
        return roomNow(room)
    }

    private fun roomNow(room: JsonObject) = RoomNow(
        members = (room["members"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject },
        revision = room.int("revision") ?: 0,
        authorityGatewayId = room.text("authority_gateway_id").orEmpty(),
        authorityEpoch = room.int("authority_epoch") ?: 0,
    )

    @OptIn(ExperimentalUuidApi::class)
    private suspend fun replaceMembers(roomId: String, room: RoomNow, members: List<JsonObject>): RoomNow {
        val reply = home(MEMBERS_UPDATE, buildJsonObject {
            put("room_id", roomId)
            put("event_id", Uuid.random().toString())
            put("expected_revision", room.revision)
            putJsonArray("members") { members.forEach { add(rosterRow5(it)) } }
        }) as? JsonObject
        return (reply?.get("room") as? JsonObject)?.let(::roomNow) ?: room(roomId)
    }

    private suspend fun <T> withLink(gateway: SavedGateway, block: suspend (GatewayLink) -> T): T? {
        val link = links.open(gateway)
        return try {
            block(link)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RpcException) {
            // Not reached (no socket within the wait): null, which the callers say as such; a refusal goes on.
            if (e.code == 0) null else throw e
        } finally {
            link.close()
        }
    }

    companion object {
        const val INVITE = "groups.peer.invite"
        const val REGISTER = "groups.peer.register"
        const val MEMBERS_UPDATE = "groups.members.update"
        private const val TIMEOUT_MS = 30_000L
    }
}

private fun JsonObject?.strings(key: String): List<String> =
    (this?.get(key) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull

private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

/** A roster row as `groups.members.update` takes it: the member's own fields, a peer's `target` kept as it was. */
internal fun rosterRow5(member: JsonObject): JsonObject = buildJsonObject {
    listOf("member_id", "profile", "handle", "display_name").forEach { key -> member.text(key)?.let { put(key, it) } }
    (member["target"] as? JsonObject)?.let { put("target", it) }
}

/** [value] as a RoomLink identifier (lowercase, `a-z0-9._:-`, at most 48), or [fallback]. */
internal fun roomIdentifier5(value: String, fallback: String): String {
    val cleaned = value.lowercase().replace(Regex("[^a-z0-9._:-]+"), "-").replace(Regex("^[^a-z0-9]+"), "").trimEnd('-').take(48)
    return cleaned.ifEmpty { fallback }
}

/** [base], or `base-2`, `base-3`… when [taken] holds it (without case), `all` and `everyone` never. */
internal fun uniqueIn5(base: String, taken: Collection<String>): String {
    val used = taken.map { it.lowercase() }.toSet() + setOf("all", "everyone")
    if (base.lowercase() !in used) return base
    var n = 2
    while ("$base-$n".lowercase() in used) n++
    return "$base-$n"
}

/** The new seat: an id and @handle the room doesn't use yet, pinned to the lending gateway's [catalog]. */
internal fun peerMember5(current: List<JsonObject>, bot: PeerBot5, catalog: JsonObject): JsonObject {
    val gatewayId = roomIdentifier5(bot.gatewayLabel, "gateway")
    val profileId = roomIdentifier5(bot.profile, "bot")
    return buildJsonObject {
        put("member_id", uniqueIn5("$gatewayId.$profileId", current.mapNotNull { it.text("member_id") }))
        put("profile", bot.profile)
        put("handle", uniqueIn5(roomIdentifier5(bot.label, profileId), current.mapNotNull { it.text("handle") }))
        put("display_name", bot.label)
        putJsonObject("target") {
            put("kind", "peer")
            put("peer_id", gatewayId)
            put("installation_id", catalog.text("installation_id").orEmpty())
            put("profile", bot.profile)
            put("capability_digest", catalog.text("catalog_digest").orEmpty())
        }
    }
}

/** `groups.peer.invite` on the lending gateway: a grant for this room, its home and authority, and the seat. */
internal fun peerInviteParams5(roomId: String, authority: String, epoch: Int, member: JsonObject, profile: String): JsonObject = buildJsonObject {
    put("profile", profile)
    put("room_id", roomId)
    put("member_id", member.text("member_id").orEmpty())
    // The room's home is the gateway holding its authority, as hermes-bot sends it.
    put("home_install_id", authority)
    put("authority_gateway_id", authority)
    put("authority_epoch", epoch)
}

/** `groups.peer.register` on the room's gateway, from the invitation's answer. */
internal fun peerRegisterParams5(roomId: String, member: JsonObject, profile: String, invitation: JsonObject?): JsonObject {
    val grant = invitation?.text("grant")
    val url = (invitation?.get("endpoint") as? JsonObject)?.text("url")
    if (grant == null || url == null) throw RpcException(0, "The other gateway didn't send an invitation.")
    return buildJsonObject {
        put("room_id", roomId)
        put("member_id", member.text("member_id").orEmpty())
        put("target_url", url)
        put("target_profile", invitation.text("target_profile") ?: profile)
        put("grant", grant)
        invitation["catalog"]?.let { put("catalog", it) }
    }
}
