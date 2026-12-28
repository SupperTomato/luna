package dev.hermeskotlin.core.rooms

import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.RpcException
import dev.hermeskotlin.core.rpc.param
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class HostedRooms85Test {
    @Test
    fun browsingReadsOnlyOnRequestAndKeepsEachOwnersRoomAndPartialResults() = runTest {
        val gateway = FakeGateway(backgroundScope)
        gateway.answer = { call -> when (call.method) {
            "groups.list" -> """{"rooms":[{"room_id":"same","name":"Here"}]}"""
            "groups.list_all" -> if (call.param("offset") == "0") {
                """{"rooms":[{"room_id":"same","name":"Team","profile":"writer","members":[{"profile":"guest"}]},
                    {"room_id":"gone","name":"Gone","profile":"writer","disbanded_at":123}],
                    "next_offset":7,"unread_profiles":["ops"]}"""
            } else {
                """{"rooms":[{"room_id":"same","name":"Team","profile":"writer"},
                    {"room_id":"same","name":"Team","profile":"review"}],
                    "next_offset":null,"unread_profiles":["ops","docs"]}"""
            }
            else -> "{}"
        } }
        val api = RoomsApi(gateway.start())
        assertEquals("Here", api.list().single().name)
        assertEquals(0, gateway.sent("groups.list_all").size)
        val result = api.listAll("editor")
        assertEquals(listOf("writer", "review"), result.rooms.map { it.route?.profile })
        assertEquals(listOf("same", "same"), result.rooms.map { it.roomId })
        assertEquals(FakeGateway.URL, result.rooms.first().route?.gateway)
        assertEquals("guest", result.rooms.first().members.single().profile)
        assertEquals(listOf("ops", "docs"), result.unreadProfiles)
        assertNull(result.fallback)
        assertEquals(listOf("0", "7"), gateway.sent("groups.list_all").map { it.param("offset") })
        assertEquals(listOf("editor", "editor"), gateway.sent("groups.list_all").map { it.param("profile") })
        assertEquals(listOf("100", "100"), gateway.sent("groups.list_all").map { it.param("limit") })
        assertEquals(1, gateway.sent("groups.list").size)
    }

    @Test
    fun absentOrHostDeniedUsesOnlyTheAskingProfileAndLabelsTheFallback() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val api = RoomsApi(gateway.start())
        for ((error, fallback) in listOf("error:-32601" to RoomListFallback.Unsupported,
            "error:4001:permission_denied" to RoomListFallback.Restricted)) {
            gateway.answer = { call -> when (call.method) {
                "groups.list_all" -> error
                "groups.list" -> """{"rooms":[{"room_id":"one","name":"First","members":[{"profile":"guest"}]}]}"""
                else -> "{}"
            } }
            val result = api.listAll("selected")
            assertEquals(fallback, result.fallback)
            assertEquals("selected", result.rooms.single().route?.profile)
            assertEquals("selected", gateway.sent("groups.list").last().param("profile"))
        }
        assertEquals(2, gateway.sent("groups.list").size)
        assertEquals(2, gateway.sent("groups.list_all").size)
    }

    @Test
    fun neitherBadDataNorAnOrdinaryFailureIsAnEmptyListOrAReasonToChangeScope() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val api = RoomsApi(gateway.start())
        for (bad in listOf("error:5110", "error:4001:profile_mismatch", "{}", """{"rooms":[],"next_offset":0}""",
            """{"rooms":[],"next_offset":"20"}""", """{"rooms":[],"next_offset":-1}""",
            """{"rooms":[{"room_id":"r","name":"Missing owner"}],"next_offset":null}""",
            """{"rooms":[{"room_id":"r","name":"Blank owner","profile":"   "}],"next_offset":null}""",
            """{"rooms":[{"room_id":"r","name":"Padded owner","profile":" writer "}],"next_offset":null}""",
            """{"rooms":[{"room_id":"r","name":"Malformed owner","profile":5}],"next_offset":null}""",
            """{"rooms":[{"room_id":" ","name":"Bad id","profile":"p"}],"next_offset":null}""")) {
            gateway.answer = { bad }
            assertFailsWith<RpcException>(bad) { api.listAll(null) }
        }
        assertEquals(0, gateway.sent("groups.list").size)
        assertNull(gateway.sent("groups.list_all").last().param("profile"))
    }

    @Test
    fun aLaterPageCannotRestartInSingleProfileMode() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val api = RoomsApi(gateway.start())
        gateway.answer = { if (it.param("offset") == "0") """{"rooms":[],"next_offset":1}""" else "error:-32601" }
        assertFailsWith<RpcException> { api.listAll("editor") }
        assertEquals(2, gateway.sent("groups.list_all").size)
        assertEquals(0, gateway.sent("groups.list").size)
    }

    @Test
    fun aDifferentRoomCannotSupplyStateOrMessages() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val api = RoomsApi(gateway.start())
        gateway.answer = { call -> when (call.method) {
            "groups.state" -> """{"room":{"room_id":"other","name":"Different"}}"""
            "groups.log" -> """{"events":[{"room_id":"other","seq":1,"event_id":"m","kind":"message.user","actor":{"kind":"user","id":"u"}}]}"""
            else -> "{}"
        } }
        assertFailsWith<RpcException> { api.state("one") }
        assertFailsWith<RpcException> { api.log("one", 0, 20) }
    }

    @Test
    fun profileIsPreservedByRoomRepliesControlsAndWritesButNotSubstitutedForAMember() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val connection = gateway.start()
        val route = RoomRoute(FakeGateway.URL, "writer")
        val api = RoomsApi(connection).forRoute(route)
        val controls = RoomControlsApi(connection, route)
        val methods = mutableListOf<String>()
        gateway.answer = { call ->
            if (call.method.startsWith("groups.")) methods.add(call.method)
            when (call.method) {
                "groups.state", "groups.members.update", "groups.create", "groups.rename" ->
                    """{"room":{"room_id":"one","name":"Room"}}"""
                "groups.attachment.download" -> """{"data_base64":"YQ=="}"""
                "groups.send" -> "error:4001:profile_mismatch"
                "groups.disband" -> """{"tombstone":{"room_id":"one","disbanded_at":123}}"""
                "groups.log" -> """{"events":[],"cursor":0}"""
                else -> "{}"
            }
        }
        assertEquals(route, api.state("one").room.route)
        assertEquals(route, api.rename("one", "Room", "r").route)
        assertEquals(route, api.create("one", "Room", emptyList()).route)
        assertEquals(route, controls.updateMembers(RoomControlsApi.MEMBERS_UPDATE, "one", "m", 1, emptyList())?.route)
        api.capabilities()
        api.log("one", 0, 20)
        api.stop("one", "s")
        api.retry("one", "t", "member", 7)
        api.approve("one", "member", "t", 7, "deny", "request")
        controls.continueDiscussion("one", "d")
        controls.setContext("one", "c", "", "", null, null)
        controls.download("one", "e", "a")
        controls.discard("one", RoomPendingAction("retry", "member", "t", 7))
        assertFailsWith<RpcException> { api.send("one", "Body", "main", "event") }
        api.disband("one", "cancel")
        api.memberSession("one", "member")
        assertEquals("member", gateway.sent("session.list").single().param("profile"))
        assertEquals("7", gateway.sent("groups.retry").single().param("execution_generation"))
        assertEquals("member", gateway.sent("groups.retry").single().param("member_id"))
        assertEquals(1, gateway.sent("groups.send").size)
        for (method in methods) assertEquals("writer", gateway.sent(method).single().param("profile"), method)
    }

    @Test
    fun aMismatchedGatewayOrReportedProfileDoesNotOpenOrForward() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val api = RoomsApi(gateway.start())
        val elsewhere = api.forRoute(RoomRoute(GatewayUrl.parse("https://other.example"), "writer"))
        assertFailsWith<RpcException> { elsewhere.state("one") }
        assertFailsWith<RpcException> { elsewhere.send("one", "body", "main", "event") }
        assertEquals(0, gateway.sent("groups.state").size)
        assertEquals(0, gateway.sent("groups.send").size)
        gateway.answer = { """{"room":{"room_id":"one","name":"Room","profile":"different"}}""" }
        assertFailsWith<RpcException> { api.forRoute(RoomRoute(FakeGateway.URL, "writer")).state("one") }
        assertEquals(1, gateway.sent("groups.state").size)
    }

    @Test
    fun fallbackUsesOnlyItsOwnPagesAndRejectsAConflictingOwner() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val api = RoomsApi(gateway.start())
        gateway.answer = { call -> when {
            call.method == "groups.list_all" -> "error:-32601"
            call.param("offset") == "0" -> """{"rooms":[{"room_id":"one","name":"One"}],"next_offset":4}"""
            else -> """{"rooms":[{"room_id":"two","name":"Two"}]}"""
        } }
        val result = api.listAll(null)
        assertEquals(RoomListFallback.Unsupported, result.fallback)
        assertEquals(listOf("one", "two"), result.rooms.map { it.roomId })
        assertEquals(listOf(null, null), result.rooms.map { it.route?.profile })
        assertEquals(listOf("0", "4"), gateway.sent("groups.list").map { it.param("offset") })
        gateway.answer = { if (it.method == "groups.list_all") "error:-32601" else
            """{"rooms":[{"room_id":"one","name":"One","profile":"other"}]}""" }
        assertFailsWith<RpcException> { api.listAll("writer") }
    }

    @Test
    fun deletingDoesNotClaimSuccessForAnotherTombstoneOrAMissingConfirmation() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val api = RoomsApi(gateway.start()).forRoute(RoomRoute(FakeGateway.URL, "writer"))
        for (bad in listOf("{}", """{"tombstone":{"room_id":"other","disbanded_at":1}}""",
            """{"tombstone":{"room_id":"one","disbanded_at":null}}""")) {
            gateway.answer = { bad }
            assertFailsWith<RpcException> { api.disband("one", "cancel") }
        }
        assertEquals(List(3) { "writer" }, gateway.sent("groups.disband").map { it.param("profile") })
    }

    @Test
    fun aNewSocketCannotInheritAListedRoomsWritesEvenAtTheSameAddress() = runTest {
        val gateway = FakeGateway(backgroundScope)
        val api = RoomsApi(gateway.start())
        gateway.answer = { """{"rooms":[{"room_id":"one","name":"Team","profile":"writer"}],"next_offset":null}""" }
        val room = api.listAll(null).rooms.single()
        gateway.connection.stop()
        gateway.start()
        assertFailsWith<RpcException> { api.forRoute(room.route).stop(room.roomId, "cancel") }
        assertEquals(0, gateway.sent("groups.stop").size)
    }
}
