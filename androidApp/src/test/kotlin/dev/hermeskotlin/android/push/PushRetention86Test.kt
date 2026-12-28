package dev.hermeskotlin.android.push

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.notify.AppVisibility
import dev.hermeskotlin.android.notify.ChatNotifications
import dev.hermeskotlin.android.notify.NotificationActionReceiver
import dev.hermeskotlin.android.notify.Notify3Gate
import dev.hermeskotlin.android.notify.notify3Module
import dev.hermeskotlin.android.notify.notifyModule
import dev.hermeskotlin.android.push4.Push4Actions
import dev.hermeskotlin.android.push4.Push4ConnectorReceiver
import dev.hermeskotlin.android.push4.Push4OfflineAnswers
import dev.hermeskotlin.android.push4.Push4Push
import dev.hermeskotlin.android.push4.push4AndroidModule
import dev.hermeskotlin.android.push4.startPush4
import dev.hermeskotlin.android.push5.Push5Notices
import dev.hermeskotlin.android.push5.Push5OfflineReplies
import dev.hermeskotlin.android.wear.wearModule
import dev.hermeskotlin.android.wear.wearPlatformModule
import dev.hermeskotlin.core.auth.PersistentCookiesStorage
import dev.hermeskotlin.core.bots.Bot
import dev.hermeskotlin.core.cache.InMemoryOfflineDao
import dev.hermeskotlin.core.cache.OfflineCache
import dev.hermeskotlin.core.cache.PlainSealer
import dev.hermeskotlin.core.connection.GatewayConnection
import dev.hermeskotlin.core.connection.NetworkChanges
import dev.hermeskotlin.core.connection.NoNetworkChanges
import dev.hermeskotlin.core.gateway.GatewayRepository
import dev.hermeskotlin.core.gateway.SavedGateway
import dev.hermeskotlin.core.inbox.InboxStore
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.network.createHttpClient
import dev.hermeskotlin.core.push.NtfyClient
import dev.hermeskotlin.core.push.PushCrypto
import dev.hermeskotlin.core.push.PushDirection
import dev.hermeskotlin.core.push.PushGateway
import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.push4.Push4ConnectorKeys
import dev.hermeskotlin.core.push4.Push4ConnectorStore
import dev.hermeskotlin.core.push5.Push5PendingReply
import dev.hermeskotlin.core.push5.Push5ReplyBook
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.ui.di.sharedModules
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.Cookie
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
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

/** Real PendingIntents held across a change of owner, a slow transport, or a change of consent. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35], application = Application::class,
    shadows = [PushRetention86Test.WrappingKey::class, PushRetention86Test.AnswerPost::class, PushRetention86Test.ReplyPost::class],
)
@OptIn(ExperimentalCoroutinesApi::class)
class PushRetention86Test {
    @Implements(value = PushStore::class, isInAndroidSdk = false)
    class WrappingKey {
        private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        @Implementation fun wrappingKey(): SecretKey = key
    }

    // Only the final blocking write is substituted. No path, even without a shadow, has a network endpoint.
    class StalledPost {
        val calls = AtomicInteger()
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val stopped = CompletableDeferred<Unit>()
        fun post(): Boolean {
            calls.incrementAndGet()
            started.complete(Unit)
            try {
                check(release.await(10, TimeUnit.SECONDS))
                return false
            } finally {
                stopped.complete(Unit)
            }
        }
    }

    @Implements(value = Push4OfflineAnswers::class, isInAndroidSdk = false)
    class AnswerPost {
        @Implementation fun post(url: String, body: String) = GlobalContext.get().get<StalledPost>().post()
    }

    @Implements(value = Push5OfflineReplies::class, isInAndroidSdk = false)
    class ReplyPost {
        @Implementation fun post(url: String, body: String) = GlobalContext.get().get<StalledPost>().post()
    }

    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val saved = SavedGateway("https://one.fixture.test")
    private val other = SavedGateway("https://two.fixture.test")
    private val signer = PushCrypto.generateKeyPair()
    private val recipient = PushCrypto.generateKeyPair()
    private val previewKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val pairing = Push4ConnectorKeys("install-one", Base64.getEncoder().encodeToString(previewKey.encoded), profiles = listOf("work", "home"))
    private val rpc = FakeTransport()
    private lateinit var graph: Koin
    private val store get() = graph.get<PushStore>()
    private val settings get() = graph.get<SettingsStore>()
    private val gateways get() = graph.get<GatewayRepository>()
    private val notifications get() = graph.get<ChatNotifications>()
    private val now get() = System.currentTimeMillis() / 1000
    private val post get() = graph.get<StalledPost>()
    private val bot get() = PushMessage("bot-1", now, PushMessage.BOT_MESSAGE, bot = "work", session = "stored", text = "Draft ready.")
    private val approval get() = bot.copy(id = "ask-1", type = PushMessage.APPROVAL, requestId = "request", command = "Review", expires = now + 180)

    @After fun stop() {
        if (::graph.isInitialized) {
            post.release.countDown()
            graph.get<HttpClient>().close()
        }
        stopKoin()
        Dispatchers.resetMain()
    }

    private suspend fun TestScope.start() {
        val main = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(main)
        // Shadowed classes see Robolectric uptime as wall time; align it with the uninstrumented protocol clock.
        android.os.SystemClock.setCurrentTimeMillis(System.currentTimeMillis())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val engine = MockEngine(MockEngineConfig().apply {
            dispatcher = main
            addHandler { request ->
                check(request.url.encodedPath == "/api/auth/ws-ticket")
                respond("""{"ticket":"fixture","ttl_seconds":30}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        })
        graph = startKoin {
            androidContext(app)
            modules(sharedModules + notifyModule + notify3Module + push4AndroidModule + wearModule + wearPlatformModule + module {
                single<KeyValueStore> { InMemoryKeyValueStore() }
                single { StalledPost() }
                single<CoroutineScope> { backgroundScope }
                single<NetworkChanges> { NoNetworkChanges }
                single { OfflineCache(InMemoryOfflineDao(), PlainSealer, main) { 0L } }
                single { createHttpClient(engine, get<PersistentCookiesStorage>()) }
                single { NtfyClient(get()) }
                single { GatewayConnection(get(), { _, _ -> rpc }, get()) }
            })
        }.koin
        gateways.save(saved)
        graph.get<PersistentCookiesStorage>().addCookie(Url(saved.url), Cookie("session", "fixture"))
        settings.update { it.copy(pushAnywhere = true, push4 = it.push4.copy(connectorPush = true, pushLog = false)) }
        notifications.gate = graph.get<Notify3Gate>()
        startPush4(graph)
        graph.get<Push4ConnectorStore>().put(saved.url, pairing)
        // Not even a valid URL protocol if a shadow were to stop working.
        store.useServer("fixture://push")
        store.device()
        check(settings.settings.value?.pushAnywhere == true)
        store.pin(saved.url, PushGateway("fixture", PushCrypto.encodePublic(recipient.public), PushCrypto.encodePublic(signer.public)))
        runCurrent()
    }

    private fun TestScope.connect(target: SavedGateway = saved) {
        val connection = graph.get<GatewayConnection>()
        connection.start(target)
        runCurrent()
        assertTrue(connection.isConnectedTo(target.url))
    }

    private fun signed(message: PushMessage): String {
        val plain = HermesJson.encodeToString(PushMessage.serializer(), message).encodeToByteArray()
        val device = store.device()
        return PushCrypto.encodeEnvelope(PushCrypto.seal(plain, device.pushTopic, PushDirection.GatewayToPhone, device.enc.public, signer.private))
    }

    private suspend fun receive(bytes: String) {
        val done = CompletableDeferred<Unit>()
        graph.get<PushListener>().receiveDistributed(bytes.encodeToByteArray()) { check(done.complete(Unit)) }
        done.await()
        val errors = org.robolectric.shadows.ShadowLog.getLogsForTag("PushListener").map { it.msg }
        assertTrue(errors.isEmpty(), "Unexpected push exception: $errors")
    }

    private fun notice(id: Int) = manager.activeNotifications.single { it.id == id }.notification

    private fun assertFailure(id: Int, reason: Int) {
        val failure = manager.activeNotifications.singleOrNull { it.id == id }?.notification
        assertEquals(app.getString(reason), failure?.extras?.getCharSequence(Notification.EXTRA_TEXT))
        assertTrue(failure?.actions.isNullOrEmpty())
    }

    private fun TestScope.tap(action: Notification.Action, reply: String? = null): () -> Boolean {
        val fill = Intent()
        if (reply != null) {
            val results = Bundle().apply { putCharSequence(NotificationActionReceiver.KEY_TEXT, reply) }
            RemoteInput.addResultsToIntent(action.remoteInputs, fill, results)
        }
        action.actionIntent.send(app, 0, fill)
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        val component = shadowOf(action.actionIntent).savedIntent.component!!
        val receiver = shadowOf(app).registeredReceivers.map { it.broadcastReceiver }.single { it.javaClass.name == component.className }
        val future = shadowOf(shadowOf(receiver).originalPendingResult).future
        return { future.isDone }
    }

    private fun TestScope.pastReceiverBudget() {
        advanceTimeBy(9_001)
        shadowOf(Looper.getMainLooper()).idleFor(9_001, TimeUnit.MILLISECONDS)
        runCurrent()
    }

    private fun relay(): String {
        val plain = """{"issued_at":$now,"body":"Review [proposal:7]","hermes":{"profile":"work","session_id":"stored","kind":"reply"}}"""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, previewKey)
        cipher.updateAAD("hermes-preview-v1:${pairing.installId}".encodeToByteArray())
        val data = Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(plain.encodeToByteArray()))
        return """{"luna_relay":1,"type":"notify","install_id":"${pairing.installId}","body":{"hermes":{"sealed":{"data":"$data"}}}}"""
    }

    @Test fun aConnectorTapRequiresTheSamePairedProfile() = runTest {
        start()
        receive(relay())
        val tap = shadowOf(notice(Push4ConnectorReceiver.ID).contentIntent).savedIntent
        assertTrue(notifications.canOpen(tap))
        graph.get<Push4ConnectorStore>().put(saved.url, pairing.copy(profiles = listOf("home")))
        assertFalse(notifications.canOpen(tap))
    }

    @Test fun aConnectorTapCannotOpenAfterSignOutEvenIfThePairingIsStillPresent() = runTest {
        start()
        receive(relay())
        val tap = shadowOf(notice(Push4ConnectorReceiver.ID).contentIntent).savedIntent
        graph.get<PersistentCookiesStorage>().clear(Url(saved.url).host)
        assertFalse(notifications.canOpen(tap))
    }

    @Test fun aNewPairingAtTheSameAddressCannotInheritTheOldContentIntent() = runTest {
        start()
        receive(relay())
        val tap = shadowOf(notice(Push4ConnectorReceiver.ID).contentIntent).savedIntent
        val keys = graph.get<Push4ConnectorStore>()
        keys.forget(saved.url)
        keys.put(saved.url, pairing.copy(installKey = "install-two"))
        assertFalse(notifications.canOpen(tap))
    }

    private suspend fun deliverVisibleNotices() {
        graph.get<InboxStore>().bind(saved.url, now - 30)
        receive(signed(bot.copy(text = "[proposal:7]")))
        receive(signed(approval))
        receive(signed(PushMessage("run", now, PushMessage.CRON_RUN, bot = "work", job = "summary", run = "2025-04-01_12-00-00", text = "Report", notify = true)))
        receive(relay())
    }

    @Test fun visibleWithAPreviousSocketStillShowsTheSelectedGatewaysNotices() = runTest {
        start()
        connect(other)
        settings.update { it.copy(push4 = it.push4.withProfile(other.url, "work", allowed = false)) }
        val visibility = graph.get<AppVisibility>()
        Robolectric.buildActivity(Activity::class.java).create().start().use {
            assertTrue(visibility.visible.value)
            deliverVisibleNotices()
            assertEquals(
                setOf(ChatNotifications.BOT_ID, ChatNotifications.INBOX_ID, Push4Push.APPROVAL_ID, Push4ConnectorReceiver.ID),
                manager.activeNotifications.map { it.id }.toSet(),
            )
            val proposal = notice(ChatNotifications.BOT_ID).actions.last()
            assertEquals(saved.url, shadowOf(proposal.actionIntent).savedIntent.getStringExtra(Push4Actions.EXTRA_GATEWAY))
        }
    }

    @Test fun visibleAndConnectedToTheRightGatewayStillSuppressesDuplicates() = runTest {
        start()
        connect()
        val visibility = graph.get<AppVisibility>()
        Robolectric.buildActivity(Activity::class.java).create().start().use {
            assertTrue(visibility.visible.value)
            deliverVisibleNotices()
            assertTrue(manager.activeNotifications.isEmpty())
        }
    }

    @Test fun lateBotRejectionIsReportedAfterTheReceiverFinishes() = runTest {
        start()
        connect()
        receive(signed(bot))
        val finished = tap(notice(ChatNotifications.BOT_ID).actions.single(), "Reply")
        pastReceiverBudget()
        assertTrue(finished())
        assertTrue(manager.activeNotifications.isEmpty())
        assertEquals(listOf("session.resume"), rpc.calls)
        rpc.refuse.complete(Unit)
        runCurrent()
        assertFailure(ChatNotifications.BOT_ID, R.string.notification_bot_send_failed)
    }

    @Test fun aLateRejectionDoesNotOverwriteTheNewOwnersMessage() = runTest {
        start()
        connect()
        receive(signed(bot))
        tap(notice(ChatNotifications.BOT_ID).actions.single(), "Reply")
        pastReceiverBudget()
        gateways.save(other)
        notifications.postBotMessage(Bot("work"), null, "stored", "New message")
        rpc.refuse.complete(Unit)
        runCurrent()
        assertEquals("New message", notice(ChatNotifications.BOT_ID).extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }

    @Test fun revokingOfflineRepliesDuringReachabilityReportsAnUnsentReply() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineReplies = true)) }
        receive(signed(bot))
        val finished = tap(notice(ChatNotifications.BOT_ID).actions.single(), "Reply")
        settings.update { it.copy(push4 = it.push4.copy(offlineReplies = false)) }
        pastReceiverBudget()
        assertTrue(finished())
        assertEquals(0, post.calls.get())
        assertTrue(rpc.calls.isEmpty())
        assertTrue(graph.get<Push5ReplyBook>().replies.value.isEmpty())
        assertFailure(ChatNotifications.BOT_ID, R.string.notification_bot_send_failed)
    }

    @Test fun aRetiredRegistrationWhileWaitingCannotSendOrPostFailureForANewOwner() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineReplies = true)) }
        receive(signed(bot))
        tap(notice(ChatNotifications.BOT_ID).actions.single(), "Reply")
        val pin = checkNotNull(store.pinned(saved.url))
        store.retire(saved.url)
        store.device()
        store.pin(saved.url, pin)
        pastReceiverBudget()
        assertEquals(0, post.calls.get())
        assertTrue(rpc.calls.isEmpty())
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun aStalledProposalReleasesTheBroadcastButNotItsDuplicateGuard() = runTest {
        start()
        connect()
        receive(relay())
        val approve = notice(Push4ConnectorReceiver.ID).actions.first()
        val finished = tap(approve)
        pastReceiverBudget()
        val released = finished()
        approve.actionIntent.send()
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        rpc.refuse.complete(Unit)
        runCurrent()
        assertTrue(released, "proposal still holds the broadcast")
        assertEquals(listOf("session.resume"), rpc.calls)
        assertFailure(Push4ConnectorReceiver.ID, R.string.push4_proposal_failed)
    }

    @Test fun aProposalThatNeverGetsPastTheSocketWriteEventuallyReportsFailure() = runTest {
        start()
        connect()
        receive(relay())
        val finished = tap(notice(Push4ConnectorReceiver.ID).actions.first())
        pastReceiverBudget()
        assertTrue(finished())
        advanceTimeBy(30_001)
        assertEquals(listOf("session.resume"), rpc.calls)
        assertFailure(Push4ConnectorReceiver.ID, R.string.push4_proposal_failed)
    }

    @Test fun aStalledOfflineAnswerCannotHoldTheBroadcastOrSendTwice() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineAnswers = true)) }
        receive(signed(approval.copy(choices = listOf("once", "deny"))))
        val actions = notice(Push4Push.APPROVAL_ID).actions
        val before = backgroundScope.coroutineContext.job.children.toSet()
        val finished = tap(actions.first())
        post.started.await()
        try {
            pastReceiverBudget()
            actions.last().actionIntent.send()
            shadowOf(Looper.getMainLooper()).idle()
            runCurrent()
            assertTrue(finished(), "offline answer still holds the broadcast")
        } finally {
            post.release.countDown()
            post.stopped.await()
        }
        backgroundScope.coroutineContext.job.children.filterNot { it in before }.forEach { it.join() }
        assertEquals(1, post.calls.get())
        assertFailure(Push4Push.APPROVAL_ID, R.string.push4_answer_failed)
    }

    @Test fun aStalledOfflineReplyReleasesTheBroadcastAndReportsThePostFailureEvenAfterOptOut() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineReplies = true)) }
        receive(signed(bot))
        val finished = tap(notice(ChatNotifications.BOT_ID).actions.single(), "Reply")
        advanceTimeBy(3_001)
        post.started.await()
        try {
            settings.update { it.copy(push4 = it.push4.copy(offlineReplies = false)) }
            pastReceiverBudget()
            assertTrue(finished(), "offline reply still holds the broadcast")
        } finally {
            post.release.countDown()
            post.stopped.await()
        }
        graph.get<Push5ReplyBook>().replies.first { it.single().state == Push5PendingReply.State.Failed }
        assertEquals(1, post.calls.get())
        assertEquals(app.getString(R.string.push5_failed_title), notice(Push5Notices.ID).extras.getCharSequence(Notification.EXTRA_TITLE))
    }

    private class FakeTransport : RpcTransport {
        val calls = mutableListOf<String>()
        val refuse = CompletableDeferred<Unit>()
        private val frames = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}""")
        }
        override val incoming = frames.receiveAsFlow()
        override suspend fun send(text: String) {
            val request = HermesJson.parseToJsonElement(text).jsonObject
            val id = request["id"] ?: return
            val method = request.getValue("method").jsonPrimitive.content
            if (method == "session.resume" || method == "prompt.submit") calls += method
            if (method == "session.resume") {
                refuse.await()
                frames.send("""{"jsonrpc":"2.0","id":$id,"error":{"code":404,"message":"Gone"}}""")
            } else frames.send("""{"jsonrpc":"2.0","id":$id,"result":{}}""")
        }
        override suspend fun close(code: Short, reason: String) = Unit
    }
}
