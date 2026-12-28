package dev.hermeskotlin.ui.rooms

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.rooms.Room
import dev.hermeskotlin.core.rooms.RoomLine
import dev.hermeskotlin.core.rooms.RoomPendingAction
import dev.hermeskotlin.core.rooms.RoomSeenStore
import dev.hermeskotlin.core.rooms.RoomsApi
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.ui.inbox.mentions
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RoomBrowser85Test {
    private val dispatcher = UnconfinedTestDispatcher()
    private val url = GatewayUrl.parse("https://rooms.example")
    private val seen = RoomSeenStore(InMemoryKeyValueStore())
    private lateinit var socket: FakeTransport
    private lateinit var connection: GatewayConnection

    @BeforeTest fun setup() = Dispatchers.setMain(dispatcher)
    @AfterTest fun teardown() = Dispatchers.resetMain()

    private class FakeTransport(val scope: CoroutineScope, val answer: suspend (String, String?) -> String) : RpcTransport {
        private val input = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{"session_authority":true}}}""")
        }
        override val incoming = input.receiveAsFlow()
        val createIds = mutableListOf<String>()
        val calls = mutableListOf<Pair<String, String?>>()
        fun profiles(method: String) = calls.filter { it.first == method }.map { it.second }
        override suspend fun send(text: String) {
            val call = Json.parseToJsonElement(text).jsonObject
            val id = call["id"] ?: return
            val method = call["method"]?.jsonPrimitive?.content ?: return
            val profile = call["params"]?.jsonObject?.get("profile")?.jsonPrimitive?.content
            if (method == "groups.create") createIds += call["params"]!!.jsonObject["room_id"]!!.jsonPrimitive.content
            if (method.startsWith("groups.")) calls += method to profile
            scope.launch {
                val response = answer(method, profile)
                val result = if (response.startsWith("!")) """"error":{"code":5110,"message":"${response.drop(1)}"}""" else """"result":$response"""
                input.trySend("""{"jsonrpc":"2.0","id":$id,$result}""")
            }
        }
        override suspend fun close(code: Short, reason: String) { input.close() }
    }

    private fun result(method: String, owner: String?) = when (method) {
        "groups.capabilities" -> """{"driver":true,"methods":["groups.list_all","groups.send","groups.attachment.upload","groups.context"]}"""
        "groups.list" -> """{"rooms":[{"room_id":"same","name":"Local","latest_seq":1}]}"""
        "groups.list_all" -> """{"rooms":[{"room_id":"same","name":"Team","profile":"a"},{"room_id":"same","name":"Team","profile":"b"}],"next_offset":null}"""
        "groups.state" -> """{"room":{"room_id":"same","name":"Team","latest_seq":8}}"""
        "groups.log" -> """{"events":[{"room_id":"same","seq":8,"event_id":"e","kind":"message.user","actor":{"kind":"user","id":"u"},"payload":{"text":"$owner"}}],"cursor":8}"""
        "groups.disband" -> """{"tombstone":{"room_id":"same","disbanded_at":123}}"""
        "groups.rename" -> """{"room":{"room_id":"same","name":"Changed"}}"""
        "groups.attachment.upload" -> """{"attachment_id":"file","kind":"file","name":"n","mime":"text/plain","size":1}"""
        "groups.send" -> "!declined"
        else -> "{}"
    }

    private suspend fun TestScope.vm(answer: suspend (String, String?) -> String = { m, p -> result(m, p) }): RoomsViewModel {
        socket = FakeTransport(backgroundScope, answer)
        val cookies = PersistentCookiesStorage(InMemoryKeyValueStore())
        val client = createHttpClient(MockEngine(MockEngineConfig().apply {
            dispatcher = this@RoomBrowser85Test.dispatcher
            addHandler { respond("""{"ticket":"T","ttl_seconds":30}""", headers = headersOf(HttpHeaders.ContentType, "application/json")) }
        }), cookies)
        connection = GatewayConnection(AuthApi(client, cookies), { _, _ -> socket }, backgroundScope)
        connection.start(url)
        connection.state.first { it is ConnectionState.Connected }
        return RoomsViewModel(RoomsApi(connection), connection, seen, SessionsApi(client), MediaApi(client)).apply {
            bind(url, "active")
            setVisible(true)
            state.first { !it.loading }
        }
    }

    private suspend fun RoomsViewModel.browse(): List<Room> {
        browser.show()
        return browser.state.first { it?.loading == false }!!.result!!.rooms
    }

    private suspend fun TestScope.reconnect() {
        connection.stop()
        runCurrent()
        socket = FakeTransport(backgroundScope, socket.answer)
        connection.start(url)
        connection.state.first { it is ConnectionState.Connected }
        runCurrent()
    }

    @Test
    fun onlyAFreshOpeningOfTheSameOwnerRecoversTheInterruptedDraft() = runTest(dispatcher) {
        val vm = vm()
        try {
            val stale = vm.browse().first()
            vm.browser.select(stale, vm::open)
            val first = vm.opened.first { it?.canAct == true }!!
            val oldControls = vm.roomsBots
            vm.composer.setTextAndPlaceCursorAtEnd("  my draft\n")
            vm.addAttachments(listOf(OutgoingAttachment("id", "n", "text/plain", byteArrayOf(1))), first.draftKey)
            reconnect()
            assertFalse(vm.opened.value!!.canAct)
            vm.send(); vm.stop(); vm.renameRoom(first.room, "Stale")
            vm.close()
            vm.open(stale); runCurrent()
            assertNull(vm.opened.value)
            assertTrue(socket.profiles("groups.list_all").isEmpty())
            vm.browser.select(vm.browse().last(), vm::open)
            assertTrue(vm.opened.first { it?.canAct == true }!!.attachments.isEmpty())
            assertEquals("", vm.composer.text.toString())
            vm.browser.select(vm.browse().first(), vm::open)
            val reopened = vm.opened.first { it?.canAct == true }!!
            assertNotEquals(first.draftKey, reopened.draftKey)
            assertEquals("  my draft\n", vm.composer.text.toString())
            assertEquals("id", reopened.attachments.single().id)
            oldControls.saveSettings("old", "", "everyone", null)
            vm.deleteRoom(stale); runCurrent()
            for (m in listOf("groups.send", "groups.attachment.upload", "groups.context", "groups.rename", "groups.stop", "groups.disband")) {
                assertTrue(socket.profiles(m).isEmpty(), m)
            }
            vm.send(); runCurrent()
            assertEquals(listOf("a"), socket.profiles("groups.send"))
        } finally { vm.close(); vm.setVisible(false) }
    }

    @Test
    fun aTextDraftWaitsForTheNewSocketsVerifiedReadWithoutPostingIt() = runTest(dispatcher) {
        val hold = CompletableDeferred<Unit>()
        var reconnecting = false
        val vm = vm { m, p ->
            if (reconnecting && m == "groups.log" && p == "a") hold.await()
            result(m, p)
        }
        try {
            vm.browser.select(vm.browse().first(), vm::open)
            vm.opened.first { it?.canAct == true }
            vm.composer.setTextAndPlaceCursorAtEnd("keep this")
            reconnecting = true
            reconnect()
            vm.browser.select(vm.browse().first(), vm::open)
            runCurrent()
            assertFalse(vm.opened.value!!.canAct)
            assertEquals("", vm.composer.text.toString())
            vm.send()
            hold.complete(Unit); runCurrent()
            assertTrue(vm.opened.value!!.canAct)
            assertEquals("keep this", vm.composer.text.toString())
            assertTrue(socket.profiles("groups.send").isEmpty())
        } finally { hold.complete(Unit); vm.close(); vm.setVisible(false) }
    }

    @Test
    fun anImplicitFallbackMayBeAnotherProfileAfterReconnect() = runTest(dispatcher) {
        val vm = vm { m, p -> if (m == "groups.list_all") "!permission_denied" else result(m, p) }
        try {
            vm.bind(url)
            vm.browser.select(vm.browse().single(), vm::open)
            val first = vm.opened.first { it?.canAct == true }!!
            vm.composer.setTextAndPlaceCursorAtEnd("private")
            vm.addAttachments(listOf(OutgoingAttachment("id", "n", "text/plain", byteArrayOf(1))), first.draftKey)
            vm.send(); runCurrent() // Refused: a retry would normally keep this selection.
            assertEquals(1, socket.profiles("groups.send").size)
            reconnect()
            vm.browser.select(vm.browse().single(), vm::open)
            assertTrue(vm.opened.first { it?.canAct == true }!!.attachments.isEmpty())
            assertEquals("", vm.composer.text.toString())
            assertTrue(socket.profiles("groups.send").isEmpty())
        } finally { vm.close(); vm.setVisible(false) }
    }

    @Test
    fun sameIdAndAuthorityInAnotherStoreCannotClearTheLaunchDotOrEditItsRow() = runTest(dispatcher) {
        val vm = vm { m, p -> when (m) {
            "groups.list" -> """{"rooms":[{"room_id":"same","name":"Team","authority_gateway_id":"install:host","created_at":1,"latest_seq":1}]}"""
            "groups.list_all" -> """{"rooms":[{"room_id":"same","name":"Team","authority_gateway_id":"install:host","created_at":2,"profile":"active"}],"next_offset":null}"""
            "groups.state" -> """{"room":{"room_id":"same","name":"Team","authority_gateway_id":"install:host","created_at":2}}"""
            else -> result(m, p)
        } }
        try {
            vm.browser.select(vm.browse().single(), vm::open)
            val open = vm.opened.first { it?.canAct == true }!!
            assertFalse(open.inSidebar)
            vm.deleteRoom(open.room); runCurrent()
            assertEquals(1, seen.seen(url).first()["same"])
            assertEquals("Team", vm.state.value.rooms.single().name)
        } finally { vm.close(); vm.setVisible(false) }
    }

    @Test
    fun readingAndEditingASharedRoomThroughBrowseUpdatesOnlyItsUnroutedSidebarRow() = runTest(dispatcher) {
        val identity = """"room_id":"same","authority_gateway_id":"install:host","created_at":123.25"""
        seen.markSeen(url, "same", 1)
        val vm = vm { m, p -> when (m) {
            "groups.list" -> """{"rooms":[{$identity,"name":"Team","latest_seq":8}]}"""
            "groups.list_all" -> """{"rooms":[{$identity,"name":"Team","profile":"active","latest_seq":8}],"next_offset":null}"""
            "groups.state" -> """{"room":{$identity,"name":"Team","latest_seq":8}}"""
            "groups.log" -> """{"events":[{"room_id":"same","seq":8,"event_id":"e","kind":"message.member","actor":{"kind":"member","id":"m"},"payload":{"member_id":"m","text":"hello"}}],"cursor":8}"""
            "groups.rename" -> """{"room":{$identity,"name":"Changed","latest_seq":9}}"""
            else -> result(m, p)
        } }
        try {
            runCurrent()
            assertEquals(setOf("same"), vm.state.value.unread)
            vm.setVisible(false)
            vm.browser.select(vm.browse().single(), vm::open)
            val open = vm.opened.first { it?.canAct == true }!!
            runCurrent()
            assertTrue(open.inSidebar)
            assertEquals(8, seen.seen(url).first()["same"])
            assertTrue(vm.state.value.unread.isEmpty())
            vm.renameRoom(open.room, "Changed"); runCurrent()
            assertEquals("Changed", vm.state.value.rooms.single().name)
            assertNull(vm.state.value.rooms.single().route)
            assertEquals("active", vm.opened.value!!.room.route?.profile)
            vm.deleteRoom(vm.opened.value!!.room); runCurrent()
            assertTrue(vm.state.value.rooms.isEmpty())
            assertTrue(vm.state.value.unread.isEmpty())
            for (m in listOf("groups.rename", "groups.disband")) assertEquals(listOf("active"), socket.profiles(m))
        } finally { vm.close(); vm.setVisible(false) }
    }

    @Test
    fun retryingNewOnAFreshSocketReusesTheCreateIdButNeverAnotherOwners() = runTest(dispatcher) {
        val lost = CompletableDeferred<Unit>()
        val vm = vm { m, p -> when (m) {
            "groups.state" -> """{"room":{"room_id":"same","name":"Team","members":[{"profile":"x","handle":"x"},{"profile":"y","handle":"y"}]}}"""
            "groups.create" -> { lost.await(); "!no answer" }
            else -> result(m, p)
        } }
        suspend fun startOver(room: Room) {
            vm.browser.select(room, vm::open)
            vm.opened.first { it?.canAct == true }
            vm.composer.setTextAndPlaceCursorAtEnd("/new")
            vm.send(); runCurrent()
        }
        try {
            startOver(vm.browse().first())
            val asked = socket.createIds.single()
            reconnect()
            lost.complete(Unit); runCurrent()
            assertTrue(socket.createIds.isEmpty())
            startOver(vm.browse().first())
            assertEquals(listOf(asked), socket.createIds)
            startOver(vm.browse().last())
            assertNotEquals(asked, socket.createIds.last())
            assertEquals(listOf("a", "b"), socket.profiles("groups.create"))
        } finally { lost.complete(Unit); vm.close(); vm.setVisible(false) }
    }

    @Test
    fun sidebarDoesNotBrowseAutomaticallyAndStaleResultsCannotReplaceAnotherProfile() = runTest(dispatcher) {
        val hold = CompletableDeferred<Unit>()
        val vm = vm { m, p ->
            if (m == "groups.list_all" && p == "active") hold.await()
            result(m, p)
        }
        try {
            advanceTimeBy(60_001)
            assertTrue(socket.profiles("groups.list_all").isEmpty())
            vm.browser.show(); vm.browser.show(); runCurrent()
            assertEquals(listOf("active"), socket.profiles("groups.list_all"))
            assertTrue(vm.browser.state.value!!.loading)
            vm.bind(url, "other")
            hold.complete(Unit); runCurrent()
            assertNull(vm.browser.state.value)
            assertEquals(2, vm.browse().size)
            advanceTimeBy(60_001)
            assertEquals(listOf("active", "other"), socket.profiles("groups.list_all"))
            vm.bind(GatewayUrl.parse("https://elsewhere.example"), "other")
            assertNull(vm.browser.state.value)
        } finally { vm.close(); vm.setVisible(false); hold.complete(Unit) }
    }

    @Test
    fun selectingTheOwnerScopesLogFilesControlAndRetryWithoutChangingTheLocalList() = runTest(dispatcher) {
        val vm = vm()
        try {
            val (a, b) = vm.browse()
            vm.open(a); vm.opened.first { it?.loading == false }
            assertEquals("a", (vm.opened.value!!.lines.single() as RoomLine.Message).text)
            val key = vm.opened.value!!.draftKey
            vm.roomsBots.setMaxRounds(4)
            vm.addAttachments(listOf(OutgoingAttachment("id", "n", "text/plain", byteArrayOf(1))), key)
            vm.composer.setTextAndPlaceCursorAtEnd("A draft")
            vm.send(); runCurrent()
            vm.open(b); vm.opened.first { it?.loading == false }
            val open = vm.opened.value!!
            assertEquals("b", open.room.route?.profile)
            assertEquals("b", (open.lines.single() as RoomLine.Message).text)
            assertTrue(open.attachments.isEmpty())
            assertEquals("", vm.composer.text.toString())
            assertEquals(1, open.extras.maxRounds)
            vm.composer.setTextAndPlaceCursorAtEnd("B draft")
            vm.send(); vm.stop(); vm.retry(RoomPendingAction("retry", "m", "t", 2))
            vm.roomsBots.saveSettings("Task", "Notes", "everyone", null)
            vm.renameRoom(open.room, "Changed"); runCurrent()
            assertEquals(listOf("a"), socket.profiles("groups.attachment.upload"))
            assertEquals(listOf("a", "b"), socket.profiles("groups.send"))
            for (method in listOf("groups.stop", "groups.retry", "groups.context", "groups.rename")) {
                assertEquals(listOf("b"), socket.profiles(method), method)
            }
            assertEquals("b", vm.opened.value!!.room.route?.profile)
            assertEquals("Local", vm.state.value.rooms.single().name)
            assertEquals(1, seen.seen(url).first()["same"])
            vm.deleteRoom(vm.opened.value!!.room); runCurrent()
            assertEquals(listOf("b"), socket.profiles("groups.disband"))
            assertNull(vm.opened.value)
            assertEquals("Local", vm.state.value.rooms.single().name)
            vm.openById("same", "Local"); vm.opened.first { it?.loading == false }
            assertNull(vm.opened.value!!.room.route)
            assertNull(socket.profiles("groups.log").last())
            assertTrue(vm.opened.value!!.attachments.isEmpty())
        } finally { vm.close(); vm.setVisible(false) }
    }

    @Test
    fun aReadFailureIsVisibleAndDoesNotReopenOrWriteOnTheLaunchProfile() = runTest(dispatcher) {
        var failed = true
        val vm = vm { m, p -> when {
            m == "groups.list_all" && failed -> "!inventory offline"
            m == "groups.state" && p == "b" -> "!profile_mismatch"
            else -> result(m, p)
        } }
        try {
            vm.browser.show(); runCurrent()
            assertTrue(vm.browser.state.value?.error?.mentions("inventory offline") == true)
            assertFalse(vm.browser.state.value!!.loading)
            failed = false
            val b = vm.browse().last()
            vm.open(b); runCurrent()
            assertNotNull(vm.opened.value!!.error)
            vm.composer.setTextAndPlaceCursorAtEnd("No redirect")
            vm.send(); runCurrent()
            assertEquals(listOf("b"), socket.profiles("groups.state"))
            assertTrue(socket.profiles("groups.log").isEmpty())
            assertTrue(socket.profiles("groups.send").isEmpty())
        } finally { vm.close(); vm.setVisible(false) }
    }

    @Test
    fun readOnlyOwnerStaysReadOnlyWhenTheLaunchProfilePollsAndOldRowsCannotReopen() = runTest(dispatcher) {
        val vm = vm { m, p -> if (m == "groups.capabilities" && p == "b")
            """{"driver":false,"methods":["groups.list_all"]}""" else result(m, p) }
        try {
            val stale = vm.browse().last()
            val fresh = vm.browse().last()
            var opens = 0
            fun select(room: Room) = vm.browser.select(room) { opens++; vm.open(it) }
            select(stale)
            assertNull(vm.opened.value)
            select(fresh); select(fresh)
            assertEquals(1, opens)
            assertNull(vm.browser.state.value)
            vm.opened.first { it?.loading == false }
            advanceTimeBy(60_001)
            val open = vm.opened.value!!
            assertFalse(open.canAct)
            assertFalse(open.attachmentsSupported)
            assertEquals("b", (open.lines.single() as RoomLine.Message).text)
            vm.composer.setTextAndPlaceCursorAtEnd("Not sent")
            vm.send(); vm.deleteRoom(open.room); vm.stop(); runCurrent()
            for (method in listOf("groups.send", "groups.disband", "groups.stop")) assertTrue(socket.profiles(method).isEmpty())
        } finally { vm.close(); vm.setVisible(false) }
    }

    @Test
    fun losingTheConnectionInvalidatesAnOpenBrowserWithoutRequestingAnotherList() = runTest(dispatcher) {
        val vm = vm()
        try {
            val stale = vm.browse().first()
            connection.stop(); runCurrent()
            assertNotNull(vm.browser.state.value?.error)
            assertNull(vm.browser.state.value?.result)
            vm.browser.select(stale, vm::open)
            assertNull(vm.opened.value)
            assertEquals(listOf("active"), socket.profiles("groups.list_all"))
        } finally { vm.close(); vm.setVisible(false) }
    }

    @Test
    fun aLateSendCannotReplaceAnotherOwnersDraftOrAppendToItsLog() = runTest(dispatcher) {
        val release = CompletableDeferred<Unit>()
        val vm = vm { m, p ->
            if (m != "groups.send") result(m, p) else {
                if (p == "a") release.await()
                """{"event":{"room_id":"same","seq":9,"event_id":"new","kind":"message.user","actor":{"kind":"user","id":"u"},"payload":{"text":"for $p"}}}"""
            }
        }
        try {
            val (a, b) = vm.browse()
            vm.browser.select(a, vm::open)
            vm.opened.first { it?.canAct == true }
            vm.composer.setTextAndPlaceCursorAtEnd("for a")
            vm.send(); vm.send(); runCurrent()
            vm.open(b); vm.opened.first { it?.canAct == true }
            vm.composer.setTextAndPlaceCursorAtEnd("for b")
            release.complete(Unit); runCurrent()
            assertEquals("for b", vm.composer.text.toString())
            assertEquals("b", (vm.opened.value!!.lines.single() as RoomLine.Message).text)
            vm.send(); runCurrent()
            assertEquals(listOf("a", "b"), socket.profiles("groups.send"))
            assertEquals(listOf("b", "for b"), vm.opened.value!!.lines.filterIsInstance<RoomLine.Message>().map { it.text })
            assertEquals("", vm.composer.text.toString())
        } finally { release.complete(Unit); vm.close(); vm.setVisible(false) }
    }

    @Test
    fun aStoppedLaunchDriverCanStillOfferTheInventoryAndAnotherProfilesControls() = runTest(dispatcher) {
        val vm = vm { m, p -> if (m == "groups.capabilities" && p == null)
            """{"driver":false,"methods":["groups.list_all"]}""" else result(m, p) }
        try {
            assertTrue(vm.state.value.canBrowse)
            assertFalse(vm.state.value.available)
            assertTrue(socket.profiles("groups.list_all").isEmpty())
            val room = vm.browse().first()
            vm.browser.select(room, vm::open)
            vm.opened.first { it?.loading == false }
            assertTrue(vm.opened.value!!.canAct)
            assertEquals(listOf("a"), socket.profiles("groups.state"))
            assertTrue(socket.profiles("groups.list").isEmpty())
            connection.stop(); runCurrent()
            assertNotNull(vm.opened.value!!.error)
            assertFalse(vm.opened.value!!.canAct)
        } finally { vm.close(); vm.setVisible(false) }
    }
}
