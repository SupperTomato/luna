package dev.hermeskotlin.core.projects5

import dev.hermeskotlin.core.chatlist4.GatewayLink
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.RpcException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RoomPeers5Test {
    private val away = SavedGateway("https://away.fixture.example", name = "Workshop")

    private fun json(text: String) = HermesJson.parseToJsonElement(text)

    /** The room's gateway: a room with one member, its roster replaced as asked. */
    private class Home(var failRegister: Boolean = false) {
        val calls = mutableListOf<Pair<String, JsonObject>>()
        var members: JsonArray = HermesJson.parseToJsonElement("""[{"member_id":"scout","profile":"scout","handle":"scout","display_name":"Scout"}]""") as JsonArray
        var revision = 3

        fun room() = HermesJson.parseToJsonElement(
            """{"room":{"room_id":"r1","name":"Plans","revision":$revision,"authority_gateway_id":"home-install","authority_epoch":7,"members":$members}}""",
        )

        suspend fun call(method: String, params: JsonObject): JsonElement? {
            calls += method to params
            return when (method) {
                "groups.state" -> room()
                "groups.members.update" -> {
                    members = params["members"] as JsonArray
                    revision++
                    room()
                }
                "groups.peer.register" -> if (failRegister) throw RpcException(4121, "route probe failed") else HermesJson.parseToJsonElement("{}")
                else -> null
            }
        }
    }

    private inner class Lender(val invite: Boolean = true, val enabled: Boolean = true) : GatewayLink {
        override val gateway = away
        override val connected: Flow<Boolean> = flowOf(true)
        override val events: Flow<String> = flowOf()
        val calls = mutableListOf<Pair<String, JsonObject>>()
        var closed = 0
        override suspend fun call(method: String, params: JsonObject, timeoutMs: Long, waitMs: Long): JsonElement {
            calls += method to params
            return when (method) {
                "groups.capabilities" -> json(
                    """{"methods":[${if (invite) "\"groups.peer.invite\"" else ""}],"room_link":""" +
                        if (enabled) """{"enabled":true,"catalog":{"installation_id":"away-install","catalog_digest":"d1"}}}""" else """{"enabled":false,"reason":"gateway_roomlink_secret_unavailable"}}""",
                )
                "profiles.list" -> json("""{"profiles":[{"name":"critic","display_name":"Critic"},{"name":""}]}""")
                "groups.peer.invite" -> json("""{"grant":"G","target_profile":"critic","catalog":{"installation_id":"away-install"},"endpoint":{"url":"https://away.fixture.example/roomlink"}}""")
                else -> json("{}")
            }
        }
        override fun close() { closed++ }
    }

    private fun peers(home: Home, lender: Lender) = RoomPeers5(home::call, { lender }, { listOf(away) })

    private val critic = PeerBot5(away, "Workshop", "critic", "Critic")

    @Test
    fun theHomeMustBindAndTheLenderMustInvite() = runTest {
        val p = peers(Home(), Lender())
        assertTrue(p.homeCanBind(listOf("groups.peer.register", "groups.members.update")))
        assertTrue(!p.homeCanBind(listOf("groups.members.update")))
        assertEquals(listOf("critic"), p.lendableBots().map { it.profile })
        assertEquals(emptyList(), peers(Home(), Lender(invite = false)).lendableBots())
    }

    @Test
    fun aSeatIsPinnedInvitedThenBound() = runTest {
        val home = Home()
        val lender = Lender()
        assertEquals(PeerSeat5.Seated, peers(home, lender).seat("r1", critic))
        val seat = home.members.last().jsonObject
        assertEquals("workshop.critic", (seat["member_id"] as JsonPrimitive).content)
        val target = seat["target"]!!.jsonObject
        assertEquals("peer", (target["kind"] as JsonPrimitive).content)
        assertEquals("away-install", (target["installation_id"] as JsonPrimitive).content)
        val invite = lender.calls.single { it.first == "groups.peer.invite" }.second
        assertEquals("home-install", (invite["authority_gateway_id"] as JsonPrimitive).content)
        assertEquals("7", (invite["authority_epoch"] as JsonPrimitive).content)
        val register = home.calls.single { it.first == "groups.peer.register" }.second
        assertEquals("https://away.fixture.example/roomlink", (register["target_url"] as JsonPrimitive).content)
        assertEquals("G", (register["grant"] as JsonPrimitive).content)
        assertEquals(1, lender.closed)
    }

    @Test
    fun aFailedBindPutsTheRosterBack() = runTest {
        val home = Home(failRegister = true)
        val result = peers(home, Lender()).seat("r1", critic)
        assertIs<PeerSeat5.Failed>(result)
        assertEquals("groups.peer.register", result.step)
        assertEquals(listOf("scout"), home.members.map { (it.jsonObject["member_id"] as JsonPrimitive).content })
    }

    @Test
    fun aLenderWithoutARoomKeySaysWhy() = runTest {
        val home = Home()
        val result = peers(home, Lender(enabled = false)).seat("r1", critic)
        assertEquals(PeerSeat5.NotOffered("gateway_roomlink_secret_unavailable"), result)
        assertTrue(home.calls.none { it.first == "groups.members.update" })
    }

    @Test
    fun idsAndHandlesDontClash() {
        assertEquals("ok-name", roomIdentifier5("  OK Name!! ", "x"))
        assertEquals("x", roomIdentifier5("!!!", "x"))
        assertEquals("critic-2", uniqueIn5("critic", listOf("Critic")))
        assertEquals("all-2", uniqueIn5("all", emptyList()))
    }
}
