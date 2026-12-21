package dev.hermeskotlin.core.sync5

import dev.hermeskotlin.core.chat.DraftStore
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.storage.InMemoryKeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Sync5DraftsTest {

    private fun rec(session: String, text: String, at: Long, device: String = "a", deleted: Boolean = false, profile: String? = null) =
        Sync5DraftRecord(profile, session, text, 0, at, device, deleted)

    @Test
    fun theNewerEditWinsPerChat() {
        val merged = Sync5DraftMerge.merge(
            local = listOf(rec("c1", "mine", 200), rec("c2", "old here", 100)),
            remote = listOf(rec("c1", "theirs", 150, "b"), rec("c2", "new there", 300, "b"), rec("c3", "only there", 120, "b")),
            now = 400,
        )
        assertEquals(mapOf("c1" to "mine", "c2" to "new there", "c3" to "only there"), merged.associate { it.session to it.text })
    }

    @Test
    fun onATieTheTombstoneWinsThenTheLargerDevice() {
        assertTrue(Sync5DraftMerge.newer(rec("c", "x", 5), rec("c", "", 5, "b", deleted = true)).deleted)
        assertEquals("b", Sync5DraftMerge.newer(rec("c", "x", 5, "a"), rec("c", "y", 5, "b")).device)
        assertEquals("b", Sync5DraftMerge.newer(rec("c", "y", 5, "b"), rec("c", "x", 5, "a")).device)
    }

    @Test
    fun oldTombstonesGoAndTheFileStaysSmall() {
        val now = Sync5DraftMerge.TOMBSTONE_MILLIS * 2
        val merged = Sync5DraftMerge.merge(listOf(rec("gone", "", 1, deleted = true), rec("fresh", "", now - 10, deleted = true)), emptyList(), now)
        assertEquals(listOf("fresh"), merged.map { it.session })
        val many = (1..400).map { rec("c$it", "t", it.toLong()) }
        val kept = Sync5DraftMerge.merge(many, emptyList(), 500)
        assertEquals(Sync5DraftMerge.MAX_RECORDS, kept.size)
        assertEquals("c400", kept.first().session)
    }

    @Test
    fun aChatsProfileKeepsItsRecordApart() {
        val merged = Sync5DraftMerge.merge(listOf(rec("c1", "default", 1)), listOf(rec("c1", "helper", 2, "b", profile = "helper")), 3)
        assertEquals(2, merged.size)
    }

    private class FakeRemote : Sync5DraftsRemote {
        var doc = Sync5DraftsDoc()
        var writes = 0
        override suspend fun read(gateway: GatewayUrl) = doc
        override suspend fun write(gateway: GatewayUrl, doc: Sync5DraftsDoc): Boolean {
            this.doc = doc
            writes++
            return true
        }
    }

    private val gateway = GatewayUrl.parse("https://gateway.fixture.example")

    private class Device(val drafts: DraftStore, val sync: Sync5DraftSync, val scope: CoroutineScope) {
        fun start() = sync.start(scope)
    }

    /** One device on [remote]'s file; [Device.start] once the test has set it up. No polling: each sync is driven. */
    private fun TestScope.device(remote: FakeRemote, id: String, clock: () -> Long): Device {
        val drafts = DraftStore(InMemoryKeyValueStore())
        val sync = Sync5DraftSync(
            drafts, remote, InMemoryKeyValueStore(), installId = { id }, enabled = { true }, enabledFlow = MutableStateFlow(true),
            connectedGateway = MutableStateFlow(gateway), clock = clock, debounceMillis = 1_000, pollMillis = 0,
        )
        return Device(drafts, sync, CoroutineScope(coroutineContext + Job()))
    }

    private suspend fun TestScope.using(vararg devices: Device, block: suspend () -> Unit) {
        try {
            block()
        } finally {
            devices.forEach { it.scope.cancel() }
        }
    }

    @Test
    fun aDraftTypedOnOneDeviceReachesTheOtherAndASentOneIsClearedEverywhere() = runTest {
        val remote = FakeRemote()
        var now = 1_000L
        val phone = device(remote, "phone") { now }
        val desk = device(remote, "desk") { now }
        using(phone, desk) {
            phone.start()
            desk.start()
            runCurrent()

            phone.drafts.set(gateway, "c1", "Book the train", null)
            runCurrent()
            advanceTimeBy(1_500)
            runCurrent()
            assertEquals(listOf("Book the train"), remote.doc.records.map { it.text })

            now = 2_000
            desk.sync.syncNow(gateway)
            assertEquals("Book the train", desk.drafts.get(gateway, "c1"))

            // Sent on the desktop: the composer empties, and the tombstone clears the phone's.
            now = 3_000
            desk.drafts.set(gateway, "c1", "", null)
            runCurrent()
            advanceTimeBy(1_500)
            runCurrent()
            assertTrue(remote.doc.records.single().deleted)
            phone.sync.syncNow(gateway)
            assertNull(phone.drafts.get(gateway, "c1"))
        }
    }

    @Test
    fun aDraftForTheChatBeingTypedInIsOfferedNotWrittenOver() = runTest {
        val remote = FakeRemote()
        remote.doc = Sync5DraftsDoc(records = listOf(Sync5DraftRecord(null, "c1", "From the laptop", 2, 500, "laptop")))
        val phone = device(remote, "phone") { 1_000 }
        using(phone) {
            var composer = "half a thought"
            phone.sync.open = Sync5OpenChat(gateway, null, "c1", typed = { composer }, files = { 0 }, put = { composer = it })
            phone.start()
            runCurrent()
            assertEquals("half a thought", composer)
            val offer = phone.sync.offer.value!!
            assertEquals("From the laptop", offer.text)
            assertEquals(2, offer.files)
            phone.sync.accept(offer)
            assertEquals("From the laptop", composer)
            // Its files stayed on the laptop: the note stays until dismissed.
            val note = phone.sync.offer.value!!
            assertNull(note.text)
            phone.sync.dismiss(note)
            assertNull(phone.sync.offer.value)
        }
    }

    @Test
    fun anEmptyComposerTakesTheDraftAtOnce() = runTest {
        val remote = FakeRemote()
        remote.doc = Sync5DraftsDoc(records = listOf(Sync5DraftRecord(null, "c1", "Pick up the parcel", 0, 500, "laptop")))
        val phone = device(remote, "phone") { 1_000 }
        using(phone) {
            var composer = ""
            phone.sync.open = Sync5OpenChat(gateway, null, "c1", typed = { composer }, files = { 0 }, put = { composer = it })
            phone.start()
            runCurrent()
            assertEquals("Pick up the parcel", composer)
            assertNull(phone.sync.offer.value)
        }
    }

    @Test
    fun aDraftTypedHereBeforeSharingIsNotWrittenOver() = runTest {
        val remote = FakeRemote()
        remote.doc = Sync5DraftsDoc(records = listOf(Sync5DraftRecord(null, "c1", "theirs", 0, 500, "laptop")))
        val phone = device(remote, "phone") { 1_000 }
        using(phone) {
            // Typed before sharing was on: no record of it.
            phone.drafts.set(gateway, "c1", "mine, unsent", null)
            phone.start()
            runCurrent()
            assertEquals("mine, unsent", phone.drafts.get(gateway, "c1"))
        }
    }

    @Test
    fun aNewChatsDraftStaysOnTheDevice() = runTest {
        val remote = FakeRemote()
        val phone = device(remote, "phone") { 1_000 }
        using(phone) {
            phone.start()
            runCurrent()
            phone.drafts.set(gateway, null, "not a chat yet", null)
            runCurrent()
            advanceTimeBy(1_500)
            runCurrent()
            assertTrue(remote.doc.records.isEmpty())
        }
    }
}
