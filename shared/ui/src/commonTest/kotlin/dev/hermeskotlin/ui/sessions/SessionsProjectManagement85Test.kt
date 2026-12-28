package dev.hermeskotlin.ui.sessions

import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.projects.ProjectsApi
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.sessions.ActiveSessions
import dev.hermeskotlin.core.sessions.SeenStore
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.startProject
import dev.hermeskotlin.core.settings.withLastProject
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.threads.ThreadsApi
import dev.hermeskotlin.core.threads.ThreadsRepository
import dev.hermeskotlin.ui.resources.*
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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SessionsProjectManagement85Test {
    private val dispatcher = UnconfinedTestDispatcher()
    private val gateway = SavedGateway("https://hermes.example.ts.net")
    private val socket = FakeTransport()
    private lateinit var settings: SettingsStore
    private val remembered get() = settings.settings.value!!.startProject(gateway.gatewayUrl, "work")

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private suspend fun TestScope.sessions(): SessionsViewModel {
        val cookies = PersistentCookiesStorage(InMemoryKeyValueStore())
        val config = MockEngineConfig()
        config.dispatcher = dispatcher
        config.addHandler {
            val body = when (it.url.encodedPath) {
                "/api/auth/ws-ticket" -> """{"ticket":"T","ttl_seconds":30}"""
                "/api/sessions" -> """{"sessions":[{"id":"a","title":"First"}],"total":1}"""
                "/api/profiles" -> """{"profiles":[],"current":"default"}"""
                else -> "{}"
            }
            respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = createHttpClient(MockEngine(config), cookies)
        val auth = AuthApi(client, cookies)
        val connection = GatewayConnection(auth, { _, _ -> socket }, backgroundScope)
        connection.start(gateway.gatewayUrl)
        val sessions = SessionsApi(client)
        val profiles = ProfilesApi(client)
        val attention = AttentionTracker(connection, ChatHost(connection, sessions, backgroundScope), ActiveSessions(connection, backgroundScope), backgroundScope)
        settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
        settings.settings.first { it != null }
        settings.update { it.withLastProject(gateway.gatewayUrl, "work", "/one") }
        val vm = SessionsViewModel(
            sessions, auth, connection, LastChatStore(InMemoryKeyValueStore()), profiles, attention,
            SeenStore(InMemoryKeyValueStore()) { 0.0 }, DraftStore(InMemoryKeyValueStore()), ProjectsApi(connection, client),
            ThreadsRepository(ThreadsApi(connection), sessions, profiles), settings = settings,
        )
        vm.bind(gateway, "work")
        val site = vm.state.first { it.projects.isNotEmpty() }.projects.single()
        vm.selectProject(site)
        vm.state.first { it.projectSessions != null }
        assertFalse("projects.list" in socket.calls)
        vm.projectEditor.open(gateway.gatewayUrl, "work", site)
        vm.projectEditor.state.first { it != null && !it.busy }
        return vm
    }

    @Test
    fun confirmOnlyOnceAndReplaceAPreEditTreeAndItsSelectedChats() = runTest(dispatcher) {
        val vm = sessions()
        val editor = vm.projectEditor
        val remove = ProjectEdit(ProjectAction.Remove, "p_site", "/one")
        editor.ask(remove)
        editor.cancel()
        editor.confirm()
        assertFalse("projects.remove_folder" in socket.calls)
        // A tree requested before the write should never overwrite the new primary or membership.
        socket.hold = "projects.tree"
        vm.refresh()
        val old = socket.held.getValue("projects.tree")
        val reads = socket.calls.count { it == "projects.tree" }
        socket.hold = "projects.remove_folder"
        editor.ask(remove)
        editor.confirm()
        editor.confirm()
        assertTrue(editor.state.value!!.busy)
        assertEquals("/one", remembered)
        assertEquals(1, socket.calls.count { it == "projects.remove_folder" })
        socket.removed = true
        socket.reply(socket.held.getValue("projects.remove_folder"), """{"project":${socket.record}}""")
        editor.state.first { it?.current?.primary == "/two" && !it.busy }
        vm.state.first { it.project?.path == "/two" && it.listed.singleOrNull()?.id == "b" }
        socket.reply(old, socket.tree)
        runCurrent()
        assertEquals(reads + 1, socket.calls.count { it == "projects.tree" })
        assertEquals("/two", remembered)
        assertEquals(listOf("/two"), vm.state.value.project?.folders)
        assertEquals(listOf("b"), vm.state.value.listed.map { it.id })
    }

    @Test
    fun theRememberedFolderFollowsSuccessivePrimariesOnlyInTheEditedScope() = runTest(dispatcher) {
        val vm = sessions()
        val other = SavedGateway("https://away.example.org").gatewayUrl
        settings.update { it.withLastProject(gateway.gatewayUrl, null, "/one").withLastProject(other, "work", "/one") }
        val editor = vm.projectEditor
        for (path in listOf("/two", "/one")) {
            editor.ask(ProjectEdit(ProjectAction.Primary, "p_site", path))
            editor.confirm()
            vm.state.first { it.project?.path == path }
            assertEquals(path, remembered)
            assertEquals("/one", settings.settings.value!!.startProject(gateway.gatewayUrl, null))
            assertEquals("/one", settings.settings.value!!.startProject(other, "work"))
        }
    }

    @Test
    fun losingTheLastFolderClearsTheSavedPathWithoutEnablingThePreferenceOrPickingTheNextFolder() = runTest(dispatcher) {
        val site = sessions().projectEditor.state.value!!.current!!
        val owner = gateway.gatewayUrl to "work"
        val empty = site.copy(primaryPath = null, folders = emptyList())
        settings.update { it.copy(useLastProject = false) }
        settings.followProjectEdit(owner, site, empty)
        assertTrue(settings.settings.value!!.lastProjects.isEmpty())
        settings.followProjectEdit(owner, empty, site)
        assertTrue(settings.settings.value!!.lastProjects.isEmpty())
        assertFalse(settings.settings.value!!.useLastProject)
    }

    @Test
    fun anInFlightEditCannotOverrideANewerNewChatChoiceOrReselectTheChip() = runTest(dispatcher) {
        val vm = sessions()
        socket.hold = "projects.remove_folder"
        vm.projectEditor.ask(ProjectEdit(ProjectAction.Remove, "p_site", "/one"))
        vm.projectEditor.confirm()
        vm.selectProject(null)
        settings.update { it.withLastProject(gateway.gatewayUrl, "work", "/elsewhere") }
        socket.removed = true
        socket.reply(socket.held.getValue("projects.remove_folder"), """{"project":${socket.record}}""")
        vm.state.first { it.projects.singleOrNull()?.path == "/two" }
        assertEquals("/elsewhere", remembered)
        assertNull(vm.state.value.project)
    }

    @Test
    fun theLastProjectCanBeRestoredWithoutASelectedProjectOrAnyActiveChips() = runTest(dispatcher) {
        val vm = sessions()
        val editor = vm.projectEditor
        editor.ask(ProjectEdit(ProjectAction.Archive, "p_site"))
        assertFalse("projects.archive" in socket.calls)
        socket.archived = true
        editor.confirm()
        val after = vm.state.first { it.projects.isEmpty() }
        assertNull(remembered)
        assertNull(after.project)
        assertNull(after.projectSessions)
        assertTrue(after.canMakeProjects)
        assertEquals("p_site", editor.state.value!!.records!!.projects.single { it.archived }.id)
        editor.close()
        editor.open(gateway.gatewayUrl, "work", null)
        editor.state.first { it?.records != null }
        editor.ask(ProjectEdit(ProjectAction.Restore, "p_site"))
        socket.archived = false
        editor.confirm()
        assertEquals("/one", vm.state.first { it.projects.isNotEmpty() }.projects.single().path)
        assertNull(vm.state.value.project)
        assertNull(remembered)
        assertTrue(editor.state.value!!.records!!.projects.none { it.archived })
        assertEquals(2, socket.calls.count { it == "projects.archive" })
        assertEquals(2, socket.calls.count { it == "projects.list" })
        assertFalse("projects.delete" in socket.calls)
    }

    @Test
    fun aLateWriteCannotChangeAnotherProfileAndAnUnconnectedGatewayCannotUseTheOldSocket() = runTest(dispatcher) {
        val vm = sessions()
        val editor = vm.projectEditor
        val project = vm.state.value.project!!
        socket.hold = "projects.archive"
        editor.ask(ProjectEdit(ProjectAction.Archive, "p_site"))
        editor.confirm()
        vm.bind(gateway, "other")
        vm.state.first { it.projects.isNotEmpty() }
        val reads = socket.calls.count { it == "projects.tree" }
        socket.archived = true
        socket.reply(socket.held.getValue("projects.archive"), socket.records)
        runCurrent()
        assertNull(editor.state.value)
        assertEquals("/one", remembered)
        assertEquals(reads, socket.calls.count { it == "projects.tree" })
        assertEquals("p_site", vm.state.value.projects.single().id)
        val away = SavedGateway("https://away.example.org")
        vm.bind(away, "other")
        editor.open(away.gatewayUrl, "other", project)
        runCurrent()
        assertEquals(1, socket.calls.count { it == "projects.list" })
        assertEquals(said(Res.string.sessions_not_connected), editor.state.value?.error)
        assertTrue(vm.state.value.projects.isEmpty())
    }

    @Test
    fun missingMethodsLeaveOtherActionsIntactAndRefusalsKeepTheGatewayReason() = runTest(dispatcher) {
        val vm = sessions()
        val editor = vm.projectEditor
        socket.errors["projects.archive"] = -32601
        editor.ask(ProjectEdit(ProjectAction.Archive, "p_site"))
        editor.confirm()
        val rejected = editor.state.first { it?.error != null }!!
        assertEquals(said(Res.string.projects85_unsupported), rejected.error)
        assertFalse(rejected.busy)
        assertTrue(ProjectAction.Archive in rejected.unsupported)
        assertNull(rejected.pending)
        socket.errors["projects.set_primary"] = 5063
        editor.ask(ProjectEdit(ProjectAction.Primary, "p_site", "/two"))
        editor.confirm()
        assertEquals(Said.Verbatim("bad path"), editor.state.first { it?.error is Said.Verbatim }?.error)
        assertEquals("/one", remembered)
        assertEquals("/one", vm.state.value.project?.path)
        assertFalse("projects.delete" in socket.calls)
        assertEquals(1, socket.calls.count { it == "projects.archive" })
    }

    @Test
    fun addingValidatesTheGatewayPathAndKeepsTheConfirmedPrimaryIfRefreshFails() = runTest(dispatcher) {
        val vm = sessions()
        val editor = vm.projectEditor
        for (invalid in listOf("", "relative", "https://example.org/", "/two/")) {
            editor.ask(ProjectEdit(ProjectAction.Add, "p_site", invalid))
            assertNull(editor.state.value?.pending)
        }
        socket.errors["projects.tree"] = 5061
        editor.ask(ProjectEdit(ProjectAction.Add, "p_site", "~/new", primary = true))
        assertFalse("projects.add_folder" in socket.calls)
        editor.confirm()
        val after = vm.state.first { it.message != null }
        assertEquals(said(Res.string.projects85_refresh_failed, detail = "bad path"), after.message)
        assertEquals("/home/test/new", remembered)
        assertEquals("/home/test/new", after.project?.path)
        assertEquals("/home/test/new", editor.state.value?.current?.primary)
        assertEquals(1, socket.calls.count { it == "projects.add_folder" })
    }

    @Test
    fun noListOrGetLeavesTreeAndExistingActionsAlone() = runTest(dispatcher) {
        socket.errors["projects.list"] = -32601
        socket.errors["projects.get"] = -32601
        val vm = sessions()
        val editor = vm.projectEditor
        assertEquals(said(Res.string.projects85_unsupported), editor.state.value?.error)
        editor.ask(ProjectEdit(ProjectAction.Remove, "p_site", "/one"))
        editor.confirm()
        assertFalse("projects.remove_folder" in socket.calls)
        assertTrue(vm.state.value.canMakeProjects)
        assertEquals("p_site", vm.state.value.project?.id)
        assertEquals("/one", editor.state.value?.target?.path)
        editor.close()
        assertNull(editor.state.value)
    }

    private class FakeTransport : RpcTransport {
        var primary = "/one"
        val tree get() = """{"projects":[{"id":"p_site","label":"Site","path":"$primary","folders":["/one","/two"],"isAuto":false,"sessionIds":["a"]}]}"""
        var archived = false
        var removed = false
        val record: String get() = if (removed) {
            """{"id":"p_site","name":"Site","primary_path":"/two","folders":[{"path":"/two","is_primary":true}]}"""
        } else {
            """{"id":"p_site","name":"Site","primary_path":"$primary","folders":[{"path":"/one"},{"path":"/two"}],"archived":$archived}"""
        }
        val records get() = """{"projects":[$record],"active_id":null}"""
        val calls = mutableListOf<String>()
        val held = mutableMapOf<String, JsonElement>()
        val errors = mutableMapOf<String, Int>()
        var hold: String? = null
        private val inbound = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}""")
        }
        override val incoming = inbound.receiveAsFlow()
        fun reply(id: JsonElement, result: String) {
            inbound.trySend("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
        }
        override suspend fun send(text: String) {
            val msg = HermesJson.parseToJsonElement(text).jsonObject
            val id = msg["id"] ?: return
            val method = msg["method"]?.jsonPrimitive?.content ?: return
            calls += method
            if (method == hold) {
                held[method] = id
                return
            }
            errors[method]?.let {
                inbound.send("""{"jsonrpc":"2.0","id":$id,"error":{"code":$it,"message":"bad path"}}""")
                return
            }
            val chat = if (removed) "b" else "a"
            val result = when (method) {
                "projects.tree" -> when {
                    archived -> """{"projects":[]}"""
                    removed -> """{"projects":[{"id":"p_site","label":"Site","path":"/two","folders":["/two"],"isAuto":false,"sessionIds":["b"]}]}"""
                    else -> tree
                }
                "projects.list", "projects.archive" -> records
                "projects.set_primary" -> {
                    primary = msg.getValue("params").jsonObject.getValue("path").jsonPrimitive.content
                    """{"project":$record}"""
                }
                "projects.add_folder" -> """{"project":{"id":"p_site","name":"Site","primary_path":"/home/test/new","folders":[{"path":"/home/test/new","is_primary":true},{"path":"/one"},{"path":"/two"}]}}"""
                "projects.project_sessions" -> """{"project":{"id":"p_site","repos":[{"groups":[{"sessions":[{"id":"$chat","title":"Chat"}]}]}]}}"""
                else -> "{}"
            }
            reply(id, result)
        }
        override suspend fun close(code: Short, reason: String) { inbound.close() }
    }
}
