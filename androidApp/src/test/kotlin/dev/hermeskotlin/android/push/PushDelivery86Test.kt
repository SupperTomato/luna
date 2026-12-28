package dev.hermeskotlin.android.push

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import dev.hermeskotlin.android.LunaActivity
import dev.hermeskotlin.android.R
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
import dev.hermeskotlin.core.push4.Push4PushLog
import dev.hermeskotlin.core.push5.Push5PendingReply
import dev.hermeskotlin.core.push5.Push5ReplyBook
import dev.hermeskotlin.core.rpc.RpcTransport
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.withChatMuted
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.security.PrivateKey
import java.util.Base64
import kotlin.time.Duration.Companion.seconds
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Signed fixture bytes in, Android notifications and real receiver broadcasts out. No app services or real HTTP. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35], application = Application::class,
    shadows = [PushDelivery86Test.SoftwareWrappingKey::class, PushDelivery86Test.AnswerPost::class, PushDelivery86Test.ReplyPost::class],
)
@OptIn(ExperimentalCoroutinesApi::class)
class PushDelivery86Test {
    // Robolectric has no AndroidKeyStore. Only substitute the key which wraps the phone's keys at rest.
    @Implements(value = PushStore::class, isInAndroidSdk = false)
    class SoftwareWrappingKey {
        private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        @Implementation fun wrappingKey(): SecretKey = key
    }

    // Capture only the HTTP boundary. The actions still run through Android's manifest receiver and p2g sealing.
    class Posts {
        val sent = mutableListOf<Pair<String, String>>()
        var accept = true
        fun record(url: String, body: String): Boolean {
            sent += url to body
            return accept
        }
    }

    @Implements(value = Push4OfflineAnswers::class, isInAndroidSdk = false)
    class AnswerPost {
        @Implementation fun post(url: String, body: String) = GlobalContext.get().get<Posts>().record(url, body)
    }

    @Implements(value = Push5OfflineReplies::class, isInAndroidSdk = false)
    class ReplyPost {
        @Implementation fun post(url: String, body: String) = GlobalContext.get().get<Posts>().record(url, body)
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
    private val log get() = graph.get<Push4PushLog>().entries.value
    private val now get() = System.currentTimeMillis() / 1000
    private val bot get() = PushMessage("bot-1", now, PushMessage.BOT_MESSAGE, bot = "work", session = "stored", text = "Draft ready.")
    private val approval get() = bot.copy(id = "ask-1", type = PushMessage.APPROVAL, requestId = "request", command = "Review", expires = now + 180)

    @After fun stop() {
        if (::graph.isInitialized) graph.get<HttpClient>().close()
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
                single { Posts() }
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

    private fun signed(message: PushMessage, key: PrivateKey = signer.private): String {
        val plain = HermesJson.encodeToString(PushMessage.serializer(), message).encodeToByteArray()
        val device = store.device()
        return PushCrypto.encodeEnvelope(PushCrypto.seal(plain, device.pushTopic, PushDirection.GatewayToPhone, device.enc.public, key))
    }

    private suspend fun receive(bytes: String) {
        val done = CompletableDeferred<Unit>()
        graph.get<PushListener>().receiveDistributed(bytes.encodeToByteArray()) { check(done.complete(Unit)) }
        done.await()
        val errors = org.robolectric.shadows.ShadowLog.getLogsForTag("PushListener").map { it.msg }
        assertTrue(errors.isEmpty(), "Unexpected push exception: $errors")
    }

    private fun notice(id: Int) = manager.activeNotifications.single { it.id == id }.notification
    private fun assertNone() = assertTrue(manager.activeNotifications.isEmpty())
    private fun assertTarget(n: Notification, session: String, profile: String, owner: String = saved.url) {
        val tap = shadowOf(n.contentIntent).savedIntent
        assertEquals(LunaActivity::class.java.name, tap.component?.className)
        assertEquals(session, tap.getStringExtra(ChatNotifications.EXTRA_OPEN_SESSION))
        assertEquals(profile, tap.getStringExtra(ChatNotifications.EXTRA_OPEN_PROFILE) ?: tap.getStringExtra(ChatNotifications.EXTRA_OPEN_BOT))
        assertTrue(notifications.owns(tap, owner))
        assertFalse(notifications.owns(tap, other.url))
    }

    private fun TestScope.tap(action: Notification.Action, reply: String? = null) {
        assertTrue(action.isAuthenticationRequired)
        val fill = Intent()
        if (reply != null) {
            val results = Bundle().apply { putCharSequence(NotificationActionReceiver.KEY_TEXT, reply) }
            RemoteInput.addResultsToIntent(action.remoteInputs, fill, results)
        }
        action.actionIntent.send(app, 0, fill)
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
    }

    /** Await the real goAsync/finish pair, including work on Dispatchers.IO, without sleeping or polling. */
    private fun completion(action: Notification.Action): CompletableDeferred<Unit> {
        val component = shadowOf(action.actionIntent).savedIntent.component!!
        val receiver = shadowOf(app).registeredReceivers.map { it.broadcastReceiver }.single { it.javaClass.name == component.className }
        val pending = shadowOf(receiver).originalPendingResult
        val done = CompletableDeferred<Unit>()
        shadowOf(pending).future.addListener({ done.complete(Unit) }, { it.run() })
        return done
    }

    private fun outbound(): PushMessage {
        val (url, bytes) = graph.get<Posts>().sent.single()
        val device = store.device()
        assertEquals("${device.server}/${device.replyTopic}", url)
        val plain = PushCrypto.open(PushCrypto.decodeEnvelope(bytes), device.replyTopic, PushDirection.PhoneToGateway, recipient.private, device.sig.public)
        return HermesJson.decodeFromString(PushMessage.serializer(), plain.decodeToString())
    }

    @Test fun offlineApprovalIsSealedToThePinnedGatewayAndOnlySentOnce() = runTest(timeout = 10.seconds) {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineAnswers = true)) }
        receive(signed(approval.copy(choices = listOf("session", "deny"))))
        val n = notice(Push4Push.APPROVAL_ID)
        val action = n.actions.first()
        tap(action)
        val answered = completion(action)
        tap(n.actions.last())
        answered.await()
        val message = outbound()
        assertEquals(PushMessage.APPROVAL_ANSWER, message.type)
        assertEquals("request", message.requestId)
        assertEquals("session", message.choice)
        assertNone()
    }

    @Test fun revokingOfflineAnswersBeforeTappingPreventsAPost() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineAnswers = true)) }
        receive(signed(approval.copy(choices = listOf("deny"))))
        val action = notice(Push4Push.APPROVAL_ID).actions.single()
        settings.update { it.copy(push4 = it.push4.copy(offlineAnswers = false)) }
        tap(action)
        completion(action).await()
        assertTrue(graph.get<Posts>().sent.isEmpty())
    }

    @Test fun aFailedOfflinePostReplacesTheButtonsWithAnError() = runTest(timeout = 10.seconds) {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineAnswers = true)) }
        receive(signed(approval.copy(choices = listOf("once"))))
        graph.get<Posts>().accept = false
        val action = notice(Push4Push.APPROVAL_ID).actions.single()
        tap(action)
        completion(action).await()
        assertEquals("once", outbound().choice)
        val error = notice(Push4Push.APPROVAL_ID)
        assertEquals(app.getString(R.string.push4_answer_failed), error.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertTrue(error.actions.isNullOrEmpty())
    }

    @Test fun anOptedInOfflineInlineReplyWaitsForTheSignedQueuedStatus() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineReplies = true)) }
        receive(signed(bot))
        val action = notice(ChatNotifications.BOT_ID).actions.single()
        tap(action, " Offline words ")
        advanceTimeBy(3_001)
        completion(action).await()
        val message = outbound()
        assertEquals("reply", message.type)
        assertEquals("work", message.bot)
        assertEquals("stored", message.session)
        assertEquals("Offline words", message.text)
        val book = graph.get<Push5ReplyBook>()
        assertEquals(Push5PendingReply.State.Sent, book.replies.value.single().state)
        assertTarget(notice(Push5Notices.ID), "stored", "work")
        receive(signed(PushMessage("ack", now, "reply_status", requestId = message.id, status = "queued")))
        assertEquals(Push5PendingReply.State.Delivered, book.replies.value.single().state)
        assertTrue(rpc.calls.isEmpty())
        assertNone()
    }

    @Test fun distributorBroadcastRequiresTheRegisteredInstanceToken() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.copy(pushLog = true)) }
        store.up.register("test.fixture.distributor")
        val delivery = Intent(app, UnifiedPushReceiver::class.java).setAction(UnifiedPushStore.ACTION_MESSAGE)
            .putExtra(UnifiedPushStore.EXTRA_BYTES, relay().encodeToByteArray())
        fun broadcast(token: String?) {
            app.sendBroadcast(Intent(delivery).putExtra(UnifiedPushStore.EXTRA_TOKEN, token))
            shadowOf(Looper.getMainLooper()).idle()
            runCurrent()
        }
        broadcast(null)
        broadcast("old")
        assertNone()
        broadcast(store.up.token)
        graph.get<Push4PushLog>().entries.first { it.isNotEmpty() }
        assertEquals("e1", log.single().id)
        assertTarget(notice(Push4ConnectorReceiver.ID), "stored", "work")
    }

    @Test fun signedMessageDeduplicatesAcrossPushAndSocketThenInlineReplyUsesThatChat() = runTest {
        start()
        connect()
        val bytes = signed(bot)
        receive(bytes)
        receive(bytes)
        notifications.postBotMessage(Bot("work"), null, "stored", "Draft ready.")
        val notice = notice(ChatNotifications.BOT_ID)
        assertEquals(1, notice.number)
        assertTarget(notice, "stored", "work")
        assertEquals(setOf("bot-1"), store.seen.keys)
        tap(notice.actions.single(), "  A reply  ")
        rpc.assertSent("work", "stored", "A reply")
        assertNone()
    }

    @Test fun persistedReplaysAndLateWorkForARetiredIdentityAreRefused() = runTest {
        start()
        val device = store.device()
        val signer = checkNotNull(store.pinned(saved.url))
        val registration = checkNotNull(store.registrationScope(saved.url))
        val old = bot
        store.seen = mapOf(old.id to old.ts)
        receive(signed(old))
        assertNone()
        assertTrue(store.accept(device, saved.url, signer, old.copy(id = "new")))
        assertEquals(setOf(old.id, "new"), store.seen.keys)
        store.retire(saved.url)
        store.device()
        store.pin(saved.url, signer)
        assertNotEquals(registration, store.registrationScope(saved.url))
        assertFalse(store.accept(device, saved.url, signer, old.copy(id = "late")))
        assertTrue(store.seen.isEmpty())
    }

    @Test fun signingOutWithAPinAndAnOldSocketStillPresentRefusesDeliveryAndReply() = runTest {
        start()
        connect()
        receive(signed(bot))
        val reply = notice(ChatNotifications.BOT_ID).actions.single()
        graph.get<PersistentCookiesStorage>().clear(Url(saved.url).host)
        tap(reply, "No longer signed in")
        assertTrue(rpc.calls.isEmpty())
        notifications.cancelBot("work")
        receive(signed(bot.copy(id = "after")))
        assertNone()
        assertEquals(setOf("bot-1"), store.seen.keys)
    }

    @Test fun malformedStaleUnpinnedAndWrongSignerNeverNotifyOrPoisonTheReplayGuard() = runTest {
        start()
        val message = bot
        receive("not-json")
        receive("x".repeat(NtfyClient.MAX_BODY + 1))
        receive(signed(message.copy(ts = now - PushMessage.MAX_AGE_G2P_SECONDS - 10)))
        receive(signed(message.copy(ts = now + PushMessage.MAX_SKEW_SECONDS + 10)))
        receive(signed(message, PushCrypto.generateKeyPair().private))
        gateways.save(other)
        receive(signed(message))
        assertNone()
        assertTrue(store.seen.isEmpty())
        gateways.select(saved.url)
        receive(signed(message))
        assertTarget(notice(ChatNotifications.BOT_ID), "stored", "work")
    }

    @Test fun blockedMutedDisabledAndDeniedNotificationsStayQuiet() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.withProfile(saved.url, "work", allowed = false)) }
        receive(signed(bot))
        settings.update { it.withChatMuted(saved.url, "home", "stored", true) }
        receive(signed(bot.copy(id = "muted", bot = "home")))
        settings.update { it.copy(pushAnywhere = false) }
        receive(signed(bot.copy(id = "off", bot = "home", session = "other")))
        assertNone()
        settings.update { it.copy(pushAnywhere = true) }
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        receive(signed(bot.copy(id = "denied", bot = "home", session = "other")))
        assertNone()
    }

    @Test fun aRetiredRegistrationDoesNotSuppressTheNewAccountsFirstMessage() = runTest {
        start()
        receive(signed(bot))
        notifications.cancelBot("work")
        val old = store.pinned(saved.url)!!
        store.retire(saved.url)
        store.device()
        store.pin(saved.url, old)
        receive(signed(bot.copy(text = "New account")))
        assertEquals("New account", notice(ChatNotifications.BOT_ID).extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }

    @Test fun aRetainedReplyCannotReachAnotherGatewayOrAFreshSignInAtTheSameUrl() = runTest {
        start()
        connect()
        receive(signed(bot))
        val reply = notice(ChatNotifications.BOT_ID).actions.single()
        gateways.save(other)
        tap(reply, "Another gateway")
        assertTrue(rpc.calls.isEmpty())
        gateways.select(saved.url)
        // Signing out retires this registration; even the same gateway may now be signed in as someone else.
        val old = store.pinned(saved.url)!!
        store.retire(saved.url)
        store.device()
        store.pin(saved.url, old)
        tap(reply, "Other account")
        assertTrue(rpc.calls.isEmpty())
    }

    @Test fun aSocketForAnotherGatewayCannotReceiveTheInlineReply() = runTest {
        start()
        receive(signed(bot))
        connect(other)
        tap(notice(ChatNotifications.BOT_ID).actions.single(), "Wrong socket")
        assertTrue(rpc.calls.isEmpty())
    }

    @Test fun aRefusedResumeDoesNotSubmitAndReplacesTheReplyWithAnError() = runTest {
        start()
        connect()
        receive(signed(bot))
        rpc.refuse = true
        tap(notice(ChatNotifications.BOT_ID).actions.single(), "Try")
        assertEquals(listOf("session.resume"), rpc.calls.map { it.first })
        assertEquals(app.getString(R.string.notification_bot_send_failed), notice(ChatNotifications.BOT_ID).extras.getCharSequence(Notification.EXTRA_TEXT))
    }

    @Test fun signedCronDeliveryAndMarkReadStayWithTheOriginalGatewayAndRun() = runTest {
        start()
        val inbox = graph.get<InboxStore>()
        inbox.bind(saved.url, now - 30)
        val message = PushMessage("run", now, PushMessage.CRON_RUN, bot = "work", job = "summary", run = "2025-04-01_12-00-00", text = "Report", notify = true)
        receive(signed(message))
        val n = notice(ChatNotifications.INBOX_ID)
        val tap = shadowOf(n.contentIntent).savedIntent
        val run = inbox.state.value.runs.single()
        assertEquals(run.key, tap.getStringExtra(ChatNotifications.EXTRA_OPEN_INBOX))
        assertEquals(1, inbox.state.value.unread)
        gateways.save(other)
        inbox.bind(other.url, now - 30)
        inbox.receive(other.url, run)
        val mark = n.actions.single()
        mark.actionIntent.send()
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        completion(mark).await()
        assertEquals(1, inbox.state.value.unread)
        inbox.bind(saved.url)
        assertEquals(0, inbox.state.value.unread)
        assertNone()
        assertTrue(notifications.owns(tap, saved.url))
        assertFalse(notifications.owns(tap, other.url))
    }

    @Test fun signedApprovalHonoursExpiryOptInAndTheExactOfferedChoices() = runTest {
        start()
        receive(signed(approval.copy(id = "expired", expires = now - 1)))
        assertNone()
        receive(signed(approval))
        val first = notice(Push4Push.APPROVAL_ID)
        assertTrue(first.actions.isNullOrEmpty())
        settings.update { it.copy(push4 = it.push4.copy(offlineAnswers = true)) }
        receive(signed(approval.copy(id = "limited", choices = listOf("deny", "always", "deny"))))
        val updated = notice(Push4Push.APPROVAL_ID)
        val action = updated.actions.single()
        assertTrue(action.isAuthenticationRequired)
        val answer = shadowOf(action.actionIntent).savedIntent
        assertEquals("request", answer.getStringExtra(Push4Actions.EXTRA_REQUEST))
        assertEquals("deny", answer.getStringExtra(Push4Actions.EXTRA_CHOICE))
        assertTarget(updated, "stored", "work")
        receive(signed(approval.copy(id = "unsupported", choices = listOf("always"))))
        assertTrue(notice(Push4Push.APPROVAL_ID).actions.isNullOrEmpty())
    }

    @Test fun approvalTapsRemainBoundToTheOriginalRequestAndOwner() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.copy(offlineAnswers = true)) }
        suspend fun posted(id: String): Notification {
            receive(signed(approval.copy(id = id, requestId = id, session = id, choices = listOf("once"))))
            return manager.activeNotifications.single { it.tag == "push4-approval:$id" }.notification
        }
        val first = posted("Aa")
        val next = posted("BB")
        assertNotEquals(first.actions.single().actionIntent, next.actions.single().actionIntent)
        assertEquals("Aa", shadowOf(first.actions.single().actionIntent).savedIntent.getStringExtra(Push4Actions.EXTRA_REQUEST))
        assertTarget(first, "Aa", "work")
        notifications.gatewayChanged(other.url)
        assertNone()
    }

    // The connector's /notify format: only the private preview carries authenticated routing fields.
    private fun relay(
        event: String = "e1", session: String? = "stored", profile: String = "work", text: String = "Review [proposal:7]",
        keys: Push4ConnectorKeys = pairing, sealed: Boolean = true, issued: Long = now,
    ): String = buildJsonObject {
        put("luna_relay", 1)
        put("type", "notify")
        put("install_id", keys.installId)
        putJsonObject("body") {
            put("kind", "reply")
            putJsonObject("hermes") {
                put("session_id", "outer")
                put("event_id", event)
                if (!sealed) put("private_preview_unavailable", true) else putJsonObject("sealed") {
                    val plain = buildJsonObject {
                        put("title", "Update")
                        put("body", text)
                        put("issued_at", issued)
                        putJsonObject("hermes") {
                            put("kind", "reply")
                            put("profile", profile)
                            session?.let { put("session_id", it) }
                        }
                    }
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(previewKey.encoded, "AES"))
                    cipher.updateAAD("hermes-preview-v1:${keys.installId}".encodeToByteArray())
                    put("v", 1)
                    put("data", Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(plain.toString().encodeToByteArray())))
                }
            }
        }
    }.toString()

    @Test fun connectorRetryCannotResurrectADismissedNotificationAndDenyGoesToTheSealedChat() = runTest {
        start()
        connect()
        settings.update { it.copy(push4 = it.push4.copy(pushLog = true)) }
        val bytes = relay()
        receive(bytes)
        val n = notice(Push4ConnectorReceiver.ID)
        assertEquals("Review [proposal:7]", n.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals(saved.url, log.single().gateway)
        assertEquals("stored", log.single().session)
        tap(n.actions.last())
        rpc.assertSent("work", "stored", "/proposal no 7")
        assertNone()
        receive(bytes)
        assertNone()
        assertTarget(n, "stored", "work")
    }

    @Test fun sameSessionAndProposalInTwoProfilesCannotRetargetTheFirstPendingIntent() = runTest {
        start()
        connect()
        receive(relay())
        val first = notice(Push4ConnectorReceiver.ID)
        receive(relay(event = "e2", profile = "home"))
        val next = manager.activeNotifications.single { it.notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT) == "@home" }.notification
        assertNotEquals(first.contentIntent, next.contentIntent)
        assertNotEquals(first.actions.first().actionIntent, next.actions.first().actionIntent)
        tap(first.actions.first())
        rpc.assertSent("work", "stored", "/proposal yes 7")
        assertTarget(notice(Push4ConnectorReceiver.ID), "stored", "home")
    }

    @Test fun onlyAPairedAllowedProfileOfTheCurrentSignedInGatewayCanNotifyOrLog() = runTest {
        start()
        settings.update { it.copy(push4 = it.push4.withProfile(saved.url, "home", allowed = false).copy(pushLog = true)) }
        receive(relay(profile = "home"))
        receive(relay(event = "stale", issued = now - 86_400))
        receive(relay(event = "unknown", keys = pairing.copy(installKey = "other")))
        receive(relay(event = "unpaired", profile = "elsewhere"))
        gateways.save(other)
        receive(relay(event = "old"))
        gateways.select(saved.url)
        graph.get<PersistentCookiesStorage>().clear(Url(saved.url).host)
        receive(relay(event = "signed-out"))
        assertTrue(log.isEmpty())
        assertNone()
    }

    @Test fun aReplacedProposalCannotSubmitOrClearTheNewOne() = runTest {
        start()
        connect()
        receive(relay())
        val old = notice(Push4ConnectorReceiver.ID).actions.first()
        receive(relay("e2", text = "Second [proposal:9]"))
        tap(old)
        assertTrue(rpc.calls.isEmpty())
        assertEquals("Second [proposal:9]", notice(Push4ConnectorReceiver.ID).extras.getCharSequence(Notification.EXTRA_TEXT))
    }

    @Test fun aConnectorRetryCannotAnswerAProposalTwice() = runTest {
        start()
        connect()
        receive(relay())
        val approve = notice(Push4ConnectorReceiver.ID).actions.first()
        tap(approve)
        tap(approve)
        rpc.assertSent("work", "stored", "/proposal yes 7")
    }

    @Test fun aRetainedProposalDoesNotActAfterSwitchingEvenIfTheOldSocketIsStillUp() = runTest {
        start()
        connect()
        receive(relay())
        val approve = notice(Push4ConnectorReceiver.ID).actions.first()
        gateways.save(other)
        tap(approve)
        assertTrue(rpc.calls.isEmpty())
    }

    @Test fun anUnsealedSessionNeverRoutesATapOrOffersAProposal() = runTest {
        start()
        for (sealed in listOf(false, true)) {
            manager.cancelAll()
            receive(relay(event = "$sealed", sealed = sealed, session = null))
            val n = notice(Push4ConnectorReceiver.ID)
            if (!sealed) assertEquals(app.getString(R.string.push4_connector_content_free), n.extras.getCharSequence(Notification.EXTRA_TEXT))
            assertTrue(n.actions.isNullOrEmpty())
            assertFalse(shadowOf(n.contentIntent).savedIntent.hasExtra(ChatNotifications.EXTRA_OPEN_SESSION))
        }
    }

    @Test fun noProposalButtonsWhenTheProfileWasUnpairedBeforeTheTap() = runTest {
        start()
        connect()
        receive(relay())
        val approve = notice(Push4ConnectorReceiver.ID).actions.first()
        graph.get<Push4ConnectorStore>().forget(saved.url)
        tap(approve)
        assertTrue(rpc.calls.isEmpty())
    }

    @Test fun aHiddenPreviewCannotOfferBlindApproval() = runTest {
        start()
        settings.update { it.copy(notifyHideContent = true) }
        receive(relay())
        val n = notice(Push4ConnectorReceiver.ID)
        assertEquals(app.getString(R.string.notify3_hidden_text), n.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertTrue(n.actions.isNullOrEmpty())
    }

    @Test fun aRejectedProposalShowsAnErrorEvenWithGatewayStatusAlertsOff() = runTest {
        start()
        connect()
        rpc.refuse = true
        receive(relay())
        tap(notice(Push4ConnectorReceiver.ID).actions.first())
        assertEquals(listOf("session.resume"), rpc.calls.map { it.first })
        val error = notice(Push4ConnectorReceiver.ID)
        assertEquals(app.getString(R.string.push4_proposal_failed), error.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertTrue(error.actions.isNullOrEmpty())
    }

    @Test fun aBotAnswerOnlyAcknowledgesRepliesToItsOwnGatewayBotAndSession() = runTest {
        start()
        val book = graph.get<Push5ReplyBook>()
        book.sending("mine", saved.url, "work", "stored", "One")
        book.sending("other", other.url, "work", "stored", "Two")
        book.sending("home", saved.url, "home", "stored", "Three")
        receive(signed(bot))
        assertEquals(listOf("other", "home"), book.replies.value.filter { it.waiting }.map { it.id })
    }

    @Test fun anIncompleteBotMessageIsNotAnAcknowledgementForEveryProfile() = runTest {
        start()
        val book = graph.get<Push5ReplyBook>()
        book.sending("mine", saved.url, "work", "stored", "One")
        receive(signed(bot.copy(bot = null)))
        assertTrue(book.replies.value.single().waiting)
        assertNone()
    }

    @Test fun signedFailureNamesTheRightChatAndDoesNotExposeTheTypedText() = runTest {
        start()
        val book = graph.get<Push5ReplyBook>()
        book.sending("r1", saved.url, "work", "stored", "Not in a notice")
        receive(signed(PushMessage("status", now, "reply_status", requestId = "r1", status = "failed", reason = "not_open")))
        assertEquals(Push5PendingReply.State.Failed, book.replies.value.single().state)
        val error = notice(Push5Notices.ID)
        assertEquals(app.getString(R.string.push5_failed, app.getString(R.string.push5_reason_not_open)), error.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertTarget(error, "stored", "work")
    }

    private class FakeTransport : RpcTransport {
        val calls = mutableListOf<Pair<String, JsonObject>>()
        var refuse = false
        private val frames = Channel<String>(Channel.UNLIMITED).apply {
            trySend("""{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}""")
        }
        override val incoming = frames.receiveAsFlow()
        override suspend fun send(text: String) {
            val request = HermesJson.parseToJsonElement(text).jsonObject
            val id = request["id"] ?: return
            val method = request.getValue("method").jsonPrimitive.content
            if (method == "session.resume" || method == "prompt.submit") calls += method to request.getValue("params").jsonObject
            val reply = when {
                method == "session.resume" && refuse -> """"error":{"code":404,"message":"Gone"}"""
                method == "session.resume" -> """"result":{"session_id":"runtime"}"""
                else -> """"result":{}"""
            }
            frames.send("""{"jsonrpc":"2.0","id":$id,$reply}""")
        }
        override suspend fun close(code: Short, reason: String) = Unit
        fun assertSent(profile: String, session: String, text: String) {
            assertEquals(listOf("session.resume", "prompt.submit"), calls.map { it.first })
            assertEquals(profile, calls.first().second.getValue("profile").jsonPrimitive.content)
            assertEquals(session, calls.first().second.getValue("session_id").jsonPrimitive.content)
            assertEquals("runtime", calls.last().second.getValue("session_id").jsonPrimitive.content)
            assertEquals(text, calls.last().second.getValue("text").jsonPrimitive.content)
        }
    }
}
