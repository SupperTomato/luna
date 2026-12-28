package dev.hermeskotlin.ui.inbox

import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.cron.CronApi
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.inbox.InboxApi
import dev.hermeskotlin.core.inbox.InboxNotices
import dev.hermeskotlin.core.inbox.InboxStore
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.ui.AppViewModelTest.NoPushKeys
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MobileInbox85Test {
    private val dispatcher = UnconfinedTestDispatcher()
    private val gateway = SavedGateway("https://one.example.ts.net")
    private val store = InboxStore(InMemoryKeyValueStore(), dispatcher)
    private val dismissed = mutableListOf<String>()
    private val socket = FakeTransport()
    private lateinit var connection: GatewayConnection

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    /** Two profiles share job names and delivery times. Only the session in its own profile may change. */
    private class FakeTransport : RpcTransport {
        val changes = mutableListOf<String>()
        private val unread = mutableMapOf<String, Boolean>()
        var rejected: String? = null
        var held: String? = null
        var badAck: String? = null
        private var delayed: String? = null

        suspend fun release() = frames.send(checkNotNull(delayed))

        private val frames = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{"session_authority":true}}}""")
        }
        override val incoming = frames.receiveAsFlow()
        override suspend fun close(code: Short, reason: String) { frames.close() }

        override suspend fun send(text: String) {
            val call = Json.parseToJsonElement(text).jsonObject
            val id = call["id"] ?: return
            val params = call["params"]?.jsonObject
            val profile = params?.get("profile")?.jsonPrimitive?.content
            val result = when (call["method"]?.jsonPrimitive?.content) {
                "profiles.list" -> """{"profiles":[{"name":"work"},{"name":"home"}]}"""
                "inbox.list" -> {
                    val flags = listOf("a", "b", "c").map { job -> unread["$profile-$job"] ?: (job != "c") }
                    """{"items":[
                        {"session_id":"$profile-a","job_id":"a","job_name":"A","delivered_at":300,"preview":"A","unread":${flags[0]},"running":false},
                        {"session_id":"$profile-b","job_id":"b","job_name":"B","delivered_at":200,"preview":"B","unread":${flags[1]},"running":false},
                        {"session_id":"$profile-c","job_id":"c","job_name":"C","delivered_at":100,"preview":"C","unread":${flags[2]},"running":false}
                    ],"unread_count":${flags.count { it }}}"""
                }
                "inbox.read" -> {
                    val session = params!!.getValue("session_id").jsonPrimitive.content
                    val read = params.getValue("read").jsonPrimitive.content == "true"
                    changes += "$profile/$session/$read"
                    if (held == session) {
                        delayed = """{"jsonrpc":"2.0","id":$id,"result":{"session_id":"$session","unread":${!read}}}"""
                        return
                    }
                    if (rejected == session) {
                        frames.send("""{"jsonrpc":"2.0","id":$id,"error":{"code":4003,"message":"refused"}}""")
                        return
                    }
                    if (badAck != session) unread[session] = !read
                    val returned = if (badAck == session) "a-different-run" else session
                    """{"session_id":"$returned","unread":${!read}}"""
                }
                else -> "{}"
            }
            frames.send("""{"jsonrpc":"2.0","id":$id,"result":$result}""".replace("\n", ""))
        }
    }

    private suspend fun TestScope.inbox(): InboxViewModel {
        val config = MockEngineConfig()
        config.dispatcher = dispatcher
        config.addHandler { respond("""{"ticket":"T","ttl_seconds":30}""", headers = headersOf(HttpHeaders.ContentType, "application/json")) }
        val disk = InMemoryKeyValueStore()
        val cookies = PersistentCookiesStorage(disk)
        val client = createHttpClient(MockEngine(config), cookies)
        connection = GatewayConnection(AuthApi(client, cookies), { _, _ -> socket }, backgroundScope)
        connection.start(gateway.gatewayUrl)
        connection.state.first { it is ConnectionState.Connected }
        val settings = SettingsStore(disk, backgroundScope)
        settings.settings.first { it != null }
        val api = PushApi(connection)
        val push = PushSetup(api, NoPushKeys, connection, GatewayRepository(disk), settings, backgroundScope) { "Test" }
        val notices = object : InboxNotices {
            override fun runsRead(gatewayUrl: String, keys: Collection<String>) { dismissed += keys }
        }
        val vm = InboxViewModel(InboxApi(api, NoPushKeys), store, CronApi(client), push, connection, settings, notices)
        vm.bind(gateway)
        runCurrent()
        assertEquals(4, vm.state.value.unread)
        return vm
    }

    private fun unread() = store.state.value.let { state -> state.runs.filter(state::isUnread).map { it.session }.toSet() }

    @Test
    fun markFolderReadInASharedGroupOnlyAffectsTheSelectedBot() = runTest(dispatcher) {
        val vm = inbox()
        vm.addGroup("Morning")
        for (bot in listOf("work", "home")) vm.assignGroup(InboxFilter.Job(bot, "a"), "Morning")
        vm.setBotFilter("work")
        vm.markFolderRead(InboxFilter.Group("Morning"))
        runCurrent()
        assertEquals(setOf("home-a", "work-b", "home-b"), unread())
        assertEquals(listOf("work/work-a/true"), socket.changes)
        assertEquals(listOf(vm.state.value.runs.single { it.session == "work-a" }.key), dismissed)
        vm.markFolderRead(InboxFilter.Group(null))
        runCurrent()
        assertEquals(setOf("home-a", "home-b"), unread())
        assertEquals(listOf("work/work-a/true", "work/work-b/true"), socket.changes)
    }

    @Test
    fun theHeaderActionOnlyMarksTheOpenJobNotTheRestOfTheInbox() = runTest(dispatcher) {
        val vm = inbox()
        vm.setFilter(InboxFilter.Job("home", "a"))
        assertEquals("home-a", vm.state.value.shown.single().session)
        vm.markAllRead()
        runCurrent()
        assertEquals(setOf("work-a", "work-b", "home-b"), unread())
        assertEquals(listOf("home/home-a/true"), socket.changes)
    }

    @Test
    fun allBotsSyncsEveryUnreadSessionOnceEvenOnADoubleTap() = runTest(dispatcher) {
        val vm = inbox()
        vm.markAllRead()
        vm.markAllRead()
        runCurrent()
        assertEquals(listOf("home/home-a/true", "home/home-b/true", "work/work-a/true", "work/work-b/true"), socket.changes.sorted())
        assertTrue(unread().isEmpty())
        vm.refresh()
        runCurrent()
        assertTrue(unread().isEmpty(), "A refresh must not bring back acknowledged unread reports")
        assertNull(vm.state.value.message)
    }

    @Test
    fun knownNativeReportsCanStillBeClearedLocallyWhileOffline() = runTest(dispatcher) {
        val vm = inbox()
        connection.stop()
        runCurrent()
        vm.setBotFilter("home")
        vm.markAllRead()
        runCurrent()
        assertEquals(setOf("work-a", "work-b"), unread())
        assertTrue(socket.changes.isEmpty())
        assertNotNull(vm.state.value.message)
    }

    @Test
    fun aPluginOnlyReportKeepsItsLocalReadToggleWithoutAGatewayWrite() = runTest(dispatcher) {
        val vm = inbox()
        val local = vm.state.value.runs.first().copy(job = "local", session = null, at = 450)
        store.receive(gateway.gatewayUrl.value, local)
        vm.setRead(local, true)
        runCurrent()
        assertTrue(!store.state.value.isUnread(local))
        assertEquals(listOf(local.key), dismissed)
        vm.setRead(local, false)
        runCurrent()
        assertTrue(store.state.value.isUnread(local))
        assertTrue(socket.changes.isEmpty())
        assertNull(vm.state.value.message)
    }

    @Test
    fun aRefusalRestoresJustThatUnreadReportAndExplainsTheFailure() = runTest(dispatcher) {
        val vm = inbox()
        socket.rejected = "work-a"
        vm.setBotFilter("work")
        vm.markAllRead()
        runCurrent()
        assertEquals(setOf("work-a", "home-a", "home-b"), unread())
        assertNotNull(vm.state.value.message)
        assertTrue(vm.state.value.runs.single { it.session == "work-a" }.key !in dismissed)
        socket.rejected = null
        vm.markAllRead()
        runCurrent()
        assertEquals(setOf("home-a", "home-b"), unread())
        assertEquals(1, socket.changes.count { it == "work/work-b/true" })
    }

    @Test
    fun unreadMustBeConfirmedForTheRightSession() = runTest(dispatcher) {
        val vm = inbox()
        val report = vm.state.value.runs.single { it.session == "work-c" }
        socket.badAck = "work-c"
        vm.setRead(report, false)
        runCurrent()
        assertTrue(!vm.state.value.isUnread(report))
        assertNotNull(vm.state.value.message)
        socket.badAck = null
        vm.setRead(report, false)
        runCurrent()
        assertTrue(vm.state.value.isUnread(report))
        assertEquals(listOf("work/work-c/false", "work/work-c/false"), socket.changes)
        assertTrue(dismissed.isEmpty())
    }

    @Test
    fun rebindingDoesNotSendTheRestOfABatchOrReuseAnotherGatewaysSessions() = runTest(dispatcher) {
        val vm = inbox()
        socket.held = "work-a"
        vm.setBotFilter("work")
        vm.markAllRead()
        runCurrent()
        assertEquals(listOf("work/work-a/true"), socket.changes)
        val other = SavedGateway("https://two.example.ts.net")
        val local = vm.state.value.runs.single { it.session == "work-b" }.copy(session = "local", at = 400)
        store.receive(other.gatewayUrl.value, local)
        vm.bind(other)
        runCurrent()
        socket.release()
        runCurrent()
        assertEquals(listOf(local), vm.state.value.runs)
        vm.setRead(local, true)
        runCurrent()
        assertEquals(listOf("work/work-a/true"), socket.changes)
        assertNull(vm.state.value.message)
    }
}
