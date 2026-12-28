package dev.hermeskotlin.ui.sessions

import android.content.ComponentName
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.composeunstyled.theme.ColorScheme
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.BotChats
import dev.hermeskotlin.core.bots.BotHealth
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.bots.RuntimeCheck
import dev.hermeskotlin.core.bots.SidebarModeStore
import dev.hermeskotlin.core.chat.AttentionTracker
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.cron.CronApi
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.inbox.InboxStore
import dev.hermeskotlin.core.media.MediaApi
import dev.hermeskotlin.core.models.ModelsApi
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.projects.ProjectsApi
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.rooms.RoomSeenStore
import dev.hermeskotlin.core.rooms.RoomsApi
import dev.hermeskotlin.core.sessions.ActiveSessions
import dev.hermeskotlin.core.sessions.SeenStore
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.threads.ThreadsApi
import dev.hermeskotlin.core.threads.ThreadsRepository
import dev.hermeskotlin.designsystem.HermesTheme
import dev.hermeskotlin.ui.AppViewModelTest.NoPushKeys
import dev.hermeskotlin.ui.bots.BotsViewModel
import dev.hermeskotlin.ui.bots.SideChatsViewModel
import dev.hermeskotlin.ui.rooms.RoomsViewModel
import dev.hermeskotlin.ui.shell.LocalLunaListMode
import dev.hermeskotlin.ui.shell.LunaListMode
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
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

/**
 * The Unread and Pinned chips narrow the chat list, so Select all under one of them picks the chats it shows and no
 * other: the bulk actions (pin, archive, delete, move) take every chat the header counts.
 */
@RunWith(RobolectricTestRunner::class)
// Tall enough that all four chats show at once, under the docked sidebar's pages.
@Config(sdk = [35], qualifiers = "w360dp-h1280dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SelectAllUnderHomeChipsTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()

    // The library has no manifest declaring the activity that hosts the sidebar.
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
    }).around(composeRule)

    private val services = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @After
    fun stopServices() {
        stopKoin()
        services.cancel()
    }

    /** The chats on screen, by the menu that holding one opens. */
    private val rows = SemanticsMatcher("holds for \"Session actions\"") { it.config.getOrNull(SemanticsActions.OnLongClick)?.label == "Session actions" }

    /** Narrows the list to what [filter] keeps, in the sheet behind the list's key. */
    private fun narrowTo(filter: String) {
        composeRule.onNodeWithContentDescription("Sort and filter").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText(filter) and isSelectable()).performClick()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()
    }

    /** Starts a selection with this chat, from its menu. */
    private fun SemanticsNodeInteraction.select() {
        performSemanticsAction(SemanticsActions.OnLongClick) { assertTrue(it()) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Select").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun selectAllUnderUnreadOrPinnedPicksOnlyTheChatsShown() {
        showSidebar()
        composeRule.onAllNodes(rows).assertCountEquals(4)

        val picked = listOf("Unread", "Pinned").associateWith { filter ->
            narrowTo(filter)
            // The filter leaves two of the four chats on screen: one is picked from its menu, the rest by Select all.
            composeRule.onAllNodes(rows).assertCountEquals(2).onFirst().select()
            composeRule.onNodeWithText("Select all").performClick()
            composeRule.waitForIdle()
            val header = composeRule.onNode(hasText(" selected", substring = true)).fetchSemanticsNode()
                .config[SemanticsProperties.Text].joinToString("") { it.text }
            composeRule.onNodeWithContentDescription("Cancel selection").performClick()
            composeRule.waitForIdle()
            header
        }

        assertEquals(mapOf("Unread" to "2 selected", "Pinned" to "2 selected"), picked)
    }

    @Test
    fun aChatsMenuStartsASelectionWithIt() {
        showSidebar()
        val row = composeRule.onNodeWithText("Alpha")
        assertEquals("Session actions", row.fetchSemanticsNode().config[SemanticsActions.OnLongClick].label)
        row.select()
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
    }

    @Test
    fun anotherGatewaysChatOnlyOffersToOpenOnItsOwnGateway() {
        var opened: ChatAway? = null
        val other = SavedGateway("https://other.example", name = "Other")
        showSidebar(other) { opened = it }
        val row = composeRule.onNodeWithText("Away chat").assertIsDisplayed()
        row.performSemanticsAction(SemanticsActions.OnClick) { assertTrue(it()) }
        assertEquals(other, opened?.gateway)
        assertEquals("a", (opened as ChatAway.Chat).session.id)
        row.assert(hasContentDescription("On Other"))
        row.assert(!hasAnyDescendant(hasClickAction()))
        row.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
    }

    /** The real sidebar, docked as on a wide screen, over gateways that answer for their chat lists and nothing else. */
    private fun showSidebar(other: SavedGateway? = null, onOpenAway: (ChatAway) -> Unit = {}) {
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val engine = MockEngine { request ->
            when {
                request.url.encodedPath != "/api/sessions" -> respond("{}", HttpStatusCode.NotFound, json)
                request.url.host == "other.example" -> respond(OTHER_CHATS, HttpStatusCode.OK, json)
                else -> respond(CHATS, HttpStatusCode.OK, json)
            }
        }
        val cookies = PersistentCookiesStorage(InMemoryKeyValueStore())
        val client = createHttpClient(engine, cookies)
        val auth = AuthApi(client, cookies)
        val connection = GatewayConnection(auth, { _, _ -> error("Unexpected socket") }, services)
        val sessions = SessionsApi(client)
        val profiles = ProfilesApi(client)
        val media = MediaApi(client)
        val host = ChatHost(connection, sessions, services)
        val attention = AttentionTracker(connection, host, ActiveSessions(connection, services), services)
        val seen = SeenStore(InMemoryKeyValueStore()) { 0.0 }
        val gateway = SavedGateway("https://gateway.example")
        val gateways = GatewayRepository(InMemoryKeyValueStore())
        if (other != null) runBlocking {
            gateways.save(other)
            gateways.save(gateway)
            cookies.addCookie(Url(other.url + "/api"), Cookie("hermes_session_at", "x", domain = "other.example", path = "/"))
        }
        val settings = SettingsStore(InMemoryKeyValueStore(), services)
        startKoin {
            modules(module {
                single { settings }
                single { gateways }
                single { host }
                single { InboxStore(InMemoryKeyValueStore()) }
                single { PushSetup(PushApi(connection), NoPushKeys, connection, gateways, settings, services) { "Test" } }
                viewModel { SideChatsViewModel(sessions, LastChatStore(InMemoryKeyValueStore())) }
            })
        }
        val list = SessionsViewModel(
            sessions, auth, connection, LastChatStore(InMemoryKeyValueStore()), profiles, attention, seen,
            DraftStore(InMemoryKeyValueStore()), ProjectsApi(connection, client),
            ThreadsRepository(ThreadsApi(connection), sessions, profiles), gateways = gateways,
        )
        val botsApi = BotsApi(connection)
        val bots = BotsViewModel(
            api = botsApi, chats = BotChats(botsApi), connection = connection, seenStore = seen,
            modes = SidebarModeStore(InMemoryKeyValueStore()), sessions = sessions, profiles = profiles,
            health = BotHealth(connection, host, services) { RuntimeCheck(ok = true) },
            cron = CronApi(client), models = ModelsApi(connection), host = host, attention = attention,
        )
        val rooms = RoomsViewModel(RoomsApi(connection), connection, RoomSeenStore(InMemoryKeyValueStore()), sessions, media)
        composeRule.setContent {
            HermesTheme(ColorScheme.Dark) {
                CompositionLocalProvider(LocalLunaListMode provides LunaListMode.Nav) {
                    SessionsSidebar(
                        gateway = gateway, profile = null, selectedId = null, visible = true, onOpenAway = onOpenAway,
                        onOpenSession = { _, _ -> }, onNewChat = {}, onDeleted = { _, _ -> }, onSessionExpired = {},
                        onSignOut = {}, onOpenGateways = {}, onOpenSettings = {}, onSwitchProfile = {},
                        onOpenBot = { _, _, _ -> }, onOpenBotSession = { _, _, _ -> }, onNewBotChat = {},
                        onEditBot = { _, _ -> }, onBotDeleted = {},
                        viewModel = list, bots = bots, rooms = rooms,
                    )
                }
            }
        }
        // The gateway answers on another thread; Robolectric's paused main looper has to run to take the answer in.
        composeRule.waitUntil(30_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            list.statuses.value.count { it.value.newReply } == 2 &&
                (other == null || list.otherGateways.value.any { it.sessions.isNotEmpty() })
        }
        composeRule.waitForIdle()
    }

    private companion object {
        // Deliberately the same id as Alpha on this gateway.
        const val OTHER_CHATS = """{"sessions":[{"id":"a","title":"Away chat"}],"total":1}"""

        /** Unread leaves Beta and Gamma, Pinned leaves Alpha and Beta; Delta is hidden under both. */
        const val CHATS = """{"sessions":[
            {"id":"a","title":"Alpha","pinned":true},
            {"id":"b","title":"Beta","pinned":true,"unread":true},
            {"id":"c","title":"Gamma","unread":true},
            {"id":"d","title":"Delta"}],"total":4}"""
    }
}
