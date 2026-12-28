package dev.hermeskotlin.ui.scratch

import dev.hermeskotlin.core.auth.AuthUser
import dev.hermeskotlin.core.auth.SignInGate
import dev.hermeskotlin.core.gateway.GatewayUrl
import dev.hermeskotlin.core.scratch.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ScratchEditor86Test {
    private val rev = "a".repeat(64)
    private val changed = "b".repeat(64)
    private val newer = "c".repeat(64)

    private inner class Notes : ScratchStorage {
        var local = ScratchDraft()
        var writes = 0
        var fail = false
        var pause: CompletableDeferred<Unit>? = null
        val calls = mutableListOf<String>()
        var reply: ScratchReply = ScratchCopy(null, rev)

        override suspend fun local(chat: ScratchChat) = local
        override suspend fun write(chat: ScratchChat, before: ScratchDraft, after: ScratchDraft): Boolean {
            pause?.await()
            writes++
            if (fail || before != local) return false
            local = after
            return true
        }
        override suspend fun check(chat: ScratchChat): ScratchReply {
            calls += "check"
            pause?.await()
            return reply
        }
        override suspend fun save(chat: ScratchChat, text: String, revision: String): ScratchReply {
            calls += "save:$revision:$text"
            pause?.await()
            return reply
        }
        override suspend fun delete(chat: ScratchChat, revision: String): ScratchReply {
            calls += "delete:$revision"
            return reply
        }
    }

    private suspend fun TestScope.editor(notes: Notes, current: () -> Boolean = { true }): ScratchEditor {
        val owner = checkNotNull(ScratchChat.bind(GatewayUrl.parse("https://gateway.example"),
            AuthUser(userId = "a", provider = "stub"), "default", "s", SignInGate.holding { it }, false))
        return ScratchEditor(this, notes, owner, current = current).also { it.open(); runCurrent() }
    }

    @Test
    fun offlineEditsAreDurableWithoutAnyTransferAndDeletionNeedsConfirmation() = runTest {
        val notes = Notes()
        val editor = editor(notes)
        notes.pause = CompletableDeferred()
        editor.edit("one")
        editor.edit("two")
        editor.edit("final")
        assertTrue(editor.saving)
        assertFalse(editor.canLeave)
        notes.pause?.complete(Unit)
        runCurrent()
        assertTrue(editor.canLeave)
        assertEquals("final", editor(notes).draft?.text)
        editor.ask(ScratchAction.Clear)
        editor.cancel()
        editor.confirm()
        assertEquals("final", notes.local.text)
        editor.ask(ScratchAction.Clear)
        editor.confirm()
        runCurrent()
        assertEquals(ScratchDraft(), notes.local)
        assertTrue(notes.calls.isEmpty())
    }

    @Test
    fun lostNetworkRetryAndConflictDoNotReplaceLocalUntilChosen() = runTest {
        val notes = Notes()
        val editor = editor(notes)
        editor.edit("mine")
        runCurrent()
        editor.ask(ScratchAction.Upload)
        editor.confirm()
        assertTrue(notes.calls.isEmpty())
        notes.reply = ScratchIssue.Offline
        editor.check()
        runCurrent()
        assertEquals(ScratchIssue.Offline, editor.issue)
        assertEquals("mine", notes.local.text)
        notes.reply = ScratchCopy(null, rev)
        editor.check()
        runCurrent()
        assertEquals(listOf("check", "check"), notes.calls)
        notes.reply = ScratchCopy("theirs", changed, conflict = true)
        editor.ask(ScratchAction.Upload)
        assertEquals(2, notes.calls.size)
        editor.confirm()
        runCurrent()
        assertEquals("save:$rev:mine", notes.calls.last())
        assertEquals("mine", notes.local.text)
        assertTrue(editor.remote?.conflict == true)
        assertEquals("theirs", editor.remote?.text)
        editor.ask(ScratchAction.Use)
        editor.confirm()
        runCurrent()
        assertEquals("theirs", notes.local.text)
        assertFalse(editor.remote?.conflict == true)
        assertTrue(notes.local.synced)
        assertEquals(3, notes.calls.size)
    }

    @Test
    fun keepMineUsesSeenRevisionAndServerDeleteLeavesLocal() = runTest {
        val notes = Notes()
        val editor = editor(notes)
        editor.edit("mine")
        runCurrent()
        notes.reply = ScratchCopy("another", rev)
        editor.check()
        runCurrent()
        notes.reply = ScratchCopy("mine", changed)
        editor.ask(ScratchAction.Upload)
        editor.confirm()
        runCurrent()
        assertEquals("save:$rev:mine", notes.calls.last())
        assertTrue(notes.local.synced)
        notes.reply = ScratchCopy(null, newer)
        editor.ask(ScratchAction.Delete)
        assertEquals(2, notes.calls.size)
        editor.confirm()
        runCurrent()
        assertEquals("delete:$changed", notes.calls.last())
        assertEquals("mine", notes.local.text)
        assertFalse(notes.local.synced)
    }

    @Test
    fun switchDropsLateResultsAndRepeatedTapsDoNotDuplicate() = runTest {
        var current = true
        val notes = Notes()
        val editor = editor(notes) { current }
        notes.pause = CompletableDeferred()
        notes.reply = ScratchCopy("remote", rev)
        editor.check()
        editor.check()
        runCurrent()
        assertTrue(editor.busy)
        current = false
        notes.pause?.complete(Unit)
        runCurrent()
        assertEquals(listOf("check"), notes.calls)
        assertNull(editor.remote)
        editor.edit("late")
        runCurrent()
        assertEquals(ScratchDraft(), notes.local)
    }

    @Test
    fun storageFailureKeepsTheTextAndPreventsSyncUntilRetry() = runTest {
        val notes = Notes()
        val editor = editor(notes)
        notes.fail = true
        editor.edit("unsaved")
        runCurrent()
        assertTrue(editor.localError)
        assertFalse(editor.canLeave)
        assertEquals("unsaved", editor.draft?.text)
        editor.check()
        assertTrue(notes.calls.isEmpty())
        notes.fail = false
        editor.retryLocal()
        runCurrent()
        assertEquals("unsaved", notes.local.text)
        assertTrue(editor.canLeave)
        editor.edit("🌙".repeat(4097))
        runCurrent()
        assertTrue(editor.tooLarge)
        assertEquals("unsaved", notes.local.text)
    }
}
