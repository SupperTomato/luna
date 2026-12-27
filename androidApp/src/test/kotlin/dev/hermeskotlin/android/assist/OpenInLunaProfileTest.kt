package dev.hermeskotlin.android.assist

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.core.view.children
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.automation.AskBarActivity
import dev.hermeskotlin.android.notify.AppVisibility
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.android.notify.ReadAloudKeeper
import dev.hermeskotlin.android.notify.VoiceCallKeeper
import dev.hermeskotlin.core.auth.AuthApi
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.BotsApi
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.profiles.ProfileStore
import dev.hermeskotlin.core.profiles.ProfilesApi
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.CallTarget
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.voice.AudioApi
import dev.hermeskotlin.core.voice.DeviceDictation
import dev.hermeskotlin.core.voice.NoDeviceDictation
import dev.hermeskotlin.core.voice.ReadAloudKeepAlive
import dev.hermeskotlin.core.voice.Recording
import dev.hermeskotlin.core.voice.SpeechPlayer
import dev.hermeskotlin.core.voice.SpokenAudio
import dev.hermeskotlin.core.voice.VoiceActivity
import dev.hermeskotlin.core.voice.VoiceRecorder
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.fail

/**
 * "Open in Luna" on the assistant's panel, in both places that show it: Luna is told which profile the chat is in.
 * Told only the chat, it opens it in the profile on screen, which needn't be the one the assistant answers as.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OpenInLunaProfileTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val saved = SavedGateway("https://gateway.test")
    private val gateway = OneChatGateway()
    private val store = InMemoryKeyValueStore()
    private val cookies = PersistentCookiesStorage(store)

    // Only the socket's ticket is served; every other HTTP call fails.
    private val client = createHttpClient(
        MockEngine { request ->
            if (request.url.encodedPath.endsWith("ws-ticket")) {
                respond("""{"ticket":"T","ttl_seconds":30}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                respond("", HttpStatusCode.ServiceUnavailable)
            }
        },
        cookies,
    )
    private val auth = AuthApi(client, cookies)
    private val connection = GatewayConnection(auth, { _, _ -> gateway }, appScope)
    private val settings = SettingsStore(store, appScope)

    @Before
    fun signIn() {
        // The panel's edge asks for another frame in every frame, so the test hands them out; left to itself, idling never ends.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(FRAME)
        val gateways = GatewayRepository(store)
        val profiles = ProfileStore(store)
        runBlocking {
            gateways.save(saved)
            cookies.addCookie(Url(saved.url + "/"), Cookie("session", "token", path = "/"))
            // Luna is on one profile; the assistant answers as another, picked for it in Settings.
            profiles.set(saved.gatewayUrl, "home")
            settings.settings.first { it != null }
        }
        settings.update {
            it.copy(automationAskBar = true, assistantTargets = mapOf(saved.url to CallTarget(profile = "work", label = "Work")))
        }
        startKoin {
            modules(
                module {
                    single { gateways }
                    single { auth }
                    single { profiles }
                    single { connection }
                    single { SessionsApi(client) }
                    single { AudioApi(client) }
                    single<VoiceRecorder> { Silent }
                    single<SpeechPlayer> { Silent }
                    single<CoroutineScope> { appScope }
                    single { settings }
                    single<DeviceDictation> { NoDeviceDictation }
                    single { BotsApi(connection) }
                    single { ProfilesApi(client) }
                    single<ReadAloudKeepAlive> { ReadAloudKeeper(app) }
                    single { AppVisibility(app) }
                    single { VoiceCallKeeper(app, settings) }
                },
            )
        }
    }

    @After
    fun signOut() {
        // Compose lets go of the frame it was waiting for, so the next screen in this process starts clean.
        shadowOf(Looper.getMainLooper()).idleFor(FRAME)
        appScope.cancel()
        stopKoin()
    }

    // One panel per Android version: Compose may keep the first Koin it finds for as long as the process runs.
    @Test
    @Config(sdk = [33])
    fun theAskBarsChatOpensInTheProfileItWasMadeIn() {
        // Settings turns the bar's activity on with its switch.
        app.packageManager.setComponentEnabledSetting(
            ComponentName(app, AskBarActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        val ask = Intent(AskBarActivity.ACTION_ASK).setClass(app, AskBarActivity::class.java).putExtra(AskBarActivity.EXTRA_TEXT, "What's next?")
        val bar = Robolectric.buildActivity(AskBarActivity::class.java, ask).setup()
        try {
            assertOpensTheChatInItsProfile(bar.get().window.decorView)
        } finally {
            bar.pause().stop().destroy()
        }
    }

    @Test
    @Config(sdk = [30])
    fun theAssistantsChatOpensInTheProfileItWasMadeIn() {
        val session = LunaAssistSession(app)
        shadowOf(session).create()
        // An activity's window stands in for the one Android gives the assistant.
        val host = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val panel = session.onCreateContentView()
            host.get().setContentView(panel)
            session.onShow(Bundle(), 0)
            type(panel, "What's next?")
            assertOpensTheChatInItsProfile(panel)
        } finally {
            session.onDestroy()
            host.pause().stop().destroy()
        }
    }

    /** Sends what's in the field, and taps Open in Luna once the gateway has it. */
    private fun assertOpensTheChatInItsProfile(panel: View) {
        tap(panel, "Send")
        await("the question") { gateway.asked.takeIf { it } }
        assertEquals("work", gateway.madeIn)

        tap(panel, "Open in Luna")
        val luna = assertNotNull(shadowOf(app).nextStartedActivity)
        assertEquals(ComponentName(app, LunaActivity::class.java), luna.component)
        assertEquals("stored-1", luna.getStringExtra(ChatNotifications.EXTRA_OPEN_SESSION))
        assertEquals("work", luna.getStringExtra(ChatNotifications.EXTRA_OPEN_PROFILE), "The profile Luna opens the chat in")
    }

    private fun type(panel: View, text: String) {
        val write = await("the field") { nodes(panel).firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.SetText)?.action } }
        write(AnnotatedString(text))
    }

    /** Taps the button named [label] once it's there and can be tapped. */
    private fun tap(panel: View, label: String) {
        val click = await(label) {
            nodes(panel).firstOrNull { node ->
                label in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() && SemanticsProperties.Disabled !in node.config
            }?.config?.getOrNull(SemanticsActions.OnClick)?.action
        }
        click()
    }

    private fun nodes(panel: View): List<SemanticsNode> =
        panel.composeRoot()?.semanticsOwner?.getAllSemanticsNodes(mergingEnabled = true).orEmpty()

    private fun View.composeRoot(): RootForTest? = when (this) {
        is RootForTest -> this
        is ViewGroup -> children.firstNotNullOfOrNull { it.composeRoot() }
        else -> null
    }

    /** What [look] finds, a frame at a time while the gateway answers on its own threads. */
    private fun <T : Any> await(what: String, look: () -> T?): T {
        repeat(3_000) {
            look()?.let { return it }
            shadowOf(Looper.getMainLooper()).idleFor(FRAME)
            Thread.sleep(5)
        }
        fail("Never came: $what")
    }

    private object Silent : VoiceRecorder, SpeechPlayer {
        override suspend fun record(activity: VoiceActivity, onLevel: (Float) -> Unit, onSpeech: () -> Unit) =
            Recording(byteArrayOf(), "audio/wav", false)

        override fun finish() = Unit

        override suspend fun play(audio: SpokenAudio) = Unit
    }

    /** A gateway socket that says it's ready, makes the one chat asked of it and takes its question. */
    private class OneChatGateway : RpcTransport {
        /** The profile the chat was made in. */
        @Volatile var madeIn: String? = null

        @Volatile var asked = false

        private val inbound = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}""")
        }

        override val incoming: Flow<String> = inbound.receiveAsFlow()

        override suspend fun send(text: String) {
            val message = Json.parseToJsonElement(text).jsonObject
            val id = message["id"] ?: return
            val result = when (message["method"]?.jsonPrimitive?.contentOrNull) {
                "session.create" -> {
                    madeIn = message["params"]?.jsonObject?.get("profile")?.jsonPrimitive?.contentOrNull
                    """{"session_id":"live-1","stored_session_id":"stored-1"}"""
                }
                "prompt.submit" -> {
                    asked = true
                    """{"status":"streaming"}"""
                }
                else -> "{}"
            }
            inbound.trySend("""{"jsonrpc":"2.0","id":$id,"result":$result}""")
        }

        override suspend fun close(code: Short, reason: String) {
            inbound.close()
        }
    }

    private companion object {
        val FRAME: Duration = Duration.ofMillis(16)
    }
}
