package dev.hermeskotlin.ui

import android.content.ComponentName
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextRange
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.*
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.cron.CronApi
import dev.hermeskotlin.core.cron.CronBlueprintsApi
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.inbox.InboxStore
import dev.hermeskotlin.core.journey.JourneyApi
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.models.ModelsApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.pet.PetApi
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.projects.ProjectsApi
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.rooms.RoomSeenStore
import dev.hermeskotlin.core.rooms.RoomsApi
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.sessions.ActiveSessions
import dev.hermeskotlin.core.sessions.SeenStore
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.InMemoryBlobFile
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.WallpaperStore
import dev.hermeskotlin.core.slash.SlashApi
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.threads.ThreadsApi
import dev.hermeskotlin.core.threads.ThreadsRepository
import dev.hermeskotlin.core.voice.*
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.AppViewModelTest.NoPushKeys
import dev.hermeskotlin.ui.admin.CronBlueprintsViewModel
import dev.hermeskotlin.ui.bots.BotsViewModel
import dev.hermeskotlin.ui.bots.SideChatsViewModel
import dev.hermeskotlin.ui.chat.ChatScreen
import dev.hermeskotlin.ui.chat.ChatTarget
import dev.hermeskotlin.ui.chat.ChatViewModel
import dev.hermeskotlin.ui.rooms.RoomsViewModel
import dev.hermeskotlin.ui.sessions.ScheduledPage
import dev.hermeskotlin.ui.sessions.ScheduledViewModel
import dev.hermeskotlin.ui.sessions.SessionsSidebar
import dev.hermeskotlin.ui.sessions.SessionsViewModel
import dev.hermeskotlin.ui.shell.LocalLunaListMode
import dev.hermeskotlin.ui.shell.LunaListMode
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Exercise the shared screens with Android Back, touch menus and the phone composer. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneParity85Test {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val app = RuntimeEnvironment.getApplication()
                Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                    ComponentName(app.packageName, ComponentActivity::class.java.name),
                )
                base.evaluate()
            }
        }
    }).around(compose)

    @Test
    fun backProtectsAnEditedJobAndLeavesAnUnchangedOne() {
        compose.setContent {
            HermesTheme(ColorScheme.Light) {
                ScheduledPage(gateway, visible = true, selectedId = null, onBack = {}, onOpenRun = {}, onSessionExpired = {})
            }
        }
        fun newJob() = compose.onAllNodesWithText("New job").onFirst().performClick()
        fun back() = compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }

        newJob()
        compose.onNode(hasSetTextAction() and hasContentDescription("Prompt")).performTextInput("List the changes")
        back()
        compose.onNodeWithText("Discard changes?").assertExists()
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("List the changes").assertExists()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Discard").performClick()
        compose.onNodeWithText("Scheduled").assertExists()
        newJob()
        compose.onNodeWithText("List the changes").assertDoesNotExist()
        back()
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        compose.onNodeWithText("Scheduled").assertExists()
    }

    @Test
    fun listRenameReachesTheOpenChatOnlyAfterGatewayConfirmation() {
        val chat = compose.runOnIdle { host.open(gateway.gatewayUrl, "stored", "Notebook") }
        compose.setContent {
            HermesTheme(ColorScheme.Light) {
                CompositionLocalProvider(LocalLunaListMode provides LunaListMode.Home) {
                    SessionsSidebar(
                        gateway, profile = null, selectedId = "stored", visible = true,
                        onOpenSession = { _, _ -> }, onNewChat = {}, onDeleted = { _, _ -> }, onSessionExpired = {},
                        onSignOut = {}, onOpenGateways = {}, onOpenSettings = {}, onSwitchProfile = {},
                        onOpenBot = { _, _, _ -> }, onOpenBotSession = { _, _, _ -> }, onNewBotChat = {},
                        onEditBot = { _, _ -> }, onBotDeleted = {},
                    )
                }
            }
        }
        // The snapshot and PATCH replies come from another thread onto Robolectric's paused looper.
        fun awaitReply(done: () -> Boolean) = compose.waitUntil(5_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            done()
        }
        fun rename(title: String) {
            val before = patches.size
            compose.waitUntilExactlyOneExists(hasText("Notebook") and hasClickAction(), 5_000)
            compose.onNodeWithText("Notebook").performTouchInput { longClick() }
            compose.onNodeWithText("Rename").performClick()
            compose.onNode(hasSetTextAction() and hasText("Notebook")).performTextReplacement(title)
            compose.onNode(hasSetTextAction() and hasText(title)).assertExists()
            compose.onNodeWithText("Save").performClick()
            compose.onNodeWithText("Rename chat").assertDoesNotExist()
            awaitReply { patches.size > before }
            assertEquals(title.trim(), patches.last())
        }

        rename("Taken")
        compose.waitUntilExactlyOneExists(hasText("Notebook") and hasClickAction(), 5_000)
        assertEquals("Notebook", chat.state.value.title)

        rename("  Plans  ")
        assertEquals("Notebook", chat.state.value.title)
        acceptRename.complete(Unit)
        awaitReply { chat.state.value.title == "Plans" }
        assertEquals(listOf("Taken", "Plans"), patches.toList())
    }

    @Test
    fun filePickReplacesOnlyTheReferenceAtTheCursor() {
        val field = showChat()
        val before = "Read @file:"
        field.performTextInput("$before then summarize")
        field.performTextInputSelection(TextRange(before.length))
        compose.waitUntilExactlyOneExists(hasText("report.txt"), 5_000)
        compose.onNodeWithText("report.txt").performClick()
        field.assertTextEquals("Read @file:report.txt  then summarize")
        assertEquals(listOf(Json.parseToJsonElement("""{"word":"./"}""")), paths.toList())
    }

    @Test
    fun folderPickOffersOnlyFoldersAndKeepsTheNameFilterLocal() {
        val field = showChat()
        field.performTextInput("Compare @folder:docs/re")
        compose.waitUntilExactlyOneExists(hasText("releases"), 5_000)
        compose.onNodeWithText("report.txt").assertDoesNotExist()
        assertEquals(listOf(Json.parseToJsonElement("""{"word":"docs/"}""")), paths.toList())
        compose.onNodeWithText("releases").performClick()
        field.assertTextEquals("Compare @folder:docs/releases/")
    }

    @Test
    fun ordinaryTextAndBotMentionsDoNotStartPathCompletion() {
        val field = showChat()
        val drafts = listOf(
            "@", "@f", "@helper", "mail@file:docs/", "Read @file:notes.md then notes/private/",
            "@folder:\"unfinished/\nother text/\"",
        )
        for (draft in drafts) {
            field.performTextReplacement(draft)
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithText("A file").assertDoesNotExist()
            compose.onNodeWithText("A folder").assertDoesNotExist()
            assertTrue(paths.isEmpty(), "Unexpected path request for $draft: $paths")
        }
    }

    private fun showChat(): SemanticsNodeInteraction {
        compose.runOnIdle { connection.start(gateway.gatewayUrl) }
        compose.setContent {
            HermesTheme(ColorScheme.Light) {
                ChatScreen(ChatTarget(gateway, "stored", "Notebook"), {}, {}, null, { _, _ -> }, {})
            }
        }
        compose.waitUntil(5_000) { host.session.value?.state?.value?.model == "fixture-model" }
        return compose.onNode(hasSetTextAction()).performClick()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gateway = SavedGateway("https://fixture.example")
    private val patches = CopyOnWriteArrayList<String>()
    private val acceptRename = CompletableDeferred<Unit>()
    private val paths = CopyOnWriteArrayList<JsonObject>()
    private lateinit var connection: GatewayConnection
    private lateinit var host: ChatHost

    @Before
    fun services() {
        val store = InMemoryKeyValueStore()
        val cookies = PersistentCookiesStorage(store)
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val client = createHttpClient(MockEngine { request ->
            val body = when (request.url.encodedPath) {
                "/api/cron/jobs" -> "[]"
                "/api/cron/delivery-targets" -> """{"targets":[]}"""
                "/api/auth/ws-ticket" -> """{"ticket":"fixture","ttl_seconds":30}"""
                "/api/sessions" -> """{"sessions":[{"id":"stored","title":"Notebook"}],"total":1}"""
                "/api/sessions/stored/messages" -> """{"session_id":"stored","messages":[]}"""
                "/api/sessions/stored/mutation-snapshot" -> """{"exists":true,"runtime_generation":1,"runtime_revision":2}"""
                "/api/sessions/stored" -> if (request.method == HttpMethod.Patch) {
                    val title = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("title").jsonPrimitive.content
                    patches += title
                    if (title == "Taken") return@MockEngine respond("""{"detail":"Already taken"}""", HttpStatusCode.BadRequest, json)
                    acceptRename.await()
                    "{}"
                } else "{}"
                else -> return@MockEngine respond("{}", HttpStatusCode.NotFound, json)
            }
            respond(body, headers = json)
        }, cookies)
        val auth = AuthApi(client, cookies)
        connection = GatewayConnection(auth, { _, _ -> Socket() }, scope)
        val sessions = SessionsApi(client)
        host = ChatHost(connection, sessions, scope)
        val profiles = ProfilesApi(client)
        val bots = BotsApi(connection)
        val models = ModelsApi(connection)
        val media = MediaApi(client)
        val cron = CronApi(client)
        val seen = SeenStore(store) { 0.0 }
        startKoin {
            modules(module {
                single { SettingsStore(store, scope) }
                single { GatewayRepository(store) }
                single { host }
                single { ProjectsApi(connection, client) }
                single { WallpaperStore(InMemoryBlobFile(), scope) }
                single { InboxStore(store) }
                single { PushSetup(PushApi(connection), NoPushKeys, connection, get(), get(), scope) { "Test" } }
                single { AttentionTracker(connection, host, ActiveSessions(connection, scope), scope) }
                viewModel { ScheduledViewModel(cron, connection, models) }
                viewModel { CronBlueprintsViewModel(CronBlueprintsApi(client), null) }
                viewModel { SideChatsViewModel(sessions, LastChatStore(store)) }
                viewModel { RoomsViewModel(RoomsApi(connection), connection, RoomSeenStore(store), sessions, media) }
                viewModel {
                    SessionsViewModel(
                        sessions, auth, connection, LastChatStore(store), profiles, get(), seen, DraftStore(store), get(),
                        ThreadsRepository(ThreadsApi(connection), sessions, profiles),
                    )
                }
                viewModel {
                    BotsViewModel(
                        bots, BotChats(bots), connection, seen, SidebarModeStore(store), sessions, profiles,
                        BotHealth(connection, host, scope) { RuntimeCheck(ok = true) }, cron, models, host, get(),
                    )
                }
                viewModel {
                    ChatViewModel(
                        connection, host, LastChatStore(store), DraftStore(store), models, media, SlashApi(connection),
                        sessions, profiles, get(), PetApi(connection), JourneyApi(client), AudioApi(client),
                        object : VoiceRecorder {
                            override suspend fun record(activity: VoiceActivity, onLevel: (Float) -> Unit, onSpeech: () -> Unit) =
                                error("No recording in this test")
                            override fun finish() = Unit
                        },
                        object : SpeechPlayer { override suspend fun play(audio: SpokenAudio) = Unit },
                        scope, bots, { null },
                        object : VoiceKeepAlive {
                            override fun hold(onEnd: () -> Unit, onLost: () -> Unit) = false
                            override fun release() = Unit
                        },
                        NoDeviceDictation, { _, _ -> null },
                    )
                }
            })
        }
    }

    @After
    fun stopServices() {
        acceptRename.cancel()
        scope.cancel()
        stopKoin()
    }

    private inner class Socket : RpcTransport {
        private val inbound = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}""")
        }
        override val incoming = inbound.receiveAsFlow()

        override suspend fun send(text: String) {
            val call = Json.parseToJsonElement(text).jsonObject
            val id = call["id"] ?: return
            val result = when (call["method"]?.jsonPrimitive?.content) {
                "session.resume" -> """{"session_id":"runtime","running":false,"info":{"model":"fixture-model"}}"""
                "complete.path" -> {
                    paths += call.getValue("params").jsonObject
                    """{"items":[{"display":"report.txt"},{"display":"releases/","meta":"dir"}]}"""
                }
                else -> "{}"
            }
            inbound.send("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
        }

        override suspend fun close(code: Short, reason: String) { inbound.close() }
    }
}
