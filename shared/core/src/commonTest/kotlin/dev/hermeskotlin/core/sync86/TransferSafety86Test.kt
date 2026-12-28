package dev.hermeskotlin.core.sync86

import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.chat.OfflineOutbox
import dev.hermeskotlin.core.chat.OutgoingAttachment
import dev.hermeskotlin.core.chat.SendOutcome
import dev.hermeskotlin.core.connection.ConnectionState
import dev.hermeskotlin.core.rpc.FakeGateway
import dev.hermeskotlin.core.rpc.event
import dev.hermeskotlin.core.rpc.spendAccount
import dev.hermeskotlin.core.settings.SettingsStore
import dev.hermeskotlin.core.settings.spendKey
import dev.hermeskotlin.core.settings.withSpendLimit
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import dev.hermeskotlin.core.storage.KeyValueStore
import dev.hermeskotlin.core.sync86.Transfers86Test.Inbox
import dev.hermeskotlin.core.sync86.Transfers86Test.Phone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class TransferSafety86Test {
    private val account = "a".repeat(64)
    private val key = spendKey(FakeGateway.URL, "work")
    private val draft = TransferSource86("unsent note", listOf(
        OutgoingAttachment("local", "note.pdf", "application/pdf", byteArrayOf(5, 4, 3)),
    ))

    private fun Phone.signIn(asAccount: String) {
        gateway.ready = { event("gateway.ready", payload = """{"session_authority":true,"spend_account_v1":"$asAccount"}""") }
    }

    @Test fun protectedHoldIsNeverPackedOrPreparedUnderAnotherAccountOrItsOwn() = runTest {
        for (signedIn in listOf("b".repeat(64), account)) {
            val settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
            settings.settings.first { it != null }
            settings.update { it.withSpendLimit(key, account, 42) }
            val inbox = Inbox(session = null)
            val phone = Phone(this, inbox, spendSettings = settings)
            val outbox = OfflineOutbox(phone.store, phone.gateway.connection, phone.host, settings, backgroundScope)
            phone.signIn(account)
            phone.connect()
            phone.gateway.connection.stop()
            assertTrue(outbox.offer(phone.chat, "account A"))
            // Also guard a paused snapshot from a client that allowed pausing protected rows.
            val held = outbox.entries.value.single().copy(pausedForTransfer = true, reviewOnly = true)
            assertEquals(account, held.spendAccount)
            phone.signIn(signedIn)
            val desk = phone.connect()
            val socket = assertIs<ConnectionState.Connected>(phone.gateway.connection.state.value)
            assertEquals(signedIn, socket.ready.spendAccount())
            desk.refresh()
            val source = TransferSource86(held.text, emptyList(), held)
            var retired = false
            assertFailsWith<TransferFailure86> { desk.publish(source) { retired = true; true } }
            assertEquals(listOf("list"), inbox.ops)
            assertFalse(retired)
            assertFailsWith<TransferFailure86> { source.pack(42) }
        }
    }

    @Test fun protectedFilesStayReadyAndAnExplicitRetryCanStillClaim() = runTest {
        val settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
        val inbox = Inbox(session = null)
        val phone = Phone(this, inbox, spendSettings = settings)
        phone.signIn(account)
        val desk = phone.connect()
        desk.refresh()
        val review = desk.restore(desk.publish(draft) { true })
        settings.update { it.withSpendLimit(key, account, 42) }
        assertEquals(SendOutcome.NotSent, desk.send(review))
        assertFalse("claim" in inbox.ops)
        assertTrue(phone.chat.state.value.error.orEmpty().contains("Insights"))
        phone.assertNoSend()
        settings.update { it.withSpendLimit(key, account, null) }
        assertEquals(SendOutcome.Sent, desk.send(review))
        assertEquals(1, inbox.ops.count { it == "claim" })
        assertEquals(1, phone.gateway.sent("prompt.submit").size)
    }

    @Test fun protectionEnabledDuringClaimStillStopsDispatch() = runTest {
        val settings = SettingsStore(InMemoryKeyValueStore(), backgroundScope)
        val inbox = Inbox(session = null)
        val phone = Phone(this, inbox, spendSettings = settings)
        phone.signIn(account)
        val desk = phone.connect()
        desk.refresh()
        val review = desk.restore(desk.publish(draft) { true })
        inbox.afterClaim = { settings.update { it.withSpendLimit(key, account, 42) } }
        assertEquals(SendOutcome.NotSent, desk.send(review))
        assertEquals(1, inbox.ops.count { it == "claim" })
        phone.assertNoSend()
        assertFailsWith<TransferFailure86> { desk.send(review) }
    }

    private fun Phone.assertNoSend() {
        for (call in listOf("session.create", "file.attach", "image.attach_bytes", "prompt.submit")) {
            assertTrue(gateway.sent(call).isEmpty(), call)
        }
    }

    private class Disk(private val values: MutableMap<String, String> = mutableMapOf()) : KeyValueStore {
        var failAt = 0
        var beforeQueueRemoval: (() -> Unit)? = null
        private var receiptWrites = 0
        fun snapshot() = Disk(values.toMutableMap())
        override suspend fun get(key: String) = values[key]
        override suspend fun remove(key: String) {
            if (key == "offline_outbox") beforeQueueRemoval?.invoke()
            values.remove(key)
        }
        override suspend fun put(key: String, value: String) {
            if (key.startsWith("luna.transfer86.") && ++receiptWrites == failAt) error("journal write failed")
            values[key] = value
        }
    }

    @Test fun anExpiredPreparationNeverRetiresTheOnlyUsableCopy() = runTest {
        val inbox = Inbox().apply { expires = 1 }
        val phone = Phone(this, inbox)
        val desk = phone.connect()
        desk.refresh()
        var retired = false
        assertFailsWith<TransferFailure86> { desk.publish(draft) { retired = true; true } }
        assertFalse(retired)
        assertFalse("publish" in inbox.ops)
        assertNull(desk.refresh().unfinished)
    }

    @Test fun firstJournalFailureNeverRetiresOrPublishes() = runTest {
        val disk = Disk().apply { failAt = 1 }
        val inbox = Inbox()
        val phone = Phone(this, inbox, disk)
        val desk = phone.connect()
        desk.refresh()
        var retired = false
        assertFailsWith<IllegalStateException> { desk.publish(draft) { retired = true; true } }
        assertFalse(retired)
        assertNull(desk.refresh().unfinished)
        assertFalse("publish" in inbox.ops)
        phone.assertNoSend()
    }

    @Test fun draftCrashBeforeRetirementKeepsLocalButFailedSecondWriteRecoversExactFilesOnRestart() = runTest {
        val disk = Disk().apply { failAt = 2 }
        val inbox = Inbox()
        val phone = Phone(this, inbox, disk)
        val drafts = DraftStore(disk)
        drafts.set(FakeGateway.URL, inbox.session, draft.text, "work")
        val desk = phone.connect()
        desk.refresh()
        lateinit var before: Disk
        assertFailsWith<IllegalStateException> {
            desk.publish(draft) {
                before = disk.snapshot()
                drafts.retireTransfer86(FakeGateway.URL, inbox.session, "work", draft.text)
            }
        }
        assertNull(DraftStore(disk).get(FakeGateway.URL, inbox.session, "work"))
        val intact = Phone(this, inbox, before)
        assertNull(intact.connect().refresh().unfinished)
        assertEquals(draft.text, DraftStore(before).get(FakeGateway.URL, inbox.session, "work"))
        val resumed = Phone(this, inbox, disk.snapshot())
        val again = resumed.connect()
        val item = assertNotNull(again.refresh().unfinished)
        assertEquals(digest(inbox.payload), item.revision)
        assertFalse("publish" in inbox.ops)
        val review = again.restore(again.finish(item))
        assertEquals(draft.text, review.text)
        assertContentEquals(draft.files.single().bytes, review.attachments.single().bytes)
        assertEquals(1, inbox.ops.count { it == "prepare" })
        for (device in listOf(phone, intact, resumed)) device.assertNoSend()
    }

    private suspend fun TestScope.outbox(phone: Phone): OfflineOutbox {
        val settings = SettingsStore(phone.store, backgroundScope)
        settings.settings.first { it != null }
        return OfflineOutbox(phone.store, phone.gateway.connection, phone.host, settings, backgroundScope) { 42L }
            .also { it.start() }
    }

    @Test fun outboxCrashOnlyOffersFinishOnTheRetiredSideOfTheWrite() = runTest {
        val disk = Disk()
        val inbox = Inbox(session = null)
        val phone = Phone(this, inbox, disk)
        val box = outbox(phone)
        assertTrue(box.offer(phone.chat, "hold me"))
        assertTrue(box.pauseForTransfer(phone.chat, box.waitingFor(phone.chat).single()))
        val held = box.waitingFor(phone.chat).single()
        val desk = phone.connect()
        desk.refresh()
        lateinit var before: Disk
        lateinit var taking: Disk
        lateinit var after: Disk
        disk.beforeQueueRemoval = { taking = disk.snapshot() }
        inbox.publishUnavailable = true
        assertFailsWith<TransferFailure86> {
            desk.publish(TransferSource86(held.text, emptyList(), held)) {
                before = disk.snapshot()
                assertTrue(box.takeForTransfer(phone.chat, held))
                after = disk.snapshot()
                true
            }
        }
        inbox.publishUnavailable = false
        val untouched = Phone(this, inbox, before)
        assertNull(untouched.connect().refresh().unfinished)
        val intact = Phone(this, inbox, taking.snapshot())
        val waiting = outbox(intact)
        assertNull(intact.connect().refresh().unfinished)
        assertEquals(held.id, waiting.waitingFor(intact.chat).single().id)
        val edited = Phone(this, inbox, taking)
        val editing = outbox(edited)
        val editDesk = edited.connect()
        assertEquals(held.text, editing.withdraw(held.id))
        assertNull(editDesk.refresh().unfinished, "Taking it back into the composer is not a transfer")
        val resumed = Phone(this, inbox, after)
        val retired = outbox(resumed)
        val again = resumed.connect()
        val item = assertNotNull(again.refresh().unfinished)
        assertTrue(retired.entries.value.isEmpty())
        assertEquals(held.id, "out-${item.id}")
        assertEquals(digest(inbox.payload), item.revision)
        assertEquals(1, inbox.ops.count { it == "publish" })
        val review = again.restore(again.finish(item))
        assertEquals(held.id, review.pendingId)
        assertEquals(held.text, review.text)
        assertEquals(1, inbox.ops.count { it == "prepare" })
        for (device in listOf(phone, untouched, intact, edited, resumed)) device.assertNoSend()
    }

    @Test fun activationCommittedButReplyLostIsListedOnceNotOfferedForAnotherPublish() = runTest {
        val disk = Disk()
        val inbox = Inbox().apply { losePublishReply = true }
        val phone = Phone(this, inbox, disk)
        val desk = phone.connect()
        desk.refresh()
        assertFailsWith<TransferFailure86> { desk.publish(draft) { true } }
        val resumed = Phone(this, inbox, disk.snapshot())
        val again = resumed.connect()
        val list = again.refresh()
        assertNull(list.unfinished)
        assertEquals(draft.text, again.restore(list.items.single()).text)
        assertFailsWith<TransferFailure86> { again.finish(list.items.single()) }
        assertEquals(1, inbox.ops.count { it == "publish" })
        resumed.assertNoSend()
    }
}
