package dev.hermeskotlin.core.push5

import dev.hermeskotlin.core.push4.Push4Settings
import dev.hermeskotlin.core.settings.AppSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Push5RepliesTest {
    private var clock = 1_800_000_000L
    private val gateway = "https://hermes.fixture.example"

    private fun book(persistence: Push5ReplyPersistence = Push5MemoryPersistence()) = Push5ReplyBook(persistence) { clock }

    @Test
    fun offByDefault() {
        assertFalse(Push4Settings().offlineReplies)
        assertFalse(AppSettings().push4.offlineReplies)
    }

    @Test
    fun theConnectionWinsWheneverItIsUp() {
        assertEquals(Push5Route.Direct, push5Route(connected = true, offlineReplies = true, pinned = true))
        assertEquals(Push5Route.Direct, push5Route(connected = true, offlineReplies = false, pinned = false))
        assertEquals(Push5Route.Sealed, push5Route(connected = false, offlineReplies = true, pinned = true))
        // Off, or no pinned gateway to seal to: the usual path, which waits for the gateway.
        assertEquals(Push5Route.Unavailable, push5Route(connected = false, offlineReplies = false, pinned = true))
        assertEquals(Push5Route.Unavailable, push5Route(connected = false, offlineReplies = true, pinned = false))
    }

    @Test
    fun textIsTrimmedAndCapped() {
        assertEquals("on my way", Push5Reply.clean("  on my way \n"))
        assertNull(Push5Reply.clean("   "))
        assertNull(Push5Reply.clean(null))
        assertEquals(1000, Push5Reply.clean("a".repeat(1000))?.length)
        assertNull(Push5Reply.clean("a".repeat(1001)))
        // 700 three-byte characters are under the character cap but over the byte cap.
        assertNull(Push5Reply.clean("界".repeat(700)))
        assertTrue(Push5Reply.fits("界".repeat(666)))
    }

    @Test
    fun aReplyWaitsThenIsDeliveredByTheGatewaysWord() {
        val book = book()
        book.sending("r1", gateway, "work", "ses_1", "Ship it")
        assertEquals(Push5PendingReply.State.Sending, book.replies.value.single().state)
        book.posted("r1", ok = true)
        val sent = book.forSession("ses_1").single()
        assertEquals(Push5PendingReply.State.Sent, sent.state)
        assertTrue(sent.waiting)
        assertEquals("Ship it", sent.text)
        assertTrue(book.status("r1", gateway, Push5Reply.STATUS_QUEUED, null))
        assertEquals(Push5PendingReply.State.Delivered, book.replies.value.single().state)
        // Delivered: the chat shows it as the user's own message, so the note goes.
        assertTrue(book.forSession("ses_1").isEmpty())
    }

    @Test
    fun aRefusalSaysWhy() {
        val book = book()
        book.sending("r1", gateway, "work", "ses_1", "Ship it")
        book.posted("r1", ok = true)
        assertTrue(book.status("r1", gateway, Push5Reply.STATUS_FAILED, "not_open"))
        val failed = book.forSession("ses_1").single()
        assertEquals(Push5PendingReply.State.Failed, failed.state)
        assertEquals(Push5ReplyFailure.NotOpen, failed.failure)
        assertEquals(Push5ReplyFailure.Other, Push5ReplyFailure.fromWire("something new"))
        assertEquals(Push5ReplyFailure.Other, Push5ReplyFailure.fromWire(null))
    }

    @Test
    fun aStatusFromAnotherGatewayOrForAnUnknownReplyChangesNothing() {
        val book = book()
        book.sending("r1", gateway, "work", "ses_1", "Ship it")
        book.posted("r1", ok = true)
        assertFalse(book.status("r1", "https://other.fixture.example", Push5Reply.STATUS_QUEUED, null))
        assertFalse(book.status("nope", gateway, Push5Reply.STATUS_QUEUED, null))
        assertEquals(Push5PendingReply.State.Sent, book.replies.value.single().state)
        // Once delivered, a late failure can't undo it.
        book.status("r1", gateway, Push5Reply.STATUS_QUEUED, null)
        assertFalse(book.status("r1", gateway, Push5Reply.STATUS_FAILED, "rate"))
        assertEquals(Push5PendingReply.State.Delivered, book.replies.value.single().state)
    }

    @Test
    fun aPostThatFailedIsFailedAtOnce() {
        val book = book()
        book.sending("r1", gateway, "work", "ses_1", "Ship it")
        book.posted("r1", ok = false)
        assertEquals(Push5ReplyFailure.Post, book.forSession("ses_1").single().failure)
    }

    @Test
    fun theBotsAnswerMeansItsWaitingRepliesArrived() {
        val book = book()
        book.sending("r1", gateway, "work", "ses_1", "one")
        book.posted("r1", ok = true)
        book.sending("r2", gateway, "work", "ses_2", "two")
        book.posted("r2", ok = true)
        book.answered("work", "ses_1")
        assertEquals(Push5PendingReply.State.Delivered, book.replies.value.first { it.id == "r1" }.state)
        assertEquals(Push5PendingReply.State.Sent, book.replies.value.first { it.id == "r2" }.state)
        // Another bot's message in that chat id isn't this bot's answer.
        book.answered("research", "ses_2")
        assertEquals(Push5PendingReply.State.Sent, book.replies.value.first { it.id == "r2" }.state)
    }

    @Test
    fun aReplyNobodyAnswersFailsAfterItsWindowAndOldOnesGo() {
        val book = book()
        book.sending("r1", gateway, "work", "ses_1", "Ship it")
        book.posted("r1", ok = true)
        clock += Push5Reply.ANSWER_WAIT_SECONDS
        book.expire()
        assertTrue(book.forSession("ses_1").single().waiting)
        clock += 1
        book.expire()
        assertEquals(Push5ReplyFailure.NoAnswer, book.forSession("ses_1").single().failure)
        clock += Push5Reply.KEEP_SECONDS + 1
        book.expire()
        assertTrue(book.replies.value.isEmpty())
    }

    @Test
    fun dismissRemovesOne() {
        val book = book()
        book.sending("r1", gateway, "work", "ses_1", "a")
        book.sending("r2", gateway, "work", "ses_1", "b")
        book.dismiss("r1")
        assertEquals(listOf("r2"), book.replies.value.map { it.id })
        assertTrue(book.forSession(null).isEmpty())
    }

    @Test
    fun whatIsSavedNeverHoldsTheWords() {
        val saved = mutableListOf<List<Push5PendingReply>>()
        val persistence = object : Push5ReplyPersistence {
            override fun load() = saved.lastOrNull().orEmpty()
            override fun save(replies: List<Push5PendingReply>) {
                saved += replies
            }
        }
        val book = book(persistence)
        book.sending("r1", gateway, "work", "ses_1", "a private sentence")
        book.posted("r1", ok = true)
        // The book's own copy has the words for the open chat; the storage never gets them.
        assertEquals("a private sentence", book.replies.value.single().text)
        assertTrue(saved.isNotEmpty() && saved.all { list -> list.all { it.text == null } })
        // A fresh book (a restart) knows the reply but not its words.
        val restarted = Push5ReplyBook(persistence) { clock }
        val again = restarted.replies.value.single()
        assertEquals("r1", again.id)
        assertEquals(Push5PendingReply.State.Sent, again.state)
        assertNull(again.text)
        // The serialized form has no text field at all (it is @Transient).
        val json = dev.hermeskotlin.core.network.HermesJson.encodeToString(Push5PendingReply.serializer(), book.replies.value.single())
        assertFalse(json.contains("private"), json)
    }

    @Test
    fun theGatewaysAnswerSaysWhatIsMissing() {
        assertEquals(Push5GatewayGap.Unknown, Push5Gateway.gap(asked = false, output = null))
        // No plugin, or an older one that answers with its usage line.
        assertEquals(Push5GatewayGap.Plugin, Push5Gateway.gap(asked = true, output = null))
        assertEquals(Push5GatewayGap.Plugin, Push5Gateway.gap(asked = true, output = """{"ok":false,"error":"usage: /herald-push info"}"""))
        assertEquals(Push5GatewayGap.Plugin, Push5Gateway.gap(asked = true, output = "not json"))
        assertEquals(Push5GatewayGap.Reader, Push5Gateway.gap(asked = true, output = """{"ok":true,"on":true,"reading":false,"injection":["default"]}"""))
        assertEquals(Push5GatewayGap.Injection, Push5Gateway.gap(asked = true, output = """{"ok":true,"on":true,"reading":true,"injection":[]}"""))
        assertEquals(Push5GatewayGap.None, Push5Gateway.gap(asked = true, output = """{"ok":true,"on":true,"reading":true,"injection":["default"],"extra":1}"""))
    }
}
