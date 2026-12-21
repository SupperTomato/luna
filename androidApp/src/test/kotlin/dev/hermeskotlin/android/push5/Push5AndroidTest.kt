package dev.hermeskotlin.android.push5

import android.app.Application
import android.content.Context
import dev.hermeskotlin.core.push.PushMessage
import dev.hermeskotlin.core.push5.Push5PendingReply
import dev.hermeskotlin.core.push5.Push5ReplyBook
import dev.hermeskotlin.core.push5.Push5ReplyFailure
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = Application::class)
class Push5AndroidTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theSavedListHoldsNoWords() {
        val persistence = Push5PrefsPersistence(context)
        var clock = 1_800_000_000L
        val book = Push5ReplyBook(persistence) { clock }
        book.sending("r1", "https://hermes.fixture.example", "work", "ses_1", "a private sentence")
        book.posted("r1", ok = true)
        val raw = context.getSharedPreferences(Push5PrefsPersistence.PREFS, Context.MODE_PRIVATE).all.values.joinToString()
        assertTrue(raw.contains("r1"))
        assertFalse(raw, raw.contains("private"))
        // After a restart the reply is still known, as sent and waiting, without its words.
        clock += 60
        val again = Push5ReplyBook(Push5PrefsPersistence(context)) { clock }.replies.value.single()
        assertEquals(Push5PendingReply.State.Sent, again.state)
        assertNull(again.text)
    }

    @Test
    fun everyFailureHasItsOwnWords() {
        val said = Push5ReplyFailure.entries.map { context.getString(Push5Notices.reason(it)) }
        assertEquals(said.size, said.toSet().size)
        assertTrue(said.all { it.isNotBlank() })
    }

    @Test
    fun withoutItsPiecesTheUsualPathIsLeftAlone(): Unit = runBlocking {
        // No Koin graph (or one without push5's pieces): Reply takes the usual way, and push messages pass on.
        if (GlobalContext.getOrNull() == null) {
            assertFalse(Push5OfflineReplies.replied("work", "ses_1", "hello"))
            assertFalse(Push5Status.heard(PushMessage(id = "m", ts = 1, type = "reply_status", requestId = "r1"), null))
        }
    }
}
