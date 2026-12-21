package dev.hermeskotlin.core.sync5

import dev.hermeskotlin.core.network.HermesJson
import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.sessions.SessionSummary
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Sync5ClearTest {

    private fun clear(kind: String?, sessions: List<String> = emptyList(), request: String? = null, room: String? = null) =
        PushMessage(id = "m1", ts = 1_700_000_000, type = PushMessage.CLEAR, kind = kind, sessionIds = sessions, requestId = request, room = room)

    @Test
    fun aClearIsReadFromThePushThatCarriesIt() {
        val json = """{"id":"x","ts":1,"type":"clear","kind":"completion","session_ids":["s-1","s-2"],"profile":"helper"}"""
        val message = HermesJson.decodeFromString(PushMessage.serializer(), json)
        val signal = Sync5ClearSignal.parse(message)
        assertEquals(Sync5ClearSignal(Sync5ClearKind.Completion, listOf("s-1", "s-2"), profile = "helper"), signal)
    }

    @Test
    fun aMalformedClearMatchesNothing() {
        assertNull(Sync5ClearSignal.parse(clear("later", listOf("s-1"))), "unknown kind")
        assertNull(Sync5ClearSignal.parse(clear(null, listOf("s-1"))), "no kind")
        assertNull(Sync5ClearSignal.parse(clear("completion", (1..17).map { "s-$it" })), "more than 16 chats")
        assertNull(Sync5ClearSignal.parse(clear("completion", listOf("bad id with spaces"))), "not an id")
        assertNull(Sync5ClearSignal.parse(clear("completion")), "names nothing")
        assertNull(Sync5ClearSignal.parse(clear("completion", request = "r-1")), "a finished reply is never a request's")
        assertNull(Sync5ClearSignal.parse(clear("waiting", request = "../x")), "request id isn't one")
        assertNull(Sync5ClearSignal.parse(clear("completion", listOf("s-1")).copy(type = PushMessage.BOT_MESSAGE)), "not a clear")
    }

    @Test
    fun aCompletionClearsTheRepliesOfTheChatsItNames() {
        val signal = Sync5ClearSignal.parse(clear("completion", listOf("s-1")))!!
        assertTrue(Sync5ClearRules.matches(signal, Sync5Notice.Reply("s-1", null, 0)))
        assertFalse(Sync5ClearRules.matches(signal, Sync5Notice.Reply("s-2", null, 0)))
        assertFalse(Sync5ClearRules.matches(signal, Sync5Notice.Request("r-1", "s-1", null)), "a reply's clear leaves the chat's waiting question")
    }

    @Test
    fun aWaitingClearTakesTheRequestItNamesOrEveryRequestOfItsChats() {
        val one = Sync5ClearSignal.parse(clear("waiting", listOf("s-1"), request = "r-1"))!!
        assertTrue(Sync5ClearRules.matches(one, Sync5Notice.Request("r-1", null, null)))
        assertFalse(Sync5ClearRules.matches(one, Sync5Notice.Request("r-2", "s-1", null)))
        assertFalse(Sync5ClearRules.matches(one, Sync5Notice.Reply("s-1", null, 0)))
        val chat = Sync5ClearSignal.parse(clear("waiting", listOf("s-1")))!!
        assertTrue(Sync5ClearRules.matches(chat, Sync5Notice.Request("r-2", "s-1", null)))
        assertFalse(Sync5ClearRules.matches(chat, Sync5Notice.Request("r-3", null, null)), "a request of an unknown chat stays")
    }

    @Test
    fun aRoomsLinesGoWithItsCompletion() {
        val signal = Sync5ClearSignal.parse(clear("completion", room = "room-1"))!!
        assertTrue(Sync5ClearRules.matches(signal, Sync5Notice.Room("room-1")))
        assertFalse(Sync5ClearRules.matches(signal, Sync5Notice.Room("room-2")))
    }

    private fun row(id: String, active: Double?, readAt: Double?, unread: Boolean = false, lineage: List<String>? = null) =
        SessionSummary(id = id, lastActive = active, lastReadAt = readAt, unread = unread, lineageIds = lineage)

    @Test
    fun onlyAWatermarkPastTheLastActivityCountsAsReadElsewhere() {
        assertTrue(Sync5ClearRules.readElsewhere(row("a", active = 100.0, readAt = 100.0)))
        assertTrue(Sync5ClearRules.readElsewhere(row("a", active = 100.0, readAt = 130.0)))
        assertFalse(Sync5ClearRules.readElsewhere(row("a", active = 130.0, readAt = 100.0)), "activity after the read")
        assertFalse(Sync5ClearRules.readElsewhere(row("a", active = 100.0, readAt = null)), "an untracked chat says nothing")
        assertFalse(Sync5ClearRules.readElsewhere(row("a", active = 100.0, readAt = 0.0)), "zero is a mark-unread")
        assertFalse(Sync5ClearRules.readElsewhere(row("a", active = 100.0, readAt = 130.0, unread = true)), "the gateway says unread")
        assertFalse(Sync5ClearRules.readElsewhere(row("a", active = null, readAt = 130.0)), "no activity known")
    }

    @Test
    fun repliesReadAreFoundByProfileAndByTheirChatsLineage() {
        val shown = listOf(
            Sync5Notice.Reply("a", null, 0),
            Sync5Notice.Reply("old-b", null, 0),
            Sync5Notice.Reply("c", null, 0),
            Sync5Notice.Reply("a", "helper", 0),
            Sync5Notice.Request("r-1", "a", null),
        )
        val lists = mapOf<String?, List<SessionSummary>>(
            null to listOf(row("a", 10.0, 12.0), row("b", 10.0, 12.0, lineage = listOf("old-b", "b")), row("c", 20.0, 12.0)),
            // The helper profile's list wasn't read: its notification stays.
        )
        val read = Sync5ClearRules.repliesRead(shown, lists)
        assertEquals(listOf(Sync5Notice.Reply("a", null, 0), Sync5Notice.Reply("old-b", null, 0)), read)
    }

    @Test
    fun aRequestGoesOnlyWhenItsChatIsFollowedAndItNoLongerWaits() {
        val shown = listOf(
            Sync5Notice.Request("r-1", "a", null),
            Sync5Notice.Request("r-2", "a", null),
            Sync5Notice.Request("r-3", "b", null),
            Sync5Notice.Request("r-4", null, null),
        )
        val gone = Sync5ClearRules.requestsGone(shown, tracked = setOf("a"), waiting = setOf("r-2"))
        assertEquals(listOf(Sync5Notice.Request("r-1", "a", null)), gone)
    }

    @Test
    fun theReportCarriesIdsOnly() {
        val body = HermesJson.parseToJsonElement(Sync5ReadReporter.body(Sync5ClearKind.Completion, (1..20).map { "s-$it" }, "helper")).jsonObject
        assertEquals(setOf("kind", "session_ids", "profile"), body.keys)
        assertEquals("completion", body["kind"]!!.jsonPrimitive.content)
        assertEquals(16, (body["session_ids"] as JsonArray).size)
        assertEquals("s-1", body["session_ids"]!!.jsonArray.first().jsonPrimitive.content)
    }
}
