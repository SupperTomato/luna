package dev.hermeskotlin.android.notify

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import dev.hermeskotlin.android.HermesApplication
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.wear.wearModule
import dev.hermeskotlin.android.wear.wearPlatformModule
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.cache.InMemoryOfflineDao
import dev.hermeskotlin.core.cache.OfflineCache
import dev.hermeskotlin.core.cache.PlainSealer
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatLinks
import dev.hermeskotlin.core.chat.LastChat
import dev.hermeskotlin.core.chat.LastChatStore
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.connection.NetworkChanges
import dev.hermeskotlin.core.connection.NoNetworkChanges
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.profiles.ProfileStore
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.ui.AppViewModel
import dev.hermeskotlin.ui.Route
import dev.hermeskotlin.ui.chat.ChatViewModel
import dev.hermeskotlin.ui.di.sharedModules
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.ext.android.getViewModel
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowApplication
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = HermesApplication::class, shadows = [Notify3Bubble85Test.NoServices::class])
class Notify3Bubble85Test {
    // Start the real app graph with in-memory storage and no background services.
    @Implements(value = HermesApplication::class, isInAndroidSdk = false)
    class NoServices : ShadowApplication() {
        @Implementation fun onCreate() = Unit
    }

    @After fun stop() {
        stopKoin()
        Dispatchers.resetMain()
    }

    private val saved = SavedGateway("https://gateway.test")

    private suspend fun TestScope.startApp(running: Set<String> = emptySet()): Koin {
        val main = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(main)
        val context = RuntimeEnvironment.getApplication()
        // The API 30 shadow doesn't grant the merged manifest's signature permission at install.
        // BatterySaver registers an AndroidX non-exported receiver when ChatNotifier starts.
        shadowOf(context).grantPermissions("${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        val engine = MockEngine(MockEngineConfig().apply {
            dispatcher = main
            addHandler { request ->
                val json = headersOf(HttpHeaders.ContentType, "application/json")
                when (val path = request.url.encodedPath) {
                    "/api/sessions/b/messages" -> respond("""{"session_id":"b","messages":[{"role":"assistant","content":"Ready."}]}""", HttpStatusCode.OK, json)
                    else -> if (path.endsWith("ws-ticket")) {
                        respond("""{"ticket":"T","ttl_seconds":30}""", HttpStatusCode.OK, json)
                    } else respond("", HttpStatusCode.ServiceUnavailable)
                }
            }
        })
        val koin = startKoin {
            androidContext(context)
            modules(sharedModules + notifyModule + notify3Module + wearModule + wearPlatformModule + module {
                single<KeyValueStore> { InMemoryKeyValueStore() }
                single<CoroutineScope> { backgroundScope }
                single<NetworkChanges> { NoNetworkChanges }
                single { OfflineCache(InMemoryOfflineDao(), PlainSealer, main) { 0L } }
                single { createHttpClient(engine, get<PersistentCookiesStorage>()) }
                single { GatewayConnection(get(), { _, _ -> BotTransport(running) }, get()) }
            })
        }.koin
        koin.get<GatewayRepository>().save(saved)
        koin.get<PersistentCookiesStorage>().addCookie(Url(saved.url), Cookie("session", "test"))
        koin.get<ProfileStore>().set(saved.gatewayUrl, "home")
        koin.get<LastChatStore>().set(saved.gatewayUrl, LastChat("a", "First"), "home")
        koin.get<SettingsStore>().update { it.copy(notifyBubbles = true) }
        val notifications = koin.get<ChatNotifications>()
        notifications.gate = koin.get<Notify3Gate>()
        return koin
    }

    private fun bubbleIntent(koin: Koin): Intent {
        koin.get<ChatNotifications>().postBotMessage(Bot("writer"), null, "b", "Ready.")
        val manager = RuntimeEnvironment.getApplication().getSystemService(NotificationManager::class.java)
        val notice = manager.activeNotifications.single { it.id == ChatNotifications.BOT_ID }.notification
        return Intent(shadowOf(assertNotNull(notice.bubbleMetadata?.intent)).savedIntent)
    }

    @Test
    fun expandingABubbleLeavesTheMainChatAloneAndOrdinaryLinksStillOpenThere() = runTest {
        val koin = startApp()
        val context = RuntimeEnvironment.getApplication()
        fun link(id: String) = Intent(Intent.ACTION_VIEW, Uri.parse("hermes://session/$id"), context, LunaActivity::class.java)
        fun AppViewModel.chat() = (route.value as Route.Chat).target.let { it.profile to it.storedSessionId }

        // As in LunaActivity, the intent arrives before Compose asks Koin for this activity's view model.
        val phone = Robolectric.buildActivity(LunaActivity::class.java, link("cold")).create()
        val app = phone.get().getViewModel<AppViewModel>()
        runCurrent()
        assertEquals("home" to "cold", app.chat())
        phone.newIntent(link("a"))
        runCurrent()
        assertEquals("home" to "a", app.chat())

        val host = koin.get<ChatHost>()
        val chat = phone.get().getViewModel<ChatViewModel>()
        chat.open((app.route.value as Route.Chat).target)
        runCurrent()
        val original = assertNotNull(host.session.value)
        app.consumeChatAsked()
        val intent = bubbleIntent(koin)
        assertEquals(Notify3BubbleActivity::class.java.name, intent.component?.className)
        val window = Robolectric.buildActivity(Notify3BubbleActivity::class.java, intent).create()
        runCurrent()
        val bubble = window.get().appModel
        runCurrent()
        val bubbleChat = window.get().chatModel
        bubbleChat.open((bubble.route.value as Route.Chat).target)
        runCurrent()
        assertSame(original, host.session.value, "Showing the bubble must not stop the main session")
        assertEquals(listOf("home" to "a", "writer" to "b"), listOf(app.chat(), bubble.chat()))
        assertTrue(!app.chatAsked.value && bubble.chatAsked.value)
        assertTrue(bubbleChat.state.value.hasConversation)
        assertEquals("a", koin.get<LastChatStore>().get(saved.gatewayUrl, "home")?.sessionId)
        phone.newIntent(link("warm"))
        runCurrent()
        assertEquals("home" to "warm", app.chat())
        assertEquals("writer" to "b", bubble.chat())
        koin.get<ChatLinks>().open("another", "Another", "other")
        runCurrent()
        assertEquals("other" to "another", app.chat())
        assertEquals("writer" to "b", bubble.chat())
        window.destroy()
        runCurrent()
        assertSame(original, host.session.value)
        phone.destroy()
    }

    @Test
    fun collapsingABubbleShowsItsPendingApprovalAndKeepsTheServiceUntilItsWindowIsGone() = runTest {
        val koin = startApp(setOf("b"))
        koin.get<ChatNotifier>().start()
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        val hold = koin.get<ChatServiceKeeper>().hold
        val window = Robolectric.buildActivity(Notify3BubbleActivity::class.java, bubbleIntent(koin)).create().start()
        runCurrent()
        val app = window.get().appModel
        runCurrent()
        window.get().chatModel.open((app.route.value as Route.Chat).target)
        runCurrent()
        assertTrue(window.get().chatModel.state.value.running)
        assertEquals(ChatService::class.java.name, shadowOf(context).nextStartedService?.component?.className)
        assertTrue(manager.activeNotifications.none { it.id == ChatNotifications.REQUEST_ID })

        window.stop()
        runCurrent()
        assertTrue(hold.wanted)
        val request = manager.activeNotifications.single { it.id == ChatNotifications.REQUEST_ID }
        assertEquals("ask-b", request.tag)
        val tap = shadowOf(request.notification.contentIntent).savedIntent
        assertEquals("b", tap.getStringExtra(ChatNotifications.EXTRA_OPEN_SESSION))
        assertEquals("writer", tap.getStringExtra(ChatNotifications.EXTRA_OPEN_PROFILE))
        window.destroy()
        runCurrent()
        assertFalse(hold.wanted)
        assertTrue(manager.activeNotifications.none { it.id == ChatNotifications.REQUEST_ID })
    }

    @Test
    fun closingABubbleDoesNotCancelOrRepeatTheSameApprovalInTheMainChat() = runTest {
        val koin = startApp(setOf("b"))
        koin.get<ChatNotifier>().start()
        koin.get<GatewayConnection>().start(saved)
        val main = koin.get<ChatHost>()
        main.open(saved.gatewayUrl, "b", "Writer", "writer")
        runCurrent()
        val manager = RuntimeEnvironment.getApplication().getSystemService(NotificationManager::class.java)
        fun request() = manager.activeNotifications.single { it.id == ChatNotifications.REQUEST_ID }.notification
        val posted = request()
        val window = Robolectric.buildActivity(Notify3BubbleActivity::class.java, bubbleIntent(koin)).create()
        val bubble = window.get().getViewModel<Notify3BubbleWindow>().host.open(saved.gatewayUrl, "b", "Writer", "writer")
        runCurrent()
        assertEquals("ask-b", bubble.state.value.inputRequests.single().id)
        assertSame(posted, request())
        window.destroy()
        runCurrent()
        assertSame(posted, request())
        assertTrue(koin.get<ChatServiceKeeper>().hold.wanted)
        main.close()
        runCurrent()
        assertFalse(koin.get<ChatServiceKeeper>().hold.wanted)
    }

    private class BotTransport(private val running: Set<String>) : RpcTransport {
        private val frames = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}""")
        }
        override val incoming = frames.receiveAsFlow()
        override suspend fun send(text: String) {
            val request = Json.parseToJsonElement(text).jsonObject
            val id = request["id"] ?: return
            val result = when (request["method"]?.jsonPrimitive?.content) {
                "profiles.list" -> """{"profiles":[{"name":"writer","canonical_session":{"id":"b"}}]}"""
                "session.resume" -> {
                    val chat = request.getValue("params").jsonObject.getValue("session_id").jsonPrimitive.content
                    if (chat !in running) "{}" else """{"session_id":"rt-$chat","running":true,"open_requests":[{"id":"ask-$chat","method":"approval","params":{"command":"example"}}]}"""
                }
                else -> "{}"
            }
            frames.send("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
        }
        override suspend fun close(code: Short, reason: String) = Unit
    }
}
