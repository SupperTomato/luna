package dev.hermeskotlin.core.sync86

import dev.hermeskotlin.core.chat.AttachmentReader
import dev.hermeskotlin.core.chat.AttachmentSource
import dev.hermeskotlin.core.chat.ChatHost
import dev.hermeskotlin.core.chat.ChatSession
import dev.hermeskotlin.core.chat.OfflineOutbox
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.chats3.PrivateProfilesGuard
import dev.hermeskotlin.core.chats3.TemporaryChats
import dev.hermeskotlin.core.memorybots.IncognitoChats
import dev.hermeskotlin.core.memorybots.MemoryGuardApi
import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.json
import dev.hermeskotlin.core.rpc.param
import dev.hermeskotlin.core.sessions.SessionsApi
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.storage.KeyValueStore
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.io.encoding.Base64
import kotlin.test.*

class Transfers86Test {
    internal class Inbox(val session: String? = "stored") {
        private val scope = "a".repeat(64)
        private var item: JsonObject? = null
        var payload = ""
        var corrupt = false
        var old = false
        var marked = false
        var expires = 4_000_000_000L
        var publishUnavailable = false
        var losePublishReply = false
        var afterClaim: () -> Unit = {}
        val ops = mutableListOf<String>()

        suspend fun reply(engine: MockRequestHandleScope, request: HttpRequestData) = with(engine) {
            when (request.url.encodedPath) {
                "/api/plugins/kyllene-memory-guard/status" -> return@with json(
                    if (marked) """{"incognito":[{"session_id":"stored"}]}""" else "{}",
                )
                "/api/luna/transfers" -> Unit
                else -> return@with json("""{"messages":[]}""")
            }
            assertEquals("work", request.url.parameters["profile"])
            assertEquals(setOf("profile"), request.url.parameters.names())
            val fields = HermesJson.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
            fun value(key: String) = fields[key]?.jsonPrimitive?.contentOrNull
            assertEquals(session, value("session"))
            assertEquals(digest(FakeGateway.URL.value), value("gateway"))
            val op = value("op")!!
            ops += op
            if (old) return@with json("{}", HttpStatusCode.NotFound)
            if (op != "list") assertEquals(scope, value("scope"))
            fun state() = item?.get("state")?.jsonPrimitive?.content
            fun set(state: String) { item = JsonObject(item!! + ("state" to JsonPrimitive(state))) }
            if (op !in listOf("list", "prepare")) {
                assertEquals(value("revision"), item!!["revision"]!!.jsonPrimitive.content)
                assertEquals(value("id"), item!!["id"]!!.jsonPrimitive.content)
            }
            when (op) {
                "prepare" -> {
                    payload = value("payload")!!
                    assertEquals(value("revision"), digest(payload))
                    val data = HermesJson.parseToJsonElement(payload).jsonObject
                    if (data["kind"]?.jsonPrimitive?.content == "pending") {
                        assertEquals("out-${value("id")}", data["pendingId"]?.jsonPrimitive?.content)
                    }
                    val files = data.getValue("files").jsonArray
                    item = buildJsonObject {
                        put("id", value("id")); put("revision", value("revision")); put("state", "prepared")
                        put("kind", data.getValue("kind")); put("createdAt", data.getValue("createdAt"))
                        put("files", files.size); put("bytes", files.sumOf { it.jsonObject.getValue("size").jsonPrimitive.int })
                        put("expires", expires)
                    }
                }
                "publish" -> {
                    if (publishUnavailable) return@with json("{}", HttpStatusCode.ServiceUnavailable)
                    set("ready")
                    if (losePublishReply) return@with json("{}", HttpStatusCode.ServiceUnavailable)
                }
                "claim" -> {
                    if (state() != "ready") return@with json("{}", HttpStatusCode.Conflict)
                    set("claimed")
                    afterClaim()
                }
                "discard" -> { assertEquals(state(), value("expected")); set("deleted") }
                "list", "restore" -> Unit
                else -> error(op)
            }
            json(buildJsonObject {
                put("scope", scope); put("gateway", value("gateway")); put("profile", "work"); put("session", session)
                if (op == "list") putJsonArray("items") { if (state() in listOf("ready", "claimed")) add(item!!) }
                else put("item", item!!)
                if (op == "claim") put("nonce", value("nonce"))
                if (op == "restore") put("payload", if (corrupt) payload + " " else payload)
            }.toString())
        }
    }

    internal class Phone(
        val scope: TestScope, val inbox: Inbox, val store: KeyValueStore = InMemoryKeyValueStore(),
        spendSettings: SettingsStore? = null,
    ) {
        val gateway = FakeGateway(scope.backgroundScope, spendSettings = spendSettings).apply {
            ready = { FakeGateway.QUIET_READY }
            http = { inbox.reply(this, it) }
            answer = { call -> when (call.method) {
                "session.resume", "session.create" -> """{"session_id":"live","stored_session_id":"stored","running":false}"""
                "file.attach" -> """{"attached":true,"ref_text":"@file:note.pdf"}"""
                "image.attach_bytes" -> """{"attached":true,"path":"staged.png"}"""
                "prompt.submit" -> """{"status":"started"}"""
                else -> "{}"
            } }
        }
        val sessions = SessionsApi(gateway.client)
        val host = ChatHost(gateway.connection, sessions, scope.backgroundScope)
        val guard = MemoryGuardApi(gateway.client)
        val service = Transfers86(gateway.client, store, TemporaryChats(store, sessions, null), IncognitoChats(guard),
            PrivateProfilesGuard { emptyList() }, guard, StandardTestDispatcher(scope.testScheduler))
        val chat: ChatSession = host.open(FakeGateway.URL, inbox.session, null, profile = "work")
        fun desk() = service.open(host, chat, 123L) { true }
        suspend fun connect(): TransferDesk86 {
            gateway.start()
            if (inbox.session != null) chat.state.first { it.runtimeSessionId == "live" }
            return desk()
        }
    }

    private val photo = byteArrayOf(1, 2, 0, -1)
    private val pdf = "pdf bytes".encodeToByteArray()
    private val draft get() = TransferSource86("hello 🌙", listOf(
        OutgoingAttachment("local", "moon.png", "image/png", photo),
        OutgoingAttachment("local2", "note.pdf", "application/pdf", byteArrayOf(), source = AttachmentSource(pdf.size.toLong()) {
            object : AttachmentReader {
                var read = false
                override suspend fun read(buffer: ByteArray): Int {
                    if (read) return -1
                    read = true
                    pdf.copyInto(buffer)
                    return pdf.size
                }
                override fun close() = Unit
            }
        }),
    ))

    @Test fun twoPhonesRestoreBytesButOnlyOneCanSend() = runTest {
        val inbox = Inbox()
        val first = Phone(this, inbox)
        val second = Phone(this, inbox)
        val a = first.connect()
        val b = second.connect()
        assertTrue(inbox.ops.isEmpty())
        assertTrue(a.refresh().items.isEmpty())
        val ready = a.publish(draft) { true }
        val copy = b.restore(b.refresh().items.single())
        val original = a.restore(ready)
        assertEquals("hello 🌙", copy.text)
        assertContentEquals(photo, copy.attachments.first().bytes)
        assertContentEquals(pdf, copy.attachments.last().bytes)
        assertEquals("note.pdf", copy.files.last().name)
        val phones = listOf(first, second)
        assertTrue(phones.all { it.gateway.sent("prompt.submit").isEmpty() && it.gateway.sent("image.attach_bytes").isEmpty() })
        val one = async { runCatching { a.send(original) } }
        val two = async { runCatching { b.send(copy) } }
        val results = listOf(one.await(), two.await())
        assertEquals(1, results.count { it.getOrNull() == SendOutcome.Sent })
        assertEquals(1, results.count { it.exceptionOrNull() is TransferFailure86 })
        assertEquals(1, phones.sumOf { it.gateway.sent("prompt.submit").size })
        val winner = phones.single { it.gateway.sent("prompt.submit").isNotEmpty() }.gateway
        assertEquals(Base64.encode(photo), winner.sent("image.attach_bytes").single().param("content_base64"))
        assertEquals("data:application/pdf;base64,${Base64.encode(pdf)}", winner.sent("file.attach").single().param("data_url"))
        assertTrue(winner.sent("prompt.submit").single().param("text")!!.contains("hello 🌙"))
    }

    @Test fun offlinePendingIsPausedThenMovedNotAutoSubmittedEvenInNewChat() = runTest {
        val inbox = Inbox(session = null)
        val phone = Phone(this, inbox)
        val settings = SettingsStore(phone.store, backgroundScope)
        settings.settings.first { it != null }
        val outbox = OfflineOutbox(phone.store, phone.gateway.connection, phone.host, settings, backgroundScope) { 42L }
        outbox.start()
        assertTrue(outbox.offer(phone.chat, "queued"))
        assertTrue(outbox.pauseForTransfer(phone.chat, outbox.waitingFor(phone.chat).single()))
        val held = outbox.waitingFor(phone.chat).single()
        val desk = phone.connect()
        desk.refresh()
        desk.publish(TransferSource86(held.text, emptyList(), held)) { outbox.takeForTransfer(phone.chat, held) }
        assertTrue(outbox.entries.value.isEmpty())
        val second = Phone(this, inbox)
        val other = second.connect()
        val review = other.restore(other.refresh().items.single())
        assertEquals(held.id, review.pendingId)
        assertEquals(42L, review.item.createdAt)
        assertEquals("queued", review.text)
        assertTrue(second.gateway.sent("session.create").isEmpty())
        assertTrue(phone.gateway.sent("prompt.submit").isEmpty())
        assertEquals(SendOutcome.Sent, other.send(review))
        assertEquals("queued", second.gateway.sent("prompt.submit").single().param("text"))
    }

    @Test fun editRaceMissingEndpointIncognitoAndBadDataLeaveDraftAlone() = runTest {
        val inbox = Inbox()
        val phone = Phone(this, inbox)
        val desk = phone.connect()
        phone.service.incognito.arm(123, true)
        assertFailsWith<TransferFailure86> { desk.refresh() }
        phone.service.incognito.arm(123, false)
        phone.service.temporary.arm(123, true)
        assertFailsWith<TransferFailure86> { desk.refresh() }
        phone.service.temporary.arm(123, false)
        inbox.marked = true
        assertFailsWith<TransferFailure86> { desk.refresh() }
        assertTrue(inbox.ops.isEmpty())
        inbox.marked = false
        inbox.old = true
        assertEquals(TransferFailure86.Reason.Unsupported, assertFailsWith<TransferFailure86> { desk.refresh() }.reason)
        inbox.old = false
        desk.refresh()
        val invalid = OutgoingAttachment("id", "../x", "text/plain", photo)
        val huge = OutgoingAttachment("id", "x", "text/plain", photo, source = AttachmentSource(4_000_001) { error("opened") })
        for (file in listOf(invalid, huge)) {
            assertFailsWith<TransferFailure86> { desk.publish(TransferSource86("", listOf(file))) { error("retired") } }
        }
        assertFailsWith<TransferFailure86> { desk.publish(draft) { false } }
        assertTrue(desk.refresh().items.isEmpty())
        assertFalse("publish" in inbox.ops)
        val item = desk.publish(draft) { true }
        inbox.corrupt = true
        assertFailsWith<TransferFailure86> { desk.restore(item) }
        inbox.corrupt = false
        desk.discard(item)
        assertFailsWith<TransferFailure86> { desk.restore(item) }
        assertTrue(phone.gateway.sent("prompt.submit").isEmpty())
    }

    @Test fun lostActivationResumesByReceiptButLostClaimNeverReplays() = runTest {
        val inbox = Inbox()
        val phone = Phone(this, inbox)
        val desk = phone.connect()
        desk.refresh()
        inbox.publishUnavailable = true
        assertFailsWith<TransferFailure86> { desk.publish(draft) { true } }
        inbox.publishUnavailable = false
        val again = phone.desk()
        val item = again.finish(assertNotNull(again.refresh().unfinished))
        assertEquals(1, inbox.ops.count { it == "prepare" })
        val review = again.restore(item)
        inbox.afterClaim = { phone.host.invalidateOwner() }
        assertFailsWith<TransferFailure86> { again.send(review) }
        assertTrue(phone.gateway.sent("image.attach_bytes").isEmpty())
        val other = Phone(this, inbox).connect()
        val taken = other.restore(other.refresh().items.single())
        assertEquals("claimed", taken.item.state)
        assertFailsWith<TransferFailure86> { other.send(taken) }
        assertEquals(1, inbox.ops.count { it == "claim" })
    }
}
