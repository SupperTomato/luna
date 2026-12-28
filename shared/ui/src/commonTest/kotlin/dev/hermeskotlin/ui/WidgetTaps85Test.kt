package dev.hermeskotlin.ui

import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.BotChats
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.chat.AppLink
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.AccessTokens
import dev.hermeskotlin.core.gateway.ClientCertAliases
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.profiles.ProfileStore
import dev.hermeskotlin.core.push.PushApi
import dev.hermeskotlin.core.push.PushSetup
import dev.hermeskotlin.core.sessions.SessionSummary
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.widgets4.widgets4Chats
import dev.hermeskotlin.core.widgets4.widgets4Now
import io.ktor.client.engine.mock.MockEngine
import io.ktor.http.Cookie
import io.ktor.http.Url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetTaps85Test : ResourceTest() {
    @Test
    fun chatsAndNowRowsOpenTheLaunchProfileWithoutChangingTheSelectedList() = runTest {
        val home = SavedGateway("https://gateway.test")
        val store = InMemoryKeyValueStore()
        val gateways = GatewayRepository(store)
        gateways.save(home)
        val profiles = ProfileStore(store)
        profiles.set(home.gatewayUrl, "work")
        val cookies = PersistentCookiesStorage(store)
        cookies.addCookie(Url(home.url + "/"), Cookie("hermes_session_at", "token", path = "/"))
        val client = createHttpClient(MockEngine { awaitCancellation() }, cookies)
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val auth = AuthApi(client, cookies)
            val connection = GatewayConnection(auth, { _, _ -> error("No socket expected") }, backgroundScope)
            val sessions = SessionsApi(client)
            val settings = SettingsStore(store, backgroundScope)
            val push = PushSetup(PushApi(connection), AppViewModelTest.NoPushKeys, connection, gateways, settings, backgroundScope) { "Test" }
            val links = ChatLinks()
            val chats = widgets4Chats(listOf(SessionSummary("same")), setOf("same"), 1.0, 1)
            val now = widgets4Now(chats, null, null, 1)
            fun follow(uri: String?) = links.follow(assertNotNull(AppLink.parse(assertNotNull(uri))))
            follow(chats.rows.single().link) // Cold start: the tap waits for sign-in.
            val app = AppViewModel(
                gateways, auth, connection, LastChatStore(store), ChatHost(connection, sessions, backgroundScope), profiles,
                links, BotChats(BotsApi(connection)), push, AccessTokens(store), settings, sessions, BotsApi(connection), certs = ClientCertAliases(),
            )
            fun checkTarget(profile: String?) {
                runCurrent()
                val target = assertIs<Route.Chat>(app.route.value).target
                assertEquals("same", target.storedSessionId)
                assertEquals(profile, target.profile)
                assertEquals("work", app.chatsProfile.value)
            }
            checkTarget(null)
            follow("hermes://session/same") // No profile specified: still the selected list.
            checkTarget("work")
            follow(now.rows.single().link)
            checkTarget(null)
        } finally {
            Dispatchers.resetMain()
            client.close()
        }
    }
}
